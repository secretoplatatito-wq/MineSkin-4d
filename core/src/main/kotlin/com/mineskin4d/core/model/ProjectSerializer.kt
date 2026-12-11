package com.mineskin4d.core.model

import com.mineskin4d.core.importer.BedrockGeometryImporter
import com.mineskin4d.core.json.JsonCodec
import com.mineskin4d.core.json.JsonNumber
import com.mineskin4d.core.json.JsonObject
import com.mineskin4d.core.json.jsonArrayOf
import com.mineskin4d.core.json.jsonObjectOf
import com.mineskin4d.core.texture.PngCodec
import java.util.Base64

object ProjectSerializer {
  const val CURRENT_SCHEMA_VERSION = 2

  fun toJson(project: SkinProject): String {
    val partsJson = project.model.parts.map { p ->
      val vertsJson = p.vertices.map { v ->
        jsonArrayOf(
          v.position.x, v.position.y, v.position.z,
          v.normal.x, v.normal.y, v.normal.z,
          v.uv.u, v.uv.v,
        )
      }
      val trisJson = p.triangles.map { t ->
        jsonArrayOf(t.i0, t.i1, t.i2, t.materialIndex)
      }
      jsonObjectOf(
        "id" to p.id,
        "name" to p.name,
        "materialId" to p.materialId,
        "visible" to p.visible,
        "assignedBoneId" to p.assignedBoneId,
        "sourceNodeName" to p.sourceNodeName,
        "previewTintArgb" to p.previewTintArgb,
        "vertices" to vertsJson,
        "triangles" to trisJson,
      )
    }

    val materialsJson = project.model.materials.map { m ->
      jsonObjectOf(
        "id" to m.id,
        "name" to m.name,
        "baseColorArgb" to m.baseColorArgb,
        "textureId" to m.textureId,
        "alphaMode" to m.alphaMode,
        "doubleSided" to m.doubleSided,
      )
    }

    val texturesJson = project.model.textures.map { t ->
      val pngBase64 = Base64.getEncoder().encodeToString(PngCodec.encodeRgba(t.width, t.height, t.argbPixels))
      jsonObjectOf(
        "id" to t.id,
        "name" to t.name,
        "width" to t.width,
        "height" to t.height,
        "sourceRelativePath" to t.sourceRelativePath,
        "hasTransparency" to t.hasTransparency,
        "pngBase64" to pngBase64,
      )
    }

    val bonesJson = project.model.bones.map { b ->
      jsonObjectOf(
        "id" to b.id,
        "name" to b.name,
        "parentId" to b.parentId,
        "pivot" to jsonArrayOf(b.pivot.x, b.pivot.y, b.pivot.z),
        "rotationDeg" to jsonArrayOf(b.rotationDeg.x, b.rotationDeg.y, b.rotationDeg.z),
        "targetBedrockBone" to b.targetBedrockBone.id,
        "sourceArmatureBone" to b.sourceArmatureBone,
      )
    }

    val customAnimsJson = project.customAnimations.map { clip ->
      val tracksJson = clip.tracks.map { t ->
        val kfsJson = t.keyframes.map { kf ->
          jsonObjectOf(
            "timeSec" to kf.timeSec,
            "rotationDeg" to jsonArrayOf(kf.rotationDeg.x, kf.rotationDeg.y, kf.rotationDeg.z),
            "positionOffset" to jsonArrayOf(kf.positionOffset.x, kf.positionOffset.y, kf.positionOffset.z),
          )
        }
        jsonObjectOf(
          "boneId" to t.boneId,
          "preset" to t.preset.name,
          "axis" to t.axis.name,
          "speed" to t.speed,
          "amplitudeDeg" to t.amplitudeDeg,
          "phaseOffsetDeg" to t.phaseOffsetDeg,
          "keyframes" to kfsJson,
        )
      }
      jsonObjectOf(
        "id" to clip.id,
        "name" to clip.name,
        "loop" to clip.loop,
        "lengthSec" to clip.lengthSec,
        "tracks" to tracksJson,
      )
    }

    val particlesJson = project.particleAttachments.map { pa ->
      jsonObjectOf(
        "id" to pa.id,
        "name" to pa.name,
        "boneId" to pa.boneId,
        "preset" to pa.preset.name,
        "particleIdentifier" to pa.particleIdentifier,
        "isCustomJson" to pa.isCustomJson,
        "offset" to jsonArrayOf(pa.offset.x, pa.offset.y, pa.offset.z),
        "colorArgb" to pa.colorArgb,
        "ratePerSec" to pa.ratePerSec,
        "particleSize" to pa.particleSize,
        "speed" to pa.speed,
        "enabled" to pa.enabled,
      )
    }

    val profile = project.conversionProfile
    val root = jsonObjectOf(
      "schemaVersion" to CURRENT_SCHEMA_VERSION,
      "id" to project.id,
      "name" to project.name,
      "createdAtEpochMs" to project.createdAtEpochMs,
      "updatedAtEpochMs" to project.updatedAtEpochMs,
      "status" to project.status.name,
      "archived" to project.archived,
      "slimModel" to project.slimModel,
      "includeSourceInBundle" to project.includeSourceInBundle,
      "animationMode" to project.animationMode.name,
      "defaultMinecraftAnim" to project.defaultMinecraftAnim.name,
      "activeCustomAnimationId" to project.activeCustomAnimationId,
      "customAnimations" to customAnimsJson,
      "particleAttachments" to particlesJson,
      "conversionProfile" to jsonObjectOf(
        "preset" to profile.preset.name,
        "voxelResolutionPerUnit" to profile.voxelResolutionPerUnit,
        "textureResolution" to profile.textureResolution,
        "greedyCubeMerge" to profile.greedyCubeMerge,
        "maxRecommendedCubes" to profile.maxRecommendedCubes,
        "targetGeometryFormatVersion" to profile.targetGeometryFormatVersion,
        "pixelArtNearestFilter" to profile.pixelArtNearestFilter,
        "useFlatColorFallbackWhenMissingTexture" to profile.useFlatColorFallbackWhenMissingTexture,
        "preserveSourceTextureDetails" to profile.preserveSourceTextureDetails,
        "unitScaleToBedrockPixels" to profile.unitScaleToBedrockPixels,
        "colorQuantizeStep" to profile.colorQuantizeStep,
        "surfaceDetailLevel" to profile.surfaceDetailLevel,
        "optimizeToBudget" to profile.optimizeToBudget,
      ),
      "model" to jsonObjectOf(
        "id" to project.model.id,
        "name" to project.model.name,
        "sourceFormat" to project.model.sourceFormat.name,
        "sourceFileName" to project.model.sourceFileName,
        "parts" to partsJson,
        "materials" to materialsJson,
        "textures" to texturesJson,
        "bones" to bonesJson,
      ),
    )

    return root.toJsonString(pretty = false)
  }

  fun fromJson(json: String): SkinProject {
    val root = JsonCodec.parse(json) as? JsonObject
      ?: throw IllegalArgumentException("Project JSON must be an object")

    val schemaVersion = root.optInt("schemaVersion") ?: 1
    val id = root.optString("id") ?: throw IllegalArgumentException("Missing project id")
    val name = root.optString("name") ?: "Untitled Project"
    val created = root.optDouble("createdAtEpochMs")?.toLong() ?: System.currentTimeMillis()
    val updated = root.optDouble("updatedAtEpochMs")?.toLong() ?: created
    val status = root.optString("status")?.let { runCatching { ProjectStatus.valueOf(it) }.getOrNull() } ?: ProjectStatus.DRAFT
    val archived = root.optBool("archived") ?: false
    val slimModel = root.optBool("slimModel") ?: false
    val includeSource = root.optBool("includeSourceInBundle") ?: false

    val profObj = root.optObject("conversionProfile")
    val preset = profObj?.optString("preset")?.let { runCatching { ProfilePreset.valueOf(it) }.getOrNull() }
      ?: ProfilePreset.ENHANCED_4D
    val profile = ConversionProfile(
      preset = preset,
      voxelResolutionPerUnit = profObj?.optInt("voxelResolutionPerUnit") ?: 10,
      textureResolution = profObj?.optInt("textureResolution") ?: 256,
      greedyCubeMerge = profObj?.optBool("greedyCubeMerge") ?: true,
      maxRecommendedCubes = profObj?.optInt("maxRecommendedCubes") ?: 350,
      targetGeometryFormatVersion = profObj?.optString("targetGeometryFormatVersion") ?: "1.12.0",
      pixelArtNearestFilter = profObj?.optBool("pixelArtNearestFilter") ?: true,
      useFlatColorFallbackWhenMissingTexture = profObj?.optBool("useFlatColorFallbackWhenMissingTexture") ?: true,
      preserveSourceTextureDetails = profObj?.optBool("preserveSourceTextureDetails") ?: true,
      unitScaleToBedrockPixels = profObj?.optDouble("unitScaleToBedrockPixels")?.toFloat() ?: 16f,
      colorQuantizeStep = profObj?.optInt("colorQuantizeStep") ?: 16,
      surfaceDetailLevel = profObj?.optInt("surfaceDetailLevel") ?: 2,
      optimizeToBudget = profObj?.optBool("optimizeToBudget") ?: false,
    )

    val modelObj = root.optObject("model") ?: throw IllegalArgumentException("Missing model object")
    val sourceFormat = modelObj.optString("sourceFormat")?.let { runCatching { SourceFormat.valueOf(it) }.getOrNull() }
      ?: SourceFormat.GLB

    val textures = modelObj.optArray("textures")?.items.orEmpty().mapNotNull { tVal ->
      val tObj = tVal as? JsonObject ?: return@mapNotNull null
      val b64 = tObj.optString("pngBase64") ?: return@mapNotNull null
      val decoded = PngCodec.decodeRgba(Base64.getDecoder().decode(b64)) ?: return@mapNotNull null
      TextureAsset(
        id = tObj.optString("id") ?: "tex",
        name = tObj.optString("name") ?: "tex.png",
        width = decoded.width,
        height = decoded.height,
        argbPixels = decoded.argbPixels,
        sourceRelativePath = tObj.optString("sourceRelativePath"),
        hasTransparency = tObj.optBool("hasTransparency") ?: decoded.hasTransparency,
      )
    }

    val materials = modelObj.optArray("materials")?.items.orEmpty().mapNotNull { mVal ->
      val mObj = mVal as? JsonObject ?: return@mapNotNull null
      MaterialAsset(
        id = mObj.optString("id") ?: "mat_0",
        name = mObj.optString("name") ?: "Material",
        baseColorArgb = mObj.optDouble("baseColorArgb")?.toInt() ?: 0xFFD9DFF2.toInt(),
        textureId = mObj.optString("textureId"),
        alphaMode = mObj.optString("alphaMode") ?: "OPAQUE",
        doubleSided = mObj.optBool("doubleSided") ?: false,
      )
    }.ifEmpty { listOf(MaterialAsset("mat_0", "Default")) }

    val bones = modelObj.optArray("bones")?.items.orEmpty().mapNotNull { bVal ->
      val bObj = bVal as? JsonObject ?: return@mapNotNull null
      val piv = bObj.optArray("pivot")?.items
      val rot = bObj.optArray("rotationDeg")?.items
      Bone(
        id = bObj.optString("id") ?: return@mapNotNull null,
        name = bObj.optString("name") ?: "bone",
        parentId = bObj.optString("parentId"),
        pivot = Vec3(num(piv?.getOrNull(0)), num(piv?.getOrNull(1)), num(piv?.getOrNull(2))),
        rotationDeg = Vec3(num(rot?.getOrNull(0)), num(rot?.getOrNull(1)), num(rot?.getOrNull(2))),
        targetBedrockBone = BedrockBoneType.fromId(bObj.optString("targetBedrockBone")) ?: BedrockBoneType.CUSTOM,
        sourceArmatureBone = bObj.optString("sourceArmatureBone"),
      )
    }

    val parts = modelObj.optArray("parts")?.items.orEmpty().mapNotNull { pVal ->
      val pObj = pVal as? JsonObject ?: return@mapNotNull null
      val verts = pObj.optArray("vertices")?.items.orEmpty().mapNotNull { vVal ->
        val arr = (vVal as? com.mineskin4d.core.json.JsonArray)?.items ?: return@mapNotNull null
        if (arr.size < 8) return@mapNotNull null
        Vertex(
          position = Vec3(num(arr[0]), num(arr[1]), num(arr[2])),
          normal = Vec3(num(arr[3]), num(arr[4]), num(arr[5])),
          uv = Vec2(num(arr[6]), num(arr[7])),
        )
      }
      val tris = pObj.optArray("triangles")?.items.orEmpty().mapNotNull { tVal ->
        val arr = (tVal as? com.mineskin4d.core.json.JsonArray)?.items ?: return@mapNotNull null
        if (arr.size < 3) return@mapNotNull null
        Triangle(
          i0 = (arr[0] as? JsonNumber)?.value?.toInt() ?: 0,
          i1 = (arr[1] as? JsonNumber)?.value?.toInt() ?: 0,
          i2 = (arr[2] as? JsonNumber)?.value?.toInt() ?: 0,
          materialIndex = (arr.getOrNull(3) as? JsonNumber)?.value?.toInt() ?: 0,
        )
      }
      MeshPart(
        id = pObj.optString("id") ?: "part",
        name = pObj.optString("name") ?: "Part",
        vertices = verts,
        triangles = tris,
        materialId = pObj.optString("materialId"),
        visible = pObj.optBool("visible") ?: true,
        assignedBoneId = pObj.optString("assignedBoneId"),
        sourceNodeName = pObj.optString("sourceNodeName"),
        previewTintArgb = pObj.optDouble("previewTintArgb")?.toInt() ?: 0xFF9D6CFF.toInt(),
      )
    }

    val nodes = parts.mapIndexed { idx, p ->
      SceneNode("node_$idx", p.name, meshPartIds = listOf(p.id), boneId = p.assignedBoneId)
    }

    val model = ModelAsset(
      id = modelObj.optString("id") ?: id,
      name = modelObj.optString("name") ?: name,
      sourceFormat = sourceFormat,
      sourceFileName = modelObj.optString("sourceFileName") ?: "model",
      parts = parts,
      materials = materials,
      textures = textures,
      bones = bones,
      nodes = nodes,
      importReport = ImportReport(
        sourceFormat = sourceFormat,
        fileName = modelObj.optString("sourceFileName") ?: "model",
        partCount = parts.size,
        triangleCount = parts.sumOf { it.triangles.size },
        vertexCount = parts.sumOf { it.vertices.size },
        materialCount = materials.size,
        textureCount = textures.size,
        boneCount = bones.size,
        hasSkinWeights = false,
        diagnostics = emptyList(),
      ),
    )

    val animMode = root.optString("animationMode")
      ?.let { runCatching { AnimationMode.valueOf(it) }.getOrNull() }
      ?: AnimationMode.MINECRAFT_DEFAULT
    val defaultMcAnim = root.optString("defaultMinecraftAnim")
      ?.let { runCatching { MinecraftDefaultAnimation.valueOf(it) }.getOrNull() }
      ?: MinecraftDefaultAnimation.IDLE
    val activeAnimId = root.optString("activeCustomAnimationId")

    val customAnims = root.optArray("customAnimations")?.items.orEmpty().mapNotNull { cVal ->
      val cObj = cVal as? JsonObject ?: return@mapNotNull null
      val tracks = cObj.optArray("tracks")?.items.orEmpty().mapNotNull { tVal ->
        val tObj = tVal as? JsonObject ?: return@mapNotNull null
        val kfs = tObj.optArray("keyframes")?.items.orEmpty().mapNotNull { kVal ->
          val kObj = kVal as? JsonObject ?: return@mapNotNull null
          val rot = kObj.optArray("rotationDeg")?.items
          val pos = kObj.optArray("positionOffset")?.items
          BoneKeyframe(
            timeSec = kObj.optDouble("timeSec")?.toFloat() ?: 0f,
            rotationDeg = Vec3(num(rot?.getOrNull(0)), num(rot?.getOrNull(1)), num(rot?.getOrNull(2))),
            positionOffset = Vec3(num(pos?.getOrNull(0)), num(pos?.getOrNull(1)), num(pos?.getOrNull(2))),
          )
        }
        BoneAnimationTrack(
          boneId = tObj.optString("boneId") ?: return@mapNotNull null,
          preset = tObj.optString("preset")?.let { runCatching { MotionPreset.valueOf(it) }.getOrNull() } ?: MotionPreset.STATIC,
          axis = tObj.optString("axis")?.let { runCatching { Axis3D.valueOf(it) }.getOrNull() } ?: Axis3D.X,
          speed = tObj.optDouble("speed")?.toFloat() ?: 1f,
          amplitudeDeg = tObj.optDouble("amplitudeDeg")?.toFloat() ?: 28f,
          phaseOffsetDeg = tObj.optDouble("phaseOffsetDeg")?.toFloat() ?: 0f,
          keyframes = kfs,
        )
      }
      CustomAnimationClip(
        id = cObj.optString("id") ?: return@mapNotNull null,
        name = cObj.optString("name") ?: "Custom Clip",
        loop = cObj.optBool("loop") ?: true,
        lengthSec = cObj.optDouble("lengthSec")?.toFloat() ?: 2.0f,
        tracks = tracks,
      )
    }

    val particles = root.optArray("particleAttachments")?.items.orEmpty().mapNotNull { pVal ->
      val pObj = pVal as? JsonObject ?: return@mapNotNull null
      val off = pObj.optArray("offset")?.items
      val preset = pObj.optString("preset")?.let { runCatching { ParticlePreset.valueOf(it) }.getOrNull() }
        ?: ParticlePreset.CUSTOM_SPARKLE
      ParticleAttachment(
        id = pObj.optString("id") ?: return@mapNotNull null,
        name = pObj.optString("name") ?: preset.label,
        boneId = pObj.optString("boneId") ?: "bone_body",
        preset = preset,
        particleIdentifier = pObj.optString("particleIdentifier") ?: preset.bedrockId,
        isCustomJson = pObj.optBool("isCustomJson") ?: preset.isCustomJson,
        offset = Vec3(num(off?.getOrNull(0)), num(off?.getOrNull(1)), num(off?.getOrNull(2))),
        colorArgb = pObj.optDouble("colorArgb")?.toInt() ?: preset.defaultColorArgb,
        ratePerSec = pObj.optDouble("ratePerSec")?.toFloat() ?: 14f,
        particleSize = pObj.optDouble("particleSize")?.toFloat() ?: 0.08f,
        speed = pObj.optDouble("speed")?.toFloat() ?: 0.65f,
        enabled = pObj.optBool("enabled") ?: true,
      )
    }

    return SkinProject(
      schemaVersion = schemaVersion,
      id = id,
      name = name,
      createdAtEpochMs = created,
      updatedAtEpochMs = updated,
      status = status,
      archived = archived,
      slimModel = slimModel,
      includeSourceInBundle = includeSource,
      model = model,
      conversionProfile = profile,
      animationMode = animMode,
      defaultMinecraftAnim = defaultMcAnim,
      customAnimations = customAnims,
      activeCustomAnimationId = activeAnimId,
      particleAttachments = particles,
    )
  }

  private fun num(v: Any?): Float = ((v as? JsonNumber)?.value ?: 0.0).toFloat()
}
