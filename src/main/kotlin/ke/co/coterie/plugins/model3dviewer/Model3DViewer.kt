package ke.co.coterie.plugins.model3dviewer

import com.google.gson.Gson
import com.intellij.ide.ui.LafManager
import com.intellij.ide.ui.LafManagerListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.jcef.JBCefBrowser
import com.intellij.ui.jcef.JBCefBrowserBase
import com.intellij.ui.jcef.JBCefJSQuery
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.callback.CefContextMenuParams
import org.cef.callback.CefMenuModel
import org.cef.callback.CefRunContextMenuCallback
import org.cef.handler.CefContextMenuHandler
import org.cef.handler.CefDisplayHandlerAdapter
import org.cef.handler.CefLoadHandlerAdapter
import java.awt.BorderLayout
import java.awt.Color
import java.nio.file.Paths
import javax.swing.JComponent
import javax.swing.JPanel

class Model3DViewer(val project: Project, val file: VirtualFile) : JBCefBrowser() {

    private val animationListQuery = JBCefJSQuery.create(this as JBCefBrowserBase)
    private val loadingStatusQuery = JBCefJSQuery.create(this as JBCefBrowserBase)
    private val missingTexturesQuery = JBCefJSQuery.create(this as JBCefBrowserBase)
    @Volatile
    private var isPageReady = false
    private val pendingCommands = mutableListOf<String>()

    private val viewerService = Model3DViewerService.getInstance(project)
    private val animationStateService = Model3DAnimationStateService.getInstance(project)

    @Volatile
    private var currentBackground: String =
        Model3DBackground.resolve(Model3DSettings.getInstance().state.backgroundMode)

    private val settingsListener: () -> Unit = { updateBackground() }

    private val loadingBanner = Model3DLoadingBanner()

    val viewerComponent: JComponent = JPanel(BorderLayout()).apply {
        isOpaque = true
        background = Model3DBackground.swingColor(currentBackground)
        add(loadingBanner, BorderLayout.NORTH)
        add(this@Model3DViewer.component, BorderLayout.CENTER)
    }

    private data class LoadingStatus(
        val phase: String = "",
        val url: String? = null,
        val loaded: Long = 0,
        val total: Long = 0,
        val percent: Int = 0,
        val message: String? = null,
    )

    private val assetToken: String

    init {
        viewerService.registerViewer(file, this)

        animationListQuery.addHandler { animationsJson ->
            val animations = runCatching {
                GSON.fromJson(animationsJson, Array<String>::class.java)?.toList()
            }.getOrNull()?.filter { it.isNotEmpty() }.orEmpty()

            animationStateService.updateAvailableAnimations(file, animations)

            val state = animationStateService.getState(file)
            state.selectedAnimation?.let { selectAnimation(it) }
            toggleAnimation(state.isPlaying)
            null
        }

        loadingStatusQuery.addHandler { statusJson ->
            val status = try {
                GSON.fromJson(statusJson, LoadingStatus::class.java)
            } catch (e: Exception) {
                null
            }
            if (status != null) {
                ApplicationManager.getApplication().invokeLater { applyLoadingStatus(status) }
            }
            null
        }

        missingTexturesQuery.addHandler { pathsJson ->
            val missing = runCatching {
                GSON.fromJson(pathsJson, Array<String>::class.java)?.toList()
            }.getOrNull()?.filter { it.isNotBlank() }.orEmpty()
            if (missing.isNotEmpty()) {
                ApplicationManager.getApplication().invokeLater {
                    loadingBanner.warnMissingTextures(missing)
                    viewerComponent.revalidate()
                    viewerComponent.repaint()
                }
            }
            null
        }

        jbCefClient.addDisplayHandler(object : CefDisplayHandlerAdapter() {
            override fun onConsoleMessage(
                browser: CefBrowser?,
                level: org.cef.CefSettings.LogSeverity?,
                message: String?,
                source: String?,
                line: Int
            ): Boolean {
                LOG.debug("JS Console [$level] $source:$line - $message")
                return false
            }
        }, cefBrowser)

        jbCefClient.addLoadHandler(object : CefLoadHandlerAdapter() {
            override fun onLoadEnd(browser: CefBrowser?, frame: CefFrame?, httpStatusCode: Int) {
                if (frame != null && !frame.isMain) return

                val jsCallback = animationListQuery.inject("animationsJson")
                browser?.executeJavaScript(
                    """
                    window.sendAnimationListToKotlin = function(animations) {
                        var animationsJson = JSON.stringify(animations);
                        $jsCallback
                    };
                    if (window.__model3dAnimations) {
                        window.sendAnimationListToKotlin(window.__model3dAnimations);
                    }
                    """.trimIndent(),
                    browser.url,
                    0
                )

                val loadingCallback = loadingStatusQuery.inject("statusJson")
                browser?.executeJavaScript(
                    """
                    window.sendLoadingStatusToKotlin = function(status) {
                        var statusJson = JSON.stringify(status);
                        $loadingCallback
                    };
                    if (window.__model3dLoadingStatus) {
                        window.sendLoadingStatusToKotlin(window.__model3dLoadingStatus);
                    }
                    """.trimIndent(),
                    browser.url,
                    0
                )

                val missingTexturesCallback = missingTexturesQuery.inject("pathsJson")
                browser?.executeJavaScript(
                    """
                    window.sendMissingTexturesToKotlin = function(paths) {
                        var pathsJson = JSON.stringify(paths);
                        $missingTexturesCallback
                    };
                    if (window.__model3dMissingTextures && window.__model3dMissingTextures.length > 0) {
                        window.sendMissingTexturesToKotlin(window.__model3dMissingTextures);
                    }
                    """.trimIndent(),
                    browser.url,
                    0
                )

                isPageReady = true
                synchronized(pendingCommands) {
                    pendingCommands.forEach { js ->
                        browser?.executeJavaScript(js, browser.url, 0)
                    }
                    pendingCommands.clear()
                }
            }
        }, cefBrowser)

        jbCefClient.addContextMenuHandler(object : CefContextMenuHandler {
            override fun onBeforeContextMenu(
                p0: CefBrowser?,
                p1: CefFrame?,
                p2: CefContextMenuParams?,
                p3: CefMenuModel?
            ) {}

            override fun runContextMenu(
                p0: CefBrowser?,
                p1: CefFrame?,
                p2: CefContextMenuParams?,
                p3: CefMenuModel?,
                p4: CefRunContextMenuCallback?
            ): Boolean = false

            override fun onContextMenuCommand(
                p0: CefBrowser?,
                p1: CefFrame?,
                p2: CefContextMenuParams?,
                p3: Int,
                p4: Int
            ): Boolean = false

            override fun onContextMenuDismissed(p0: CefBrowser?, p1: CefFrame?) {}
        }, cefBrowser)

        Model3DSchemeHandlerFactory.ensureRegistered()

        val modelPath = Paths.get(file.path)
        val projectRoot = project.basePath?.let { Paths.get(it) }
        assetToken = Model3DAssetRegistry.register(modelPath, projectRoot)
        val wireframe = Model3DWireframeWidget.wireframeEnabled
        val modelUrlPath = Model3DAssetRegistry.urlPath(assetToken) ?: modelPath.fileName.toString()
        val serverUrl = Model3DSchemeHandlerFactory.viewerUrl(
            assetToken,
            modelUrlPath,
            wireframe,
            Model3DAutoRotateWidget.autoRotateEnabled,
            currentBackground
        )
        LOG.debug("Loading 3D viewer: $serverUrl (file: ${file.path})")
        loadURL(serverUrl)

        Model3DSettings.getInstance().addSettingsChangeListener(settingsListener)
        ApplicationManager.getApplication().messageBus.connect(this)
            .subscribe(LafManagerListener.TOPIC, LafManagerListener { _: LafManager -> updateBackground() })
    }

    private fun updateBackground() {
        val resolved = Model3DBackground.resolve(Model3DSettings.getInstance().state.backgroundMode)
        if (resolved == currentBackground) return
        currentBackground = resolved
        executeJavaScript("if (window.setBackground) { window.setBackground('$resolved'); }")
        ApplicationManager.getApplication().invokeLater {
            viewerComponent.background = Model3DBackground.swingColor(resolved)
            viewerComponent.repaint()
        }
    }

    private fun executeJavaScript(js: String) {
        if (isPageReady) {
            cefBrowser.executeJavaScript(js, cefBrowser.url, 0)
        } else {
            synchronized(pendingCommands) {
                pendingCommands.add(js)
            }
        }
    }

    private fun applyLoadingStatus(status: LoadingStatus) {
        when (status.phase) {
            "start" -> loadingBanner.start()
            "progress" -> loadingBanner.progress(status.percent, status.total)
            "parsing" -> loadingBanner.parsing()
            "loaded" -> loadingBanner.done()
            "error" -> loadingBanner.error(status.message)
        }
        viewerComponent.revalidate()
        viewerComponent.repaint()
    }

    fun toggleWireframe(enabled: Boolean) {
        executeJavaScript("if (window.toggleWireframe) { window.toggleWireframe($enabled); }")
    }

    fun toggleAutoRotate(enabled: Boolean) {
        executeJavaScript("if (window.toggleAutoRotate) { window.toggleAutoRotate($enabled); }")
    }

    fun toggleAnimation(enabled: Boolean) {
        executeJavaScript("if (window.toggleAnimation) { window.toggleAnimation($enabled); }")
    }

    fun selectAnimation(animationName: String) {
        val encodedName = GSON.toJson(animationName)
        executeJavaScript("if (window.selectAnimation) { window.selectAnimation($encodedName); }")
    }

    fun highlightMaterials(indices: List<Int>) {
        val encoded = GSON.toJson(indices)
        executeJavaScript("if (window.highlightMaterials) { window.highlightMaterials($encoded); }")
    }

    fun highlightMeshes(indices: List<Int>) {
        val encoded = GSON.toJson(indices)
        executeJavaScript("if (window.highlightMeshes) { window.highlightMeshes($encoded); }")
    }

    fun highlightNodes(indices: List<Int>) {
        val encoded = GSON.toJson(indices)
        executeJavaScript("if (window.highlightNodes) { window.highlightNodes($encoded); }")
    }

    fun highlightByNames(kind: String, names: List<String>) {
        val encodedKind = GSON.toJson(kind)
        val encodedNames = GSON.toJson(names)
        executeJavaScript("if (window.highlightByNames) { window.highlightByNames($encodedKind, $encodedNames); }")
    }

    fun clearHighlight() {
        executeJavaScript("if (window.clearMaterialHighlight) { window.clearMaterialHighlight(); }")
    }

    override fun getBackgroundColor(): Color = Model3DBackground.swingColor(currentBackground)

    override fun dispose() {
        Model3DSettings.getInstance().removeSettingsChangeListener(settingsListener)
        Model3DAssetRegistry.unregister(assetToken)
        Disposer.dispose(animationListQuery)
        Disposer.dispose(loadingStatusQuery)
        Disposer.dispose(missingTexturesQuery)
        super.dispose()
    }

    companion object {
        private val LOG = Logger.getInstance(Model3DViewer::class.java)
        private val GSON = Gson()
    }
}
