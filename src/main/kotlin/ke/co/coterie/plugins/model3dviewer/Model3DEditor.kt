package ke.co.coterie.plugins.model3dviewer

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.VirtualFile
import org.jetbrains.annotations.Nls
import java.awt.BorderLayout
import java.beans.PropertyChangeListener
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.SwingConstants

class Model3DEditor(private val project: Project, private val file: VirtualFile) : FileEditor, UserDataHolderBase() {

    private var model3DViewer: Model3DViewer? = null

    private val mainPanel = JPanel(BorderLayout()).apply {
        isOpaque = true
        background = Model3DBackground.swingColor(
            Model3DBackground.resolve(Model3DSettings.getInstance().state.backgroundMode)
        )
    }

    init {
        // The viewer is now served entirely from the plugin (bundled assets + model
        // bytes over a synthetic origin) — there is no external server to wait for.
        ApplicationManager.getApplication().invokeLater {
            if (!project.isDisposed && file.isValid) {
                try {
                    model3DViewer = Model3DViewer(project, file)
                    mainPanel.removeAll()
                    mainPanel.add(model3DViewer!!.viewerComponent, BorderLayout.CENTER)
                    mainPanel.revalidate()
                    mainPanel.repaint()
                } catch (t: Throwable) {
                    showError(t.message ?: t.toString())
                }
            }
        }
    }

    private fun showError(message: String) {
        val html = "<html><div style='text-align:center'>" +
            "Failed to load the 3D Model Viewer.<br>" +
            message.escapeForHtml() +
            "</div></html>"
        mainPanel.removeAll()
        mainPanel.add(JLabel(html, SwingConstants.CENTER), BorderLayout.CENTER)
        mainPanel.revalidate()
        mainPanel.repaint()
    }

    private fun String.escapeForHtml(): String =
        replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            // Preserve line breaks so multi-line errors stay readable in Swing HTML.
            .replace("\r\n", "<br>")
            .replace("\n", "<br>")
            .replace("\r", "<br>")

    override fun dispose() {
        model3DViewer?.dispose()
    }

    override fun getFile(): VirtualFile {
        return file
    }

    override fun getComponent(): JComponent {
        return mainPanel
    }

    override fun getPreferredFocusedComponent(): JComponent? {
        return model3DViewer?.component
    }

    override fun getName(): @Nls(capitalization = Nls.Capitalization.Title) String {
        return "3D Model Editor"
    }

    override fun setState(p0: FileEditorState) {

    }

    override fun isModified(): Boolean {
        return false
    }

    override fun isValid(): Boolean {
        return file.isValid
    }

    override fun addPropertyChangeListener(listener: PropertyChangeListener) {

    }

    override fun removePropertyChangeListener(listener: PropertyChangeListener) {

    }
}
