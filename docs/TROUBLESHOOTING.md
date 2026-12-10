# Troubleshooting & Known Limitations

## 1. "My custom 3D model reverted to normal Steve/Alex when exported as a Skin Pack"

- **Cause**: Route A (**Standard Bedrock Skin Pack**) uses `manifest.json` (`skin_pack`) and `skins.json`, which Microsoft's official schema restricts to `geometry.humanoid.custom` and `geometry.humanoid.customSlim`.
- **Resolution**: Route A bakes a clean 64x64 standard skin texture onto the official humanoid model. To test custom cuboid geometry locally, export via **Route B (Experimental Custom Player Resource Pack)** and read its scope warnings carefully.

## 2. "Cut Plane applied 0 split faces on my model"

- **Cause**: The cut plane landed cleanly inside empty space or exactly along an existing seam without straddling any triangles.
- **Resolution**: Adjust the **Cut Plane Height / Axis** slider until the translucent plane preview intersects the torso/limb geometry, or use **Connected Components** first if the parts are already disconnected shells.

## 3. "Missing MTL / Missing Texture warnings on OBJ import"

- **Cause**: Android's SAF document picker only grants read access to the files you explicitly select. Picking `character.obj` alone does not grant access to `character.mtl` or `albedo.png`.
- **Resolution**: In the SAF picker, multi-select `character.obj`, `character.mtl`, and all `.png`/`.jpg` textures together. Alternatively, allow flat material-color fallback during Conversion.

## 4. "Player model reverts to vanilla or held items look misaligned in Bedrock 26.66 / 26.70"

- **Context**: Public issue `MCPE-244786` (created `2026-12-07`, status `Unconfirmed`) lists `26.66 Hotfix` for custom player geometry/held-item issues, and the `26.70` ("Deep Freeze", `2026-12-08`) changelog does not document a fix.
- **Resolution**: Log your exact Bedrock build, platform, and route inside **Compatibility Center** and test in a local non-production world first. Remove Route B anytime under **Minecraft Settings -> Global Resources**.

## 5. "Gradle Robolectric tests fail offline in restricted containers"

- **Cause**: Robolectric fetches `android-all-instrumented` runtime jars from Maven Central unless pre-cached in `.m2`.
- **Note**: In `app/build.gradle.kts`, if `/home/appuser/.m2/.../16-robolectric-13921718-i7` is present locally, `robolectric.offline=true` and `robolectric.dependency.dir` are configured automatically. On standard developer machines or GitHub Actions runners with Maven access, `./gradlew :app:testDebugUnitTest` resolves automatically.
