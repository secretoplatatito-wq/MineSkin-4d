package com.mineskin4d.core.exporter

import com.mineskin4d.core.geometry.BedrockConverter
import com.mineskin4d.core.json.JsonObject
import com.mineskin4d.core.json.jsonArrayOf
import com.mineskin4d.core.json.jsonObjectOf
import com.mineskin4d.core.model.AnimationMode
import com.mineskin4d.core.model.Axis3D
import com.mineskin4d.core.model.BedrockGeometry
import com.mineskin4d.core.model.BoneAnimationTrack
import com.mineskin4d.core.model.CustomAnimationClip
import com.mineskin4d.core.model.ExportFileEntry
import com.mineskin4d.core.model.ExportPackage
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.MotionPreset
import com.mineskin4d.core.model.ParticleAttachment
import com.mineskin4d.core.model.ProjectSerializer
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.texture.PngCodec
import com.mineskin4d.core.texture.TextureAtlasBaker
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.round

object BedrockPackExporter {

  fun buildExportPackage(
    project: SkinProject,
    route: ExportRoute,
    sourceModelFiles: List<ExportFileEntry> = emptyList(),
  ): ExportPackage {
    val slug = project.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "mineskin_pack" }
    return when (route) {
      ExportRoute.STANDARD_SKIN_PACK -> buildStandardSkinPack(project, slug)
      ExportRoute.EXPERIMENTAL_PLAYER_RESOURCE_PACK -> buildExperimentalResourcePack(project, slug)
      ExportRoute.SOURCE_PROJECT_BUNDLE -> buildSourceProjectBundle(project, slug, sourceModelFiles)
    }
  }

  private fun buildStandardSkinPack(project: SkinProject, slug: String): ExportPackage {
    val headerUuid = deterministicUuid("skinpack_header_${project.id}")
    val moduleUuid = deterministicUuid("skinpack_module_${project.id}")
    val skinTex = TextureAtlasBaker.bakeStandardSkin64x64(project.model, project.slimModel)
    val skinFileName = "${slug}_skin.png"
    val geometryId = if (project.slimModel) "geometry.humanoid.customSlim" else "geometry.humanoid.custom"

    val manifest = jsonObjectOf(
      "format_version" to 1,
      "header" to jsonObjectOf(
        "name" to "pack.name",
        "version" to jsonArrayOf(1, 0, 0),
        "uuid" to headerUuid,
      ),
      "modules" to jsonArrayOf(
        jsonObjectOf(
          "version" to jsonArrayOf(1, 0, 0),
          "type" to "skin_pack",
          "uuid" to moduleUuid,
        )
      ),
    )

    val skinsJson = jsonObjectOf(
      "serialize_name" to slug,
      "localization_name" to slug,
      "skins" to jsonArrayOf(
        jsonObjectOf(
          "localization_name" to "${slug}_01",
          "geometry" to geometryId,
          "texture" to skinFileName,
          "type" to "free",
        )
      ),
    )

    val lang = """
      skinpack.$slug=${project.name}
      skin.$slug.${slug}_01=${project.name}
      pack.name=${project.name} (MineSkin 4D Standard Skin)
    """.trimIndent() + "\n"

    val files = listOf(
      ExportFileEntry("manifest.json", manifest.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("skins.json", skinsJson.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry(skinFileName, PngCodec.encodeRgba(skinTex.width, skinTex.height, skinTex.argbPixels)),
      ExportFileEntry("texts/en_US.lang", lang.toByteArray(StandardCharsets.UTF_8)),
    )

    return ExportPackage(
      route = ExportRoute.STANDARD_SKIN_PACK,
      fileName = "${slug}_standard_skin.mcpack",
      files = files,
      installGuide = listOf(
        "Open or share '${slug}_standard_skin.mcpack' with Minecraft Bedrock Edition.",
        "Open Dressing Room -> Owned / Classic Skins to select '${project.name}'.",
        "Note: Standard skin packs use official humanoid geometry ($geometryId) with your baked 64x64 skin texture. Custom 4D/8D cuboid meshes require the Experimental Resource Pack route.",
      ),
      rollbackGuide = listOf(
        "In Minecraft Bedrock, open Settings -> Storage -> Skin Packs, select '${project.name}', and delete it.",
      ),
    )
  }

  private fun buildExperimentalResourcePack(project: SkinProject, slug: String): ExportPackage {
    val conv = if (project.convertedGeometry != null && project.bakedAtlasTexture != null) {
      project.convertedGeometry to project.bakedAtlasTexture
    } else {
      val out = BedrockConverter.convert(project.model, project.conversionProfile)
      out.geometry to out.bakedTexture
    }
    val geo = conv.first
    val tex = conv.second

    val headerUuid = deterministicUuid("respack_header_${project.id}")
    val moduleUuid = deterministicUuid("respack_module_${project.id}")

    val manifest = jsonObjectOf(
      "format_version" to 2,
      "header" to jsonObjectOf(
        "name" to "pack.name",
        "description" to "pack.description",
        "uuid" to headerUuid,
        "version" to jsonArrayOf(1, 0, 0),
        "min_engine_version" to jsonArrayOf(1, 21, 0),
      ),
      "modules" to jsonArrayOf(
        jsonObjectOf(
          "type" to "resources",
          "uuid" to moduleUuid,
          "version" to jsonArrayOf(1, 0, 0),
        )
      ),
    )

    val geoJson = serializeBedrockGeometry(geo)
    val enabledParticles = project.particleAttachments.filter { it.enabled }
    val activeClip = if (project.animationMode == AnimationMode.CUSTOM) {
      project.customAnimations.firstOrNull { it.id == project.activeCustomAnimationId }
        ?: project.customAnimations.firstOrNull()
    } else null
    val hasCustomMotionOrParticles = activeClip != null || enabledParticles.isNotEmpty()

    val animMap = linkedMapOf<String, Any?>()
    val animateList = mutableListOf<Any?>()
    val particleEffectsMap = linkedMapOf<String, Any?>()
    val extraEntries = mutableListOf<ExportFileEntry>()

    if (activeClip != null && activeClip.tracks.isNotEmpty()) {
      animMap["custom_motion"] = "animation.player.mineskin_custom"
      animateList += "custom_motion"
      val animFile = serializeBedrockAnimation(project, activeClip)
      extraEntries += ExportFileEntry(
        "animations/player.mineskin.animation.json",
        animFile.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8),
      )
    }

    if (enabledParticles.isNotEmpty()) {
      animMap["particle_loop"] = "animation.player.mineskin_particles"
      animateList += "particle_loop"
      val particleAnim = serializeParticleEmitterAnimation(project, enabledParticles)
      extraEntries += ExportFileEntry(
        "animations/player.mineskin_particles.animation.json",
        particleAnim.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8),
      )
      for (pa in enabledParticles) {
        val effectKey = particleEffectKey(pa)
        particleEffectsMap[effectKey] = pa.particleIdentifier
        if (pa.isCustomJson) {
          val pJson = serializeBedrockParticle(pa)
          val fileSlug = pa.particleIdentifier.substringAfter(':').replace(Regex("[^a-zA-Z0-9_]+"), "_")
          extraEntries += ExportFileEntry(
            "particles/$fileSlug.particle.json",
            pJson.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8),
          )
        }
      }
    }

    val entityDescEntries = linkedMapOf<String, Any?>(
      "identifier" to "minecraft:player",
      "materials" to jsonObjectOf(
        "default" to "entity_alphatest",
        "cape" to "entity_alphatest",
        "animated" to "player_animated",
      ),
      "textures" to jsonObjectOf(
        "default" to "textures/entity/mineskin_custom",
      ),
      "geometry" to jsonObjectOf(
        "default" to geo.identifier,
      ),
      "render_controllers" to jsonArrayOf(
        "controller.render.player.third_person",
      ),
    )
    if (animMap.isNotEmpty()) {
      entityDescEntries["animations"] = jsonObjectOf(*animMap.entries.map { it.key to it.value }.toTypedArray())
      entityDescEntries["scripts"] = jsonObjectOf(
        "animate" to jsonArrayOf(*animateList.toTypedArray()),
      )
    }
    if (particleEffectsMap.isNotEmpty()) {
      entityDescEntries["particle_effects"] = jsonObjectOf(*particleEffectsMap.entries.map { it.key to it.value }.toTypedArray())
    }

    // Client-entity override based on Mojang/bedrock-samples resource_pack/entity/player.entity.json
    val playerEntityJson = jsonObjectOf(
      "format_version" to "1.10.0",
      "minecraft:client_entity" to jsonObjectOf(
        "description" to jsonObjectOf(*entityDescEntries.entries.map { it.key to it.value }.toTypedArray())
      ),
    )

    val lang = """
      pack.name=[EXPERIMENTAL] ${project.name} Player Model
      pack.description=MineSkin 4D local custom player geometry override. Affects local player rendering globally while active.
    """.trimIndent() + "\n"

    val readmeExperimental = """
      MINESKIN 4D — EXPERIMENTAL CUSTOM PLAYER RESOURCE PACK
      ====================================================
      IMPORTANT SCOPE & LIMITATIONS:
      1. This is NOT a Dressing Room skin pack. It overrides minecraft:player globally in local/world resource packs.
      2. Remote multiplayer players without this pack will NOT see your custom geometry and may render using their standard skin or local override.
      3. Held-item positioning, armor layers, capes, and first-person arm rendering may be altered or misaligned depending on your Bedrock build (check Compatibility Center, e.g., 26.66 / MCPE-244786 vs 26.70).
      4. Custom animations exported: ${if (activeClip != null) activeClip.name else "None (Minecraft default)"}.
      5. Particle emitters exported: ${enabledParticles.size}.
      6. Rollback: Disable or remove this pack in Minecraft Settings -> Global Resources or World Resource Packs.
    """.trimIndent() + "\n"

    val files = listOf(
      ExportFileEntry("manifest.json", manifest.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("models/entity/player.geo.json", geoJson.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("entity/player.entity.json", playerEntityJson.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("textures/entity/mineskin_custom.png", PngCodec.encodeRgba(tex.width, tex.height, tex.argbPixels)),
      ExportFileEntry("texts/en_US.lang", lang.toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("MINESKIN_README_EXPERIMENTAL.txt", readmeExperimental.toByteArray(StandardCharsets.UTF_8)),
    ) + extraEntries

    val motionSummary = if (hasCustomMotionOrParticles) {
      "Includes ${if (activeClip != null) "custom animation '${activeClip.name}'" else "default motion"} and ${enabledParticles.size} particle emitter(s)."
    } else {
      "Uses standard Minecraft player animations."
    }

    return ExportPackage(
      route = ExportRoute.EXPERIMENTAL_PLAYER_RESOURCE_PACK,
      fileName = "${slug}_experimental_player_rp.mcpack",
      files = files,
      installGuide = listOf(
        "Import '${slug}_experimental_player_rp.mcpack' into Minecraft Bedrock Edition.",
        "Activate it in Settings -> Global Resources (or in a specific World -> Resource Packs).",
        motionSummary,
        "EXPERIMENTAL WARNING: Overriding minecraft:player affects local rendering globally and is not an individually selectable Dressing Room skin. Remote players will not see custom geometry unless they also load the pack.",
      ),
      rollbackGuide = listOf(
        "Open Minecraft -> Settings -> Global Resources (or World -> Resource Packs), deactivate '[EXPERIMENTAL] ${project.name} Player Model', and restart your world.",
        "To remove permanently, delete it under Settings -> Storage -> Resource Packs.",
      ),
    )
  }

  private fun buildSourceProjectBundle(
    project: SkinProject,
    slug: String,
    sourceModelFiles: List<ExportFileEntry>,
  ): ExportPackage {
    val conv = if (project.convertedGeometry != null && project.bakedAtlasTexture != null) {
      project.convertedGeometry to project.bakedAtlasTexture
    } else {
      val out = BedrockConverter.convert(project.model, project.conversionProfile)
      out.geometry to out.bakedTexture
    }

    val projectSummary = jsonObjectOf(
      "schemaVersion" to project.schemaVersion,
      "id" to project.id,
      "name" to project.name,
      "status" to project.status.name,
      "slimModel" to project.slimModel,
      "sourceFormat" to project.model.sourceFormat.name,
      "sourceFileName" to project.model.sourceFileName,
      "conversionPreset" to project.conversionProfile.preset.name,
      "partCount" to project.model.parts.size,
      "boneCount" to project.model.bones.size,
      "outputCubes" to conv.first.totalCubes,
      "includesOriginalSourceAssets" to (project.includeSourceInBundle && sourceModelFiles.isNotEmpty()),
    )

    val skin64 = TextureAtlasBaker.bakeStandardSkin64x64(project.model, project.slimModel)
    val fullProjectJson = ProjectSerializer.toJson(
      project.copy(
        convertedGeometry = conv.first,
        bakedAtlasTexture = conv.second,
      )
    )

    val materialsMeta = jsonObjectOf(
      "materials" to project.model.materials.map { m ->
        jsonObjectOf(
          "id" to m.id,
          "name" to m.name,
          "baseColorArgb" to m.baseColorArgb,
          "textureId" to m.textureId,
          "alphaMode" to m.alphaMode,
          "doubleSided" to m.doubleSided,
        )
      }
    )

    val rigMeta = jsonObjectOf(
      "bones" to project.model.bones.map { b ->
        jsonObjectOf(
          "id" to b.id,
          "name" to b.name,
          "parentId" to b.parentId,
          "targetBedrockBone" to b.targetBedrockBone.id,
          "pivot" to vec3Array(b.pivot),
          "rotationDeg" to vec3Array(b.rotationDeg),
        )
      },
      "partAssignments" to project.model.parts.map { p ->
        jsonObjectOf(
          "partId" to p.id,
          "partName" to p.name,
          "assignedBoneId" to p.assignedBoneId,
          "triangles" to p.triangles.size,
        )
      },
    )

    val entries = mutableListOf(
      ExportFileEntry("project.json", fullProjectJson.toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("metadata/summary.json", projectSummary.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("metadata/materials.json", materialsMeta.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("metadata/rig.json", rigMeta.toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("geometry/${slug}.geo.json", serializeBedrockGeometry(conv.first).toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8)),
      ExportFileEntry("textures/${slug}_atlas.png", PngCodec.encodeRgba(conv.second.width, conv.second.height, conv.second.argbPixels)),
      ExportFileEntry("textures/${slug}_skin_64x64.png", PngCodec.encodeRgba(skin64.width, skin64.height, skin64.argbPixels)),
    )

    project.customAnimations.firstOrNull { it.id == project.activeCustomAnimationId }
      ?.let { clip ->
        entries += ExportFileEntry(
          "animations/${slug}.animation.json",
          serializeBedrockAnimation(project, clip).toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8),
        )
      }
    project.particleAttachments.filter { it.enabled && it.isCustomJson }.forEach { pa ->
      val fileSlug = pa.particleIdentifier.substringAfter(':').replace(Regex("[^a-zA-Z0-9_]+"), "_")
      entries += ExportFileEntry(
        "particles/$fileSlug.particle.json",
        serializeBedrockParticle(pa).toJsonString(pretty = true).toByteArray(StandardCharsets.UTF_8),
      )
    }

    if (project.includeSourceInBundle) {
      for (sf in sourceModelFiles) {
        val cleanName = sf.relativePath.replace("..", "").trimStart('/')
        entries += ExportFileEntry("source/$cleanName", sf.bytes)
      }
    }

    return ExportPackage(
      route = ExportRoute.SOURCE_PROJECT_BUNDLE,
      fileName = "${slug}_project_bundle.zip",
      files = entries,
      installGuide = listOf(
        "Save '${slug}_project_bundle.zip' as a portable, re-openable backup containing full project.json, materials & rig metadata, Bedrock geometry JSON, baked atlas, and 64x64 skin PNG.",
        "To resume editing later, pick '${slug}_project_bundle.zip' in the Import screen on Android or Desktop.",
        if (project.includeSourceInBundle) "Source model files were included per your export preference."
        else "Source model files were excluded to keep third-party assets separate.",
      ),
      rollbackGuide = listOf(
        "This archive is a standalone project backup and makes no changes to Minecraft.",
      ),
    )
  }

  fun serializeBedrockGeometry(geo: BedrockGeometry): JsonObject {
    val bonesJson = geo.bones.map { b ->
      val cubesJson = b.cubes.map { c ->
        val faceObj = if (c.uv.perFace.isNotEmpty()) {
          val map = LinkedHashMap<String, Any?>()
          for ((faceName, fuv) in c.uv.perFace) {
            map[faceName] = jsonObjectOf(
              "uv" to jsonArrayOf(r2(fuv.uv.first), r2(fuv.uv.second)),
              "uv_size" to jsonArrayOf(r2(fuv.uvSize.first), r2(fuv.uvSize.second)),
            )
          }
          jsonObjectOf(*map.entries.map { it.key to it.value }.toTypedArray())
        } else {
          jsonArrayOf(r2(c.uv.boxUv?.first ?: 0f), r2(c.uv.boxUv?.second ?: 0f))
        }

        val cubeEntries = linkedMapOf<String, Any?>(
          "origin" to vec3Array(c.origin),
          "size" to vec3Array(c.size),
          "uv" to faceObj,
        )
        if (c.pivot != null) cubeEntries["pivot"] = vec3Array(c.pivot)
        if (c.rotation != null) cubeEntries["rotation"] = vec3Array(c.rotation)
        if (c.inflate != 0f) cubeEntries["inflate"] = r2(c.inflate)
        if (c.mirror) cubeEntries["mirror"] = true
        jsonObjectOf(*cubeEntries.entries.map { it.key to it.value }.toTypedArray())
      }

      val boneMap = linkedMapOf<String, Any?>(
        "name" to b.name,
        "pivot" to vec3Array(b.pivot),
      )
      if (b.parent != null) boneMap["parent"] = b.parent
      if (b.rotation != Vec3.ZERO) boneMap["rotation"] = vec3Array(b.rotation)
      if (cubesJson.isNotEmpty()) boneMap["cubes"] = cubesJson
      jsonObjectOf(*boneMap.entries.map { it.key to it.value }.toTypedArray())
    }

    return jsonObjectOf(
      "format_version" to geo.formatVersion,
      "minecraft:geometry" to jsonArrayOf(
        jsonObjectOf(
          "description" to jsonObjectOf(
            "identifier" to geo.identifier,
            "texture_width" to geo.textureWidth,
            "texture_height" to geo.textureHeight,
            "visible_bounds_width" to r2(geo.visibleBoundsWidth),
            "visible_bounds_height" to r2(geo.visibleBoundsHeight),
            "visible_bounds_offset" to vec3Array(geo.visibleBoundsOffset),
          ),
          "bones" to bonesJson,
        )
      ),
    )
  }

  fun writeZipBytes(files: List<ExportFileEntry>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zos ->
      val seen = HashSet<String>()
      for (entry in files) {
        val safePath = entry.relativePath.trimStart('/')
        require(!safePath.contains("..")) { "Unsafe zip entry path: $safePath" }
        if (!seen.add(safePath)) continue
        zos.putNextEntry(ZipEntry(safePath))
        zos.write(entry.bytes)
        zos.closeEntry()
      }
    }
    return out.toByteArray()
  }

  private fun particleEffectKey(pa: ParticleAttachment): String =
    "fx_${pa.id.replace(Regex("[^a-zA-Z0-9_]+"), "_").take(12)}"

  fun serializeBedrockAnimation(project: SkinProject, clip: CustomAnimationClip): JsonObject {
    val boneById = project.model.bones.associateBy { it.id }
    val bonesMap = linkedMapOf<String, Any?>()

    for (track in clip.tracks) {
      val bone = boneById[track.boneId] ?: continue
      val boneEntry = linkedMapOf<String, Any?>()
      if (track.keyframes.isNotEmpty()) {
        val rotMap = linkedMapOf<String, Any?>()
        val posMap = linkedMapOf<String, Any?>()
        track.keyframes.sortedBy { it.timeSec }.forEach { kf ->
          val tKey = "%.2f".format(kf.timeSec)
          rotMap[tKey] = vec3Array(kf.rotationDeg)
          if (kf.positionOffset != Vec3.ZERO) {
            posMap[tKey] = vec3Array(kf.positionOffset * 16f)
          }
        }
        if (rotMap.isNotEmpty()) boneEntry["rotation"] = jsonObjectOf(*rotMap.entries.map { it.key to it.value }.toTypedArray())
        if (posMap.isNotEmpty()) boneEntry["position"] = jsonObjectOf(*posMap.entries.map { it.key to it.value }.toTypedArray())
      } else {
        val molangRot = trackToMolangRotation(track)
        boneEntry["rotation"] = jsonArrayOf(molangRot.first, molangRot.second, molangRot.third)
      }
      if (boneEntry.isNotEmpty()) {
        bonesMap[bone.name] = jsonObjectOf(*boneEntry.entries.map { it.key to it.value }.toTypedArray())
      }
    }

    return jsonObjectOf(
      "format_version" to "1.8.0",
      "animations" to jsonObjectOf(
        "animation.player.mineskin_custom" to jsonObjectOf(
          "loop" to clip.loop,
          "animation_length" to r2(clip.lengthSec),
          "bones" to jsonObjectOf(*bonesMap.entries.map { it.key to it.value }.toTypedArray()),
        )
      ),
    )
  }

  private fun trackToMolangRotation(track: BoneAnimationTrack): Triple<Any, Any, Any> {
    val spd = r2(track.speed * 180f)
    val amp = r2(track.amplitudeDeg)
    val expr = when (track.preset) {
      MotionPreset.SPIN_WHEELS -> "query.anim_time * $spd"
      MotionPreset.FLAP_WINGS, MotionPreset.BOB_HOVER, MotionPreset.PULSE_SPIKES, MotionPreset.SWAY_TAIL_CAPE ->
        "math.sin(query.anim_time * $spd) * $amp"
      MotionPreset.SWORD_SLASH -> "-math.abs(math.sin(query.anim_time * $spd)) * $amp"
      MotionPreset.STATIC -> 0.0
    }
    return when (track.axis) {
      Axis3D.X -> Triple(expr, 0.0, 0.0)
      Axis3D.Y -> Triple(0.0, expr, 0.0)
      Axis3D.Z -> Triple(0.0, 0.0, expr)
    }
  }

  fun serializeParticleEmitterAnimation(project: SkinProject, attachments: List<ParticleAttachment>): JsonObject {
    val boneById = project.model.bones.associateBy { it.id }
    val particleList = attachments.map { pa ->
      val locator = boneById[pa.boneId]?.name ?: "body"
      jsonObjectOf(
        "effect" to particleEffectKey(pa),
        "locator" to locator,
      )
    }
    return jsonObjectOf(
      "format_version" to "1.8.0",
      "animations" to jsonObjectOf(
        "animation.player.mineskin_particles" to jsonObjectOf(
          "loop" to true,
          "animation_length" to 1.0,
          "particle_effects" to jsonObjectOf(
            "0.0" to jsonArrayOf(*particleList.toTypedArray()),
          ),
        )
      ),
    )
  }

  fun serializeBedrockParticle(pa: ParticleAttachment): JsonObject {
    val r = r2(((pa.colorArgb ushr 16) and 0xFF) / 255f)
    val g = r2(((pa.colorArgb ushr 8) and 0xFF) / 255f)
    val b = r2((pa.colorArgb and 0xFF) / 255f)
    val size = r2(pa.particleSize.coerceIn(0.02f, 0.4f))
    return jsonObjectOf(
      "format_version" to "1.10.0",
      "particle_effect" to jsonObjectOf(
        "description" to jsonObjectOf(
          "identifier" to pa.particleIdentifier,
          "basic_render_parameters" to jsonObjectOf(
            "material" to "particles_alpha",
            "texture" to "textures/particle/particles",
          ),
        ),
        "components" to jsonObjectOf(
          "minecraft:emitter_rate_steady" to jsonObjectOf(
            "spawn_rate" to r2(pa.ratePerSec),
            "max_particles" to 64,
          ),
          "minecraft:emitter_lifetime_looping" to jsonObjectOf(
            "active_time" to 1.0,
          ),
          "minecraft:emitter_shape_point" to jsonObjectOf(
            "offset" to vec3Array(pa.offset * 16f),
          ),
          "minecraft:particle_lifetime_expression" to jsonObjectOf(
            "max_lifetime" to 1.1,
          ),
          "minecraft:particle_initial_speed" to r2(pa.speed),
          "minecraft:particle_motion_dynamic" to jsonObjectOf(
            "linear_acceleration" to jsonArrayOf(0.0, 0.5, 0.0),
          ),
          "minecraft:particle_appearance_billboard" to jsonObjectOf(
            "size" to jsonArrayOf(size, size),
            "facing_camera_mode" to "rotate_xyz",
          ),
          "minecraft:particle_appearance_tinting" to jsonObjectOf(
            "color" to jsonArrayOf(r, g, b, 1.0),
          ),
        ),
      ),
    )
  }

  private fun vec3Array(v: Vec3) = jsonArrayOf(r2(v.x), r2(v.y), r2(v.z))

  private fun r2(v: Float): Double = round(v * 100.0) / 100.0

  private fun deterministicUuid(seed: String): String =
    UUID.nameUUIDFromBytes(seed.toByteArray(StandardCharsets.UTF_8)).toString()
}
