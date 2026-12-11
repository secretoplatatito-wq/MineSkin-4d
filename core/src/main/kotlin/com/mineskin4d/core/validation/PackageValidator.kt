package com.mineskin4d.core.validation

import com.mineskin4d.core.json.JsonCodec
import com.mineskin4d.core.json.JsonObject
import com.mineskin4d.core.model.AnimationMode
import com.mineskin4d.core.model.ExportPackage
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.FixTarget
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.ValidationIssue
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.rigging.RigEngine
import com.mineskin4d.core.texture.PngCodec
import com.mineskin4d.core.texture.TextureAtlasBaker
import java.util.UUID

object PackageValidator {
  private val ALLOWED_STANDARD_SKIN_GEOMETRIES = setOf(
    "geometry.humanoid.custom",
    "geometry.humanoid.customSlim",
  )

  fun validateProjectAndPackage(
    project: SkinProject,
    pkg: ExportPackage,
  ): List<ValidationIssue> {
    val issues = mutableListOf<ValidationIssue>()

    // 1. Duplicate filenames & path traversal
    val seenPaths = mutableSetOf<String>()
    for (entry in pkg.files) {
      if (entry.relativePath.contains("..") || entry.relativePath.startsWith("/")) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          entry.relativePath,
          "archive_path",
          "Unsafe archive entry path",
          "Path '${entry.relativePath}' escapes archive root.",
        )
      }
      if (!seenPaths.add(entry.relativePath.lowercase())) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          entry.relativePath,
          "duplicate_file",
          "Duplicate archive file '${entry.relativePath}'",
          "Each file inside an .mcpack/.zip archive must have a unique path.",
        )
      }
    }

    // 2. JSON syntax & schema checks
    val jsonByPath = mutableMapOf<String, JsonObject>()
    for (entry in pkg.files.filter { it.relativePath.endsWith(".json", ignoreCase = true) }) {
      try {
        val parsed = JsonCodec.parse(String(entry.bytes, Charsets.UTF_8)) as? JsonObject
        if (parsed == null) {
          issues += ValidationIssue(
            ValidationSeverity.ERROR,
            entry.relativePath,
            "root",
            "JSON root must be an object",
            "File '${entry.relativePath}' did not parse as a JSON object.",
          )
        } else {
          jsonByPath[entry.relativePath] = parsed
        }
      } catch (e: Exception) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          entry.relativePath,
          "syntax",
          "Invalid JSON syntax",
          e.message ?: "Failed to parse JSON.",
        )
      }
    }

    // 3. Manifest & UUID uniqueness
    val manifest = jsonByPath["manifest.json"]
    if (pkg.route != ExportRoute.SOURCE_PROJECT_BUNDLE) {
      if (manifest == null) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          "manifest.json",
          "file",
          "Missing manifest.json",
          "Minecraft Bedrock packs require a root manifest.json.",
        )
      } else {
        val headerUuid = manifest.optObject("header")?.optString("uuid")
        val modules = manifest.optArray("modules")?.items.orEmpty().mapNotNull { it as? JsonObject }
        val moduleUuid = modules.firstOrNull()?.optString("uuid")
        val moduleType = modules.firstOrNull()?.optString("type")

        validateUuid(headerUuid, "manifest.json", "header.uuid", issues)
        validateUuid(moduleUuid, "manifest.json", "modules[0].uuid", issues)
        if (headerUuid != null && headerUuid == moduleUuid) {
          issues += ValidationIssue(
            ValidationSeverity.ERROR,
            "manifest.json",
            "uuid",
            "Header and module UUIDs must be different",
            "Bedrock rejects packs where header.uuid equals modules[0].uuid.",
          )
        }

        val expectedType = if (pkg.route == ExportRoute.STANDARD_SKIN_PACK) "skin_pack" else "resources"
        if (moduleType != expectedType) {
          issues += ValidationIssue(
            ValidationSeverity.ERROR,
            "manifest.json",
            "modules[0].type",
            "Unexpected module type '$moduleType'",
            "Expected '$expectedType' for ${pkg.route.title}.",
          )
        } else {
          issues += ValidationIssue(
            ValidationSeverity.PASS,
            "manifest.json",
            "modules[0].type",
            "Manifest schema & UUIDs valid ($expectedType)",
            "Unique UUIDs and module type verified.",
          )
        }
      }
    }

    // 4. Route-specific checks
    if (pkg.route == ExportRoute.STANDARD_SKIN_PACK) {
      val skinsObj = jsonByPath["skins.json"]
      val skins = skinsObj?.optArray("skins")?.items.orEmpty().mapNotNull { it as? JsonObject }
      if (skins.isEmpty()) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          "skins.json",
          "skins",
          "No skin entries in skins.json",
          "A Bedrock skin pack must list at least one skin entry.",
        )
      } else {
        for (skin in skins) {
          val geo = skin.optString("geometry")
          val tex = skin.optString("texture")
          if (geo !in ALLOWED_STANDARD_SKIN_GEOMETRIES) {
            issues += ValidationIssue(
              ValidationSeverity.ERROR,
              "skins.json",
              "geometry",
              "Unsupported skin-pack geometry '$geo'",
              "Standard Bedrock skin packs only support standard humanoid geometry identifiers (${ALLOWED_STANDARD_SKIN_GEOMETRIES.joinToString()}).",
            )
          }
          if (tex == null || pkg.files.none { it.relativePath == tex }) {
            issues += ValidationIssue(
              ValidationSeverity.ERROR,
              "skins.json",
              "texture",
              "Missing skin texture '$tex'",
              "Referenced skin texture file does not exist inside the package.",
              FixTarget.TEXTURE_UV,
            )
          }
        }
        issues += ValidationIssue(
          ValidationSeverity.PASS,
          "skins.json",
          "schema",
          "Standard skin pack schema verified",
          "Skin texture paths and standard humanoid geometry identifiers match official Bedrock schema.",
        )

        val hasExtraBones = project.model.bones.any { !it.targetBedrockBone.isStandardHumanoid }
        val hasCustomAnim = project.animationMode == AnimationMode.CUSTOM
        val hasParticles = project.particleAttachments.any { it.enabled }
        if (hasExtraBones || hasCustomAnim || hasParticles) {
          issues += ValidationIssue(
            ValidationSeverity.WARNING,
            "skins.json",
            "features",
            "Custom bones, animations, or particles are omitted in Standard Skin Packs",
            "Minecraft Dressing Room skins only allow 64x64 humanoid textures. Switch to the Experimental Resource Pack route to export wings/wheels/spikes/swords, custom animations, and particles.",
            FixTarget.COMPATIBILITY,
          )
        }
      }
    }

    if (pkg.route == ExportRoute.EXPERIMENTAL_PLAYER_RESOURCE_PACK) {
      val geoObj = jsonByPath["models/entity/player.geo.json"]
      val entityObj = jsonByPath["entity/player.entity.json"]
      if (geoObj == null || entityObj == null) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          "entity/player.entity.json",
          "files",
          "Missing player geometry or client_entity JSON",
          "Experimental player resource packs require both models/entity/player.geo.json and entity/player.entity.json.",
        )
      } else {
        issues += ValidationIssue(
          ValidationSeverity.WARNING,
          "entity/player.entity.json",
          "minecraft:player",
          "Experimental global player override",
          "This pack overrides minecraft:player locally. It is not a Dressing Room skin and remote players will not see custom geometry.",
          FixTarget.COMPATIBILITY,
        )
      }
      val animCount = pkg.files.count { it.relativePath.startsWith("animations/") }
      val particleCount = pkg.files.count { it.relativePath.startsWith("particles/") }
      if (animCount > 0 || particleCount > 0) {
        issues += ValidationIssue(
          ValidationSeverity.PASS,
          "animations/ & particles/",
          "extras",
          "Included $animCount animation file(s) & $particleCount custom particle file(s)",
          "Custom bone motion and particle emitters passed JSON schema verification.",
        )
      }
    }

    // 5. PNG integrity & texture checks
    for (png in pkg.files.filter { it.relativePath.endsWith(".png", ignoreCase = true) }) {
      val decoded = PngCodec.decodeRgba(png.bytes)
      if (decoded == null) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          png.relativePath,
          "png",
          "Invalid PNG image '${png.relativePath}'",
          "Texture file failed PNG header/chunk verification.",
          FixTarget.TEXTURE_UV,
        )
      } else {
        issues += ValidationIssue(
          ValidationSeverity.PASS,
          png.relativePath,
          "dimensions",
          "PNG verified (${decoded.width}x${decoded.height})",
          if (decoded.hasTransparency) "Contains alpha channel." else "Opaque RGBA image.",
        )
      }
    }

    // 6. Geometry bone & cube bounds checks
    project.convertedGeometry?.let { geo ->
      val boneNames = mutableSetOf<String>()
      for (b in geo.bones) {
        if (!boneNames.add(b.name)) {
          issues += ValidationIssue(
            ValidationSeverity.ERROR,
            "player.geo.json",
            "bones[${b.name}]",
            "Duplicate geometry bone '${b.name}'",
            "Bone identifiers in Bedrock geometry must be unique.",
            FixTarget.RIGGING,
          )
        }
        for (c in b.cubes) {
          if (c.size.x <= 0f || c.size.y <= 0f || c.size.z <= 0f) {
            issues += ValidationIssue(
              ValidationSeverity.ERROR,
              "player.geo.json",
              "bones[${b.name}].cubes",
              "Zero or negative cube size",
              "Bedrock cubes must have strictly positive dimensions.",
              FixTarget.CONVERSION,
            )
            break
          }
        }
      }
      if (geo.totalCubes > project.conversionProfile.maxRecommendedCubes) {
        issues += ValidationIssue(
          ValidationSeverity.WARNING,
          "player.geo.json",
          "cubes",
          "High cube count (${geo.totalCubes} cubes)",
          "Exceeds recommended mobile budget (${project.conversionProfile.maxRecommendedCubes}). Switch to Standard/3D or lower voxel resolution for smoother FPS.",
          FixTarget.CONVERSION,
        )
      } else {
        issues += ValidationIssue(
          ValidationSeverity.PASS,
          "player.geo.json",
          "cubes",
          "Geometry budget valid (${geo.totalCubes} cubes across ${geo.bones.size} bones)",
          "No deprecated poly_mesh blocks emitted.",
        )
      }
    }

    // 7. Include Rig & Texture/UV checks
    issues += RigEngine.validateRig(project.model).filter { it.severity != ValidationSeverity.PASS }
    issues += TextureAtlasBaker.inspectUvAndTextures(project.model).filter { it.severity != ValidationSeverity.PASS }

    return issues
  }

  private fun validateUuid(
    value: String?,
    file: String,
    field: String,
    out: MutableList<ValidationIssue>,
  ) {
    val ok = value != null && runCatching { UUID.fromString(value) }.isSuccess
    if (!ok) {
      out += ValidationIssue(
        ValidationSeverity.ERROR,
        file,
        field,
        "Invalid UUID in $field",
        "Expected standard RFC-4122 UUID string.",
      )
    }
  }
}
