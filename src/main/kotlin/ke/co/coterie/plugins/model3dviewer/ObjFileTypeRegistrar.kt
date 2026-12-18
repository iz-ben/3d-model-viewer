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
        scheduleSync()
        settings.addSettingsChangeListener {
            scheduleSync()
        }
    }

    private fun scheduleSync() {
        val app = ApplicationManager.getApplication()
        val reconcile = Runnable {
            app.runWriteAction {
                val state = Model3DSettings.getInstance().state
                isObjRegistered = reconcileExtension(
                    ObjFileType.INSTANCE,
                    "obj",
                    state.objSupportEnabled,
                    isObjRegistered,
                )
                isUsdzRegistered = reconcileExtension(
                    UsdzFileType.INSTANCE,
                    "usdz",
                    state.usdzSupportEnabled,
                    isUsdzRegistered,
                )
            }
        }
        if (app.isDispatchThread) {
            reconcile.run()
        } else {
            app.invokeLater(reconcile)
        }
    }

    private fun reconcileExtension(
        fileType: FileType,
        extension: String,
        shouldRegister: Boolean,
        currentlyRegistered: Boolean,
    ): Boolean {
        if (shouldRegister && !currentlyRegistered) {
            return try {
                FileTypeManager.getInstance().associateExtension(fileType, extension)
                true
            } catch (e: Exception) {
                LOG.warn("Failed to register .$extension file type", e)
                false
            }
        }
        if (!shouldRegister && currentlyRegistered) {
            return try {
                FileTypeManager.getInstance().removeAssociatedExtension(fileType, extension)
                false
            } catch (e: Exception) {
                LOG.warn("Failed to unregister .$extension file type", e)
                true
            }
        }
        return currentlyRegistered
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
