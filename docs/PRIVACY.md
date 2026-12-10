# Privacy Policy & Local-First Guarantee

**MineSkin 4D** operates strictly as an offline, client-side 3D preparation tool.

## What MineSkin 4D Does NOT Collect

- **No model or texture uploads**: All GLB/glTF, OBJ/MTL, Blockbench, and Bedrock JSON parsing, segmentation, rigging, texture baking, and `.mcpack` packaging run locally on your device.
- **No analytics, ads, or trackers**: Zero telemetry SDKs are linked in the Android or Desktop builds.
- **No third-party account credentials**: MineSkin 4D never requests Microsoft, Mojang, or Roblox logins, passwords, or cookies.
- **No background private folder scanning**: MineSkin 4D never reads Minecraft's `premium_cache`, Android `data/` directories, or other apps' storage.

## User Control Over Local Data

- Projects are saved exclusively inside app-scoped storage (`filesDir/projects/` + local Room database + DataStore preferences).
- Inside the app, users can export a project backup (`.zip`), delete individual projects, or clear local caches at any time from **Dashboard** and **Settings**.
- When exporting a Source Project Bundle (Route C), source 3D asset files are **excluded by default** unless the user explicitly enables source inclusion.
