package icons

import com.intellij.openapi.util.IconLoader
import javax.swing.Icon

/**
 * Icon definitions for 3D model file types.
 * GLB: Default gray/white color scheme
 * GLTF: Blue accent color
 * OBJ: Orange accent color
 */
object Model3DIcon {
    @JvmField
    val glbIcon: Icon = IconLoader.getIcon("/icons/glb_dark.svg", Model3DIcon::class.java)

    @JvmField
    val glbIconLight: Icon = IconLoader.getIcon("/icons/glb_light.svg", Model3DIcon::class.java)

    @JvmField
    val gltfIcon: Icon = IconLoader.getIcon("/icons/gltf_dark.svg", Model3DIcon::class.java)

    @JvmField
    val gltfIconLight: Icon = IconLoader.getIcon("/icons/gltf_light.svg", Model3DIcon::class.java)

    @JvmField
    val objIcon: Icon = IconLoader.getIcon("/icons/obj_dark.svg", Model3DIcon::class.java)

    @JvmField
    val objIconLight: Icon = IconLoader.getIcon("/icons/obj_light.svg", Model3DIcon::class.java)

    @JvmField
    val stlIcon: Icon = IconLoader.getIcon("/icons/stl_dark.svg", Model3DIcon::class.java)

    @JvmField
    val stlIconLight: Icon = IconLoader.getIcon("/icons/stl_light.svg", Model3DIcon::class.java)

    @JvmField
    val plyIcon: Icon = IconLoader.getIcon("/icons/ply_dark.svg", Model3DIcon::class.java)

    @JvmField
    val plyIconLight: Icon = IconLoader.getIcon("/icons/ply_light.svg", Model3DIcon::class.java)

    @JvmField
    val daeIcon: Icon = IconLoader.getIcon("/icons/dae_dark.svg", Model3DIcon::class.java)

    @JvmField
    val daeIconLight: Icon = IconLoader.getIcon("/icons/dae_light.svg", Model3DIcon::class.java)

    @JvmField
    val threeMfIcon: Icon = IconLoader.getIcon("/icons/threemf_dark.svg", Model3DIcon::class.java)

    @JvmField
    val threeMfIconLight: Icon = IconLoader.getIcon("/icons/threemf_light.svg", Model3DIcon::class.java)

    @JvmField
    val tdsIcon: Icon = IconLoader.getIcon("/icons/tds_dark.svg", Model3DIcon::class.java)

    @JvmField
    val tdsIconLight: Icon = IconLoader.getIcon("/icons/tds_light.svg", Model3DIcon::class.java)

    @JvmField
    val amfIcon: Icon = IconLoader.getIcon("/icons/amf_dark.svg", Model3DIcon::class.java)

    @JvmField
    val amfIconLight: Icon = IconLoader.getIcon("/icons/amf_light.svg", Model3DIcon::class.java)

    @JvmField
    val vrmlIcon: Icon = IconLoader.getIcon("/icons/vrml_dark.svg", Model3DIcon::class.java)

    @JvmField
    val vrmlIconLight: Icon = IconLoader.getIcon("/icons/vrml_light.svg", Model3DIcon::class.java)

    @JvmField
    val dracoIcon: Icon = IconLoader.getIcon("/icons/draco_dark.svg", Model3DIcon::class.java)

    @JvmField
    val dracoIconLight: Icon = IconLoader.getIcon("/icons/draco_light.svg", Model3DIcon::class.java)

    @JvmField
    val usdzIcon: Icon = IconLoader.getIcon("/icons/usdz_dark.svg", Model3DIcon::class.java)

    @JvmField
    val usdzIconLight: Icon = IconLoader.getIcon("/icons/usdz_light.svg", Model3DIcon::class.java)

    @JvmField
    val fbxIcon: Icon = IconLoader.getIcon("/icons/fbx_dark.svg", Model3DIcon::class.java)

    @JvmField
    val fbxIconLight: Icon = IconLoader.getIcon("/icons/fbx_light.svg", Model3DIcon::class.java)

    // Legacy aliases for backwards compatibility
    @JvmField
    @Deprecated("Use glbIcon instead", ReplaceWith("glbIcon"))
    val icon_darkMode: Icon = glbIcon

    @JvmField
    @Deprecated("Use glbIconLight instead", ReplaceWith("glbIconLight"))
    val icon_lightMode: Icon = glbIconLight
}
