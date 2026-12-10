package com.mineskin4d.core.importer

import com.mineskin4d.core.json.JsonCodec
import com.mineskin4d.core.json.JsonNumber
import com.mineskin4d.core.json.JsonObject
import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.Bone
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
import java.util.UUID

object BedrockGeometryImporter {
  private val PART_PALETTE = intArrayOf(
    0xFF38BDF8.toInt(),
    0xFF9D6CFF.toInt(),
    0xFFA3E635.toInt(),
    0xFFE056FD.toInt(),
    0xFFFBBF24.toInt(),
  )

  fun importBytes(
    fileName: String,
    bytes: ByteArray,
    companionTexture: TextureAsset? = null,
  ): ModelAsset {
    val root = JsonCodec.parse(String(bytes, Charsets.UTF_8)) as? JsonObject
      ?: throw IllegalArgumentException("Bedrock geometry JSON must be an object")

    val diagnostics = mutableListOf<ImportDiagnostic>()
    val geoArr = root.optArray("minecraft:geometry")
    val geoObj: JsonObject
    val texWidth: Int
    val texHeight: Int
    val identifier: String
    val bonesArray: List<JsonObject>

    if (geoArr != null && geoArr.items.isNotEmpty()) {
      geoObj = geoArr.items.first() as? JsonObject
        ?: throw IllegalArgumentException("Invalid minecraft:geometry entry")
      val desc = geoObj.optObject("description")
      identifier = desc?.optString("identifier") ?: "geometry.imported"
      texWidth = desc?.optInt("texture_width") ?: 64
      texHeight = desc?.optInt("texture_height") ?: 64
      bonesArray = geoObj.optArray("bones")?.items.orEmpty().mapNotNull { it as? JsonObject }
    } else {
      // Legacy geometry.* key format
      val legacyEntry = root.entries.entries.firstOrNull { (k, v) -> k.startsWith("geometry.") && v is JsonObject }
        ?: throw IllegalArgumentException("No minecraft:geometry or geometry.* definition found in $fileName")
      identifier = legacyEntry.key
      geoObj = legacyEntry.value as JsonObject
      texWidth = geoObj.optInt("texturewidth") ?: 64
      texHeight = geoObj.optInt("textureheight") ?: 64
      bonesArray = geoObj.optArray("bones")?.items.orEmpty().mapNotNull { it as? JsonObject }
    }

    val bones = mutableListOf<Bone>()
    val parts = mutableListOf<MeshPart>()
    val nodes = mutableListOf<SceneNode>()

    val scaleToMeters = 1f / 16f

    bonesArray.forEachIndexed { bIdx, bObj ->
      val boneName = bObj.optString("name") ?: "bone_$bIdx"
      val parentName = bObj.optString("parent")
      val pivotArr = bObj.optArray("pivot")?.items
      val rotArr = bObj.optArray("rotation")?.items
      val pivotPx = if (pivotArr != null && pivotArr.size >= 3) {
        Vec3(num(pivotArr[0]), num(pivotArr[1]), num(pivotArr[2]))
      } else Vec3.ZERO
      val rotDeg = if (rotArr != null && rotArr.size >= 3) {
        Vec3(num(rotArr[0]), num(rotArr[1]), num(rotArr[2]))
      } else Vec3.ZERO

      val boneId = "bone_$boneName"
      val targetType = BedrockBoneType.fromId(boneName) ?: GlbGltfImporter.guessBedrockBoneType(boneName)
      bones += Bone(
        id = boneId,
        name = boneName,
        parentId = parentName?.let { "bone_$it" },
        pivot = pivotPx * scaleToMeters,
        rotationDeg = rotDeg,
        targetBedrockBone = targetType,
        sourceArmatureBone = boneName,
      )

      if (bObj.optArray("poly_mesh") != null || bObj.optObject("poly_mesh") != null) {
        diagnostics += ImportDiagnostic(
          ValidationSeverity.WARNING,
          "LEGACY_POLY_MESH",
          "Bone '$boneName' uses deprecated poly_mesh. Converting to cube-based representation on export is recommended.",
        )
      }

      val cubes = bObj.optArray("cubes")?.items.orEmpty().mapNotNull { it as? JsonObject }
      if (cubes.isNotEmpty()) {
        val verts = mutableListOf<Vertex>()
        val tris = mutableListOf<Triangle>()
        val boneRotMat = Mat4.rotationAroundPivot(pivotPx * scaleToMeters, rotDeg)

        for (cObj in cubes) {
          val originArr = cObj.optArray("origin")?.items ?: continue
          val sizeArr = cObj.optArray("size")?.items ?: continue
          if (originArr.size < 3 || sizeArr.size < 3) continue
          val inflate = (cObj.optDouble("inflate") ?: 0.0).toFloat()
          val ox = num(originArr[0]) - inflate
          val oy = num(originArr[1]) - inflate
          val oz = num(originArr[2]) - inflate
          val sx = num(sizeArr[0]) + inflate * 2f
          val sy = num(sizeArr[1]) + inflate * 2f
          val sz = num(sizeArr[2]) + inflate * 2f

          val cubePivotArr = cObj.optArray("pivot")?.items
          val cubeRotArr = cObj.optArray("rotation")?.items
          val cubeMat = if (cubePivotArr != null && cubePivotArr.size >= 3 && cubeRotArr != null && cubeRotArr.size >= 3) {
            val cp = Vec3(num(cubePivotArr[0]), num(cubePivotArr[1]), num(cubePivotArr[2])) * scaleToMeters
            val cr = Vec3(num(cubeRotArr[0]), num(cubeRotArr[1]), num(cubeRotArr[2]))
            boneRotMat * Mat4.rotationAroundPivot(cp, cr)
          } else {
            boneRotMat
          }

          appendBoxMesh(
            minPx = Vec3(ox, oy, oz),
            sizePx = Vec3(sx, sy, sz),
            scaleToMeters = scaleToMeters,
            transform = cubeMat,
            texWidth = texWidth.toFloat(),
            texHeight = texHeight.toFloat(),
            uvObj = cObj.optObject("uv"),
            uvArr = cObj.optArray("uv")?.items,
            vertsOut = verts,
            trisOut = tris,
          )
        }

        if (tris.isNotEmpty()) {
          val partId = "part_${parts.size}"
          parts += MeshPart(
            id = partId,
            name = boneName,
            vertices = verts,
            triangles = tris,
            materialId = "mat_0",
            assignedBoneId = boneId,
            sourceNodeName = boneName,
            previewTintArgb = PART_PALETTE[parts.size % PART_PALETTE.size],
          )
          nodes += SceneNode(
            id = "node_$bIdx",
            name = boneName,
            parentId = parentName,
            meshPartIds = listOf(partId),
            boneId = boneId,
          )
        }
      }
    }

    if (parts.isEmpty()) {
      throw IllegalArgumentException("No cubes found in Bedrock geometry '$identifier'")
    }

    val materials = listOf(
      MaterialAsset(
        id = "mat_0",
        name = "Bedrock Texture",
        textureId = companionTexture?.id,
        alphaMode = if (companionTexture?.hasTransparency == true) "MASK" else "OPAQUE",
      )
    )
    val textures = listOfNotNull(companionTexture)

    val report = ImportReport(
      sourceFormat = SourceFormat.BEDROCK_GEO,
      fileName = fileName,
      partCount = parts.size,
      triangleCount = parts.sumOf { it.triangles.size },
      vertexCount = parts.sumOf { it.vertices.size },
      materialCount = materials.size,
      textureCount = textures.size,
      boneCount = bones.size,
      hasSkinWeights = false,
      diagnostics = diagnostics,
    )

    return ModelAsset(
      id = UUID.randomUUID().toString(),
      name = identifier.removePrefix("geometry."),
      sourceFormat = SourceFormat.BEDROCK_GEO,
      sourceFileName = fileName,
      parts = parts,
      materials = materials,
      textures = textures,
      bones = bones,
      nodes = nodes,
      importReport = report,
    )
  }

  private fun num(v: Any?): Float = ((v as? JsonNumber)?.value ?: 0.0).toFloat()

  internal fun appendBoxMesh(
    minPx: Vec3,
    sizePx: Vec3,
    scaleToMeters: Float,
    transform: Mat4,
    texWidth: Float,
    texHeight: Float,
    uvObj: JsonObject?,
    uvArr: List<Any?>?,
    vertsOut: MutableList<Vertex>,
    trisOut: MutableList<Triangle>,
  ) {
    val x0 = minPx.x * scaleToMeters
    val y0 = minPx.y * scaleToMeters
    val z0 = minPx.z * scaleToMeters
    val x1 = (minPx.x + sizePx.x) * scaleToMeters
    val y1 = (minPx.y + sizePx.y) * scaleToMeters
    val z1 = (minPx.z + sizePx.z) * scaleToMeters

    val boxU = (uvArr?.getOrNull(0) as? JsonNumber)?.value?.toFloat() ?: 0f
    val boxV = (uvArr?.getOrNull(1) as? JsonNumber)?.value?.toFloat() ?: 0f
    val w = sizePx.x.coerceAtLeast(0.1f)
    val h = sizePx.y.coerceAtLeast(0.1f)
    val d = sizePx.z.coerceAtLeast(0.1f)

    fun faceRect(face: String): Pair<Pair<Float, Float>, Pair<Float, Float>> {
      val fObj = uvObj?.optObject(face)
      if (fObj != null) {
        val uv = fObj.optArray("uv")?.items
        val sz = fObj.optArray("uv_size")?.items
        val u = (uv?.getOrNull(0) as? JsonNumber)?.value?.toFloat() ?: 0f
        val v = (uv?.getOrNull(1) as? JsonNumber)?.value?.toFloat() ?: 0f
        val us = (sz?.getOrNull(0) as? JsonNumber)?.value?.toFloat() ?: w
        val vs = (sz?.getOrNull(1) as? JsonNumber)?.value?.toFloat() ?: h
        return (u to v) to (us to vs)
      }
      return when (face) {
        "north" -> (boxU + d to boxV + d) to (w to h)
        "east" -> (boxU to boxV + d) to (d to h)
        "south" -> (boxU + d + w + d to boxV + d) to (w to h)
        "west" -> (boxU + d + w to boxV + d) to (d to h)
        "up" -> (boxU + d to boxV) to (w to d)
        "down" -> (boxU + d + w to boxV) to (w to d)
        else -> (0f to 0f) to (1f to 1f)
      }
    }

    fun addQuad(face: String, p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, normal: Vec3) {
      val (uvStart, uvSz) = faceRect(face)
      val u0 = uvStart.first / texWidth
      val v0 = uvStart.second / texHeight
      val u1 = (uvStart.first + uvSz.first) / texWidth
      val v1 = (uvStart.second + uvSz.second) / texHeight

      val base = vertsOut.size
      val wn = transform.transformDirection(normal)
      vertsOut += Vertex(transform.transformPoint(p0), wn, Vec2(u0, v0))
      vertsOut += Vertex(transform.transformPoint(p1), wn, Vec2(u1, v0))
      vertsOut += Vertex(transform.transformPoint(p2), wn, Vec2(u1, v1))
      vertsOut += Vertex(transform.transformPoint(p3), wn, Vec2(u0, v1))
      trisOut += Triangle(base, base + 1, base + 2)
      trisOut += Triangle(base, base + 2, base + 3)
    }

    // North (-Z)
    addQuad("north", Vec3(x0, y1, z0), Vec3(x1, y1, z0), Vec3(x1, y0, z0), Vec3(x0, y0, z0), Vec3(0f, 0f, -1f))
    // South (+Z)
    addQuad("south", Vec3(x1, y1, z1), Vec3(x0, y1, z1), Vec3(x0, y0, z1), Vec3(x1, y0, z1), Vec3(0f, 0f, 1f))
    // East (+X)
    addQuad("east", Vec3(x1, y1, z0), Vec3(x1, y1, z1), Vec3(x1, y0, z1), Vec3(x1, y0, z0), Vec3(1f, 0f, 0f))
    // West (-X)
    addQuad("west", Vec3(x0, y1, z1), Vec3(x0, y1, z0), Vec3(x0, y0, z0), Vec3(x0, y0, z1), Vec3(-1f, 0f, 0f))
    // Up (+Y)
    addQuad("up", Vec3(x0, y1, z1), Vec3(x1, y1, z1), Vec3(x1, y1, z0), Vec3(x0, y1, z0), Vec3(0f, 1f, 0f))
    // Down (-Y)
    addQuad("down", Vec3(x0, y0, z0), Vec3(x1, y0, z0), Vec3(x1, y0, z1), Vec3(x0, y0, z1), Vec3(0f, -1f, 0f))
  }
}
