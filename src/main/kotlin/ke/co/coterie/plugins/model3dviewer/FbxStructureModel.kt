package ke.co.coterie.plugins.model3dviewer

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Builds the Model Explorer [GltfStructureNode] tree for Binary and ASCII `.fbx` files (#67),
 * exposing FBX metadata (version, creator, units, up-axis, frame rate, counts), hierarchical
 * `Model` scene graph (meshes, bones, cameras, lights, nulls), Lambert/Phong materials,
 * deformers/morph channels, textures, and animation clips.
 */
object FbxStructureModel {

    private data class CacheKey(val path: String, val lastModified: Long, val length: Long)
    private val cache = ConcurrentHashMap<CacheKey, GltfStructureNode>()

    fun load(file: File): GltfStructureNode? {
        if (!file.exists() || !file.canRead()) return null
        val key = CacheKey(file.absolutePath, file.lastModified(), file.length())
        cache[key]?.let { return it }
        val doc = FbxAssetParser.parse(file) ?: return null
        val built = build(doc)
        if (cache.size >= 8) cache.clear()
        cache[key] = built
        return built
    }

    fun invalidate(file: File) {
        val path = file.absolutePath
        cache.keys.removeIf { it.path == path }
    }

    fun build(doc: FbxAssetParser.FbxDocument): GltfStructureNode {
        val childrenByParent = HashMap<Long, MutableList<Long>>()
        val ooChildrenByParent = HashMap<Long, MutableList<Long>>()
        for (conn in doc.connections) {
            childrenByParent.getOrPut(conn.parentId) { mutableListOf() }.add(conn.childId)
            if (conn.type.equals("OO", ignoreCase = true)) {
                ooChildrenByParent.getOrPut(conn.parentId) { mutableListOf() }.add(conn.childId)
            }
        }

        val models = doc.objects.values.filter { it.kind == "Model" }
        val geometries = doc.objects.values.filter { it.kind == "Geometry" }
        val materials = doc.objects.values.filter { it.kind == "Material" }
        val textures = doc.objects.values.filter { it.kind == "Texture" }
        val videos = doc.objects.values.associateBy({ it.id }, { it })
        val deformers = doc.objects.values.filter { it.kind == "Deformer" }
        val animStacks = doc.objects.values.filter { it.kind == "AnimationStack" }

        val totalVerts = geometries.sumOf { it.vertexCount ?: 0 }
        val boneCount = models.count { it.subType.equals("LimbNode", ignoreCase = true) }

        val categories = mutableListOf<GltfStructureNode>()

        // 1. Metadata summary (#67)
        val metadataRows = buildList {
            add(GltfStructureNode("Format", doc.versionLabel))
            doc.creator?.takeIf { it.isNotBlank() }?.let { add(GltfStructureNode("Creator", it)) }
            doc.unitsLabel?.let { add(GltfStructureNode("Units", it)) }
            doc.upAxisLabel?.let { add(GltfStructureNode("Up Axis", it)) }
            doc.frameRateLabel?.let { add(GltfStructureNode("Frame Rate", it)) }
            add(GltfStructureNode("Vertices", totalVerts.toString()))
            add(GltfStructureNode("Geometries", geometries.size.toString()))
            add(GltfStructureNode("Materials", "${materials.size} (Lambert/Phong)"))
            add(GltfStructureNode("Skeleton Bones", boneCount.toString()))
            add(GltfStructureNode("Animation Clips", animStacks.size.toString()))
        }
        categories += GltfStructureNode("Metadata", doc.versionLabel, children = metadataRows)

        // 2. Scene Hierarchy (Model graph: meshes, bones, cameras, lights, nulls) (#67)
        // Restrict parent/child scene-graph links to object-object ("OO") connections so
        // property links ("OP", e.g. Camera LookAtProperty) do not reparent target models.
        val modelIds = models.mapTo(HashSet()) { it.id }
        val childModelParent = HashMap<Long, Long>()
        for (conn in doc.connections) {
            if (!conn.type.equals("OO", ignoreCase = true)) continue
            if (conn.childId in modelIds && (conn.parentId == 0L || conn.parentId in modelIds)) {
                childModelParent.putIfAbsent(conn.childId, conn.parentId)
            }
        }
        val rootModels = models.filter { (childModelParent[it.id] ?: 0L) == 0L }
        if (rootModels.isNotEmpty()) {
            val visited = HashSet<Long>()
            fun buildModelSubtree(model: FbxAssetParser.FbxObjectInfo): GltfStructureNode {
                visited.add(model.id)
                val allConnectedObjs = childrenByParent[model.id].orEmpty().mapNotNull { doc.objects[it] }
                val ooConnectedObjs = ooChildrenByParent[model.id].orEmpty().mapNotNull { doc.objects[it] }
                val geomVerts = ooConnectedObjs.filter { it.kind == "Geometry" }.sumOf { it.vertexCount ?: 0 }
                val matCount = allConnectedObjs.count { it.kind == "Material" }
                val subModelChildren = ooConnectedObjs
                    .filter { it.kind == "Model" && it.id !in visited }
                    .map { buildModelSubtree(it) }

                val role = when (model.subType.lowercase()) {
                    "mesh" -> "mesh"
                    "limbnode" -> "bone"
                    "camera" -> "camera"
                    "light" -> "light"
                    "null", "" -> "node"
                    else -> model.subType.lowercase()
                }
                val details = buildList {
                    add(role)
                    if (geomVerts > 0) add("$geomVerts verts")
                    if (matCount > 0) add("$matCount mat(s)")
                }.joinToString(" · ")

                val displayLabel = model.name.ifEmpty { "Model ${model.id}" }
                val candidateNames = candidateNamesFor(model.name)
                return GltfStructureNode(
                    label = displayLabel,
                    secondary = details,
                    highlightKind = if (role == "mesh") "mesh" else "node",
                    highlightNames = candidateNames,
                    children = subModelChildren,
                )
            }
            val hierarchyNodes = rootModels.map { buildModelSubtree(it) }
            categories += GltfStructureNode(
                label = "Scene Hierarchy (${models.size})",
                children = hierarchyNodes,
            )
        }

        // 3. Materials (Lambert / Phong shading info) (#67)
        if (materials.isNotEmpty()) {
            val matNodes = materials.mapIndexed { idx, mat ->
                val shading = mat.shadingModel?.replaceFirstChar { it.uppercase() } ?: "Phong"
                val texCount = childrenByParent[mat.id].orEmpty().count { doc.objects[it]?.kind == "Texture" }
                val detail = buildList {
                    add("$shading (non-PBR)")
                    if (texCount > 0) add("$texCount texture(s)")
                }.joinToString(" · ")
                val label = mat.name.ifEmpty { "Material $idx" }
                GltfStructureNode(
                    label = label,
                    secondary = detail,
                    highlightKind = "material",
                    highlightNames = candidateNamesFor(mat.name),
                )
            }
            categories += GltfStructureNode("Materials (${materials.size})", children = matNodes)
        }

        // 4. Textures (embedded Video Content vs external RelativeFilename) (#64, #67)
        if (textures.isNotEmpty()) {
            val texNodes = textures.mapIndexed { idx, tex ->
                val video = childrenByParent[tex.id].orEmpty()
                    .asSequence()
                    .mapNotNull { videos[it] }
                    .firstOrNull { it.kind == "Video" }
                val relPath = tex.relativeFilename ?: video?.relativeFilename
                val embeddedBytes = video?.embeddedContentBytes
                val sourceLabel = when {
                    embeddedBytes != null && embeddedBytes > 0 -> "embedded (${embeddedBytes} B)"
                    !relPath.isNullOrBlank() -> relPath.replace('\\', '/').substringAfterLast('/')
                    else -> "external"
                }
                GltfStructureNode(
                    label = tex.name.ifEmpty { "Texture $idx" },
                    secondary = sourceLabel,
                )
            }
            categories += GltfStructureNode("Textures (${textures.size})", children = texNodes)
        }

        // 5. Skins & Morph Targets (#66, #67)
        val skins = deformers.filter { it.subType.equals("Skin", ignoreCase = true) }
        val blendChannels = deformers.filter { it.subType.equals("BlendShapeChannel", ignoreCase = true) }
        if (skins.isNotEmpty() || blendChannels.isNotEmpty()) {
            val defNodes = buildList {
                skins.forEachIndexed { idx, skin ->
                    val clusters = childrenByParent[skin.id].orEmpty().count {
                        doc.objects[it]?.subType?.equals("Cluster", ignoreCase = true) == true
                    }
                    add(GltfStructureNode(skin.name.ifEmpty { "Skin $idx" }, "skin · $clusters cluster(s)"))
                }
                blendChannels.forEachIndexed { idx, ch ->
                    add(GltfStructureNode(ch.name.ifEmpty { "Morph $idx" }, "morph target"))
                }
            }
            categories += GltfStructureNode("Deformers & Morphs (${defNodes.size})", children = defNodes)
        }

        // 6. Animation Clips (AnimationStacks) (#66, #67)
        if (animStacks.isNotEmpty()) {
            val clipNodes = animStacks.mapIndexed { idx, stack ->
                val layers = childrenByParent[stack.id].orEmpty().count { doc.objects[it]?.kind == "AnimationLayer" }
                val detail = if (layers > 0) "$layers layer(s)" else "take"
                GltfStructureNode(stack.name.ifEmpty { "Clip $idx" }, detail)
            }
            categories += GltfStructureNode("Animations (${animStacks.size})", children = clipNodes)
        }

        val rootSummary = listOfNotNull(doc.versionLabel, doc.unitsLabel, doc.upAxisLabel)
            .joinToString(" · ")
            .ifEmpty { null }
        return GltfStructureNode(
            label = "FBX",
            secondary = rootSummary,
            children = categories,
        )
    }

    private fun candidateNamesFor(rawName: String): List<String> {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return emptyList()
        val sanitized = FbxAssetParser.sanitizeThreeName(trimmed)
        return if (sanitized == trimmed) listOf(trimmed) else listOf(trimmed, sanitized)
    }
}
