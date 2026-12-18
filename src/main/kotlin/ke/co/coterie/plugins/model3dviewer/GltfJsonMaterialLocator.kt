package ke.co.coterie.plugins.model3dviewer

import com.intellij.json.psi.JsonArray
import com.intellij.json.psi.JsonFile
import com.intellij.json.psi.JsonObject
import com.intellij.json.psi.JsonValue
import com.intellij.openapi.util.TextRange

/**
 * Maps caret/selection ranges inside the glTF JSON (a [JsonFile]) to the material indices
 * they refer to, using JSON PSI so the mapping is position-accurate:
 *
 *  - inside `materials[i]`                -> material i
 *  - inside `meshes[m].primitives[p]`     -> that primitive's material
 *  - inside `meshes[m]` (but no primitive)-> every material used by mesh m
 *  - inside `nodes[n]`                    -> every material of the mesh node n references
 *
 * Ranges spanning several items contribute the union of their materials.
 */
object GltfJsonMaterialLocator {

    fun materialsForRanges(
        psiFile: JsonFile,
        index: GltfMaterialIndex,
        ranges: List<TextRange>
    ): Set<Int> {
        val root = psiFile.topLevelValue as? JsonObject ?: return emptySet()
        val out = mutableSetOf<Int>()
        for (range in ranges) {
            collect(root, index, range, out)
        }
        return out.filterTo(mutableSetOf()) { index.isValidMaterial(it) }
    }

    private fun collect(
        root: JsonObject,
        index: GltfMaterialIndex,
        range: TextRange,
        out: MutableSet<Int>
    ) {
        forEachHit(arrayItems(root, "materials"), range) { i, _ ->
            out.add(i)
        }

        forEachHit(arrayItems(root, "meshes"), range) { m, meshItem ->
            val primitives = (meshItem as? JsonObject)?.let { arrayItems(it, "primitives") } ?: emptyList()
            var matchedPrimitive = false
            forEachHit(primitives, range) { p, _ ->
                matchedPrimitive = true
                index.materialForPrimitive(m, p)?.let { out.add(it) }
            }
            if (!matchedPrimitive) {
                out.addAll(index.materialsForMesh(m))
            }
        }

        forEachHit(arrayItems(root, "nodes"), range) { n, _ ->
            out.addAll(index.materialsForNode(n))
        }
    }

    /**
     * Visits only the array elements whose textRange overlaps [range], using
     * binary search on the sorted, disjoint PSI element ranges (#73).
     */
    private inline fun forEachHit(
        items: List<JsonValue>,
        range: TextRange,
        action: (Int, JsonValue) -> Unit,
    ) {
        if (items.isEmpty()) return
        var lo = 0
        var hi = items.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (items[mid].textRange.endOffset < range.startOffset) {
                lo = mid + 1
            } else {
                hi = mid
            }
        }
        var idx = lo
        while (idx < items.size) {
            val item = items[idx]
            val tr = item.textRange
            if (tr.startOffset > range.endOffset) break
            if (item.hits(range)) {
                action(idx, item)
            }
            idx++
        }
    }

    private fun arrayItems(obj: JsonObject, name: String): List<JsonValue> =
        (obj.findProperty(name)?.value as? JsonArray)?.valueList ?: emptyList()

    private fun JsonValue.hits(range: TextRange): Boolean {
        val tr = textRange
        return if (range.isEmpty) tr.containsOffset(range.startOffset) else tr.intersects(range)
    }
}
