package ke.co.coterie.plugins.model3dviewer

import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Maps opaque per-file tokens to the on-disk directory that backs a viewer.
 *
 * The bundled viewer app is served from plugin resources; the actual model and
 * its relative assets (e.g. a glTF's `Textures/foo.png`) are served straight
 * from disk. To avoid exposing the whole filesystem, each opened model is
 * registered under a random token whose resolution is confined to a single
 * base directory, and any path-traversal attempt that escapes it is rejected.
 *
 * When the model lives inside the open project, the project root is used as the
 * base and the model is addressed by its project-relative path. This lets a
 * model reference sibling assets that sit outside its own folder (for example a
 * glTF whose textures live in a `../glTF/` directory) while still refusing any
 * path that escapes the project. When the model is outside the project (or no
 * project root is known), the base falls back to the model's own directory.
 *
 * Because the project root can be a wide base, resolution is additionally
 * confined to an allowlist of model/texture/buffer file extensions, so a
 * malicious model cannot reference arbitrary non-asset project files (source
 * code, `.env`, `.git` internals, etc.) as external buffers or images.
 */
object Model3DAssetRegistry {

    /**
     * File extensions that may be served from disk: model containers, their
     * geometry/material sidecars, and texture image formats the viewer loads.
     * Anything else (source code, configs, secrets, extension-less files) is
     * rejected even when it sits within the traversal base.
     */
    private val ALLOWED_ASSET_EXTENSIONS = setOf(
        // Model containers and sidecars.
        "gltf", "glb", "obj", "mtl", "stl", "bin",
        "ply", "dae", "3mf", "3ds", "amf", "wrl", "vrml", "drc", "usdz", "fbx",
        // Texture / image formats.
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "tga",
        "ktx2", "ktx", "basis", "dds", "hdr", "exr",
    )

    /**
     * Model formats whose exporters commonly embed machine-local paths or bare
     * texture filenames (glTF/GLB intentionally excluded to preserve strict URI
     * resolution for `.bin` buffers and relative textures).
     */
    private val SIBLING_FALLBACK_MODEL_EXTENSIONS = setOf(
        "fbx", "obj", "dae", "3ds", "wrl", "vrml", "3mf", "amf",
    )

    /** Texture/material sidecar extensions eligible for sibling compatibility lookup. */
    private val SIBLING_FALLBACK_ASSET_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "tga",
        "ktx2", "ktx", "basis", "dds", "hdr", "exr", "mtl",
    )

    private data class Entry(
        val baseDir: Path,
        val urlPath: String,
        val modelDir: Path,
        val modelStem: String,
        val modelExt: String,
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    /**
     * Register a model file, returning a token used to build viewer URLs.
     *
     * @param modelFile the model file on disk.
     * @param projectRoot the open project's root directory, if any. When the
     *   model is inside it, the whole project becomes the traversal boundary.
     */
    fun register(modelFile: Path, projectRoot: Path? = null): String {
        val normalized = modelFile.toAbsolutePath().normalize()
        val modelDir = normalized.parent ?: normalized
        val fileNameStr = normalized.fileName.toString()
        val modelStem = fileNameStr.substringBeforeLast('.')
        val modelExt = fileNameStr.substringAfterLast('.', "").lowercase()
        val root = projectRoot?.toAbsolutePath()?.normalize()
        val (baseDir, relPath) =
            if (root != null && normalized != root && normalized.startsWith(root)) {
                root to root.relativize(normalized)
            } else {
                modelDir to normalized.fileName
            }
        // Path.toString() uses the OS separator; rebuild with '/' for URLs.
        val urlPath = relPath.joinToString("/") { it.toString() }
        val token = UUID.randomUUID().toString().replace("-", "")
        entries[token] = Entry(baseDir, urlPath, modelDir, modelStem, modelExt)
        return token
    }

    fun unregister(token: String) {
        entries.remove(token)
    }

    /**
     * The URL path (relative to the token) that addresses the main model file,
     * e.g. `RobotExpressive.glb` or `models/gltf/Helmet/glTF/Helmet.gltf`.
     */
    fun urlPath(token: String): String? = entries[token]?.urlPath

    /**
     * Resolve a relative path against the token's base directory. Returns null
     * if the token is unknown, the resolved path escapes the base directory
     * (path-traversal guard), or the file is not an allowlisted asset type.
     *
     * For FBX/OBJ/3DS models that embed authoring-machine paths or bare texture
     * filenames in `RelativeFilename` (#64), falls back to confined sibling
     * directories (`<modelDir>`, `<modelDir>/textures`, `<modelDir>/Textures`,
     * `<modelDir>/<stem>.fbm`) when the direct path is missing, while still
     * enforcing `baseDir` containment and [ALLOWED_ASSET_EXTENSIONS].
     */
    fun resolve(token: String, relativePath: String): Path? {
        val entry = entries[token] ?: return null
        val cleaned = relativePath.replace('\\', '/').trimStart('/')
        if (cleaned.isEmpty()) return null
        val base = entry.baseDir.toAbsolutePath().normalize()
        val realBase = runCatching { base.toRealPath() }.getOrDefault(base)
        val mainModel = base.resolve(entry.urlPath).normalize()

        val hasWindowsDrive = cleaned.length >= 3 && cleaned[0].isLetter() && cleaned[1] == ':' && cleaned[2] == '/'
        val direct = if (hasWindowsDrive) null else runCatching { base.resolve(cleaned).normalize() }.getOrNull()
        if (direct != null && direct.startsWith(base)) {
            val ext = direct.fileName.toString().substringAfterLast('.', "").lowercase()
            val allowed = ext in ALLOWED_ASSET_EXTENSIONS || direct == mainModel
            if (java.nio.file.Files.exists(direct, java.nio.file.LinkOption.NOFOLLOW_LINKS) ||
                java.nio.file.Files.isSymbolicLink(direct)
            ) {
                val realDirect = runCatching { direct.toRealPath() }.getOrNull()
                if (allowed && realDirect != null && realDirect.startsWith(realBase) &&
                    java.nio.file.Files.isRegularFile(realDirect)
                ) {
                    return direct
                }
                // Reject symlinks escaping realBase rather than returning an unsafe path.
                return resolveSiblingFallback(entry, base, realBase, cleaned)
            }
            // Direct path does not exist on disk: try confined sibling texture fallback
            // for formats that need it; otherwise preserve `direct` (when allowed and its
            // existing ancestors stay inside `realBase`) so callers produce a clean 404.
            val fallback = resolveSiblingFallback(entry, base, realBase, cleaned)
            if (fallback != null) return fallback
            return if (allowed && isWithinRealBase(direct, base, realBase)) direct else null
        }

        return resolveSiblingFallback(entry, base, realBase, cleaned)
    }

    private fun resolveSiblingFallback(entry: Entry, base: Path, realBase: Path, cleaned: String): Path? {
        if (entry.modelExt !in SIBLING_FALLBACK_MODEL_EXTENSIONS) return null
        val bareName = cleaned.substringAfterLast('/')
        if (bareName.isEmpty() || bareName == "." || bareName == "..") return null
        val ext = bareName.substringAfterLast('.', "").lowercase()
        if (ext !in SIBLING_FALLBACK_ASSET_EXTENSIONS) return null

        val dir = entry.modelDir
        val candidates = listOf(
            dir.resolve(bareName),
            dir.resolve("textures").resolve(bareName),
            dir.resolve("Textures").resolve(bareName),
            dir.resolve("${entry.modelStem}.fbm").resolve(bareName),
        )
        for (candidate in candidates) {
            val norm = candidate.toAbsolutePath().normalize()
            if (!norm.startsWith(base)) continue
            val realCandidate = runCatching { norm.toRealPath() }.getOrNull() ?: continue
            if (realCandidate.startsWith(realBase) && java.nio.file.Files.isRegularFile(realCandidate)) {
                return norm
            }
        }
        return null
    }

    private fun isWithinRealBase(path: Path, base: Path, realBase: Path): Boolean {
        var cur: Path? = path
        while (cur != null && cur.startsWith(base)) {
            if (java.nio.file.Files.exists(cur, java.nio.file.LinkOption.NOFOLLOW_LINKS) ||
                java.nio.file.Files.isSymbolicLink(cur)
            ) {
                val realCur = runCatching { cur.toRealPath() }.getOrNull() ?: return false
                if (!realCur.startsWith(realBase)) return false
            }
            if (cur == base) break
            cur = cur.parent
        }
        return true
    }
}
