package ke.co.coterie.plugins.model3dviewer

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt

/**
 * Clean-room parser for Binary (7.x 32-bit and 7.5+ 64-bit) and ASCII FBX files (#31, #67).
 *
 * Extracts header metadata, GlobalSettings (units, up-axis, frame rate), scene objects
 * (Model, Geometry, Material, Texture, Video, Deformer, AnimationStack), and Connections
 * without inflating multi-megabyte vertex or keyframe buffers.
 */
object FbxAssetParser {

    private val BINARY_MAGIC = "Kaydara FBX Binary  \u0000".toByteArray(StandardCharsets.US_ASCII)

    data class FbxObjectInfo(
        val id: Long,
        val kind: String,
        val name: String,
        val subType: String,
        var vertexCount: Int? = null,
        var shadingModel: String? = null,
        var relativeFilename: String? = null,
        var embeddedContentBytes: Int? = null,
    )

    data class FbxConnection(
        val type: String,
        val childId: Long,
        val parentId: Long,
        val property: String? = null,
    )

    data class FbxDocument(
        val isBinary: Boolean,
        val version: Int?,
        val creator: String?,
        val unitScaleFactor: Double?,
        val upAxis: Int?,
        val upAxisSign: Int?,
        val frameRate: Double?,
        val objects: Map<Long, FbxObjectInfo>,
        val connections: List<FbxConnection>,
    ) {
        val versionLabel: String
            get() {
                val fmt = if (isBinary) "Binary FBX" else "ASCII FBX"
                val v = version ?: return fmt
                val major = v / 1000
                val minor = (v % 1000) / 100
                return "$fmt $major.$minor ($v)"
            }

        val unitsLabel: String?
            get() {
                val scale = unitScaleFactor ?: return null
                val unitName = when {
                    kotlin.math.abs(scale - 0.1) < 1e-4 -> "mm"
                    kotlin.math.abs(scale - 1.0) < 1e-4 -> "cm"
                    kotlin.math.abs(scale - 100.0) < 1e-4 -> "m"
                    kotlin.math.abs(scale - 2.54) < 1e-3 -> "in"
                    kotlin.math.abs(scale - 30.48) < 1e-2 -> "ft"
                    else -> "×$scale cm"
                }
                return if (unitName.startsWith("×")) unitName else "$unitName (scale $scale)"
            }

        val upAxisLabel: String?
            get() {
                val axis = when (upAxis) {
                    0 -> "X"
                    1 -> "Y"
                    2 -> "Z"
                    else -> return null
                }
                val sign = if ((upAxisSign ?: 1) < 0) "-" else "+"
                return "$sign$axis-up"
            }

        val frameRateLabel: String?
            get() = frameRate?.takeIf { it > 0.0 }?.let { fps ->
                when {
                    kotlin.math.abs(fps - 24000.0 / 1001.0) < 1e-3 -> "23.976 fps"
                    kotlin.math.abs(fps - fps.roundToInt()) < 1e-2 -> "${fps.roundToInt()} fps"
                    else -> "%.2f fps".format(java.util.Locale.US, fps)
                }
            }
    }

    fun parse(file: File): FbxDocument? {
        if (!file.exists() || !file.canRead() || file.length() < 16) return null
        return runCatching {
            if (isBinaryFbx(file)) parseBinary(file) else parseAscii(file)
        }.getOrNull()
    }

    fun isBinaryFbx(file: File): Boolean {
        if (file.length() < 27) return false
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(BINARY_MAGIC.size)
            val read = raf.read(header)
            if (read < BINARY_MAGIC.size) return false
            return header.contentEquals(BINARY_MAGIC)
        }
    }

    // ---- Binary FBX parser ---------------------------------------------------------

    private data class RecordHeader(
        val endOffset: Long,
        val numProperties: Long,
        val propertyListLen: Long,
        val name: String,
        val propertiesStart: Long,
        val childrenStart: Long,
    ) {
        val isNullRecord: Boolean
            get() = endOffset == 0L && numProperties == 0L && propertyListLen == 0L && name.isEmpty()
    }

    private sealed interface PropVal {
        data class LongVal(val v: Long) : PropVal
        data class DoubleVal(val v: Double) : PropVal
        data class StrVal(val v: String) : PropVal
        data class ArrayHeader(val type: Char, val count: Int, val byteLen: Int) : PropVal
        data class RawHeader(val byteLen: Int) : PropVal
    }

    private fun parseBinary(file: File): FbxDocument? {
        RandomAccessFile(file, "r").use { raf ->
            val fileLen = raf.length()
            if (fileLen < 27) return null
            raf.seek(23)
            val version = raf.readIntLE()
            val is64 = version >= 7500
            val sentinelLen = if (is64) 25L else 13L

            var creator: String? = null
            var unitScale: Double? = null
            var upAxis: Int? = null
            var upAxisSign: Int? = null
            var timeMode: Int? = null
            var customFps: Double? = null
            val objects = LinkedHashMap<Long, FbxObjectInfo>()
            val connections = ArrayList<FbxConnection>()

            while (raf.filePointer + sentinelLen <= fileLen) {
                val top = readRecordHeader(raf, is64, fileLen) ?: break
                if (top.isNullRecord) break
                when (top.name) {
                    "Creator" -> {
                        val props = readProperties(raf, top, maxProps = 1)
                        creator = (props.firstOrNull() as? PropVal.StrVal)?.v
                    }
                    "FBXHeaderExtension" -> {
                        scanChildren(raf, top, is64, fileLen) { child ->
                            if (child.name == "Creator" && creator == null) {
                                val p = readProperties(raf, child, maxProps = 1)
                                creator = (p.firstOrNull() as? PropVal.StrVal)?.v
                            }
                        }
                    }
                    "GlobalSettings" -> {
                        scanChildren(raf, top, is64, fileLen) { child ->
                            if (child.name == "Properties70" || child.name == "Properties60") {
                                scanChildren(raf, child, is64, fileLen) { propNode ->
                                    if (propNode.name == "P" || propNode.name == "Property") {
                                        val props = readProperties(raf, propNode, maxProps = 5)
                                        val key = (props.getOrNull(0) as? PropVal.StrVal)?.v
                                        val value = props.lastOrNull()
                                        when (key) {
                                            "UnitScaleFactor" -> unitScale = value.asDouble()
                                            "UpAxis" -> upAxis = value.asInt()
                                            "UpAxisSign" -> upAxisSign = value.asInt()
                                            "TimeMode" -> timeMode = value.asInt()
                                            "CustomFrameRate" -> customFps = value.asDouble()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "Objects" -> {
                        scanChildren(raf, top, is64, fileLen) { objNode ->
                            val headerProps = readProperties(raf, objNode, maxProps = 3)
                            val id = (headerProps.getOrNull(0) as? PropVal.LongVal)?.v
                            val rawName = (headerProps.getOrNull(1) as? PropVal.StrVal)?.v.orEmpty()
                            val subType = (headerProps.getOrNull(2) as? PropVal.StrVal)?.v.orEmpty()
                            if (id != null) {
                                val info = FbxObjectInfo(
                                    id = id,
                                    kind = objNode.name,
                                    name = cleanFbxObjectName(rawName),
                                    subType = subType,
                                )
                                inspectBinaryObjectChildren(raf, objNode, is64, fileLen, info)
                                objects[id] = info
                            }
                        }
                    }
                    "Connections" -> {
                        scanChildren(raf, top, is64, fileLen) { cNode ->
                            if (cNode.name == "C" || cNode.name == "Connect") {
                                val props = readProperties(raf, cNode, maxProps = 4)
                                val cType = (props.getOrNull(0) as? PropVal.StrVal)?.v ?: return@scanChildren
                                val childId = (props.getOrNull(1) as? PropVal.LongVal)?.v ?: return@scanChildren
                                val parentId = (props.getOrNull(2) as? PropVal.LongVal)?.v ?: return@scanChildren
                                val prop = (props.getOrNull(3) as? PropVal.StrVal)?.v
                                connections.add(FbxConnection(cType, childId, parentId, prop))
                            }
                        }
                    }
                }
                raf.seek(top.endOffset)
            }

            return FbxDocument(
                isBinary = true,
                version = version,
                creator = creator,
                unitScaleFactor = unitScale,
                upAxis = upAxis,
                upAxisSign = upAxisSign,
                frameRate = resolveFrameRate(timeMode, customFps),
                objects = objects,
                connections = connections,
            )
        }
    }

    private fun inspectBinaryObjectChildren(
        raf: RandomAccessFile,
        objNode: RecordHeader,
        is64: Boolean,
        fileLen: Long,
        info: FbxObjectInfo,
    ) {
        when (info.kind) {
            "Geometry" -> {
                scanChildren(raf, objNode, is64, fileLen) { child ->
                    if (child.name == "Vertices") {
                        val p = readProperties(raf, child, maxProps = 1).firstOrNull()
                        if (p is PropVal.ArrayHeader && p.count >= 3) {
                            info.vertexCount = p.count / 3
                        }
                    }
                }
            }
            "Material" -> {
                scanChildren(raf, objNode, is64, fileLen) { child ->
                    if (child.name == "ShadingModel") {
                        val p = readProperties(raf, child, maxProps = 1).firstOrNull()
                        info.shadingModel = (p as? PropVal.StrVal)?.v
                    }
                }
            }
            "Texture", "Video" -> {
                scanChildren(raf, objNode, is64, fileLen) { child ->
                    when (child.name) {
                        "RelativeFilename" -> {
                            val p = readProperties(raf, child, maxProps = 1).firstOrNull()
                            info.relativeFilename = (p as? PropVal.StrVal)?.v?.takeIf { it.isNotBlank() }
                        }
                        "Content" -> {
                            val p = readProperties(raf, child, maxProps = 1).firstOrNull()
                            val size = when (p) {
                                is PropVal.RawHeader -> p.byteLen
                                is PropVal.ArrayHeader -> p.count
                                else -> 0
                            }
                            if (size > 0) info.embeddedContentBytes = size
                        }
                    }
                }
            }
        }
    }

    private inline fun scanChildren(
        raf: RandomAccessFile,
        parent: RecordHeader,
        is64: Boolean,
        fileLen: Long,
        visitor: (RecordHeader) -> Unit,
    ) {
        val sentinelLen = if (is64) 25L else 13L
        val maxEnd = minOf(parent.endOffset, fileLen)
        if (parent.childrenStart >= maxEnd) return
        raf.seek(parent.childrenStart)
        while (raf.filePointer + sentinelLen <= maxEnd) {
            val child = readRecordHeader(raf, is64, maxEnd) ?: break
            if (child.isNullRecord) break
            visitor(child)
            raf.seek(child.endOffset)
        }
    }

    private fun readRecordHeader(raf: RandomAccessFile, is64: Boolean, maxEndOffset: Long): RecordHeader? {
        val minBytes = if (is64) 25 else 13
        if (raf.filePointer + minBytes > maxEndOffset) return null
        val buf = ByteArray(minBytes)
        raf.readFully(buf)
        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        val endOffset: Long
        val numProps: Long
        val propListLen: Long
        val nameLen: Int
        if (is64) {
            endOffset = bb.long
            numProps = bb.long
            propListLen = bb.long
            nameLen = bb.get().toInt() and 0xFF
        } else {
            endOffset = bb.int.toLong() and 0xFFFFFFFFL
            numProps = bb.int.toLong() and 0xFFFFFFFFL
            propListLen = bb.int.toLong() and 0xFFFFFFFFL
            nameLen = bb.get().toInt() and 0xFF
        }
        val name = if (nameLen > 0) {
            if (raf.filePointer + nameLen > maxEndOffset) return null
            val nb = ByteArray(nameLen)
            raf.readFully(nb)
            String(nb, StandardCharsets.UTF_8)
        } else {
            ""
        }
        val propsStart = raf.filePointer
        if (endOffset == 0L && numProps == 0L && propListLen == 0L && name.isEmpty()) {
            return RecordHeader(0L, 0L, 0L, "", propsStart, propsStart)
        }
        if (numProps < 0L || propListLen < 0L) return null
        if (endOffset < propsStart || endOffset > maxEndOffset) return null
        if (propListLen > endOffset - propsStart) return null
        val childrenStart = propsStart + propListLen
        return RecordHeader(endOffset, numProps, propListLen, name, propsStart, childrenStart)
    }

    private fun readProperties(raf: RandomAccessFile, header: RecordHeader, maxProps: Int): List<PropVal> {
        val count = minOf(header.numProperties, maxProps.toLong()).toInt()
        if (count <= 0 || header.propertyListLen <= 0) return emptyList()
        raf.seek(header.propertiesStart)
        val limit = header.childrenStart
        val result = ArrayList<PropVal>(count)
        for (i in 0 until count) {
            if (raf.filePointer >= limit) break
            val typeCode = raf.read().takeIf { it >= 0 }?.toChar() ?: break
            val value: PropVal = when (typeCode) {
                'Y' -> PropVal.LongVal(raf.readShortLE().toLong())
                'C', 'B' -> PropVal.LongVal((raf.read() and 0xFF).toLong())
                'I' -> PropVal.LongVal(raf.readIntLE().toLong())
                'L' -> PropVal.LongVal(raf.readLongLE())
                'F' -> PropVal.DoubleVal(java.lang.Float.intBitsToFloat(raf.readIntLE()).toDouble())
                'D' -> PropVal.DoubleVal(java.lang.Double.longBitsToDouble(raf.readLongLE()))
                'S' -> {
                    val len = raf.readIntLE()
                    if (len < 0 || raf.filePointer + len > limit) break
                    val bytes = ByteArray(len)
                    raf.readFully(bytes)
                    PropVal.StrVal(String(bytes, StandardCharsets.UTF_8))
                }
                'R' -> {
                    val len = raf.readIntLE()
                    if (len < 0 || raf.filePointer + len > limit) break
                    raf.seek(raf.filePointer + len)
                    PropVal.RawHeader(len)
                }
                'f', 'd', 'l', 'i', 'b' -> {
                    if (raf.filePointer + 12 > limit) break
                    val arrLen = raf.readIntLE()
                    val encoding = raf.readIntLE()
                    val compLen = raf.readIntLE()
                    val skipBytes = if (encoding == 1) compLen.toLong() else {
                        val elemWidth = when (typeCode) {
                            'd', 'l' -> 8L
                            'f', 'i' -> 4L
                            else -> 1L
                        }
                        arrLen.toLong() * elemWidth
                    }
                    if (skipBytes < 0 || raf.filePointer + skipBytes > limit) break
                    raf.seek(raf.filePointer + skipBytes)
                    PropVal.ArrayHeader(typeCode, arrLen, skipBytes.toInt())
                }
                else -> break
            }
            result.add(value)
        }
        return result
    }

    // ---- ASCII FBX parser ----------------------------------------------------------

    private val ASCII_VERSION_RE = Regex("""FBX\s+(\d+)\.(\d+)\.(\d+)""", RegexOption.IGNORE_CASE)
    private val FBX_VERSION_PROP_RE = Regex("""FBXVersion:\s*(\d+)""")
    private val CREATOR_RE = Regex("""Creator:\s*"([^"]*)"""")
    private val PROP70_RE = Regex("""P:\s*"([^"]+)"\s*,\s*"[^"]*"\s*,\s*"[^"]*"\s*,\s*"[^"]*"\s*,\s*([^\r\n]+)""")
    private val OBJECT_HEADER_RE =
        Regex("""^\s*(Model|Geometry|Material|Texture|Video|Deformer|AnimationStack|AnimationLayer|NodeAttribute):\s*(-?\d+)\s*,\s*"([^"]*)"\s*,\s*"([^"]*)"\s*\{""")
    private val CONNECTION_RE =
        Regex("""^\s*C:\s*"([A-Z]+)"\s*,\s*(-?\d+)\s*,\s*(-?\d+)(?:\s*,\s*"([^"]*)")?""")
    private val VERTICES_COUNT_RE = Regex("""^\s*Vertices:\s*\*(\d+)\s*\{""")
    private val SHADING_MODEL_RE = Regex("""^\s*ShadingModel:\s*"([^"]*)"""")
    private val RELATIVE_FILE_RE = Regex("""^\s*RelativeFilename:\s*"([^"]*)"""")

    private fun parseAscii(file: File): FbxDocument? {
        var sawFbxMarker = false
        var version: Int? = null
        var creator: String? = null
        var unitScale: Double? = null
        var upAxis: Int? = null
        var upAxisSign: Int? = null
        var timeMode: Int? = null
        var customFps: Double? = null
        val objects = LinkedHashMap<Long, FbxObjectInfo>()
        val connections = ArrayList<FbxConnection>()

        var currentObject: FbxObjectInfo? = null
        var currentObjDepth = 0
        var braceDepth = 0
        var inGlobalSettings = false
        var globalSettingsDepth = 0

        file.bufferedReader(StandardCharsets.UTF_8).useLines { lines ->
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.startsWith(";")) {
                    if (trimmed.contains("FBX", ignoreCase = true)) {
                        sawFbxMarker = true
                        if (version == null) {
                            ASCII_VERSION_RE.find(trimmed)?.let { m ->
                                val maj = m.groupValues[1].toIntOrNull() ?: 7
                                val min = m.groupValues[2].toIntOrNull() ?: 0
                                val rev = m.groupValues[3].toIntOrNull() ?: 0
                                version = maj * 1000 + min * 100 + rev * 10
                            }
                        }
                    }
                    continue
                }
                if (trimmed.isEmpty()) continue

                if (version == null) {
                    FBX_VERSION_PROP_RE.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                        version = it
                        sawFbxMarker = true
                    }
                }
                if (creator == null && trimmed.startsWith("Creator:")) {
                    creator = CREATOR_RE.find(trimmed)?.groupValues?.getOrNull(1)
                    sawFbxMarker = true
                }
                if (trimmed.startsWith("GlobalSettings:")) {
                    inGlobalSettings = true
                    globalSettingsDepth = braceDepth
                    sawFbxMarker = true
                }
                if (inGlobalSettings && trimmed.startsWith("P:")) {
                    PROP70_RE.find(trimmed)?.let { m ->
                        val key = m.groupValues[1]
                        val rawVal = m.groupValues[2].trim().trim('"')
                        when (key) {
                            "UnitScaleFactor" -> unitScale = rawVal.toDoubleOrNull()
                            "UpAxis" -> upAxis = rawVal.toIntOrNull()
                            "UpAxisSign" -> upAxisSign = rawVal.toIntOrNull()
                            "TimeMode" -> timeMode = rawVal.toIntOrNull()
                            "CustomFrameRate" -> customFps = rawVal.toDoubleOrNull()
                        }
                    }
                }

                OBJECT_HEADER_RE.find(trimmed)?.let { m ->
                    val kind = m.groupValues[1]
                    val id = m.groupValues[2].toLongOrNull()
                    val rawName = m.groupValues[3]
                    val subType = m.groupValues[4]
                    if (id != null) {
                        val obj = FbxObjectInfo(id, kind, cleanFbxObjectName(rawName), subType)
                        objects[id] = obj
                        currentObject = obj
                        currentObjDepth = braceDepth
                        sawFbxMarker = true
                    }
                }

                currentObject?.let { obj ->
                    when (obj.kind) {
                        "Geometry" -> VERTICES_COUNT_RE.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                            if (it >= 3) obj.vertexCount = it / 3
                        }
                        "Material" -> SHADING_MODEL_RE.find(trimmed)?.groupValues?.getOrNull(1)?.let {
                            obj.shadingModel = it
                        }
                        "Texture", "Video" -> RELATIVE_FILE_RE.find(trimmed)?.groupValues?.getOrNull(1)?.let {
                            if (it.isNotBlank()) obj.relativeFilename = it
                        }
                    }
                }

                CONNECTION_RE.find(trimmed)?.let { m ->
                    val cType = m.groupValues[1]
                    val childId = m.groupValues[2].toLongOrNull()
                    val parentId = m.groupValues[3].toLongOrNull()
                    val prop = m.groupValues.getOrNull(4)?.takeIf { it.isNotEmpty() }
                    if (childId != null && parentId != null) {
                        connections.add(FbxConnection(cType, childId, parentId, prop))
                        sawFbxMarker = true
                    }
                }

                forEachStructuralBrace(trimmed) { ch ->
                    if (ch == '{') braceDepth++
                    else if (ch == '}') {
                        braceDepth = maxOf(0, braceDepth - 1)
                        if (currentObject != null && braceDepth <= currentObjDepth) {
                            currentObject = null
                        }
                        if (inGlobalSettings && braceDepth <= globalSettingsDepth) {
                            inGlobalSettings = false
                        }
                    }
                }
            }
        }

        if (!sawFbxMarker && objects.isEmpty()) return null
        return FbxDocument(
            isBinary = false,
            version = version,
            creator = creator,
            unitScaleFactor = unitScale,
            upAxis = upAxis,
            upAxisSign = upAxisSign,
            frameRate = resolveFrameRate(timeMode, customFps),
            objects = objects,
            connections = connections,
        )
    }

    // ---- Shared utilities ----------------------------------------------------------

    internal fun cleanFbxObjectName(raw: String): String {
        val nulIdx = raw.indexOf('\u0000')
        val withoutBinaryClass = if (nulIdx >= 0) raw.substring(0, nulIdx) else raw
        return withoutBinaryClass
            .substringAfter("::", withoutBinaryClass)
            .trim()
    }

    internal fun sanitizeThreeName(name: String): String =
        name.replace(Regex("""[\s.:/\\]+"""), "_")

    private inline fun forEachStructuralBrace(line: String, onBrace: (Char) -> Unit) {
        var inString = false
        var escaped = false
        for (ch in line) {
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                continue
            }
            when (ch) {
                ';' -> return
                '"' -> inString = true
                '{', '}' -> onBrace(ch)
            }
        }
    }

    internal fun resolveFrameRate(timeMode: Int?, customFps: Double?): Double? {
        if (timeMode == 14) return customFps?.takeIf { it > 0.0 }
        val standard = when (timeMode) {
            1 -> 120.0
            2 -> 100.0
            3 -> 60.0
            4 -> 50.0
            5 -> 48.0
            6, 7 -> 30.0
            8, 9 -> 30000.0 / 1001.0
            10 -> 25.0
            11 -> 24.0
            12 -> 1000.0
            13 -> 24000.0 / 1001.0
            15 -> 96.0
            16 -> 72.0
            17 -> 60000.0 / 1001.0
            18 -> 120000.0 / 1001.0
            else -> null
        }
        return standard ?: customFps?.takeIf { it > 0.0 }
    }

    private fun PropVal?.asDouble(): Double? = when (this) {
        is PropVal.DoubleVal -> v
        is PropVal.LongVal -> v.toDouble()
        else -> null
    }

    private fun PropVal?.asInt(): Int? = when (this) {
        is PropVal.LongVal -> v.toInt()
        is PropVal.DoubleVal -> v.toInt()
        else -> null
    }

    private fun RandomAccessFile.readShortLE(): Short {
        val b0 = read()
        val b1 = read()
        return ((b1 shl 8) or (b0 and 0xFF)).toShort()
    }

    private fun RandomAccessFile.readIntLE(): Int {
        val b0 = read() and 0xFF
        val b1 = read() and 0xFF
        val b2 = read() and 0xFF
        val b3 = read() and 0xFF
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    private fun RandomAccessFile.readLongLE(): Long {
        val lo = readIntLE().toLong() and 0xFFFFFFFFL
        val hi = readIntLE().toLong() and 0xFFFFFFFFL
        return lo or (hi shl 32)
    }
}
