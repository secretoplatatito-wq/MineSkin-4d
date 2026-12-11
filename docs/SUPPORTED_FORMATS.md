# Supported Input Formats & Export Routes

## Supported Input Formats
- **GLB / glTF 2.0 (`.glb`, `.gltf`)**: Preferred path. Reads `POSITION`, `NORMAL`, `TEXCOORD_0`, `JOINTS_0`, `WEIGHTS_0`, `materials` (`baseColorFactor`, `baseColorTexture`, `alphaMode`), embedded/linked PNG/JPG textures, skin joints, and glTF `animations` (rotation/translation keyframes).
- **Wavefront OBJ + MTL (`.obj`, `.mtl`, `.png`/`.jpg`)**: Multi-select `.obj`, `.mtl`, and textures via Android SAF. Triangulates quads/n-gons and reports missing textures with flat-color fallback options.
- **Minecraft Bedrock Geometry (`.geo.json`)**: Supports `1.12.0`–`1.26.40` `minecraft:geometry` arrays and legacy `geometry.*` objects for round-trip inspection.
- **Blockbench (`.bbmodel`)**: Parses `outliner` bone groups, `elements` cubes, and embedded base64 PNG textures.
- **Archives (`.zip`, `.mcpack`)**: Restores full MineSkin Route C bundles (`project.json`) or extracts Bedrock `.mcpack` / `.zip` archives containing `.glb`, `.gltf`, `.obj`, `.bbmodel`, `.geo.json`, and companion textures.
- **Skin & Character Images (`.png`, `.jpg`, `.webp`)**: Maps `64x64` / `64x32` Minecraft skins (or arbitrary artwork) onto a rigged humanoid ready for 3D/4D editing.
- **Roblox Avatars**: Export your owned avatar as `.glb` or `.obj` + `.mtl` + `.png` from Roblox Studio or Blender, then multi-select via SAF. MineSkin never asks for Roblox credentials or tokens.

## Export Routes
1. **Standard Bedrock Skin Pack (`.mcpack`)**: Emits `manifest.json` (`type: "skin_pack"`), `skins.json` (`geometry.humanoid.custom` or `geometry.humanoid.customSlim`), `texts/en_US.lang`, and a baked `64x64` skin PNG. Official Dressing Room route; does **not** carry custom 4D/8D cuboid geometry.
2. **Experimental Custom Player Resource Pack (`.mcpack`)**: Emits `manifest.json` (`type: "resources"`), `models/entity/player.geo.json`, `entity/player.entity.json` (`minecraft:player`), `textures/entity/mineskin_custom.png`, custom animations/particles, and `MINESKIN_README_EXPERIMENTAL.txt`. Overrides local player rendering globally; remote players without the pack will not see custom geometry.
3. **Source Project Bundle (`.zip`)**: Exports full restorable `project.json`, metadata/rig summaries, `.geo.json`, baked atlas PNG, `64x64` skin PNG, and optional user-consented source model files.
4. **Standalone Texture PNGs (`.png`)**: Separate SAF PNG export for both your **Model/Atlas Texture** and the **64x64 Standard Skin Bake**.
