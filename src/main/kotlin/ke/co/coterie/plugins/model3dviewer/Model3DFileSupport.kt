package ke.co.coterie.plugins.model3dviewer

import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

/**
 * Central helper for determining whether a file is a supported 3D model file
 * and whether such a file is currently in focus. Used by the status bar widget
 * factories so their widgets are only shown when a matching file is active.
 */
object Model3DFileSupport {
    private val BUILT_IN_EXTENSIONS = setOf(
        "glb", "gltf", "fbx", "stl",
        "ply", "dae", "3mf", "3ds", "amf", "wrl", "vrml", "drc",
    )
    private val GLTF_EXTENSIONS = setOf("glb", "gltf")
    private val STRUCTURED_EXTENSIONS = setOf("glb", "gltf", "fbx")

    /**
     * True for glTF-family files (`.glb` / `.gltf`) whose JSON structure can be navigated.
     */
    fun isGltfStructured(file: VirtualFile?): Boolean =
        file?.extension?.lowercase() in GLTF_EXTENSIONS

    /**
     * True for files whose internal structure the Model Explorer tool window can inspect
     * (`.glb`, `.gltf`, and `.fbx`).
     */
    fun isStructured(file: VirtualFile?): Boolean =
        file?.extension?.lowercase() in STRUCTURED_EXTENSIONS

    fun isSupported(file: VirtualFile?): Boolean {
        val extension = file?.extension?.lowercase() ?: return false
        if (extension in BUILT_IN_EXTENSIONS) {
            return true
        }
        val state = Model3DSettings.getInstance().state
        return when (extension) {
            "obj" -> state.objSupportEnabled
            "usdz" -> state.usdzSupportEnabled
            else -> false
        }
    }

    /**
     * Resolves the real 3D model file backing a [FileEditor]. For the JSON split editor
     * ([Model3DTextEditorWithPreview]) the editor's own file is an in-memory JSON file,
     * so we resolve the model file from the preview side instead.
     */
    fun resolveModelFile(editor: FileEditor?): VirtualFile? = when (editor) {
        is Model3DTextEditorWithPreview -> editor.modelFile
        else -> editor?.file
    }

    /**
     * Returns true when [editor] shows a supported 3D model.
     *
     * Extension-based [isSupported] can't recognise three.js model JSON (`.json` is
     * deliberately not a supported extension, so the default JSON editor keeps working
     * and only one editor provider claims the file). For that one case our own editor is
     * proof of support: [Model3DJsonEditorProvider] only builds it for accepted model
     * JSON, and checking the editor type needs no disk IO.
     *
     * The bypass is scoped to `.json` so every other format still goes through
     * [isSupported] — in particular OBJ keeps honouring the runtime enable/disable setting.
     */
    fun isSupportedEditor(editor: FileEditor?): Boolean {
        val file = resolveModelFile(editor)
        if (isSupported(file)) return true
        return file?.extension?.lowercase() == "json" &&
            (editor is Model3DTextEditorWithPreview || editor is Model3DEditor)
    }

    /**
     * Returns true when the editor currently in focus holds a supported 3D model file.
     */
    fun isSupportedFileInFocus(project: Project): Boolean {
        val editor = FileEditorManager.getInstance(project).selectedEditor
        return isSupportedEditor(editor)
    }
}
