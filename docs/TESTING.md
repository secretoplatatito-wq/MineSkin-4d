# Testing & QA Plan

## Automated Test Suites

### 1. Shared `:core` JVM Tests (`core/src/test/kotlin/com/mineskin4d/core/CorePipelineTest.kt`)

Executed via `./gradlew :core:test`:

- Coordinate normalization (`normalizeToPlayerScale`, Z-up to Y-up, origin grounding)
- Connected-component extraction on single-mesh mascot assets
- Cut-plane slicing with planar boundary cap generation
- Guided humanoid bone mapping and rig cycle/parent validation
- Deterministic voxelization & 3D greedy cuboid merging (verifies reduced cuboid counts & zero `poly_mesh`)
- Official 64x64 skin layout baking and PNG encode/decode round-trip
- Route A (Standard Skin Pack), Route B (Experimental Resource Pack), and Route C (Source Bundle) package generation + `PackageValidator` ZIP-slip/schema validation
- Version string normalization (`1.26.70 -> 26.70`, `1.26.66 Hotfix -> 26.66`) and `CompatibilityEngine` assessment

### 2. Android Unit & Robolectric Compose CUJ Tests (`app/src/test/java/com/example/`)

Executed via `./gradlew :app:testDebugUnitTest`:

- `ExampleUnitTest`: Pure JVM assertion sanity check.
- `ExampleRobolectricTest`: Android context resource verification (`R.string.app_name == "MineSkin 4D"`).
- `MineSkinRobolectricCujTest`: Launches `MainActivity` under Robolectric + Compose UI Test, taps `onboarding_continue_button`, verifies `new_import_button` on Dashboard, navigates to Compatibility Center via `dashboard_compat_button`, and verifies `compat_version_input`.

### 3. Optional Desktop Smoke Test (`desktop/src/test/kotlin/com/mineskin4d/desktop/DesktopSmokeTest.kt`)

Executed via `./gradlew -PincludeDesktop=true :desktop:test`:

- Verifies `:desktop` invokes `StarterTemplates`, `BedrockConverter`, `BedrockPackExporter`, `PackageValidator`, and ZIP packaging cleanly.

## Manual Device & Minecraft Bedrock Matrix

Automated CI validates file schemas, PNG headers, UUIDs, and UI navigation, **not** in-game Bedrock rendering. Before publishing device claims, record real tests using the in-app **Compatibility Center -> Log Device Test Report** form across:

- Android & Windows Bedrock builds (`26.66`, `26.70`, and newer)
- Standard Skin Pack Dressing Room import (Route A)
- Experimental `minecraft:player` Global/World Resource Pack rendering (Route B)
- Held items, first-person arm, armor overlay, cape behavior, alpha transparency, and multiplayer visibility
