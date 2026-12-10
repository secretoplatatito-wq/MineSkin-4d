# Contributing to MineSkin 4D

Thank you for helping improve **MineSkin 4D**! This project is an independent, local-first creator studio built in Kotlin, Jetpack Compose, and pure-Kotlin 3D geometry modules.

## Principles We Enforce

1. **Technical Honesty First**:
   - Never advertise standard `.mcpack` skin packs (`skins.json`) as supporting arbitrary custom geometry.
   - Label `minecraft:player` resource-pack overrides as **EXPERIMENTAL** with explicit scope, multiplayer, and rollback notes.
   - Treat `3D`, `4D`, and `8D` purely as MineSkin quality/complexity presets, not official Mojang formats.
   - Never rely on deprecated `poly_mesh` as the default geometry export route.
2. **Respect Platforms & IP**:
   - Do not add `premium_cache` replacement scripts, APK patching, memory injectors, or Roblox credential scraping.
   - Keep all model processing strictly offline/local without telemetry or third-party trackers.
3. **Verify Before Opening a PR**:
   ```bash
   ./gradlew :core:test
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:assembleDebug
   ./gradlew -PincludeDesktop=true :desktop:test
   npm --prefix website run build
   ```
4. **Compatibility Matrix Updates**:
   - Cite official changelogs, Microsoft Learn creator documentation, or Bug Tracker URLs with a verified `YYYY-MM-DD` checked date.
   - Never claim a Bedrock version renders custom geometry on-device unless you tested it and included device/platform/route details.
