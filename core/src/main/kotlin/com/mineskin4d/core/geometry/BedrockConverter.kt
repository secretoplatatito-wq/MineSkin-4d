package com.mineskin4d.core.geometry

import com.mineskin4d.core.importer.BedrockGeometryImporter
import com.mineskin4d.core.model.BedrockBone
import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.BedrockCube
import com.mineskin4d.core.model.BedrockFaceUv
import com.mineskin4d.core.model.BedrockGeometry
import com.mineskin4d.core.model.BedrockUvSpec
import com.mineskin4d.core.model.Bone
import com.mineskin4d.core.model.BoundingBox
import com.mineskin4d.core.model.ComplexityRating
import com.mineskin4d.core.model.ConversionProfile
import com.mineskin4d.core.model.ConversionReport
import com.mineskin4d.core.model.ImportDiagnostic
import com.mineskin4d.core.model.ImportReport
import com.mineskin4d.core.model.Mat4
import com.mineskin4d.core.model.MaterialAsset
import com.mineskin4d.core.model.MeshPart
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.SceneNode
import com.mineskin4d.core.model.SourceFormat
import com.mineskin4d.core.model.TextureAsset
import com.mineskin4d.core.model.Triangle
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.model.Vec2
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.model.Vertex
import com.mineskin4d.core.rigging.RigEngine
import com.mineskin4d.core.scene.SceneNormalizer
import com.mineskin4d.core.texture.PngCodec
import com.mineskin4d.core.texture.TextureAtlasBaker
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class ConversionOutput(
  val geometry: BedrockGeometry,
  val bakedTexture: TextureAsset,
  val previewModel: ModelAsset,
  val report: ConversionReport,
)

object BedrockConverter {

  /**
   * Deterministic pipeline converting a segmented/rigged [ModelAsset] into
   * cube-based Minecraft Bedrock geometry + quantized color-palette atlas PNG.
   * Never emits deprecated `poly_mesh`.
   */
  fun convert(
    sourceModel: ModelAsset,
    profile: ConversionProfile,
    identifier: String = "geometry.mineskin.custom_player",
  ): ConversionOutput {
    val normalized = SceneNormalizer.normalizeToPlayerScale(sourceModel)
    val (riggedModel, _) = RigEngine.autoGuidedRig(normalized)

    val bonesById = riggedModel.bones.associateBy { it.id }
    val partsByBoneId = riggedModel.parts.filter { it.visible }.groupBy { part ->
      val bId = part.assignedBoneId
      if (bId != null && bId in bonesById) bId
      else riggedModel.bones.firstOrNull { it.targetBedrockBone == BedrockBoneType.BODY }?.id
        ?: riggedModel.bones.first().id
    }

    val pxScale = profile.unitScaleToBedrockPixels
    val resPerUnit = profile.voxelResolutionPerUnit.coerceIn(4, 24)
    val voxelStepMeters = 1f / resPerUnit.toFloat()
    val voxelSizePx = voxelStepMeters * pxScale

    val paletteColors = linkedMapOf<Int, Int>() // quantized ARGB -> palette index
    fun registerColor(argb: Int): Int {
      // Quantize to 5-bit per channel so similar pixels merge cleanly into cuboids
      val r = (((argb ushr 16) and 0xFF) / 16) * 16 + 8
      val g = (((argb ushr 8) and 0xFF) / 16) * 16 + 8
      val b = ((argb and 0xFF) / 16) * 16 + 8
      val q = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
      return paletteColors.getOrPut(q) { paletteColors.size }
    }

    data class BoneVoxelSpec(
      val bone: Bone,
      val cuboids: List<MergedCuboid>,
      val simplified: Boolean,
    )

    val simplifiedParts = mutableListOf<String>()
    val warnings = mutableListOf<String>()
    val boneSpecs = mutableListOf<BoneVoxelSpec>()

    for (bone in riggedModel.bones) {
      val assignedParts = partsByBoneId[bone.id].orEmpty()
      if (assignedParts.isEmpty()) {
        boneSpecs += BoneVoxelSpec(bone, emptyList(), false)
        continue
      }
      val boneBounds = BoundingBox.fromPoints(assignedParts.flatMap { it.vertices }.map { it.position })
      val nx = ceil((boneBounds.size.x / voxelStepMeters).toDouble()).toInt().coerceIn(1, 40)
      val ny = ceil((boneBounds.size.y / voxelStepMeters).toDouble()).toInt().coerceIn(1, 48)
      val nz = ceil((boneBounds.size.z / voxelStepMeters).toDouble()).toInt().coerceIn(1, 40)

      // Voxel grid storing color index + 1 (0 = empty)
      val grid = IntArray(nx * ny * nz)

      fun idx(x: Int, y: Int, z: Int) = (y * nz + z) * nx + x

      for (part in assignedParts) {
        if (part.triangles.size > 400) {
          simplifiedParts += "${part.name} (${part.triangles.size} tris -> voxelized at ${resPerUnit}/m)"
        }
        for (tri in part.triangles) {
          val v0 = part.vertices[tri.i0]
          val v1 = part.vertices[tri.i1]
          val v2 = part.vertices[tri.i2]
          val triBounds = BoundingBox.fromPoints(listOf(v0.position, v1.position, v2.position))
          val centerUv = Vec2(
            (v0.uv.u + v1.uv.u + v2.uv.u) / 3f,
            (v0.uv.v + v1.uv.v + v2.uv.v) / 3f,
          )
          val sampleArgb = TextureAtlasBaker.sampleTriangleColor(
            riggedModel,
            part.materialId,
            centerUv,
            profile.pixelArtNearestFilter,
          )
          if (((sampleArgb ushr 24) and 0xFF) < 20) continue
          val colorSlot = registerColor(sampleArgb) + 1

          val xMin = floor(((triBounds.min.x - boneBounds.min.x) / voxelStepMeters).toDouble()).toInt().coerceIn(0, nx - 1)
          val xMax = floor(((triBounds.max.x - boneBounds.min.x) / voxelStepMeters).toDouble()).toInt().coerceIn(0, nx - 1)
          val yMin = floor(((triBounds.min.y - boneBounds.min.y) / voxelStepMeters).toDouble()).toInt().coerceIn(0, ny - 1)
          val yMax = floor(((triBounds.max.y - boneBounds.min.y) / voxelStepMeters).toDouble()).toInt().coerceIn(0, ny - 1)
          val zMin = floor(((triBounds.min.z - boneBounds.min.z) / voxelStepMeters).toDouble()).toInt().coerceIn(0, nz - 1)
          val zMax = floor(((triBounds.max.z - boneBounds.min.z) / voxelStepMeters).toDouble()).toInt().coerceIn(0, nz - 1)

          for (vy in yMin..yMax) {
            for (vz in zMin..zMax) {
              for (vx in xMin..xMax) {
                val cellCenter = Vec3(
                  boneBounds.min.x + (vx + 0.5f) * voxelStepMeters,
                  boneBounds.min.y + (vy + 0.5f) * voxelStepMeters,
                  boneBounds.min.z + (vz + 0.5f) * voxelStepMeters,
                )
                if (pointNearTriangle(cellCenter, v0.position, v1.position, v2.position, voxelStepMeters * 0.85f)) {
                  grid[idx(vx, vy, vz)] = colorSlot
                }
              }
            }
          }
        }
      }

      val cuboids = if (profile.greedyCubeMerge) {
        greedyMergeVoxels(grid, nx, ny, nz, boneBounds.min, voxelSizePx, pxScale)
      } else {
        unmergedVoxels(grid, nx, ny, nz, boneBounds.min, voxelSizePx, pxScale)
      }
      boneSpecs += BoneVoxelSpec(bone, cuboids, assignedParts.any { it.triangles.size > 400 })
    }

    // Build deterministic palette texture atlas where each color gets an 8x8 tile
    val texSize = profile.textureResolution.coerceIn(64, 512)
    val colorList = paletteColors.keys.toList().ifEmpty { listOf(0xFF9D6CFF.toInt()) }
    val tilePx = 8
    val tilesPerRow = (texSize / tilePx).coerceAtLeast(1)
    val atlasPixels = IntArray(texSize * texSize) { 0xFF1A1D2D.toInt() }

    colorList.forEachIndexed { cIdx, argb ->
      val tx = (cIdx % tilesPerRow) * tilePx
      val ty = (cIdx / tilesPerRow) * tilePx
      if (ty + tilePx <= texSize) {
        for (yy in 0 until tilePx) {
          for (xx in 0 until tilePx) {
            atlasPixels[(ty + yy) * texSize + (tx + xx)] = argb
          }
        }
      }
    }

    val bakedTexture = TextureAsset(
      id = "converted_palette_atlas",
      name = "mineskin_converted_${texSize}.png",
      width = texSize,
      height = texSize,
      argbPixels = atlasPixels,
      hasTransparency = false,
    )

    val bedrockBones = boneSpecs.map { spec ->
      val cubes = spec.cuboids.map { c ->
        val cIdx = (c.colorSlot - 1).coerceIn(0, colorList.lastIndex)
        val tileU = ((cIdx % tilesPerRow) * tilePx + 1).toFloat()
        val tileV = ((cIdx / tilesPerRow) * tilePx + 1).toFloat()
        val uvFace = BedrockFaceUv(tileU to tileV, (tilePx - 2).toFloat() to (tilePx - 2).toFloat())
        BedrockCube(
          origin = c.originPx,
          size = c.sizePx,
          uv = BedrockUvSpec(
            perFace = mapOf(
              "north" to uvFace,
              "south" to uvFace,
              "east" to uvFace,
              "west" to uvFace,
              "up" to uvFace,
              "down" to uvFace,
            )
          ),
        )
      }
      val parentName = spec.bone.parentId?.let { pid -> bonesById[pid]?.name }
      BedrockBone(
        name = spec.bone.name,
        parent = parentName,
        pivot = spec.bone.pivot * pxScale,
        rotation = spec.bone.rotationDeg,
        cubes = cubes,
      )
    }

    val geometry = BedrockGeometry(
      formatVersion = profile.targetGeometryFormatVersion,
      identifier = identifier,
      textureWidth = texSize,
      textureHeight = texSize,
      visibleBoundsWidth = 2.0f,
      visibleBoundsHeight = 2.5f,
      visibleBoundsOffset = Vec3(0f, 1.25f, 0f),
      bones = bedrockBones,
    )

    val totalCubes = geometry.totalCubes
    val complexity = when {
      totalCubes > profile.maxRecommendedCubes * 1.5 -> ComplexityRating.EXTREME
      totalCubes > profile.maxRecommendedCubes -> ComplexityRating.HIGH
      totalCubes > profile.maxRecommendedCubes * 0.55 -> ComplexityRating.MODERATE
      else -> ComplexityRating.LOW
    }

    if (complexity == ComplexityRating.HIGH || complexity == ComplexityRating.EXTREME) {
      warnings += "Output has $totalCubes cubes (recommended budget for ${profile.preset.title}: ${profile.maxRecommendedCubes}). Consider lowering voxel resolution or switching to Standard/3D."
    }
    if (riggedModel.parts.any { it.hasSkinWeights }) {
      warnings += "Source skin weights were baked into rigid Bedrock bone cube groups."
    }

    val hash = computeDeterministicHash(geometry, bakedTexture)
    val report = ConversionReport(
      sourceTriangles = sourceModel.totalTriangles,
      outputCubes = totalCubes,
      outputBones = bedrockBones.size,
      textureWidth = texSize,
      textureHeight = texSize,
      complexityRating = complexity,
      simplifiedParts = simplifiedParts,
      warnings = warnings,
      deterministicHash = hash,
    )

    val previewModel = bedrockGeometryToPreviewModel(geometry, bakedTexture)
    return ConversionOutput(geometry, bakedTexture, previewModel, report)
  }

  /** Rebuilds a renderable 3D ModelAsset directly from [geometry] for Converted Output preview. */
  fun bedrockGeometryToPreviewModel(
    geometry: BedrockGeometry,
    texture: TextureAsset,
  ): ModelAsset {
    val scaleToMeters = 1f / 16f
    val parts = mutableListOf<MeshPart>()
    val bones = mutableListOf<Bone>()
    val nodes = mutableListOf<SceneNode>()

    geometry.bones.forEachIndexed { bIdx, b ->
      val boneId = "conv_bone_${b.name}"
      bones += Bone(
        id = boneId,
        name = b.name,
        parentId = b.parent?.let { "conv_bone_$it" },
        pivot = b.pivot * scaleToMeters,
        rotationDeg = b.rotation,
        targetBedrockBone = BedrockBoneType.fromId(b.name) ?: BedrockBoneType.CUSTOM,
      )
      val verts = mutableListOf<Vertex>()
      val tris = mutableListOf<Triangle>()
      val bMat = Mat4.rotationAroundPivot(b.pivot * scaleToMeters, b.rotation)

      for (cube in b.cubes) {
        val uvMap = cube.uv.perFace
        val boxUv = cube.uv.boxUv
        val x0 = cube.origin.x * scaleToMeters
        val y0 = cube.origin.y * scaleToMeters
        val z0 = cube.origin.z * scaleToMeters
        val x1 = (cube.origin.x + cube.size.x) * scaleToMeters
        val y1 = (cube.origin.y + cube.size.y) * scaleToMeters
        val z1 = (cube.origin.z + cube.size.z) * scaleToMeters

        fun faceUv(face: String): Pair<Vec2, Vec2> {
          val f = uvMap[face]
          return if (f != null) {
            val u0 = f.uv.first / geometry.textureWidth.toFloat()
            val v0 = f.uv.second / geometry.textureHeight.toFloat()
            val u1 = (f.uv.first + f.uvSize.first) / geometry.textureWidth.toFloat()
            val v1 = (f.uv.second + f.uvSize.second) / geometry.textureHeight.toFloat()
            Vec2(u0, v0) to Vec2(u1, v1)
          } else {
            val bx = (boxUv?.first ?: 0f) / geometry.textureWidth.toFloat()
            val by = (boxUv?.second ?: 0f) / geometry.textureHeight.toFloat()
            Vec2(bx, by) to Vec2((bx + 0.05f).coerceAtMost(1f), (by + 0.05f).coerceAtMost(1f))
          }
        }

        fun quad(face: String, p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, n: Vec3) {
          val (uvMin, uvMax) = faceUv(face)
          val base = verts.size
          val wn = bMat.transformDirection(n)
          verts += Vertex(bMat.transformPoint(p0), wn, Vec2(uvMin.u, uvMin.v))
          verts += Vertex(bMat.transformPoint(p1), wn, Vec2(uvMax.u, uvMin.v))
          verts += Vertex(bMat.transformPoint(p2), wn, Vec2(uvMax.u, uvMax.v))
          verts += Vertex(bMat.transformPoint(p3), wn, Vec2(uvMin.u, uvMax.v))
          tris += Triangle(base, base + 1, base + 2)
          tris += Triangle(base, base + 2, base + 3)
        }

        quad("north", Vec3(x0, y1, z0), Vec3(x1, y1, z0), Vec3(x1, y0, z0), Vec3(x0, y0, z0), Vec3(0f, 0f, -1f))
        quad("south", Vec3(x1, y1, z1), Vec3(x0, y1, z1), Vec3(x0, y0, z1), Vec3(x1, y0, z1), Vec3(0f, 0f, 1f))
        quad("east", Vec3(x1, y1, z0), Vec3(x1, y1, z1), Vec3(x1, y0, z1), Vec3(x1, y0, z0), Vec3(1f, 0f, 0f))
        quad("west", Vec3(x0, y1, z1), Vec3(x0, y1, z0), Vec3(x0, y0, z0), Vec3(x0, y0, z1), Vec3(-1f, 0f, 0f))
        quad("up", Vec3(x0, y1, z1), Vec3(x1, y1, z1), Vec3(x1, y1, z0), Vec3(x0, y1, z0), Vec3(0f, 1f, 0f))
        quad("down", Vec3(x0, y0, z0), Vec3(x1, y0, z0), Vec3(x1, y0, z1), Vec3(x0, y0, z1), Vec3(0f, -1f, 0f))
      }

      if (tris.isNotEmpty()) {
        val pid = "conv_part_$bIdx"
        parts += MeshPart(
          id = pid,
          name = "${b.name} (${b.cubes.size} cubes)",
          vertices = verts,
          triangles = tris,
          materialId = "mat_converted",
          assignedBoneId = boneId,
          previewTintArgb = 0xFF38BDF8.toInt(),
        )
        nodes += SceneNode("conv_node_$bIdx", b.name, b.parent, meshPartIds = listOf(pid), boneId = boneId)
      }
    }

    val mat = MaterialAsset("mat_converted", "Converted Bedrock Atlas", textureId = texture.id)
    return ModelAsset(
      id = UUID.randomUUID().toString(),
      name = "${geometry.identifier} (Converted)",
      sourceFormat = SourceFormat.BEDROCK_GEO,
      sourceFileName = "converted.geo.json",
      parts = parts,
      materials = listOf(mat),
      textures = listOf(texture),
      bones = bones,
      nodes = nodes,
      importReport = ImportReport(
        sourceFormat = SourceFormat.BEDROCK_GEO,
        fileName = "converted.geo.json",
        partCount = parts.size,
        triangleCount = parts.sumOf { it.triangles.size },
        vertexCount = parts.sumOf { it.vertices.size },
        materialCount = 1,
        textureCount = 1,
        boneCount = bones.size,
        hasSkinWeights = false,
        diagnostics = listOf(ImportDiagnostic(ValidationSeverity.PASS, "CONVERTED", "Bedrock cuboid preview generated.")),
      ),
    )
  }

  internal data class MergedCuboid(
    val originPx: Vec3,
    val sizePx: Vec3,
    val colorSlot: Int,
  )

  internal fun greedyMergeVoxels(
    grid: IntArray,
    nx: Int,
    ny: Int,
    nz: Int,
    minMeters: Vec3,
    voxelSizePx: Float,
    pxScale: Float,
  ): List<MergedCuboid> {
    val visited = BooleanArray(grid.size)
    val result = mutableListOf<MergedCuboid>()
    fun idx(x: Int, y: Int, z: Int) = (y * nz + z) * nx + x

    for (y in 0 until ny) {
      for (z in 0 until nz) {
        for (x in 0 until nx) {
          val i = idx(x, y, z)
          val color = grid[i]
          if (color == 0 || visited[i]) continue

          // Expand along X
          var wx = 1
          while (x + wx < nx && !visited[idx(x + wx, y, z)] && grid[idx(x + wx, y, z)] == color) {
            wx++
          }

          // Expand along Z
          var wz = 1
          zLoop@ while (z + wz < nz) {
            for (dx in 0 until wx) {
              val ci = idx(x + dx, y, z + wz)
              if (visited[ci] || grid[ci] != color) break@zLoop
            }
            wz++
          }

          // Expand along Y
          var wy = 1
          yLoop@ while (y + wy < ny) {
            for (dz in 0 until wz) {
              for (dx in 0 until wx) {
                val ci = idx(x + dx, y + wy, z + dz)
                if (visited[ci] || grid[ci] != color) break@yLoop
              }
            }
            wy++
          }

          for (dy in 0 until wy) {
            for (dz in 0 until wz) {
              for (dx in 0 until wx) {
                visited[idx(x + dx, y + dy, z + dz)] = true
              }
            }
          }

          val originPx = Vec3(
            minMeters.x * pxScale + x * voxelSizePx,
            minMeters.y * pxScale + y * voxelSizePx,
            minMeters.z * pxScale + z * voxelSizePx,
          )
          val sizePx = Vec3(wx * voxelSizePx, wy * voxelSizePx, wz * voxelSizePx)
          result += MergedCuboid(originPx, sizePx, color)
        }
      }
    }
    return result
  }

  private fun unmergedVoxels(
    grid: IntArray,
    nx: Int,
    ny: Int,
    nz: Int,
    minMeters: Vec3,
    voxelSizePx: Float,
    pxScale: Float,
  ): List<MergedCuboid> {
    val result = mutableListOf<MergedCuboid>()
    for (y in 0 until ny) {
      for (z in 0 until nz) {
        for (x in 0 until nx) {
          val color = grid[(y * nz + z) * nx + x]
          if (color == 0) continue
          result += MergedCuboid(
            originPx = Vec3(
              minMeters.x * pxScale + x * voxelSizePx,
              minMeters.y * pxScale + y * voxelSizePx,
              minMeters.z * pxScale + z * voxelSizePx,
            ),
            sizePx = Vec3(voxelSizePx, voxelSizePx, voxelSizePx),
            colorSlot = color,
          )
        }
      }
    }
    return result
  }

  private fun pointNearTriangle(p: Vec3, a: Vec3, b: Vec3, c: Vec3, threshold: Float): Boolean {
    val ab = b - a
    val ac = c - a
    val ap = p - a
    val d1 = ab.dot(ap)
    val d2 = ac.dot(ap)
    val closest = if (d1 <= 0f && d2 <= 0f) {
      a
    } else {
      val bp = p - b
      val d3 = ab.dot(bp)
      val d4 = ac.dot(bp)
      if (d3 >= 0f && d4 <= d3) {
        b
      } else {
        val vc = d1 * d4 - d3 * d2
        if (vc <= 0f && d1 >= 0f && d3 <= 0f) {
          val v = d1 / (d1 - d3)
          a + ab * v
        } else {
          val cp = p - c
          val d5 = ab.dot(cp)
          val d6 = ac.dot(cp)
          if (d6 >= 0f && d5 <= d6) {
            c
          } else {
            val vb = d5 * d2 - d1 * d6
            if (vb <= 0f && d2 >= 0f && d6 <= 0f) {
              val w = d2 / (d2 - d6)
              a + ac * w
            } else {
              val va = d3 * d6 - d5 * d4
              if (va <= 0f && (d4 - d3) >= 0f && (d5 - d6) >= 0f) {
                val w = (d4 - d3) / ((d4 - d3) + (d5 - d6))
                b + (c - b) * w
              } else {
                val denom = 1f / (va + vb + vc).coerceAtLeast(1e-6f)
                val v = vb * denom
                val w = vc * denom
                a + ab * v + ac * w
              }
            }
          }
        }
      }
    }
    return (p - closest).lengthSquared() <= threshold * threshold
  }

  private fun computeDeterministicHash(geometry: BedrockGeometry, tex: TextureAsset): String {
    val md = MessageDigest.getInstance("SHA-256")
    md.update(geometry.identifier.toByteArray())
    md.update(geometry.totalCubes.toString().toByteArray())
    md.update(geometry.bones.size.toString().toByteArray())
    val png = PngCodec.encodeRgba(tex.width, tex.height, tex.argbPixels)
    md.update(png)
    return md.digest().take(6).joinToString("") { "%02x".format(it) }
  }
}
