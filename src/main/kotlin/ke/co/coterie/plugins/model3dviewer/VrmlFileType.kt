package ke.co.coterie.plugins.model3dviewer

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import icons.Model3DIcon
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class VrmlLanguage private constructor() : Language("VRML") {
    companion object {
        @JvmField
        val INSTANCE = VrmlLanguage()
    }
}

class VrmlFileType private constructor() : LanguageFileType(VrmlLanguage.INSTANCE) {
    companion object {
        @JvmField
        val INSTANCE = VrmlFileType()
    }

    override fun getName(): @NonNls String = "VRML"
    override fun getDescription(): @NlsContexts.Label String = "VRML 3D World file"
    override fun getDefaultExtension(): @NlsSafe String = "wrl"
    override fun getIcon(): Icon = Model3DIcon.vrmlIcon
}
