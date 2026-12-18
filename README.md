# 3D Model Viewer

View 3D models (GLB, glTF, FBX, STL, PLY, DAE/COLLADA, 3MF, 3DS, AMF, VRML, Draco, OBJ, USDZ, and three.js JSON) within your IntelliJ-based IDE.

[![JetBrains Marketplace Version](https://img.shields.io/jetbrains/plugin/v/29933.svg?label=Marketplace)](https://plugins.jetbrains.com/plugin/29933)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/29933.svg)](https://plugins.jetbrains.com/plugin/29933)
[![Rating](https://img.shields.io/jetbrains/plugin/r/rating/29933.svg)](https://plugins.jetbrains.com/plugin/29933/reviews)

Orbit the camera, toggle wireframe, play and scrub animations, inspect skeletons and morph targets, and explore internal model structure.

## Demo

Click any preview to play the full-quality video.

| Animation playback | Wireframe mode |
| --- | --- |
| [![Animation playback](docs/media/animation.gif)](docs/media/animation.mp4) | [![Wireframe mode](docs/media/wireframe.gif)](docs/media/wireframe.mp4) |

[![Model Explorer navigation](docs/media/model-explorer.gif)](docs/media/explorer.mp4)

## Screenshots

| | |
| --- | --- |
| ![PBR model render](docs/media/01-hero-damaged-helmet.jpg) | ![Model Explorer tool window](docs/media/02-model-explorer.jpg) |
| ![Material highlighting](docs/media/03-material-highlight.jpg) | ![glTF JSON split view](docs/media/04-gltf-json-view.jpg) |
| ![Low-poly scene](docs/media/05-forest-scene.jpg) | ![Animated model](docs/media/06-animated-robot.jpg) |

## Features

- Render 3D models directly in the editor tab
- Orbit, pan, and zoom the camera, with an **Auto-rotate** toggle
- **Wireframe** mode toggle from the status bar
- Animation playback controls (play/pause and multi-clip selector in the status bar, plus an in-viewer timeline scrubber and playback-speed selector)
- **Skeleton** bone overlay toggle and **Morph target** / blend-shape sliders for rigged models
- View the glTF JSON alongside the 3D preview, with an editor / split / preview toggle
- Highlight materials in the model by moving the caret or selecting inside the glTF JSON (works for `materials`, `meshes`, and `nodes` entries)
- **Model Explorer** tool window for **glTF/GLB** (asset, scenes, nodes, meshes, materials, accessors, buffer views, images, samplers, and animations — double-click to jump to JSON) and **FBX** (version/creator/units/up-axis/FPS metadata, scene-hierarchy graph of meshes, bones, cameras, and lights, Lambert/Phong materials, deformers/morphs, textures, and animation clips), with live 3D highlight on selection
- Missing-texture detection banner when external texture files referenced by a model are absent on disk

## Supported File Formats

| Format | Extensions | Support & Notes |
| --- | --- | --- |
| **GLB** | `.glb` | Built in, works out of the box (Draco & KTX2 supported) |
| **glTF** | `.gltf` | Built in, referenced buffers and textures resolved automatically |
| **FBX** | `.fbx` | Built in — meshes, NURBS, skeletons, multi-take animations, morph targets, embedded & sibling external textures (`textures/`, `<name>.fbm/`). *Limitations: Binary FBX 7.x is the supported baseline (older or ASCII FBX files may fail); FBX materials use Lambert/Phong shading rather than PBR, so shading differs from glTF.* |
| **STL** | `.stl` | Built in, geometry only (binary and ASCII) |
| **PLY** | `.ply` | Built in, ASCII and binary polygon / point-cloud meshes (with vertex colors) |
| **DAE (COLLADA)** | `.dae` | Built in, scene hierarchy, materials, external textures, and animations |
| **3MF** | `.3mf` | Built in, packaged 3D Manufacturing Format meshes and materials |
| **3DS** | `.3ds` | Built in, Autodesk 3D Studio meshes and sibling textures |
| **AMF** | `.amf` | Built in, Additive Manufacturing Format XML models |
| **VRML** | `.wrl`, `.vrml` | Built in, VRML 2.0 worlds and geometry |
| **Draco** | `.drc` | Built in, standalone Draco-compressed geometry |
| **three.js JSON** | `.json` | Built in for three.js BufferGeometry, Object, or Scene JSON, with a split JSON + 3D preview |
| **OBJ** | `.obj` (+ `.mtl`) | Optional — enable in **Settings > Tools > 3D Model Viewer** (automatically loads sibling `.mtl` and textures) |
| **USDZ** | `.usdz` | Optional (**experimental**) — enable in **Settings > Tools > 3D Model Viewer**. *Limitations: supports basic USDZ geometry and materials only; animations and advanced USD schemas are not supported.* |

## Installation

### From JetBrains Marketplace

1. Open **Settings** > **Plugins** > **Marketplace**
2. Search for "3D Model Viewer"
3. Click **Install**
4. Restart the IDE if prompted

### From GitHub Releases

1. Download the latest `.zip` from [GitHub Releases](https://github.com/iz-ben/3d-model-viewer/releases)
2. Open **Settings** > **Plugins**
3. Click the gear icon and choose **Install Plugin from Disk...**
4. Select the downloaded zip file
5. Restart the IDE if prompted

## Usage

1. Open any supported model file (`.glb`, `.gltf`, `.fbx`, `.stl`, `.ply`, `.dae`, `.3mf`, `.3ds`, `.amf`, `.wrl`/`.vrml`, `.drc`, three.js `.json`, or `.obj`/`.usdz` when enabled)
2. The model renders in the editor tab
3. Use the status bar widgets to toggle **Wireframe**, toggle **Auto-rotate**, **play or pause** animations, and select an animation; use the in-viewer overlay to scrub the timeline, change playback speed, toggle the skeleton overlay, or adjust morph-target sliders
4. For **glTF/GLB** and **FBX** files, open the **Model Explorer** tool window (right stripe) to inspect metadata, scene hierarchy, meshes, bones, materials, and clips, and click items to highlight them in the 3D preview

## Compatibility

Works across JetBrains IDEs and Android Studio.

## Contributing

This project uses [Conventional Commits](https://www.conventionalcommits.org/) to determine version bumps and generate the changelog automatically.

### Commit Message Format

```
<type>[optional scope]: <description>

[optional body]

[optional footer(s)]
```

### Commit Types

| Type | Description | Version Bump |
| --- | --- | --- |
| `feat:` | A new feature | Minor |
| `fix:` | A bug fix | Patch |
| `docs:` | Documentation only changes | None |
| `style:` | Code style changes (formatting, and similar) | None |
| `refactor:` | Code refactoring | None |
| `perf:` | Performance improvements | None |
| `test:` | Adding or updating tests | None |
| `chore:` | Maintenance tasks | None |

### Breaking Changes

Add `BREAKING CHANGE:` in the commit footer, or a `!` after the type, to trigger a **major** version bump:

```
feat!: remove deprecated API endpoints

BREAKING CHANGE: The v1 API has been removed in favor of v2.
```

### Examples

```bash
# Patch release (1.0.0 -> 1.0.1)
git commit -m "fix: resolve memory leak in 3D renderer"

# Minor release (1.0.0 -> 1.1.0)
git commit -m "feat: add support for FBX file format"

# Major release (1.0.0 -> 2.0.0)
git commit -m "feat!: redesign plugin settings UI"
```

## Support

If you find this plugin useful, consider supporting its development:

- Star this repository and [rate it on the JetBrains Marketplace](https://plugins.jetbrains.com/plugin/29933/reviews) to help others discover it
- Buy me a coffee: [buymeacoffee.com/coterieke](https://buymeacoffee.com/coterieke)

## License

Licensed under the MIT License. See the [LICENSE](LICENSE) file for details.

## Links

- [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/29933)
- [GitHub Repository](https://github.com/iz-ben/3d-model-viewer)
- [Report Issues](https://github.com/iz-ben/3d-model-viewer/issues)
