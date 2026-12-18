package ke.co.coterie.plugins.model3dviewer

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.openapi.util.text.StringUtil
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

/**
 * Deduplicates disk reads, JSON parsing, pretty-printing, material indexing, and
 * Model Explorer tree construction across [Model3DTextEditorWithPreview] and
 * [GltfStructurePanel] when opening `.gltf` / `.glb` files (#73).
 */
object GltfDocumentCache {

    data class Entry(
        val prettyJson: String,
        val rootObject: JsonObject?,
        val materialIndex: GltfMaterialIndex?,
        val structureRoot: GltfStructureNode?,
    )

    private data class CacheKey(
        val absolutePath: String,
        val lastModified: Long,
        val length: Long,
    )

    private const val MAX_ENTRIES = 8
    private val prettyGson = GsonBuilder().setPrettyPrinting().create()
    private val cache = ConcurrentHashMap<CacheKey, CompletableFuture<Entry?>>()

    fun load(file: File): Entry? {
        if (!file.exists() || !file.canRead()) return null
        val key = CacheKey(file.absolutePath, file.lastModified(), file.length())
        val existing = cache[key]
        if (existing != null) return existing.join()

        val created = CompletableFuture<Entry?>()
        val winner = cache.putIfAbsent(key, created)
        if (winner != null) return winner.join()

        try {
            val result = compute(file)
            created.complete(result)
            trimIfNeeded(keep = key)
            return result
        } catch (t: Throwable) {
            cache.remove(key, created)
            created.complete(null)
            return null
        }
    }

    fun invalidate(file: File) {
        val path = file.absolutePath
        cache.keys.removeIf { it.absolutePath == path }
    }

    private fun compute(file: File): Entry? {
        val rawJson = GltfAssetParser.readRawGltfJson(file) ?: return null
        val parsedElement = runCatching { JsonParser.parseString(rawJson) }.getOrNull()
        val rootObject = parsedElement?.takeIf { it.isJsonObject }?.asJsonObject
        val formatted = if (parsedElement != null) {
            runCatching { prettyGson.toJson(parsedElement) }.getOrDefault(rawJson)
        } else {
            rawJson
        }
        val normalized = StringUtil.convertLineSeparators(formatted)
        val materialIndex = rootObject?.let { GltfMaterialIndex.fromJsonObject(it) }
        val structureRoot = rootObject?.let { GltfStructureModel.build(it) }
        return Entry(
            prettyJson = normalized,
            rootObject = rootObject,
            materialIndex = materialIndex,
            structureRoot = structureRoot,
        )
    }

    private fun trimIfNeeded(keep: CacheKey) {
        if (cache.size <= MAX_ENTRIES) return
        val iterator = cache.keys.iterator()
        while (cache.size > MAX_ENTRIES && iterator.hasNext()) {
            val candidate = iterator.next()
            if (candidate != keep) {
                cache.remove(candidate)
            }
        }
    }
}
