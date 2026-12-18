package ke.co.coterie.plugins.model3dviewer

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import icons.Model3DIcon
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class UsdzLanguage private constructor() : Language("USDZ") {
    companion object {
        @JvmField
        val INSTANCE = UsdzLanguage()
    }
}

class UsdzFileType private constructor() : LanguageFileType(UsdzLanguage.INSTANCE) {
    companion object {
        @JvmField
        val INSTANCE = UsdzFileType()
    }

    override fun getName(): @NonNls String = "USDZ"
    override fun getDescription(): @NlsContexts.Label String = "USDZ 3D Model file (experimental)"
    override fun getDefaultExtension(): @NlsSafe String = "usdz"
    override fun getIcon(): Icon = Model3DIcon.usdzIcon
}
