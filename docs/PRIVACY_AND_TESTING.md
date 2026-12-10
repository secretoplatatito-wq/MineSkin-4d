# Android Storage, Privacy, Testing & Troubleshooting

## Android Storage & Privacy (`ANDROID_STORAGE.md` / `PRIVACY.md`)
- Uses Android Storage Access Framework (`ActivityResultContracts.OpenMultipleDocuments` and `CreateDocument`) and `FileProvider` for `.mcpack` sharing.
- Requests **zero** broad storage permissions (`READ_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`).
- Projects are stored locally inside `context.filesDir/projects/<id>/project.json` with `.tmp` + `.bak` atomic crash recovery.
- Zero ads, zero analytics, zero cloud model uploads, and zero Minecraft/Microsoft/Roblox login collection.

## Testing (`TESTING.md`)
- Pure-JVM core unit & integration tests: `./gradlew :core:test`
- Android Robolectric CUJ & resource tests: `./gradlew :app:testDebugUnitTest`
- Website production build check: `cd website && npm run build`

## Troubleshooting (`TROUBLESHOOTING.md`)
- **OBJ shows flat color**: Ensure `.obj`, `.mtl`, and `.png` files are multi-selected together in the SAF picker.
- **One connected mesh moves together**: Open **Segment** -> tap **Split Islands**, or use **Brush Faces** / **Cut Plane** -> **Separate Selected Region**.
- **Custom model doesn't appear in Dressing Room**: Standard `.mcpack` skin packs do not support custom geometry; use the **Experimental Custom Player Resource Pack** route and enable it under Global/World Resource Packs.
