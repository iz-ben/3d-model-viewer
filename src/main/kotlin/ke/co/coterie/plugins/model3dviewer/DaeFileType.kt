package ke.co.coterie.plugins.model3dviewer

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import icons.Model3DIcon
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class DaeLanguage private constructor() : Language("DAE") {
    companion object {
        @JvmField
        val INSTANCE = DaeLanguage()
    }
}

class DaeFileType private constructor() : LanguageFileType(DaeLanguage.INSTANCE) {
    companion object {
        @JvmField
        val INSTANCE = DaeFileType()
    }

    override fun getName(): @NonNls String = "DAE"
    override fun getDescription(): @NlsContexts.Label String = "COLLADA (DAE) 3D Model file"
    override fun getDefaultExtension(): @NlsSafe String = "dae"
    override fun getIcon(): Icon = Model3DIcon.daeIcon
}
