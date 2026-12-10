# Android Storage, SAF & Crash Recovery

**MineSkin 4D** is built to comply strictly with modern Android Scoped Storage and Google Play policies.

## Zero Broad Storage Permissions

The Android manifest (`app/src/main/AndroidManifest.xml`) requests **zero** broad file permissions:

- No `MANAGE_EXTERNAL_STORAGE`
- No `READ_EXTERNAL_STORAGE` or `WRITE_EXTERNAL_STORAGE`
- No `READ_MEDIA_IMAGES` or `READ_MEDIA_VIDEO`
- No `INTERNET` telemetry usage

## Storage Access Framework (SAF) Flow

1. **Importing Models & Linked Textures**:
   - Uses `ActivityResultContracts.OpenMultipleDocuments()` so creators can select `.glb`, `.gltf`, `.obj`, `.mtl`, `.bbmodel`, `.geo.json`, and accompanying `.png`/`.jpg`/`.webp` textures in one scoped pick.
   - Selected files are copied immediately into app-private workspace storage (`context.filesDir/projects/<id>/`) so relative `.mtl`/texture paths resolve without retaining persistent storage permissions.
   - Original user files outside the app sandbox are never modified.
2. **Exporting `.mcpack` and `.zip` Bundles**:
   - Uses `ActivityResultContracts.CreateDocument("application/octet-stream")` (or `application/zip`) so the user picks the exact destination folder.
   - Also supports Android's system share / "Open With" flow via `androidx.core.content.FileProvider` (`authority = com.aistudio.mineskin4d.mskmx.fileprovider`) defined in `res/xml/file_paths.xml`.

## Atomic Project Persistence & Crash Recovery

- Project metadata and manual Bedrock test reports are stored in Room (`MineSkinDatabase`).
- Heavy mesh/texture project state is serialized via `ProjectSerializer` (`schemaVersion = 1`) using an atomic `.tmp` write -> `.bak` rotation -> target rename sequence inside `ProjectRepository`.
- If a conversion or split is interrupted, the previous valid `.bak` snapshot remains intact for recovery.
