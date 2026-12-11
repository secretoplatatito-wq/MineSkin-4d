<div align="center">

<img src="assets/branding/mineskin_icon.png" alt="MineSkin 4D Logo" width="128" />

# MineSkin 4D

**Local-First 3D Avatar Preparation, Mesh Segmentation, Rigging & Minecraft Bedrock Asset Studio**

<p>
  <a href=".github/workflows/android-ci.yml"><img src="https://img.shields.io/badge/Workflow-Android_CI-9D6CFF?style=for-the-badge&logo=android&logoColor=white" alt="Android CI Workflow" /></a>
  <a href=".github/workflows/website-pages.yml"><img src="https://img.shields.io/badge/Workflow-GitHub_Pages-38BDF8?style=for-the-badge&logo=vite&logoColor=white" alt="Website Pages Workflow" /></a>
  <a href=".github/workflows/desktop-windows.yml"><img src="https://img.shields.io/badge/Workflow-Windows_Desktop-60A5FA?style=for-the-badge&logo=windows&logoColor=white" alt="Windows Desktop Workflow" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-A3E635?style=for-the-badge" alt="MIT License" /></a>
</p>

<p>
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3_Expressive-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Android-minSdk_24_%E2%80%A2_targetSdk_36-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android SDK" />
  <img src="https://img.shields.io/badge/OpenGL_ES-2.0_Viewport-5586A4?style=flat-square&logo=opengl&logoColor=white" alt="OpenGL ES 2.0" />
  <img src="https://img.shields.io/badge/Storage-100%25_Local_%2F_Zero_Trackers-F59E0B?style=flat-square" alt="Offline Processing" />
</p>

<img src="assets/branding/hero_banner.jpg" alt="MineSkin 4D Studio Artwork" width="880" />

<br />

> **Independent Third-Party Creator Tool** — Not created by, endorsed by, or affiliated with **Mojang AB**, **Microsoft Corporation**, **Blockbench**, or **Roblox Corporation**. Standard Bedrock `.mcpack` skin packs do not support arbitrary custom geometry; see [Important Minecraft Limitations](#important-minecraft-limitations).

</div>

---

## Quick Jump

| Section | Focus | Link |
| :--- | :--- | :--- |
| **Overview & Core Capabilities** | What MineSkin 4D actually builds & converts | [What MineSkin 4D Does](#what-mineskin-4d-does) |
| **7-Stage Studio Workflow** | Import -> Split -> Rig -> Texture -> Convert -> Validate -> Export | [Studio Workflow](#studio-workflow) |
| **Formats & Export Routes** | Real parsers & truthful Route A / B / C outputs | [Supported Formats & Export Routes](#supported-formats--export-routes) |
| **Minecraft Compatibility** | `26.70`, `26.66 (MCPE-244786)`, `1.21.50` matrix (checked 2026-12-10) | [Compatibility Matrix](#compatibility-matrix) |
| **Critical Bedrock Facts** | Standard skin packs vs custom `minecraft:player` overrides | [Important Minecraft Limitations](#important-minecraft-limitations) |
| **Architecture & Pipelines** | `:core`, `:app`, `:desktop`, `website/` & Mermaid diagram | [Architecture Overview](#architecture-overview) |
| **Build & Verification** | Exact Gradle & Vite build commands | [Build Requirements & Commands](#build-requirements--commands) |
| **Docs & Policies** | Storage, Privacy, Testing, Security & Troubleshooting | [Documentation & Governance](#documentation--governance) |

---

## What MineSkin 4D Does

**MineSkin 4D** is an offline-first Android creator tool (with a companion static site and optional shared-core JVM desktop utility) designed to turn user-provided 3D character models—such as robots, golems, original mascots, or legally owned avatar exports—into validated **Minecraft: Bedrock Edition** packages.

Many downloaded or exported character models arrive as **one fused mesh**, making it impossible to move arms, legs, or the head independently. MineSkin 4D solves this directly on Android with real mesh segmentation tools, guided humanoid rigging, RGBA texture atlas baking, deterministic cube-based voxelization with 3D greedy cuboid merging, pre-export diagnostics, and version-aware compatibility warnings.

---

## Studio Workflow

1. **Import & Inspect (`ImportScreen`)** — Pick `.glb`, `.gltf` (including animations), `.obj` (+ `.mtl`/textures), `.geo.json`, `.bbmodel`, `.zip`/`.mcpack` archives (including restorable Route C bundles), or `.png`/`.jpg` skin images via Android SAF, or launch built-in starter templates (**Iron Sentinel** / **Single-Mesh Mascot**).
2. **3D OpenGL ES 2.0 & Desktop Viewports (`ViewportGLView` / `desktop/`)** — Orbit, pan, zoom, switch Perspective/Orthographic, toggle Solid / Textured / Wireframe / UV Visualization / Bones / Bounding Boxes / Normals / Grid, and click/tap directly on parts or triangles.
3. **Mesh Segmentation (`MeshSegmenter`)** — Split fused meshes via **Connected Components**, **Material Separation**, **Interactive Triangle Brush / Flood Selection**, **Live Cut-Plane Slicing** (with optional planar hole caps), **X-Symmetry Mirroring**, and **Spatial Part Suggestions** (explicitly non-binding heuristics).
4. **Rigging, Animations & Particles (`RigEngine`)** — Map separated pieces to Bedrock humanoid or custom bones (`wing`, `wheel`, `spike`, `sword`, `tail`, `cape`), edit numeric pivots, preview **Rest / Idle / Walk / Run / Jump / Attack**, build custom keyframe tracks with timeline scrubbing, and attach live 3D particle emitters.
5. **Texture & UV Workspace (`TextureAtlasBaker`)** — Preview live UV wireframes overlaid on textures, apply UV Offset/Scale/Rotate/Flip-V transforms, paint pixels directly with brush size + alpha eraser controls, and export standalone PNGs for both your model texture and standard `64x64` skin bake.
6. **Bedrock Geometry Conversion (`BedrockConverter`)** — Choose **Standard / 3D**, **Enhanced / 4D**, **Advanced / 8D**, or full **Custom** presets (voxel density, cube budget, atlas resolution, color merge threshold, surface detail relief, schema version, auto-optimize-to-budget). Performs deterministic triangle voxelization + 3D greedy cuboid merging into cube-based geometry (never deprecated `poly_mesh`) with live 3D project thumbnails.
7. **Pre-Export Validation & Compatibility (`PackageValidator` & `CompatibilityEngine`)** — Verifies JSON syntax, manifest module types, UUID uniqueness, PNG headers, ZIP path safety, bone/cube budgets, and Bedrock version notes before writing `.mcpack` or `.zip`.

---

## Supported Formats & Export Routes

### Input Formats (Real Parsers in `:core`)

| Format | Extensions | Status | Parser Implementation |
| :--- | :--- | :--- | :--- |
| **glTF 2.0 / GLB** | `.glb`, `.gltf` | First-Class | `GlbGltfImporter.kt` (binary + embedded/linked images, skins, node transforms, animations) |
| **Wavefront OBJ + MTL** | `.obj`, `.mtl`, `.png`/`.jpg` | Supported | `ObjMtlImporter.kt` (multi-file SAF resolution, UV/normal/material preservation) |
| **Bedrock Geometry JSON** | `.geo.json`, `.json` | Supported | `BedrockGeometryImporter.kt` (`1.12.0+` bones, pivots, cubes, box & per-face UVs) |
| **Blockbench Project** | `.bbmodel` | Supported | `BlockbenchImporter.kt` (elements, outliner groups, pivots, rotations, embedded PNGs) |
| **Archives & Bundles** | `.zip`, `.mcpack` | Supported | `ZipArchiveImporter.kt` (restores Route C `project.json` or extracts `.glb`/`.obj`/`.bbmodel`/`.geo.json`/PNG) |
| **Skin & Texture Images** | `.png`, `.jpg`, `.webp` | Supported | `StarterTemplates.kt` (`createTexturedHumanoid`: maps 64x64 skins or images to rigged humanoid) |

### Export Routes (Distinct & Truthful)

| Route | Extension | Status | What It Produces |
| :--- | :--- | :--- | :--- |
| **Route A: Standard Bedrock Skin Pack** | `.mcpack` | Official Route | `manifest.json` (`skin_pack`), `skins.json` (`geometry.humanoid.custom` / `customSlim` ONLY), baked `64x64` skin PNG, `texts/en_US.lang`. |
| **Route B: Custom Player Resource Pack** | `.mcpack` | **EXPERIMENTAL** | `manifest.json` (`resources`), cube-based `models/entity/player.geo.json`, `entity/player.entity.json` (`minecraft:player` override), baked RGBA atlas, custom animations/particles, `texts/en_US.lang`, `MINESKIN_README_EXPERIMENTAL.txt`. |
| **Route C: Source Project Bundle** | `.zip` | Archive / Backup | Restorable `project.json` (versioned schema), metadata JSONs, converted `.geo.json`, baked atlas & `64x64` skin PNGs, and optional source files (excluded unless user opts in). |

---

## Compatibility Matrix

> **Research Checked:** `10 December 2026`. Documentation status is always shown separately from on-device game testing. MineSkin 4D never reads private Minecraft app directories to guess installed versions.

| Bedrock Version | Release / Reference | Route A (Standard Skin Pack) | Route B (Experimental Player RP) | Last Checked | Source |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`26.70` (`1.26.70`)** | Deep Freeze (`2026-12-08`) | `Documented` | `Experimental` *(Unverified on device; changelog lists no fix for MCPE-244786)* | `2026-12-10` | [Minecraft Release Changelogs](https://feedback.minecraft.net/hc/en-us/sections/360001186971-Release-Changelogs) |
| **`26.66 Hotfix` (`1.26.66`)** | Tracked Issue (`2026-12-07`) | `Documented` | `Known issue reported` *(`MCPE-244786` Unconfirmed: custom player geo/held-item issues)* | `2026-12-10` | [Mojang Bug Tracker](https://bugs.mojang.com/) |
| **`1.21.50 – 1.21.x`** | Creator Schema Baseline | `Documented` | `Experimental` *(Supports 1.12.0/1.21.0 geometry schemas)* | `2026-12-10` | [Microsoft Learn Skin Packs](https://learn.microsoft.com/en-us/minecraft/creator/documents/skinpacks) |

---

## Important Minecraft Limitations

- **Standard Skin Packs Cannot Load Arbitrary 3D/4D Geometry**: Per Microsoft's Bedrock skin-pack specification, `skins.json` only accepts official humanoid models (`geometry.humanoid.custom` / `customSlim`). MineSkin 4D will **never** inject custom geometry identifiers into Route A and pretend it works in Dressing Room.
- **Experimental Player Override Scope**: Route B overrides `minecraft:player` locally inside Global/World Resource Packs. It does **not** appear as an individually selectable Dressing Room skin, remote players will not see custom geometry unless they also load the pack, and held items, capes, armor, or first-person arms may shift across game updates.
- **No `premium_cache` / APK Patching / Injectors**: Community cache-swapping and memory-patching tricks are unofficial, version-fragile, and unsupported. MineSkin 4D uses clean, reversible SAF exports only.
- **"3D / 4D / 8D" Are Presets Only**: They configure MineSkin's voxel grid resolution, greedy cuboid budget, and atlas dimensions—never official Mojang formats.

---

## Architecture Overview

```mermaid
flowchart LR
  subgraph Presentation [Android App :app - Compose M3 Expressive]
    UI[Screens & Navigation] --> VM[MineSkinViewModel]
    GL[ViewportGLView - OpenGL ES 2.0] <--> VM
    ROOM[(Room DB + Atomic Files)] <--> VM
  end

  subgraph Core [Shared Pure-Kotlin Engine :core]
    IMP[Importers: GLB / OBJ / GeoJSON / BBModel] --> NORM[SceneNormalizer & UndoRedo]
    NORM --> SEG[MeshSegmenter: Components / Brush / CutPlane]
    SEG --> RIG[RigEngine: Humanoid Mapping & FK]
    RIG --> TEX[TextureAtlasBaker & PngCodec]
    TEX --> CONV[BedrockConverter: Voxel + 3D Greedy Merge]
    CONV --> VAL[PackageValidator & CompatibilityEngine]
    VAL --> EXP[BedrockPackExporter: Route A / B / C]
  end

  VM <--> IMP
  VM <--> EXP
  DESK[Optional JVM Desktop :desktop] <--> Core
```

### Repository Structure

```text
MineSkin-4D/
├── app/                         # Native Android app (Kotlin, Compose M3, OpenGL ES 2.0, Room, DataStore)
├── core/                        # Shared pure-Kotlin 3D pipeline, parsers, converter, validator, exporter
├── desktop/                     # Optional shared-core JVM Swing/Java2D desktop companion (-PincludeDesktop=true)
├── website/                     # Vite + React + TypeScript GitHub Pages companion site
├── docs/                        # Technical documentation (Architecture, Formats, Storage, Testing, Privacy)
├── assets/branding/             # Generated app icon & studio hero banner assets
├── .github/workflows/           # Reproducible CI workflows (android-ci, website-pages, desktop-windows)
├── README.md
├── LICENSE                      # MIT
├── CONTRIBUTING.md
├── CODE_OF_CONDUCT.md
└── SECURITY.md
```

---

## Build Requirements & Commands

- **JDK 21** (Android Gradle Plugin `9.1.1`, Kotlin `2.4.21`, Robolectric API 36)
- **Node.js 20+** (for `website/`)

```bash
# 1. Run all pure-Kotlin :core unit & integration tests
./gradlew :core:test

# 2. Run Android unit & Robolectric Compose CUJ tests
./gradlew :app:testDebugUnitTest

# 3. Build Android Debug APK
./gradlew :app:assembleDebug

# 4. Run optional shared-core Desktop test & distribution (JVM)
./gradlew -PincludeDesktop=true :desktop:test :desktop:installDist

# 5. Build Companion Website (outputs to website/dist/)
npm --prefix website install && npm --prefix website run build
```

> **Where to Download the APK**:
> - **GitHub Actions CI (Every push to `main`)**: Open **Actions → Android CI → latest green run → Artifacts → `mineskin-4d-debug-apk`**.
> - **GitHub Releases**: Push a version tag (`git tag v1.0.0 && git push --tags`) or run **Actions → Publish Release** (`.github/workflows/release.yml`) to attach the Android APK and Windows `.zip` directly to **Releases**.
> - **AI Studio**: Use the **Settings / Export** menu in Google AI Studio to generate an APK/AAB directly from the project.
> - **Windows `.exe` Note**: Windows packaging (`jpackage` app-image) is configured in [`.github/workflows/desktop-windows.yml`](.github/workflows/desktop-windows.yml) and [`.github/workflows/release.yml`](.github/workflows/release.yml) on `windows-latest`.

---

## Documentation & Governance

- [Architecture Overview](docs/ARCHITECTURE.md)
- [Geometry & Voxelization Pipeline](docs/GEOMETRY_PIPELINE.md)
- [Supported Formats Specification](docs/SUPPORTED_FORMATS.md)
- [Compatibility Center Notes](docs/COMPATIBILITY.md)
- [Android Storage & SAF Guide](docs/ANDROID_STORAGE.md)
- [Testing & QA Plan](docs/TESTING.md)
- [Privacy Policy](docs/PRIVACY.md) and [Security Policy](SECURITY.md)
- [Troubleshooting & Known Issues](docs/TROUBLESHOOTING.md)
- [Contributing](CONTRIBUTING.md) • [Code of Conduct](CODE_OF_CONDUCT.md) • [MIT License](LICENSE)

---

<div align="center">
  <sub>Built locally in Kotlin & Jetpack Compose • Independent open-source creator tool • MIT Licensed</sub>
</div>
