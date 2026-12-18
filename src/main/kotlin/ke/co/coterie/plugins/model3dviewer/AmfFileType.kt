package ke.co.coterie.plugins.model3dviewer

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import icons.Model3DIcon
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class AmfLanguage private constructor() : Language("AMF") {
    companion object {
        @JvmField
        val INSTANCE = AmfLanguage()
    }
}

class AmfFileType private constructor() : LanguageFileType(AmfLanguage.INSTANCE) {
    companion object {
        @JvmField
        val INSTANCE = AmfFileType()
    }

    override fun getName(): @NonNls String = "AMF"
    override fun getDescription(): @NlsContexts.Label String = "Additive Manufacturing Format (AMF) file"
    override fun getDefaultExtension(): @NlsSafe String = "amf"
    override fun getIcon(): Icon = Model3DIcon.amfIcon
}
