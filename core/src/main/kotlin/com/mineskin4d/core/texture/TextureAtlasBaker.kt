package com.mineskin4d.core.texture

import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.ConversionProfile
import com.mineskin4d.core.model.FixTarget
import com.mineskin4d.core.model.MaterialAsset
import com.mineskin4d.core.model.MeshPart
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.TextureAsset
import com.mineskin4d.core.model.ValidationIssue
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.model.Vec2
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class AtlasTileRect(
  val u0: Float,
  val v0: Float,
  val u1: Float,
  val v1: Float,
)

data class BakedAtlasResult(
  val atlasTexture: TextureAsset,
  val materialRects: Map<String, AtlasTileRect>,
  val diagnostics: List<ValidationIssue>,
)

object TextureAtlasBaker {

  fun inspectUvAndTextures(model: ModelAsset): List<ValidationIssue> {
    val issues = mutableListOf<ValidationIssue>()
    val texById = model.textures.associateBy { it.id }

    for (mat in model.materials) {
      if (mat.textureId == null) {
        issues += ValidationIssue(
          ValidationSeverity.WARNING,
          "materials",
          mat.name,
          "Material '${mat.name}' uses flat color fallback",
          "No texture map is linked; output appearance uses solid base color unless you assign a PNG texture.",
          FixTarget.TEXTURE_UV,
        )
      } else if (mat.textureId !in texById) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          "textures",
          mat.name,
          "Missing texture reference '${mat.textureId}'",
          "Material '${mat.name}' points to an unloaded texture.",
          FixTarget.TEXTURE_UV,
        )
      }
    }

    var outOfRangeCount = 0
    var zeroUvCount = 0
    for (part in model.parts) {
      var allZero = true
      for (v in part.vertices) {
        if (v.uv.u != 0f || v.uv.v != 0f) allZero = false
        if (v.uv.u < -0.01f || v.uv.u > 1.01f || v.uv.v < -0.01f || v.uv.v > 1.01f) {
          outOfRangeCount++
        }
      }
      if (allZero && part.vertices.isNotEmpty()) zeroUvCount++
    }

    if (outOfRangeCount > 0) {
      issues += ValidationIssue(
        ValidationSeverity.WARNING,
        "uv",
        "TEXCOORD_0",
        "$outOfRangeCount vertices have tiled/out-of-range UVs",
        "UV coordinates outside [0, 1] will wrap during atlas baking.",
        FixTarget.TEXTURE_UV,
      )
    }
    if (zeroUvCount > 0) {
      issues += ValidationIssue(
        ValidationSeverity.WARNING,
        "uv",
        "TEXCOORD_0",
        "$zeroUvCount mesh part(s) have missing/zero UVs",
        "Parts without UV coordinates will receive material base color swatches.",
        FixTarget.TEXTURE_UV,
      )
    }

    val transparentTextures = model.textures.filter { it.hasTransparency }
    if (transparentTextures.isNotEmpty()) {
      issues += ValidationIssue(
        ValidationSeverity.PASS,
        "textures",
        "alpha",
        "${transparentTextures.size} texture(s) contain alpha transparency",
        "Alpha channel will be preserved in baked PNG exports.",
      )
    }

    if (issues.isEmpty()) {
      issues += ValidationIssue(
        ValidationSeverity.PASS,
        "textures",
        "uv",
        "Textures and UVs look clean",
        "All materials have valid texture references and in-range UV coordinates.",
      )
    }
    return issues
  }

  /**
   * Consolidates all materials/textures of [model] into a single power-of-two atlas PNG
   * of size [profile.textureResolution].
   */
  fun bakeAtlas(model: ModelAsset, profile: ConversionProfile): BakedAtlasResult {
    val size = profile.textureResolution.coerceIn(64, 1024)
    val materials = model.materials.ifEmpty { listOf(MaterialAsset("mat_default", "Default")) }
    val texById = model.textures.associateBy { it.id }

    val cols = ceil(sqrt(materials.size.toDouble())).toInt().coerceAtLeast(1)
    val rows = ceil(materials.size.toDouble() / cols.toDouble()).toInt().coerceAtLeast(1)
    val cellW = (size / cols).coerceAtLeast(1)
    val cellH = (size / rows).coerceAtLeast(1)

    val outPixels = IntArray(size * size)
    val rects = LinkedHashMap<String, AtlasTileRect>()
    var anyTransparency = false

    materials.forEachIndexed { idx, mat ->
      val col = idx % cols
      val row = idx / cols
      val startX = col * cellW
      val startY = row * cellH
      val srcTex = mat.textureId?.let { texById[it] }

      for (py in 0 until cellH) {
        for (px in 0 until cellW) {
          val u = (px + 0.5f) / cellW.toFloat()
          val v = (py + 0.5f) / cellH.toFloat()
          val argb = if (srcTex != null) {
            sampleTexture(srcTex, u, v, profile.pixelArtNearestFilter)
          } else {
            mat.baseColorArgb
          }
          if (((argb ushr 24) and 0xFF) < 255) anyTransparency = true
          val dstX = startX + px
          val dstY = startY + py
          if (dstX < size && dstY < size) {
            outPixels[dstY * size + dstX] = argb
          }
        }
      }

      rects[mat.id] = AtlasTileRect(
        u0 = startX.toFloat() / size.toFloat(),
        v0 = startY.toFloat() / size.toFloat(),
        u1 = (startX + cellW).toFloat() / size.toFloat(),
        v1 = (startY + cellH).toFloat() / size.toFloat(),
      )
    }

    val atlas = TextureAsset(
      id = "baked_atlas",
      name = "mineskin_atlas_${size}.png",
      width = size,
      height = size,
      argbPixels = outPixels,
      hasTransparency = anyTransparency,
    )
    return BakedAtlasResult(atlas, rects, inspectUvAndTextures(model))
  }

  /**
   * Generates a standard 64x64 Minecraft Bedrock skin PNG by sampling the dominant colors/textures
   * of the parts mapped to Head, Body, Right Arm, Left Arm, Right Leg, and Left Leg.
   */
  fun bakeStandardSkin64x64(model: ModelAsset, slim: Boolean): TextureAsset {
    val w = 64
    val h = 64
    val px = IntArray(w * h) { 0x00000000 }
    val bonesById = model.bones.associateBy { it.id }
    val matsById = model.materials.associateBy { it.id }
    val texById = model.textures.associateBy { it.id }

    fun averageColorForBone(type: BedrockBoneType, defaultColor: Int): Int {
      val matchingParts = model.parts.filter { p ->
        bonesById[p.assignedBoneId]?.targetBedrockBone == type
      }
      if (matchingParts.isEmpty()) return defaultColor
      var rSum = 0L
      var gSum = 0L
      var bSum = 0L
      var count = 0L
      for (part in matchingParts) {
        val mat = matsById[part.materialId]
        val tex = mat?.textureId?.let { texById[it] }
        if (tex != null) {
          for (v in part.vertices.take(120)) {
            val c = sampleTexture(tex, v.uv.u, v.uv.v, nearest = true)
            if (((c ushr 24) and 0xFF) > 20) {
              rSum += (c ushr 16) and 0xFF
              gSum += (c ushr 8) and 0xFF
              bSum += c and 0xFF
              count++
            }
          }
        } else if (mat != null) {
          rSum += (mat.baseColorArgb ushr 16) and 0xFF
          gSum += (mat.baseColorArgb ushr 8) and 0xFF
          bSum += mat.baseColorArgb and 0xFF
          count++
        }
      }
      if (count == 0L) return defaultColor
      val r = (rSum / count).toInt().coerceIn(0, 255)
      val g = (gSum / count).toInt().coerceIn(0, 255)
      val b = (bSum / count).toInt().coerceIn(0, 255)
      return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun fillBoxUv(u: Int, v: Int, bw: Int, bh: Int, bd: Int, baseArgb: Int, addDetail: Boolean = true) {
      val r = (baseArgb ushr 16) and 0xFF
      val g = (baseArgb ushr 8) and 0xFF
      val b = baseArgb and 0xFF

      fun shade(factor: Float, rx: Int, ry: Int): Int {
        val jitter = if (addDetail && ((rx + ry) % 3 == 0)) 0.94f else 1.0f
        val f = factor * jitter
        val nr = (r * f).toInt().coerceIn(0, 255)
        val ng = (g * f).toInt().coerceIn(0, 255)
        val nb = (b * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
      }

      fun paintRect(x0: Int, y0: Int, rw: Int, rh: Int, factor: Float) {
        for (yy in 0 until rh) {
          for (xx in 0 until rw) {
            val tx = x0 + xx
            val ty = y0 + yy
            if (tx in 0 until w && ty in 0 until h) {
              px[ty * w + tx] = shade(factor, xx, yy)
            }
          }
        }
      }

      // Top & Bottom
      paintRect(u + bd, v, bw, bd, 1.08f)
      paintRect(u + bd + bw, v, bw, bd, 0.78f)
      // Right, Front, Left, Back
      paintRect(u, v + bd, bd, bh, 0.92f)
      paintRect(u + bd, v + bd, bw, bh, 1.0f)
      paintRect(u + bd + bw, v + bd, bd, bh, 0.90f)
      paintRect(u + bd + bw + bd, v + bd, bw, bh, 0.84f)
    }

    val headColor = averageColorForBone(BedrockBoneType.HEAD, 0xFF38BDF8.toInt())
    val bodyColor = averageColorForBone(BedrockBoneType.BODY, 0xFF9D6CFF.toInt())
    val rArmColor = averageColorForBone(BedrockBoneType.RIGHT_ARM, bodyColor)
    val lArmColor = averageColorForBone(BedrockBoneType.LEFT_ARM, rArmColor)
    val rLegColor = averageColorForBone(BedrockBoneType.RIGHT_LEG, 0xFF334155.toInt())
    val lLegColor = averageColorForBone(BedrockBoneType.LEFT_LEG, rLegColor)

    val armW = if (slim) 3 else 4

    // Official Minecraft 64x64 Skin UV map
    fillBoxUv(0, 0, 8, 8, 8, headColor)       // Head
    // Add simple visor/eyes on head front (8,8..15,15)
    px[11 * w + 9] = 0xFF0B0C12.toInt()
    px[11 * w + 10] = 0xFFFFFFFF.toInt()
    px[11 * w + 13] = 0xFFFFFFFF.toInt()
    px[11 * w + 14] = 0xFF0B0C12.toInt()

    fillBoxUv(16, 16, 8, 12, 4, bodyColor)   // Body
    fillBoxUv(40, 16, armW, 12, 4, rArmColor) // Right Arm
    fillBoxUv(32, 48, armW, 12, 4, lArmColor) // Left Arm
    fillBoxUv(0, 16, 4, 12, 4, rLegColor)     // Right Leg
    fillBoxUv(16, 48, 4, 12, 4, lLegColor)    // Left Leg

    return TextureAsset(
      id = "standard_skin_64",
      name = "skin_standard_64x64.png",
      width = w,
      height = h,
      argbPixels = px,
      hasTransparency = true,
    )
  }

  fun sampleTexture(tex: TextureAsset, rawU: Float, rawV: Float, nearest: Boolean): Int {
    if (tex.width <= 0 || tex.height <= 0 || tex.argbPixels.isEmpty()) return 0xFFD9DFF2.toInt()
    val u = ((rawU % 1f) + 1f) % 1f
    val v = ((rawV % 1f) + 1f) % 1f
    if (nearest) {
      val x = (u * tex.width).toInt().coerceIn(0, tex.width - 1)
      val y = (v * tex.height).toInt().coerceIn(0, tex.height - 1)
      return tex.argbPixels[y * tex.width + x]
    }
    val fx = (u * (tex.width - 1)).coerceIn(0f, (tex.width - 1).toFloat())
    val fy = (v * (tex.height - 1)).coerceIn(0f, (tex.height - 1).toFloat())
    val x0 = floor(fx).toInt()
    val y0 = floor(fy).toInt()
    val x1 = min(x0 + 1, tex.width - 1)
    val y1 = min(y0 + 1, tex.height - 1)
    val tx = fx - x0
    val ty = fy - y0
    val c00 = tex.argbPixels[y0 * tex.width + x0]
    val c10 = tex.argbPixels[y0 * tex.width + x1]
    val c01 = tex.argbPixels[y1 * tex.width + x0]
    val c11 = tex.argbPixels[y1 * tex.width + x1]
    return bilerpArgb(c00, c10, c01, c11, tx, ty)
  }

  private fun bilerpArgb(c00: Int, c10: Int, c01: Int, c11: Int, tx: Float, ty: Float): Int {
    fun ch(shift: Int): Int {
      val a = ((c00 ushr shift) and 0xFF) * (1f - tx) + ((c10 ushr shift) and 0xFF) * tx
      val b = ((c01 ushr shift) and 0xFF) * (1f - tx) + ((c11 ushr shift) and 0xFF) * tx
      return max(0, min(255, (a * (1f - ty) + b * ty).toInt()))
    }
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
  }

  fun sampleTriangleColor(
    model: ModelAsset,
    materialId: String?,
    uv: Vec2,
    nearest: Boolean,
  ): Int {
    val mat = model.materials.firstOrNull { it.id == materialId } ?: model.materials.firstOrNull()
    val tex = mat?.textureId?.let { id -> model.textures.firstOrNull { it.id == id } }
    return if (tex != null) sampleTexture(tex, uv.u, uv.v, nearest) else (mat?.baseColorArgb ?: 0xFFD9DFF2.toInt())
  }

  /**
   * Attaches [newTexture] to the full skin (all parts), a single [targetPartId], or [targetMaterialId].
   * Ensures target parts with all-zero UVs receive clean tri-planar/box UVs so the uploaded texture renders properly.
   */
  fun applyTextureToModel(
    model: ModelAsset,
    newTexture: TextureAsset,
    targetPartId: String? = null,
    targetMaterialId: String? = null,
  ): ModelAsset {
    val existingIndex = model.textures.indexOfFirst { it.id == newTexture.id }
    val nextTextures = if (existingIndex >= 0) {
      model.textures.toMutableList().apply { set(existingIndex, newTexture) }
    } else {
      model.textures + newTexture
    }

    val nextMaterials = model.materials.ifEmpty { listOf(MaterialAsset("mat_default", "Default")) }.toMutableList()
    var nextParts = model.parts

    when {
      targetPartId != null -> {
        val part = model.parts.firstOrNull { it.id == targetPartId } ?: return model
        val dedicatedMatId = "mat_custom_${UUID.randomUUID().toString().take(6)}"
        val alphaMode = if (newTexture.hasTransparency) "MASK" else "OPAQUE"
        nextMaterials += MaterialAsset(
          id = dedicatedMatId,
          name = "${part.name}_tex",
          baseColorArgb = 0xFFFFFFFF.toInt(),
          textureId = newTexture.id,
          alphaMode = alphaMode,
        )
        nextParts = model.parts.map { p ->
          if (p.id == targetPartId) ensureNonZeroBoxUvs(p).copy(materialId = dedicatedMatId) else p
        }
      }
      targetMaterialId != null -> {
        val alphaMode = if (newTexture.hasTransparency) "MASK" else "OPAQUE"
        val idx = nextMaterials.indexOfFirst { it.id == targetMaterialId }
        if (idx >= 0) {
          nextMaterials[idx] = nextMaterials[idx].copy(textureId = newTexture.id, alphaMode = alphaMode)
        }
      }
      else -> {
        val alphaMode = if (newTexture.hasTransparency) "MASK" else "OPAQUE"
        for (i in nextMaterials.indices) {
          nextMaterials[i] = nextMaterials[i].copy(textureId = newTexture.id, alphaMode = alphaMode)
        }
        nextParts = model.parts.map { ensureNonZeroBoxUvs(it) }
      }
    }

    val updatedReport = model.importReport.copy(
      materialCount = nextMaterials.size,
      textureCount = nextTextures.size,
    )
    return model.copy(
      parts = nextParts,
      materials = nextMaterials,
      textures = nextTextures,
      importReport = updatedReport,
    )
  }

  /** Flips V texture coordinates (`1 - v`) on [targetPartId] or every part to fix inverted OBJ/Roblox UVs. */
  fun flipModelUvsV(model: ModelAsset, targetPartId: String? = null): ModelAsset {
    val updatedParts = model.parts.map { part ->
      if (targetPartId != null && part.id != targetPartId) return@map part
      part.copy(
        vertices = part.vertices.map { v ->
          v.copy(uv = Vec2(v.uv.u, 1f - v.uv.v))
        }
      )
    }
    return model.copy(parts = updatedParts)
  }

  private fun ensureNonZeroBoxUvs(part: MeshPart): MeshPart {
    if (part.vertices.isEmpty()) return part
    val hasUvs = part.vertices.any { it.uv.u != 0f || it.uv.v != 0f }
    if (hasUvs) return part
    val b = part.bounds
    val sx = b.size.x.coerceAtLeast(0.001f)
    val sy = b.size.y.coerceAtLeast(0.001f)
    val sz = b.size.z.coerceAtLeast(0.001f)
    val mapped = part.vertices.map { v ->
      val nx = abs(v.normal.x)
      val ny = abs(v.normal.y)
      val nz = abs(v.normal.z)
      val (u, vv) = when {
        ny >= nx && ny >= nz -> ((v.position.x - b.min.x) / sx) to ((v.position.z - b.min.z) / sz)
        nx >= ny && nx >= nz -> ((v.position.z - b.min.z) / sz) to (1f - (v.position.y - b.min.y) / sy)
        else -> ((v.position.x - b.min.x) / sx) to (1f - (v.position.y - b.min.y) / sy)
      }
      v.copy(uv = Vec2(u.coerceIn(0f, 1f), vv.coerceIn(0f, 1f)))
    }
    return part.copy(vertices = mapped)
  }
}
