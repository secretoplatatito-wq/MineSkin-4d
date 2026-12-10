# Minecraft Bedrock Compatibility Matrix

_Last checked: 10 December 2026_

| Bedrock Version | Release Date | Standard Skin Pack | Experimental Player RP | Geometry Schema | Known Notes & Sources |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **26.70** (`1.26.70`) — *Deep Freeze* | 2026-12-08 | Documented | Experimental | Documented | [Official 26.70 Changelog](https://www.minecraft.net/en-us/article/minecraft--bedrock-edition-26-70-changelog) lists Deep Freeze content and save/suspend fixes, but does not document a specific fix for custom player geometry / MCPE-244786. |
| **26.66** (`1.26.66 Hotfix`) | 2026-12-07 | Documented | Known issue reported | Documented | [MCPE-244786](https://bugs.mojang.com/browse/MCPE-244786) (UNCONFIRMED) reports custom player geometry reverting to vanilla and held-item positioning issues on 26.66 Hotfix. |
| **1.21.50** | 2024-12-03 | Documented | Experimental | Documented | [Microsoft Learn Skin Packs](https://learn.microsoft.com/en-us/minecraft/creator/documents/packagingaskinpack?view=minecraft-bedrock-stable) & [Bedrock Geometry Reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/geometry.v1.26.40?view=minecraft-bedrock-stable). |

## Why Cache Replacement / APK Patching Is Excluded
Community workarounds involving `premium_cache/skin_packs`, Marketplace pack replacement, APK modification, or memory injection are unofficial, break across game updates, and risk corrupting game data. MineSkin 4D exclusively exports safe, reversible `.mcpack` and `.zip` archives via Android Storage Access Framework.
