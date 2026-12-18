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
    }
}
