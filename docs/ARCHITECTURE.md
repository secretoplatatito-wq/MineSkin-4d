# MineSkin 4D Architecture

MineSkin 4D follows a layered modular architecture separating pure-Kotlin 3D geometry/conversion logic (`:core`) from the native Android Jetpack Compose + OpenGL ES studio (`:app`) and optional JVM desktop tooling (`:desktop`).

## Layer Responsibilities

1. **Presentation Layer (`app/src/main/java/com/example/ui/...`)**
   - Material 3 Expressive dark-first Compose UI (`OnboardingScreen`, `DashboardScreen`, `ImportScreen`, `EditorStudioScreen`, `EditorPanels`, `ExportValidationScreen`, `CompatibilityCenterScreen`, `SettingsScreen`).
   - Real OpenGL ES 2.0 `MineSkinViewport3D` with orbit/pan/zoom, raycast part & triangle picking, wireframe, bounding boxes, vertex normals, skeleton overlay, and live cut-plane preview.

2. **Application / Use-Case Layer (`MineSkinViewModel`)**
   - Coordinates background cancellable jobs (`Dispatchers.Default` / `Dispatchers.IO`) for SAF import, mesh segmentation, guided rigging, deterministic voxel/cuboid conversion, validation, and `.mcpack`/`.zip` packaging.
   - Manages immutable `UndoRedoHistory` snapshots and triggers procedural UI audio/haptics.

3. **Domain / Core Layer (`core/src/main/kotlin/com/mineskin4d/core/...`)**
   - `model`: `ModelAsset`, `SceneNode`, `MeshPart`, `MaterialAsset`, `TextureAsset`, `Bone`, `RigMapping`, `SkinProject`, `ConversionProfile`, `BedrockGeometry`, `ExportPackage`, `ValidationIssue`, `CompatibilityResult`.
   - `importer`: `GlbGltfImporter`, `ObjMtlImporter`, `BedrockGeometryImporter`, `BlockbenchImporter`, `StarterTemplates`.
   - `scene`: `SceneNormalizer`, `UndoRedoHistory`.
   - `segmentation`: `MeshSegmenter` (connected components, material split, flood selection, mirror symmetry, cut-plane slicing + cap triangulation, spatial bone suggestions).
   - `rigging`: `RigEngine` (guided humanoid rig, hierarchy/cycle/pivot validator, Rest/Idle/Walk/Arm-Swing pose kinematics).
   - `texture`: `PngCodec`, `TextureAtlasBaker` (atlas baking & official 64x64 skin UV baking).
   - `geometry`: `BedrockConverter` (triangle-to-voxel rasterizer + 3D greedy cuboid merging + deterministic SHA-256 hash).
   - `exporter`: `BedrockPackExporter` (Standard Skin Pack, Experimental Player Resource Pack, Source Project Bundle).
   - `validation`: `PackageValidator` (JSON schema, UUIDs, module types, geometry identifiers, PNG verification, path safety).
   - `compatibility`: `CompatibilityEngine` (version normalization & route-specific assessment).

4. **Infrastructure Layer (`app/src/main/java/com/example/data`, `audio`, `viewport`)**
   - Room metadata (`MineSkinDatabase`) + atomic `.tmp`/`.bak` JSON snapshots (`ProjectSerializer`).
   - DataStore preferences (`PreferencesRepository`), Android SAF (`OpenMultipleDocuments` / `CreateDocument`), `FileProvider`, and `AudioTrack` procedural cues (`SoundEngine`).

## Conversion & Compatibility Pipelines

```mermaid
flowchart LR
    U[User SAF Files] --> I[Import Adapter<br/>GLB / OBJ / Geo / BBModel]
    I --> N[SceneNormalizer<br/>Scale 1.8m & Y-Up]
    N --> S[MeshSegmenter<br/>Islands / Brush / Cut Plane]
    S --> R[RigEngine<br/>Bedrock Bones & Pivots]
    R --> T[TextureAtlasBaker<br/>Atlas / 64x64 Skin PNG]
    T --> C[BedrockConverter<br/>Voxelizer + Greedy Cuboid Merge]
    C --> V[PackageValidator<br/>Schema + UUID + Asset Checks]
    V --> E[BedrockPackExporter<br/>.mcpack / .zip + Install Guide]
```

```mermaid
flowchart TD
    Ver[Selected Bedrock Version & Platform] --> Norm[Version Normalizer<br/>1.26.70 -> 26.70]
    Norm --> DB[Official Docs & Changelog Records]
    Norm --> Issues[Known Issue Tracker<br/>e.g. MCPE-244786]
    Norm --> Reports[Local Device Test Reports]
    DB --> Assess[Route-Specific Assessment]
    Issues --> Assess
    Reports --> Assess
    Assess --> ExportUI[Truthful Pre-Export Warnings]
```
