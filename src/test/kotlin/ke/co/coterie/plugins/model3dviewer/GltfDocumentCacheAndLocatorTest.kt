package ke.co.coterie.plugins.model3dviewer

import com.intellij.json.psi.JsonFile
import com.intellij.openapi.util.TextRange
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class GltfDocumentCacheAndLocatorTest : BasePlatformTestCase() {

    private val sampleGltf = """
        {
          "asset": { "version": "2.0" },
          "materials": [
            { "name": "Hull" },
            { "name": "Glass" },
            { "name": "Trim" }
          ],
          "meshes": [
            {
              "name": "Body",
              "primitives": [
                { "attributes": { "POSITION": 0 }, "material": 0 },
                { "attributes": { "POSITION": 1 }, "material": 2 }
              ]
            },
            {
              "name": "Canopy",
              "primitives": [
                { "attributes": { "POSITION": 2 }, "material": 1 }
              ]
            }
          ],
          "nodes": [
            { "name": "Root", "children": [1, 2] },
            { "name": "BodyNode", "mesh": 0 },
            { "name": "CanopyNode", "mesh": 1 }
          ],
          "scenes": [{ "nodes": [0] }],
          "scene": 0
        }
    """.trimIndent()

    fun testCacheDeduplicatesAndInvalidatesOnStampChange() {
        val tempFile = Files.createTempFile("cache-test-", ".gltf").toFile()
        try {
            tempFile.writeText(sampleGltf)
            val originalMtime = tempFile.lastModified()
            val first = GltfDocumentCache.load(tempFile)
            assertNotNull(first)
            val second = GltfDocumentCache.load(tempFile)
            assertSame("Unchanged file must reuse cached parsed document", first, second)
            assertEquals(3, first!!.materialIndex!!.materialCount)
            assertNotNull(first.structureRoot)

            tempFile.writeText(sampleGltf.replace("\"Trim\"", "\"Chrome\""))
            tempFile.setLastModified(originalMtime + 5_000L)
            val reloaded = GltfDocumentCache.load(tempFile)
            assertNotNull(reloaded)
            assertNotSame("Modified file must invalidate cached entry", first, reloaded)
            assertTrue(reloaded!!.prettyJson.contains("Chrome"))
        } finally {
            GltfDocumentCache.invalidate(tempFile)
            tempFile.delete()
        }
    }

    fun testGlbBinaryExtractionInCache() {
        val tempGlb = Files.createTempFile("cache-test-", ".glb").toFile()
        try {
            writeMinimalGlb(tempGlb, sampleGltf)
            val entry = GltfDocumentCache.load(tempGlb)
            assertNotNull(entry)
            val materialIndex = entry!!.materialIndex!!
            assertEquals(setOf(0, 2), materialIndex.materialsForMesh(0))
            assertEquals(setOf(0, 2), materialIndex.materialsForNode(1))
            assertEquals(setOf(1), materialIndex.materialsForNode(2))
        } finally {
            GltfDocumentCache.invalidate(tempGlb)
            tempGlb.delete()
        }
    }

    fun testBinarySearchLocatorMapsMaterialsMeshesAndNodes() {
        val tempFile = Files.createTempFile("locator-test-", ".gltf").toFile()
        try {
            tempFile.writeText(sampleGltf)
            val entry = GltfDocumentCache.load(tempFile)!!
            val pretty = entry.prettyJson
            val index = entry.materialIndex!!

            val psiFile = myFixture.configureByText(
                com.intellij.json.JsonFileType.INSTANCE,
                pretty,
            ) as JsonFile

            val glassOffset = pretty.indexOf("\"Glass\"")
            assertEquals(
                setOf(1),
                GltfJsonMaterialLocator.materialsForRanges(
                    psiFile,
                    index,
                    listOf(TextRange(glassOffset, glassOffset)),
                ),
            )

            val bodyOffset = pretty.indexOf("\"Body\"")
            assertEquals(
                setOf(0, 2),
                GltfJsonMaterialLocator.materialsForRanges(
                    psiFile,
                    index,
                    listOf(TextRange(bodyOffset, bodyOffset)),
                ),
            )

            val bodyNodeOffset = pretty.indexOf("\"BodyNode\"")
            val canopyNodeOffset = pretty.indexOf("\"CanopyNode\"")
            assertEquals(
                setOf(0, 2),
                GltfJsonMaterialLocator.materialsForRanges(
                    psiFile,
                    index,
                    listOf(TextRange(bodyNodeOffset, bodyNodeOffset)),
                ),
            )
            assertEquals(
                setOf(0, 1, 2),
                GltfJsonMaterialLocator.materialsForRanges(
                    psiFile,
                    index,
                    listOf(TextRange(bodyNodeOffset, canopyNodeOffset)),
                ),
            )
        } finally {
            GltfDocumentCache.invalidate(tempFile)
            tempFile.delete()
        }
    }

    private fun writeMinimalGlb(target: File, json: String) {
        val raw = json.toByteArray(Charsets.UTF_8)
        val paddedLen = (raw.size + 3) and -4
        val jsonChunk = ByteArray(paddedLen) { idx -> if (idx < raw.size) raw[idx] else 0x20 }
        val totalLen = 12 + 8 + paddedLen
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(0x46546C67) // "glTF"
        buf.putInt(2)
        buf.putInt(totalLen)
        buf.putInt(paddedLen)
        buf.putInt(0x4E4F534A) // "JSON"
        buf.put(jsonChunk)
        target.writeBytes(buf.array())
    }
}
