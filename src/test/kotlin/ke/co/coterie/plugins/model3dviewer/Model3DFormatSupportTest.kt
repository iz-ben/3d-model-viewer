package ke.co.coterie.plugins.model3dviewer

import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.testFramework.LightVirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.cef.misc.IntRef
import java.nio.file.Paths

class Model3DFormatSupportTest : BasePlatformTestCase() {

    fun testBuiltInExtensionsAreSupportedAndRegistered() {
        val provider = Model3DEditorProvider()
        val expectedTypes = mapOf(
            "glb" to Model3DFileType.INSTANCE,
            "gltf" to GltfFileType.INSTANCE,
            "fbx" to FbxFileType.INSTANCE,
            "stl" to StlFileType.INSTANCE,
            "ply" to PlyFileType.INSTANCE,
            "dae" to DaeFileType.INSTANCE,
            "3mf" to ThreeMfFileType.INSTANCE,
            "3ds" to TdsFileType.INSTANCE,
            "amf" to AmfFileType.INSTANCE,
            "wrl" to VrmlFileType.INSTANCE,
            "vrml" to VrmlFileType.INSTANCE,
            "drc" to DracoFileType.INSTANCE,
        )

        val ftm = FileTypeManager.getInstance()
        for ((ext, expectedType) in expectedTypes) {
            val upper = LightVirtualFile("model.${ext.uppercase()}")
            val lower = LightVirtualFile("model.$ext")
            assertTrue("Expected .$ext to be supported", Model3DFileSupport.isSupported(lower))
            assertTrue("Expected uppercase .${ext.uppercase()} to be supported", Model3DFileSupport.isSupported(upper))
            assertTrue("Expected Model3DEditorProvider to accept .$ext", provider.accept(project, lower))
            assertSame("Expected .$ext to map to ${expectedType.name}", expectedType, ftm.getFileTypeByExtension(ext))
        }

        assertFalse(Model3DFileSupport.isSupported(LightVirtualFile("notes.txt")))
        assertTrue(Model3DFileSupport.isStructured(LightVirtualFile("rig.fbx")))
        assertTrue(Model3DFileSupport.isStructured(LightVirtualFile("scene.glb")))
        assertFalse(Model3DFileSupport.isStructured(LightVirtualFile("part.stl")))
    }

    fun testOptInObjAndExperimentalUsdzSettingsGating() {
        val settings = Model3DSettings.getInstance()
        val origObj = settings.state.objSupportEnabled
        val origUsdz = settings.state.usdzSupportEnabled
        val objFile = LightVirtualFile("mesh.obj")
        val usdzFile = LightVirtualFile("scene.usdz")
        try {
            settings.setObjSupportEnabled(false)
            settings.setUsdzSupportEnabled(false)
            assertFalse(Model3DFileSupport.isSupported(objFile))
            assertFalse(Model3DFileSupport.isSupported(usdzFile))

            settings.setObjSupportEnabled(true)
            assertTrue(Model3DFileSupport.isSupported(objFile))
            assertFalse(Model3DFileSupport.isSupported(usdzFile))

            settings.setUsdzSupportEnabled(true)
            assertTrue(Model3DFileSupport.isSupported(usdzFile))
        } finally {
            settings.setObjSupportEnabled(origObj)
            settings.setUsdzSupportEnabled(origUsdz)
        }
    }

    fun testSampleFixturesStreamThroughAssetRegistry() {
        val samples = listOf(
            "sample_ascii.fbx",
            "sample_binary.fbx",
            "sample_binary74.fbx",
            "sample.ply",
            "sample.dae",
            "sample.3mf",
            "sample.3ds",
            "sample.amf",
            "sample.wrl",
            "sample.drc",
            "sample.usdz",
            "sample.stl",
            "sample.obj",
        )
        for (name in samples) {
            val url = javaClass.classLoader.getResource("models/$name")
            assertNotNull("Missing test sample models/$name", url)
            val path = Paths.get(url!!.toURI())
            val vFile = VfsUtil.findFile(path, true)
            assertNotNull("Expected VirtualFile for $name", vFile)

            val token = Model3DAssetRegistry.register(path, path.parent)
            try {
                val resolved = Model3DAssetRegistry.resolve(token, name)
                assertEquals("Expected asset registry to resolve $name", path.normalize(), resolved)
                val handler = Model3DResourceHandler.file(
                    resolved!!,
                    Model3DSchemeHandlerFactory.mimeFor(name),
                )
                handler.open(null, org.cef.misc.BoolRef(), null)
                val out = ByteArray(4096)
                val readBytes = IntRef()
                assertTrue("Expected non-empty stream for $name", handler.read(out, out.size, readBytes, null))
                assertTrue("Expected positive byte count for $name", readBytes.get() > 0)
                handler.cancel()
            } finally {
                Model3DAssetRegistry.unregister(token)
            }
        }
    }
}
