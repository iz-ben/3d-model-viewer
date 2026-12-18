package ke.co.coterie.plugins.model3dviewer

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import icons.Model3DIcon
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class PlyLanguage private constructor() : Language("PLY") {
    companion object {
        @JvmField
        val INSTANCE = PlyLanguage()
    }
}

class PlyFileType private constructor() : LanguageFileType(PlyLanguage.INSTANCE) {
    companion object {
        @JvmField
        val INSTANCE = PlyFileType()
    }

    override fun getName(): @NonNls String = "PLY"
    override fun getDescription(): @NlsContexts.Label String = "PLY Polygon 3D Model file"
    override fun getDefaultExtension(): @NlsSafe String = "ply"
    override fun getIcon(): Icon = Model3DIcon.plyIcon
}
