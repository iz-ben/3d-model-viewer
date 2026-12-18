package ke.co.coterie.plugins.model3dviewer

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/**
 * Dynamically registers/unregisters opt-in 3D file types (OBJ and experimental USDZ)
 * based on user settings.
 */
@Service(Service.Level.APP)
class ObjFileTypeRegistrar {

    @Volatile
    private var isObjRegistered = false

    @Volatile
    private var isUsdzRegistered = false

    init {
        val settings = Model3DSettings.getInstance()
        syncAssociations(settings.state)
        settings.addSettingsChangeListener {
            syncAssociations(Model3DSettings.getInstance().state)
        }
    }

    private fun syncAssociations(state: Model3DSettings.State) {
        if (state.objSupportEnabled && !isObjRegistered) {
            associate(ObjFileType.INSTANCE, "obj") { isObjRegistered = true }
        } else if (!state.objSupportEnabled && isObjRegistered) {
            disassociate(ObjFileType.INSTANCE, "obj") { isObjRegistered = false }
        }

        if (state.usdzSupportEnabled && !isUsdzRegistered) {
            associate(UsdzFileType.INSTANCE, "usdz") { isUsdzRegistered = true }
        } else if (!state.usdzSupportEnabled && isUsdzRegistered) {
            disassociate(UsdzFileType.INSTANCE, "usdz") { isUsdzRegistered = false }
        }
    }

    private fun associate(fileType: FileType, extension: String, onDone: () -> Unit) {
        ApplicationManager.getApplication().invokeLater {
            ApplicationManager.getApplication().runWriteAction {
                try {
                    FileTypeManager.getInstance().associateExtension(fileType, extension)
                    onDone()
                } catch (e: Exception) {
                    LOG.warn("Failed to register .$extension file type", e)
                }
            }
        }
    }

    private fun disassociate(fileType: FileType, extension: String, onDone: () -> Unit) {
        ApplicationManager.getApplication().invokeLater {
            ApplicationManager.getApplication().runWriteAction {
                try {
                    FileTypeManager.getInstance().removeAssociatedExtension(fileType, extension)
                    onDone()
                } catch (e: Exception) {
                    LOG.warn("Failed to unregister .$extension file type", e)
                }
            }
        }
    }

    companion object {
        private val LOG = Logger.getInstance(ObjFileTypeRegistrar::class.java)

        fun getInstance(): ObjFileTypeRegistrar =
            ApplicationManager.getApplication().getService(ObjFileTypeRegistrar::class.java)
    }
}

/**
 * Startup activity to ensure the ObjFileTypeRegistrar is initialized.
 */
class ObjFileTypeStartupActivity : ProjectActivity {
    override suspend fun execute(project: Project) {
        ObjFileTypeRegistrar.getInstance()
    }
}
