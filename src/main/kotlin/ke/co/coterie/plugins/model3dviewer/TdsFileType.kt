package ke.co.coterie.plugins.model3dviewer

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import icons.Model3DIcon
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class TdsLanguage private constructor() : Language("3DS") {
    companion object {
        @JvmField
        val INSTANCE = TdsLanguage()
    }
}

class TdsFileType private constructor() : LanguageFileType(TdsLanguage.INSTANCE) {
    companion object {
        @JvmField
        val INSTANCE = TdsFileType()
    }

    override fun getName(): @NonNls String = "3DS"
    override fun getDescription(): @NlsContexts.Label String = "Autodesk 3D Studio (3DS) Model file"
    override fun getDefaultExtension(): @NlsSafe String = "3ds"
    override fun getIcon(): Icon = Model3DIcon.tdsIcon
}
