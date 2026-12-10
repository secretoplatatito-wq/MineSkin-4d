package com.mineskin4d.core.compatibility

import com.mineskin4d.core.model.BedrockTestReport
import com.mineskin4d.core.model.CompatibilityAssessment
import com.mineskin4d.core.model.CompatibilityRecord
import com.mineskin4d.core.model.CompatibilityStatus
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.MinecraftPlatform

object CompatibilityEngine {

  /**
   * Normalizes user-entered Bedrock version spellings such as:
   * - "1.26.70" -> "26.70"
   * - "26.70" -> "26.70"
   * - "1.26.66 Hotfix" -> "26.66"
   * - "1.21.50" -> "1.21.50"
   */
  fun normalizeVersion(rawInput: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return "unknown"
    val match = Regex("""(\d+)\.(\d+)(?:\.(\d+))?""").find(trimmed) ?: return trimmed.lowercase()
    val major = match.groupValues[1].toIntOrNull() ?: return trimmed
    val minor = match.groupValues[2].toIntOrNull() ?: return trimmed
    val patch = match.groupValues[3].toIntOrNull()

    // Mojang 2026+ year-prefixed Bedrock numbering (e.g., 26.66 / 26.70 vs user "1.26.66" / "1.26.70")
    return if (major == 1 && minor >= 26 && patch != null) {
      "$minor.$patch"
    } else if (patch != null) {
      "$major.$minor.$patch"
    } else {
      "$major.$minor"
    }
  }

  /**
   * Seeded compatibility database checked on 10 December 2026 using official Microsoft Learn,
   * Mojang bedrock-samples, official 26.70 changelog, and public MCPE-244786 metadata.
   */
  val seededRecords: List<CompatibilityRecord> = listOf(
    CompatibilityRecord(
      normalizedVersion = "26.70",
      displayVersion = "26.70 (1.26.70) — Deep Freeze",
      releaseDate = "2026-12-08",
      releaseTitle = "Minecraft: Bedrock Edition 26.70 (Deep Freeze)",
      standardSkinPackStatus = CompatibilityStatus.DOCUMENTED,
      experimentalResourcePackStatus = CompatibilityStatus.EXPERIMENTAL,
      geometrySchemaStatus = CompatibilityStatus.DOCUMENTED,
      gameRenderingStatus = CompatibilityStatus.UNKNOWN,
      notes = "Official 26.70 changelog lists Deep Freeze content and suspend/save fixes, but does NOT document a specific resolution for custom player geometry / MCPE-244786. Test on your target device before relying on experimental player overrides.",
      sourceTitle = "Minecraft Bedrock 26.70 Official Changelog",
      sourceUrl = "https://www.minecraft.net/en-us/article/minecraft--bedrock-edition-26-70-changelog",
      lastCheckedDate = "2026-12-10",
    ),
    CompatibilityRecord(
      normalizedVersion = "26.66",
      displayVersion = "26.66 (1.26.66 Hotfix)",
      releaseDate = "2026-12-07",
      releaseTitle = "Minecraft: Bedrock Edition 26.66 Hotfix",
      standardSkinPackStatus = CompatibilityStatus.DOCUMENTED,
      experimentalResourcePackStatus = CompatibilityStatus.KNOWN_ISSUE_REPORTED,
      geometrySchemaStatus = CompatibilityStatus.DOCUMENTED,
      gameRenderingStatus = CompatibilityStatus.KNOWN_ISSUE_REPORTED,
      notes = "Public issue report MCPE-244786 (status: UNCONFIRMED, created 2026-12-07) lists 26.66 Hotfix as affected by custom player geometry reverting to vanilla and held-item positioning issues.",
      sourceTitle = "Mojang Issue Tracker MCPE-244786 (Unconfirmed)",
      sourceUrl = "https://bugs.mojang.com/browse/MCPE-244786",
      lastCheckedDate = "2026-12-10",
    ),
    CompatibilityRecord(
      normalizedVersion = "1.21.50",
      displayVersion = "1.21.50 (Legacy 1.21.x Baseline)",
      releaseDate = "2024-12-03",
      releaseTitle = "Minecraft Bedrock 1.21.50",
      standardSkinPackStatus = CompatibilityStatus.DOCUMENTED,
      experimentalResourcePackStatus = CompatibilityStatus.EXPERIMENTAL,
      geometrySchemaStatus = CompatibilityStatus.DOCUMENTED,
      gameRenderingStatus = CompatibilityStatus.UNKNOWN,
      notes = "Supports standard skin packs via skins.json and documented 1.12.0/1.21.0 geometry schemas for resource packs.",
      sourceTitle = "Microsoft Learn — Packaging a Skin Pack & Geometry Reference",
      sourceUrl = "https://learn.microsoft.com/en-us/minecraft/creator/documents/packagingaskinpack?view=minecraft-bedrock-stable",
      lastCheckedDate = "2026-12-10",
    ),
  )

  fun assess(
    rawVersion: String,
    platform: MinecraftPlatform,
    route: ExportRoute,
    userReports: List<BedrockTestReport> = emptyList(),
  ): CompatibilityAssessment {
    val norm = normalizeVersion(rawVersion)
    val record = seededRecords.firstOrNull { it.normalizedVersion == norm }
    val matchingReports = userReports.filter {
      it.normalizedVersion == norm && it.platform == platform && it.route == route
    }

    val warnings = mutableListOf<String>()
    val capabilities = mutableListOf<String>()

    when (route) {
      ExportRoute.STANDARD_SKIN_PACK -> {
        capabilities += "Supported Dressing Room import via manifest.json (skin_pack) and skins.json."
        capabilities += "Uses standard geometry.humanoid.custom or geometry.humanoid.customSlim."
        warnings += "Standard .mcpack skin packs do NOT support arbitrary custom 4D/8D cuboid geometry per Microsoft documentation."
      }
      ExportRoute.EXPERIMENTAL_PLAYER_RESOURCE_PACK -> {
        capabilities += "Includes cube-based player.geo.json (no deprecated poly_mesh) and minecraft:player client_entity override."
        warnings += "EXPERIMENTAL: Overrides local player rendering globally rather than appearing as a Dressing Room skin."
        warnings += "Remote players in multiplayer will not see custom geometry unless they also install the resource pack."
        warnings += "Armor layers, capes, first-person arms, and held-item offsets may require per-version testing."
      }
      ExportRoute.SOURCE_PROJECT_BUNDLE -> {
        capabilities += "Exports a portable .zip backup of your MineSkin project, Bedrock geometry JSON, and baked textures."
      }
    }

    if (platform == MinecraftPlatform.CONSOLE) {
      warnings += "Closed console platforms restrict sideloading arbitrary .mcpack files directly compared to Android and Windows."
    }

    val overall = when {
      route == ExportRoute.SOURCE_PROJECT_BUNDLE -> CompatibilityStatus.DOCUMENTED
      matchingReports.any { it.renderResult.equals("PASS", ignoreCase = true) } ->
        CompatibilityStatus.TESTED_BY_MINESKIN
      record != null -> {
        if (route == ExportRoute.STANDARD_SKIN_PACK) record.standardSkinPackStatus
        else record.experimentalResourcePackStatus
      }
      route == ExportRoute.STANDARD_SKIN_PACK -> CompatibilityStatus.DOCUMENTED
      else -> CompatibilityStatus.UNKNOWN
    }

    if (record != null) {
      warnings += record.notes
    } else if (route == ExportRoute.EXPERIMENTAL_PLAYER_RESOURCE_PACK) {
      warnings += "Version '$rawVersion' (normalized: $norm) is not in the verified matrix; mark a local test report after testing in-game."
    }

    return CompatibilityAssessment(
      inputVersion = rawVersion,
      normalizedVersion = norm,
      platform = platform,
      route = route,
      overallStatus = overall,
      routeCapabilities = capabilities,
      warnings = warnings.distinct(),
      matchedRecord = record,
    )
  }
}
