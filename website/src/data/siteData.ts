export interface PipelineStage {
  id: string;
  step: string;
  title: string;
  summary: string;
  details: string[];
  accent: 'violet' | 'cyan' | 'lime' | 'amber';
}

export interface PresetProfile {
  id: '3d' | '4d' | '8d';
  label: string;
  badge: string;
  disclaimer: string;
  voxelGrid: string;
  maxCubes: string;
  textureLimit: string;
  polyMeshDefault: string;
  bestFor: string;
  warning?: string;
}

export interface FormatSupport {
  format: string;
  extensions: string;
  direction: 'Import' | 'Export';
  status: 'First-Class' | 'Supported' | 'Experimental' | 'Archive';
  notes: string;
}

export interface CompatEntry {
  version: string;
  aliases: string;
  platform: 'Android' | 'Windows' | 'All Bedrock';
  standardSkinStatus: 'Documented' | 'Experimental' | 'Known issue reported' | 'Unknown';
  playerOverrideStatus: 'Documented' | 'Experimental' | 'Known issue reported' | 'Unknown';
  checkedDate: string;
  sourceLabel: string;
  sourceUrl: string;
  notes: string;
}

export interface FaqItem {
  question: string;
  answer: string;
}

export const REPO_SLUG = 'secretoplatatito-wq/MineSkin-4d';
export const REPO_URL = 'https://github.com/secretoplatatito-wq/MineSkin-4d';

export const PIPELINE_STAGES: PipelineStage[] = [
  {
    id: 'import',
    step: '01',
    title: 'Import',
    summary: 'Scoped SAF picker for GLB/glTF, OBJ+MTL, Bedrock .geo.json, Blockbench .bbmodel, .zip/.mcpack, and PNG/JPG skins.',
    details: [
      'Copies source files into an isolated project sandbox without requesting MANAGE_EXTERNAL_STORAGE.',
      'Extracts glTF animation tracks, restores Route C project archives, or maps 64x64 PNGs onto a rigged humanoid.',
      'Reports missing textures, oversized meshes, or duplicate bone names upfront.',
    ],
    accent: 'violet',
  },
  {
    id: 'split',
    step: '02',
    title: 'Split',
    summary: 'Solve single-mesh avatars with triangle selection, connected components, and planar cuts.',
    details: [
      'Connected-component island extraction with welded seam tolerance.',
      'Interactive brush/flood/rectangle triangle selection and live translucent Cut Plane preview.',
      'Optional planar hole capping, X-mirror symmetry helper, and non-binding spatial part hints.',
    ],
    accent: 'cyan',
  },
  {
    id: 'rig',
    step: '03',
    title: 'Rig',
    summary: 'Map separated parts to Bedrock humanoid or custom bones, adjust pivots, and scrub live FK animations.',
    details: [
      'Maps parts to standard humanoid bones or custom wing, wheel, spike, sword, tail, and cape joints.',
      'Detects cycles, duplicate bone IDs, invalid parents, and extreme pivots before conversion.',
      'Forward kinematics preview for Rest, Idle, Walk, Run, Jump, Attack, and custom keyframe timelines.',
    ],
    accent: 'lime',
  },
  {
    id: 'texture',
    step: '04',
    title: 'Texture',
    summary: 'Inspect UV wireframe overlays, transform UVs, paint pixels with alpha eraser, and export PNGs.',
    details: [
      'Live UV wireframe overlay, U/V offset-scale-rotate controls, and interactive touch pixel painting.',
      'Power-of-two atlas baking (64–512 px) and official 64x64 standard skin baking with separate PNG exports.',
      'Non-destructive material color fallback only with explicit user warning.',
    ],
    accent: 'cyan',
  },
  {
    id: 'convert',
    step: '05',
    title: 'Convert',
    summary: 'Deterministic voxelization + 3D greedy cuboid merging with full custom budget and detail controls.',
    details: [
      'Converts arbitrary source triangles into Bedrock cube/cuboid geometry instead of deprecated poly_mesh.',
      'Configurable voxel density, cube budget auto-optimization, color merge threshold, and surface detail relief.',
      'Side-by-side Original vs Converted 3D inspection on Android OpenGL ES 2.0 and Desktop.',
    ],
    accent: 'violet',
  },
  {
    id: 'validate',
    step: '06',
    title: 'Validate',
    summary: 'Zero-guesswork JSON, UUID, PNG, path-safety, and bone/UV budget diagnostics.',
    details: [
      'Validates manifest modules, UUID uniqueness, skin geometry identifiers, and PNG signatures.',
      'Blocks ZIP path traversal and verifies every texture reference resolves inside the archive.',
      'Provides PASS/WARNING/ERROR reports with direct jump-to-editor Fix buttons.',
    ],
    accent: 'amber',
  },
  {
    id: 'export',
    step: '07',
    title: 'Export',
    summary: 'Truthful .mcpack skin packs, labeled experimental player overrides, or re-openable project bundles.',
    details: [
      'Route A: Standard Bedrock Skin Pack (.mcpack) with standard humanoid geometries only.',
      'Route B: EXPERIMENTAL Custom Player Resource Pack (.mcpack) with rollback & scope warnings.',
      'Route C: Re-openable Source Project Bundle (.zip) with project.json, metadata, and optional source files.',
    ],
    accent: 'lime',
  },
];

export const PRESET_PROFILES: PresetProfile[] = [
  {
    id: '3d',
    label: 'Standard / 3D Preset',
    badge: 'Broadest Compatibility',
    disclaimer: 'MineSkin quality preset only — not an official Minecraft format.',
    voxelGrid: '12–16 cells/m',
    maxCubes: '120 cuboids max',
    textureLimit: '64x64 or 256px atlas',
    polyMeshDefault: 'Disabled (cube geometry)',
    bestFor: 'Lightweight blocky avatars, strict mobile performance budgets, and standard skin pack baking.',
  },
  {
    id: '4d',
    label: 'Enhanced / 4D Preset',
    badge: 'Balanced Detail',
    disclaimer: 'MineSkin quality preset only — does not guarantee remote server custom geometry rendering.',
    voxelGrid: '20–24 cells/m',
    maxCubes: '280 cuboids max',
    textureLimit: '512px RGBA atlas',
    polyMeshDefault: 'Disabled (greedy-merged cuboids)',
    bestFor: 'Multi-part robots, mascots, articulated limbs, capes/shoulder armor on experimental packs.',
    warning: 'Custom geometry requires Route B (Experimental Resource Pack) and will not work inside a Route A standard skin pack.',
  },
  {
    id: '8d',
    label: 'Advanced / 8D Preset',
    badge: 'High Complexity',
    disclaimer: 'MineSkin quality preset only — subject to mobile GPU & Bedrock complexity limits.',
    voxelGrid: '28–32 cells/m',
    maxCubes: '600 cuboids max',
    textureLimit: '1024px RGBA atlas',
    polyMeshDefault: 'Disabled (cuboid approximation)',
    bestFor: 'Dense showcase characters and desktop/high-end Android resource-pack testing.',
    warning: 'High cuboid counts can trigger frame drops or content errors on entry-level mobile devices.',
  },
];

export const SUPPORTED_FORMATS: FormatSupport[] = [
  {
    format: 'glTF 2.0 / GLB',
    extensions: '.glb, .gltf',
    direction: 'Import',
    status: 'First-Class',
    notes: 'Pure-Kotlin parser extracting mesh primitives, node transforms, armatures/skins, animations, and embedded textures.',
  },
  {
    format: 'Wavefront OBJ + MTL',
    extensions: '.obj, .mtl, .png/.jpg',
    direction: 'Import',
    status: 'Supported',
    notes: 'Multi-file SAF import preserving object/material groups, UVs, normals, and linked diffuse maps.',
  },
  {
    format: 'Bedrock Geometry JSON',
    extensions: '.geo.json, .json',
    direction: 'Import',
    status: 'Supported',
    notes: 'Parses format_version 1.12.0+ bone hierarchies, pivots, cubes, and UV boxes for inspection or re-export.',
  },
  {
    format: 'Blockbench Project',
    extensions: '.bbmodel',
    direction: 'Import',
    status: 'Supported',
    notes: 'Imports Blockbench JSON elements, outliner groups, pivots, rotations, and embedded PNG textures.',
  },
  {
    format: 'Archives & Bundles',
    extensions: '.zip, .mcpack',
    direction: 'Import',
    status: 'Supported',
    notes: 'Restores full MineSkin Route C bundles (project.json) or unpacks zipped models, .mcpack files, and companion textures.',
  },
  {
    format: 'Skin & Texture Images',
    extensions: '.png, .jpg, .webp',
    direction: 'Import',
    status: 'Supported',
    notes: 'Maps standard 64x64 skins or character artwork directly onto a rigged humanoid model.',
  },
  {
    format: 'Route A: Standard Skin Pack',
    extensions: '.mcpack',
    direction: 'Export',
    status: 'First-Class',
    notes: 'manifest.json (skin_pack) + skins.json (geometry.humanoid.custom / customSlim) + 64x64 skin PNGs + en_US.lang.',
  },
  {
    format: 'Route B: Player Resource Pack',
    extensions: '.mcpack',
    direction: 'Export',
    status: 'Experimental',
    notes: 'Overrides minecraft:player entity/geometry/render_controller locally. Never misrepresented as a Dressing Room skin.',
  },
  {
    format: 'Route C: Source Project Bundle',
    extensions: '.zip',
    direction: 'Export',
    status: 'Archive',
    notes: 'Restorable MineSkin project.json, metadata JSONs, converted geometry, baked atlas & 64x64 skin PNGs, and optional source files.',
  },
];

export const COMPATIBILITY_MATRIX: CompatEntry[] = [
  {
    version: '26.70 (1.26.70)',
    aliases: 'Deep Freeze • Released 2026-12-08',
    platform: 'All Bedrock',
    standardSkinStatus: 'Documented',
    playerOverrideStatus: 'Experimental',
    checkedDate: '2026-12-10',
    sourceLabel: 'Minecraft 26.70 Changelog',
    sourceUrl: 'https://feedback.minecraft.net/hc/en-us/sections/360001186971-Release-Changelogs',
    notes: 'Public 26.70 Deep Freeze changelog does not list an explicit fix or status change for custom player geometry / MCPE-244786. MineSkin records neither fixed nor broken without device verification.',
  },
  {
    version: '26.66 Hotfix (1.26.66)',
    aliases: 'Tracked via MCPE-244786',
    platform: 'All Bedrock',
    standardSkinStatus: 'Documented',
    playerOverrideStatus: 'Known issue reported',
    checkedDate: '2026-12-10',
    sourceLabel: 'Mojang Bug Tracker (MCPE-244786)',
    sourceUrl: 'https://bugs.mojang.com/',
    notes: 'Public issue MCPE-244786 (created 2026-12-07, status: Unconfirmed) reports custom player geometry reverting to vanilla and held-item alignment issues.',
  },
  {
    version: '1.21.50 – 1.21.x',
    aliases: 'Bedrock Creator Schema Baseline',
    platform: 'Android',
    standardSkinStatus: 'Documented',
    playerOverrideStatus: 'Experimental',
    checkedDate: '2026-12-10',
    sourceLabel: 'Microsoft Learn: Bedrock Skin Packs & Geometry',
    sourceUrl: 'https://learn.microsoft.com/en-us/minecraft/creator/documents/skinpacks',
    notes: 'Official Microsoft docs confirm standard skin_pack packages only accept geometry.humanoid.custom / customSlim; custom geometry requires resource pack entity definitions.',
  },
];

export const FAQS: FaqItem[] = [
  {
    question: 'Why does a standard .mcpack skin pack not render custom 3D/4D geometry?',
    answer:
      'Microsoft’s official Bedrock skin-pack specification restricts skins.json to standard humanoid geometries (geometry.humanoid.custom and geometry.humanoid.customSlim). MineSkin 4D never fakes custom geometry inside Route A; instead it bakes a clean 64x64 skin texture for Route A or lets you opt into Route B (Experimental Custom Player Resource Pack) with full warnings.',
  },
  {
    question: 'What do “3D”, “4D”, and “8D” mean inside MineSkin 4D?',
    answer:
      'They are community/creator complexity presets inside MineSkin 4D—not official Mojang file formats. 3D/Standard keeps cuboid density conservative for mobile GPUs, 4D/Enhanced increases voxel resolution and accessory bones, and 8D/Advanced targets high-detail showcases.',
  },
  {
    question: 'Why doesn’t MineSkin 4D replace premium_cache or patch the Minecraft APK?',
    answer:
      'Cache replacement, APK patching, and memory injection are unofficial, version-fragile, violate Android scoped storage boundaries, and risk corrupting paid Marketplace data. MineSkin 4D produces reversible, user-controlled .mcpack and .zip exports via Android Storage Access Framework.',
  },
  {
    question: 'Can I import a Roblox avatar or custom blender character?',
    answer:
      'Yes, provided you own or have permission to use the exported 3D model file (.glb, .gltf, or .obj + .mtl) on your device. MineSkin 4D never asks for Roblox or Microsoft credentials and never scrapes private accounts.',
  },
  {
    question: 'Why doesn’t MineSkin 4D use deprecated poly_mesh by default?',
    answer:
      'Bedrock geometry documentation marks poly_mesh deprecated for new content and prone to content errors. MineSkin 4D uses deterministic triangle voxelization plus 3D greedy cuboid merging so output models emit standard Bedrock cubes.',
  },
];
