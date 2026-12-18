package ke.co.coterie.plugins.model3dviewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import javax.swing.JLabel

class FbxParserAndSiblingAssetsTest {

    @Test
    fun parsesBinary75And74FbxMetadataAndHierarchy() {
        for ((res, expectedVer) in listOf(
            "models/sample_binary.fbx" to "Binary FBX 7.5 (7500)",
            "models/sample_binary74.fbx" to "Binary FBX 7.4 (7400)",
        )) {
            val file = File(javaClass.classLoader.getResource(res)!!.toURI())
            val doc = FbxAssetParser.parse(file)
            assertNotNull("Expected $res to parse", doc)
            assertTrue(doc!!.isBinary)
            assertEquals(expectedVer, doc.versionLabel)
            assertEquals("CleanRoomExporter 1.0", doc.creator)
            assertEquals("m (scale 100.0)", doc.unitsLabel)
            assertEquals("+Z-up", doc.upAxisLabel)
            assertEquals("24 fps", doc.frameRateLabel)

            val tree = FbxStructureModel.build(doc)
            assertEquals("FBX", tree.label)
            val hierarchy = tree.children.first { it.label.startsWith("Scene Hierarchy") }
            assertEquals(1, hierarchy.children.size)
            val cubeMesh = hierarchy.children.single()
            assertEquals("Cube Mesh", cubeMesh.label)
            assertEquals("mesh", cubeMesh.highlightKind)
            assertEquals(listOf("Cube Mesh", "Cube_Mesh"), cubeMesh.highlightNames)
            assertTrue(cubeMesh.secondary!!.contains("8 verts"))
            assertEquals("RootBone", cubeMesh.children.single().label)

            val materials = tree.children.first { it.label.startsWith("Materials") }
            assertEquals("LambertMat", materials.children.single().label)
            assertTrue(materials.children.single().secondary!!.contains("Lambert (non-PBR)"))

            val anims = tree.children.first { it.label.startsWith("Animations") }
            assertEquals("WalkCycle", anims.children.single().label)
        }
    }

    @Test
    fun parsesAsciiFbxStructureAndMorphs() {
        val file = File(javaClass.classLoader.getResource("models/sample_ascii.fbx")!!.toURI())
        val doc = FbxAssetParser.parse(file)
        assertNotNull(doc)
        assertFalse(doc!!.isBinary)
        assertEquals("ASCII FBX 7.5 (7500)", doc.versionLabel)
        assertEquals("Blender (stable FBX IO)", doc.creator)
        assertEquals("cm (scale 1.0)", doc.unitsLabel)
        assertEquals("+Y-up", doc.upAxisLabel)
        assertEquals("30 fps", doc.frameRateLabel)

        val tree = FbxStructureModel.build(doc)
        val hierarchy = tree.children.first { it.label.startsWith("Scene Hierarchy") }
        val heroRoot = hierarchy.children.single()
        assertEquals("Hero Root", heroRoot.label)
        assertEquals(2, heroRoot.children.size)

        val deformers = tree.children.first { it.label.startsWith("Deformers & Morphs") }
        assertEquals(2, deformers.children.size)
        assertTrue(deformers.children.any { it.label == "Blink" && it.secondary == "morph target" })
    }

    @Test
    fun resolvesFbxExternalSiblingTexturesAndBlocksTraversal() {
        val projectRoot = Files.createTempDirectory("fbx-sibling-project")
        val subDir = Files.createDirectories(projectRoot.resolve("assets/character"))
        val texDir = Files.createDirectories(subDir.resolve("textures"))
        val fbmDir = Files.createDirectories(subDir.resolve("hero.fbm"))
        val modelFile = Files.write(subDir.resolve("hero.fbx"), byteArrayOf(1, 2, 3))
        val albedo = Files.write(texDir.resolve("albedo.png"), byteArrayOf(9, 9))
        val normal = Files.write(fbmDir.resolve("normal.tga"), byteArrayOf(8, 8))
        val secret = Files.write(subDir.resolve(".env"), "SECRET=1".toByteArray())
        val outside = Files.createTempFile("outside-secret", ".png")

        val token = Model3DAssetRegistry.register(modelFile, projectRoot)
        try {
            // Authoring-machine Windows path falls back to <modelDir>/textures/albedo.png
            val resolvedAlbedo = Model3DAssetRegistry.resolve(
                token,
                """C:\Users\Artist\Desktop\Export\Textures\albedo.png""",
            )
            assertEquals(albedo.normalize(), resolvedAlbedo)

            // Bare filename falls back to <modelDir>/hero.fbm/normal.tga
            val resolvedNormal = Model3DAssetRegistry.resolve(token, "normal.tga")
            assertEquals(normal.normalize(), resolvedNormal)

            // Non-asset sibling files are rejected even when inside baseDir
            assertNull(Model3DAssetRegistry.resolve(token, "assets/character/.env"))
            assertNull(Model3DAssetRegistry.resolve(token, """C:\Users\Artist\.env"""))

        // Path traversal escaping projectRoot is rejected
        val relEscape = "../../../../${outside.fileName}"
        assertNull(Model3DAssetRegistry.resolve(token, relEscape))

        // Symlink inside textures/ pointing outside projectRoot is also rejected
        val symlinkTex = texDir.resolve("escaped_link.png")
        Files.createSymbolicLink(symlinkTex, outside)
        try {
            assertNull(Model3DAssetRegistry.resolve(token, "assets/character/textures/escaped_link.png"))
            assertNull(Model3DAssetRegistry.resolve(token, """C:\Users\Artist\escaped_link.png"""))
            val bareLink = Model3DAssetRegistry.resolve(token, "escaped_link.png")
            assertEquals(projectRoot.resolve("escaped_link.png").normalize(), bareLink)
            assertFalse(Files.exists(bareLink!!))
        } finally {
            Files.deleteIfExists(symlinkTex)
        }
        } finally {
            Model3DAssetRegistry.unregister(token)
            Files.deleteIfExists(outside)
            Files.deleteIfExists(secret)
            Files.deleteIfExists(normal)
            Files.deleteIfExists(albedo)
            Files.deleteIfExists(modelFile)
            Files.deleteIfExists(fbmDir)
            Files.deleteIfExists(texDir)
            Files.deleteIfExists(subDir)
            Files.deleteIfExists(projectRoot.resolve("assets"))
            Files.deleteIfExists(projectRoot)
        }
    }

    @Test
    fun loadingBannerDisplaysMissingTextureWarningAfterLoad() {
        val banner = Model3DLoadingBanner()
        banner.start()
        assertTrue(banner.isVisible)
        banner.warnMissingTextures(listOf("albedo.png", "normal.png"))
        banner.done()
        assertTrue("Banner should remain visible to warn about missing textures", banner.isVisible)
        val label = banner.components.filterIsInstance<JLabel>().single()
        assertEquals("Missing texture(s): albedo.png, normal.png", label.text)

        // Fresh load with no missing textures hides cleanly on done()
        banner.start()
        banner.done()
        assertFalse(banner.isVisible)

        // Late missing-texture callback after error() must NOT overwrite the failure message
        banner.start()
        banner.error("Corrupt FBX")
        banner.warnMissingTextures(listOf("albedo.png"))
        assertTrue(banner.isVisible)
        assertEquals("Failed to load model: Corrupt FBX", label.text)
    }

    @Test
    fun rejectsSelfLoopingMalformedBinaryFbxAndMapsStandardTimeModes() {
        val malformed = Files.createTempFile("malformed-loop", ".fbx")
        try {
            // Valid 27-byte Binary FBX 7400 preamble followed by a record whose endOffset == 27 (self-loop)
            val bytes = ByteArray(27 + 26)
            val magic = "Kaydara FBX Binary  \u0000\u001a\u0000".toByteArray(Charsets.ISO_8859_1)
            System.arraycopy(magic, 0, bytes, 0, magic.size)
            java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
                position(23)
                putInt(7400)
                putInt(27) // backward/self-loop endOffset!
                putInt(0)
                putInt(0)
                put(1.toByte())
                put('X'.code.toByte())
            }
            Files.write(malformed, bytes)
            val parsed = FbxAssetParser.parse(malformed.toFile())
            assertNotNull(parsed)
            assertTrue(parsed!!.objects.isEmpty())
        } finally {
            Files.deleteIfExists(malformed)
        }

        // Standard Autodesk FbxTime::EMode mappings
        assertEquals(30000.0 / 1001.0, FbxAssetParser.resolveFrameRate(8, null)!!, 1e-4)
        assertEquals(24000.0 / 1001.0, FbxAssetParser.resolveFrameRate(13, null)!!, 1e-4)
        assertEquals(96.0, FbxAssetParser.resolveFrameRate(15, null)!!, 1e-4)
        assertEquals(72.0, FbxAssetParser.resolveFrameRate(16, null)!!, 1e-4)
        assertEquals(60000.0 / 1001.0, FbxAssetParser.resolveFrameRate(17, null)!!, 1e-4)
        assertEquals(45.0, FbxAssetParser.resolveFrameRate(14, 45.0)!!, 1e-4)
    }

    @Test
    fun gltfRetainsExactRelativePathResolutionWithoutSiblingBufferFallback() {
        val root = Files.createTempDirectory("gltf-exact-test")
        val gltf = Files.write(root.resolve("scene.gltf"), "{}".toByteArray())
        val unrelatedBin = Files.write(root.resolve("mesh.bin"), byteArrayOf(1, 2, 3))
        val token = Model3DAssetRegistry.register(gltf, root)
        try {
            val resolved = Model3DAssetRegistry.resolve(token, "buffers/mesh.bin")
            // Must return the missing `buffers/mesh.bin` path (so caller serves 404), NOT `unrelatedBin`
            assertEquals(root.resolve("buffers/mesh.bin").normalize(), resolved)
            assertFalse(Files.exists(resolved!!))
        } finally {
            Model3DAssetRegistry.unregister(token)
            Files.deleteIfExists(unrelatedBin)
            Files.deleteIfExists(gltf)
            Files.deleteIfExists(root)
        }
    }

    @Test
    fun handlesEmptyBinaryLeafRecordsQuotedAsciiBracesAndOpConnections() {
        // 1. Binary FBX with an empty leaf record ("References", endOffset == propsStart) before "Objects"
        val binWithEmptyLeaf = Files.createTempFile("empty-leaf", ".fbx")
        try {
            val out = java.io.ByteArrayOutputStream()
            out.write("Kaydara FBX Binary  \u0000\u001a\u0000".toByteArray(Charsets.ISO_8859_1))
            val le4 = { v: Int -> java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(v).array() }
            out.write(le4(7400))
            // Empty leaf record "References": header = 13 + 10 = 23 bytes, starting at 27 -> endOffset = 50 == propsStart
            val refName = "References".toByteArray()
            out.write(le4(27 + 13 + refName.size))
            out.write(le4(0))
            out.write(le4(0))
            out.write(byteArrayOf(refName.size.toByte()))
            out.write(refName)
            // Followed by "Creator" top-level string record so we prove parsing continued past References
            val creatorName = "Creator".toByteArray()
            val creatorVal = "EmptyLeafExporter".toByteArray()
            val propBytes = 1 + 4 + creatorVal.size
            val creatorStart = out.size()
            out.write(le4(creatorStart + 13 + creatorName.size + propBytes))
            out.write(le4(1))
            out.write(le4(propBytes))
            out.write(byteArrayOf(creatorName.size.toByte()))
            out.write(creatorName)
            out.write(byteArrayOf('S'.code.toByte()))
            out.write(le4(creatorVal.size))
            out.write(creatorVal)
            out.write(ByteArray(13)) // null sentinel
            Files.write(binWithEmptyLeaf, out.toByteArray())

            val parsed = FbxAssetParser.parse(binWithEmptyLeaf.toFile())
            assertNotNull(parsed)
            assertEquals("EmptyLeafExporter", parsed!!.creator)
        } finally {
            Files.deleteIfExists(binWithEmptyLeaf)
        }

        // 2. ASCII FBX with `}` inside quoted object name + `;` comment + Camera LookAtProperty ("OP") connection
        val asciiEdge = Files.createTempFile("ascii-edge", ".fbx")
        try {
            Files.writeString(
                asciiEdge,
                """
                ; FBX 7.4.0 project file
                Objects:  {
                    Geometry: 10, "Geometry::Part}A", "Mesh" { ; comment with } brace
                        Vertices: *9 {
                            a: 0,0,0,1,0,0,0,1,0
                        }
                    }
                    Model: 20, "Model::TargetMesh", "Mesh" {
                    }
                    Model: 21, "Model::MainCam", "Camera" {
                    }
                }
                Connections:  {
                    C: "OO",20,0
                    C: "OO",21,0
                    C: "OO",10,20
                    C: "OP",20,21, "LookAtProperty"
                }
                """.trimIndent(),
            )
            val doc = FbxAssetParser.parse(asciiEdge.toFile())
            assertNotNull(doc)
            assertEquals(3, doc!!.objects[10L]?.vertexCount)
            val tree = FbxStructureModel.build(doc)
            val hierarchy = tree.children.first { it.label.startsWith("Scene Hierarchy") }
            // Both TargetMesh and MainCam remain root models (OP LookAtProperty does NOT nest TargetMesh under MainCam)
            assertEquals(2, hierarchy.children.size)
            val camNode = hierarchy.children.first { it.label == "MainCam" }
            assertTrue(camNode.children.isEmpty())
        } finally {
            Files.deleteIfExists(asciiEdge)
        }
    }
}
