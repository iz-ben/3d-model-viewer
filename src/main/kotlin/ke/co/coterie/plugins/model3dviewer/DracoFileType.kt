package ke.co.coterie.plugins.model3dviewer

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import icons.Model3DIcon
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class DracoLanguage private constructor() : Language("Draco") {
    companion object {
        @JvmField
        val INSTANCE = DracoLanguage()
    }
}

class DracoFileType private constructor() : LanguageFileType(DracoLanguage.INSTANCE) {
    companion object {
        @JvmField
        val INSTANCE = DracoFileType()
    }

    override fun getName(): @NonNls String = "Draco"
    override fun getDescription(): @NlsContexts.Label String = "Draco Compressed 3D Mesh file"
    override fun getDefaultExtension(): @NlsSafe String = "drc"
    override fun getIcon(): Icon = Model3DIcon.dracoIcon
}
