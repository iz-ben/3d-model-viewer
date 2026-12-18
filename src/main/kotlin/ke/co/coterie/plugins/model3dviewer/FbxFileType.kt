package ke.co.coterie.plugins.model3dviewer

import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.NlsContexts
import com.intellij.openapi.util.NlsSafe
import icons.Model3DIcon
import org.jetbrains.annotations.NonNls
import javax.swing.Icon

class FbxLanguage private constructor() : Language("FBX") {
    companion object {
        @JvmField
        val INSTANCE = FbxLanguage()
    }
}

class FbxFileType private constructor() : LanguageFileType(FbxLanguage.INSTANCE) {
    companion object {
        @JvmField
        val INSTANCE = FbxFileType()
    }

    override fun getName(): @NonNls String = "FBX"
    override fun getDescription(): @NlsContexts.Label String = "FBX 3D Model file"
    override fun getDefaultExtension(): @NlsSafe String = "fbx"
    override fun getIcon(): Icon = Model3DIcon.fbxIcon
}
