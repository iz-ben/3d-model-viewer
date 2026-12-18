package ke.co.coterie.plugins.model3dviewer

import com.intellij.json.psi.JsonFile
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import com.intellij.openapi.editor.event.SelectionEvent
import com.intellij.openapi.editor.event.SelectionListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiDocumentManager
import com.intellij.util.concurrency.AppExecutorUtil
import org.jetbrains.concurrency.CancellablePromise

/**
 * Listens to caret and selection changes in the glTF JSON editor and highlights the
 * corresponding materials in the 3D preview off the EDT (#73).
 */
class GltfMaterialHighlightListener(
    private val project: Project,
    private val modelFile: VirtualFile,
    private val editor: Editor,
    private val parentDisposable: Disposable,
) : CaretListener, SelectionListener {

    @Volatile
    var materialIndex: GltfMaterialIndex? = null

    private var lastHighlight: Set<Int> = emptySet()
    private var pendingLookup: CancellablePromise<*>? = null

    override fun caretPositionChanged(event: CaretEvent) = update()

    override fun selectionChanged(event: SelectionEvent) = update()

    private fun update() {
        val index = materialIndex ?: return
        if (project.isDisposed || editor.isDisposed) return
        val ranges = currentRanges()
        val document = editor.document

        pendingLookup?.cancel()
        pendingLookup = ReadAction.nonBlocking<Set<Int>> {
            val psiFile = PsiDocumentManager.getInstance(project).getPsiFile(document) as? JsonFile
                ?: return@nonBlocking emptySet()
            GltfJsonMaterialLocator.materialsForRanges(psiFile, index, ranges)
        }
            .expireWith(parentDisposable)
            .finishOnUiThread(ModalityState.defaultModalityState()) { materials ->
                if (materials == lastHighlight) return@finishOnUiThread
                lastHighlight = materials
                val viewer = Model3DViewerService.getInstance(project).getViewerForFile(modelFile)
                    ?: return@finishOnUiThread
                if (materials.isEmpty()) {
                    viewer.clearHighlight()
                } else {
                    viewer.highlightMaterials(materials.sorted())
                }
            }
            .submit(AppExecutorUtil.getAppExecutorService())
    }

    private fun currentRanges(): List<TextRange> {
        val carets = editor.caretModel.allCarets
        val selections = carets.mapNotNull { caret ->
            if (caret.hasSelection()) TextRange(caret.selectionStart, caret.selectionEnd) else null
        }
        if (selections.isNotEmpty()) {
            return selections
        }
        return carets.map { TextRange(it.offset, it.offset) }
    }
}
