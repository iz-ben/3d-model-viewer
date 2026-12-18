package ke.co.coterie.plugins.model3dviewer

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import icons.Model3DIcon
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class ThreeMfLanguage private constructor() : Language("3MF") {
    companion object {
        @JvmField
        val INSTANCE = ThreeMfLanguage()
    }
}

class ThreeMfFileType private constructor() : LanguageFileType(ThreeMfLanguage.INSTANCE) {
    companion object {
        @JvmField
        val INSTANCE = ThreeMfFileType()
    }

    override fun getName(): @NonNls String = "3MF"
    override fun getDescription(): @NlsContexts.Label String = "3D Manufacturing Format (3MF) file"
    override fun getDefaultExtension(): @NlsSafe String = "3mf"
    override fun getIcon(): Icon = Model3DIcon.threeMfIcon
}
