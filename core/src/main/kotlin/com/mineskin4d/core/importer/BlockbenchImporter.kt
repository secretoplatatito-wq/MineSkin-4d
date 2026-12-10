package com.mineskin4d.core.importer

import com.mineskin4d.core.json.JsonCodec
import com.mineskin4d.core.json.JsonNumber
import com.mineskin4d.core.json.JsonObject
import com.mineskin4d.core.json.JsonString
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
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.model.Vertex
import com.mineskin4d.core.texture.PngCodec
import java.util.Base64
import java.util.UUID

object BlockbenchImporter {
  private val PART_PALETTE = intArrayOf(
    0xFFA3E635.toInt(),
    0xFF9D6CFF.toInt(),
    0xFF38BDF8.toInt(),
    0xFFE056FD.toInt(),
    0xFFFBBF24.toInt(),
  )

  fun importBytes(fileName: String, bytes: ByteArray): ModelAsset {
    val root = JsonCodec.parse(String(bytes, Charsets.UTF_8)) as? JsonObject
      ?: throw IllegalArgumentException("Blockbench .bbmodel must be a JSON object")

    val diagnostics = mutableListOf<ImportDiagnostic>()
    val modelName = root.optString("name")?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.')
    val resObj = root.optObject("resolution")
    val texWidth = (resObj?.optInt("width") ?: 64).toFloat()
    val texHeight = (resObj?.optInt("height") ?: 64).toFloat()

    // Decode embedded base64 textures
    val textures = mutableListOf<TextureAsset>()
    root.optArray("textures")?.items.orEmpty().forEachIndexed { idx, elem ->
      val tObj = elem as? JsonObject ?: return@forEachIndexed
      val source = tObj.optString("source") ?: return@forEachIndexed
      val comma = source.indexOf(',')
      val payload = if (comma >= 0) source.substring(comma + 1) else source
      val decoded = runCatching { PngCodec.decodeRgba(Base64.getDecoder().decode(payload)) }.getOrNull()
      if (decoded != null) {
        textures += TextureAsset(
          id = "tex_$idx",
          name = tObj.optString("name") ?: "bb_tex_$idx.png",
          width = decoded.width,
          height = decoded.height,
          argbPixels = decoded.argbPixels,
          hasTransparency = decoded.hasTransparency,
        )
      }
    }

    val elementsByUuid = linkedMapOf<String, JsonObject>()
    root.optArray("elements")?.items.orEmpty().forEachIndexed { idx, elem ->
      val eObj = elem as? JsonObject ?: return@forEachIndexed
      val uuid = eObj.optString("uuid") ?: "elem_$idx"
      elementsByUuid[uuid] = eObj
    }

    val bones = mutableListOf<Bone>()
    val parts = mutableListOf<MeshPart>()
    val nodes = mutableListOf<SceneNode>()
    val assignedUuids = mutableSetOf<String>()
    val scale = 1f / 16f

    fun processGroup(groupObj: JsonObject, parentBoneId: String?) {
      val groupName = groupObj.optString("name") ?: "group_${bones.size}"
      val originArr = groupObj.optArray("origin")?.items
      val pivotPx = if (originArr != null && originArr.size >= 3) {
        Vec3(num(originArr[0]), num(originArr[1]), num(originArr[2]))
      } else Vec3.ZERO

      val boneId = "bone_${bones.size}_$groupName"
      bones += Bone(
        id = boneId,
        name = groupName,
        parentId = parentBoneId,
        pivot = pivotPx * scale,
        targetBedrockBone = BedrockBoneType.fromId(groupName) ?: GlbGltfImporter.guessBedrockBoneType(groupName),
        sourceArmatureBone = groupName,
      )

      val verts = mutableListOf<Vertex>()
      val tris = mutableListOf<Triangle>()
      val children = groupObj.optArray("children")?.items.orEmpty()

      for (child in children) {
        when (child) {
          is JsonString -> {
            val eObj = elementsByUuid[child.value] ?: continue
            assignedUuids += child.value
            appendBbElement(eObj, scale, texWidth, texHeight, verts, tris)
          }
          is JsonObject -> {
            processGroup(child, boneId)
          }
          else -> Unit
        }
      }

      if (tris.isNotEmpty()) {
        val partId = "part_${parts.size}"
        parts += MeshPart(
          id = partId,
          name = groupName,
          vertices = verts,
          triangles = tris,
          materialId = "mat_0",
          assignedBoneId = boneId,
          sourceNodeName = groupName,
          previewTintArgb = PART_PALETTE[parts.size % PART_PALETTE.size],
        )
        nodes += SceneNode(
          id = "node_${nodes.size}",
          name = groupName,
          parentId = parentBoneId,
          meshPartIds = listOf(partId),
          boneId = boneId,
        )
      }
    }

    val outliner = root.optArray("outliner")?.items.orEmpty()
    for (entry in outliner) {
      if (entry is JsonObject) {
        processGroup(entry, null)
      }
    }

    // Any ungrouped elements go into a root mesh part
    val ungroupedVerts = mutableListOf<Vertex>()
    val ungroupedTris = mutableListOf<Triangle>()
    elementsByUuid.forEach { (uuid, eObj) ->
      if (uuid !in assignedUuids) {
        appendBbElement(eObj, scale, texWidth, texHeight, ungroupedVerts, ungroupedTris)
      }
    }
    if (ungroupedTris.isNotEmpty()) {
      val partId = "part_${parts.size}"
      parts += MeshPart(
        id = partId,
        name = "${modelName}_root",
        vertices = ungroupedVerts,
        triangles = ungroupedTris,
        materialId = "mat_0",
        previewTintArgb = PART_PALETTE[parts.size % PART_PALETTE.size],
      )
      nodes += SceneNode(id = "node_${nodes.size}", name = "${modelName}_root", meshPartIds = listOf(partId))
    }

    if (parts.isEmpty()) {
      throw IllegalArgumentException("No cube elements found in Blockbench project $fileName")
    }

    val materials = listOf(
      MaterialAsset(
        id = "mat_0",
        name = "Blockbench Atlas",
        textureId = textures.firstOrNull()?.id,
        alphaMode = if (textures.firstOrNull()?.hasTransparency == true) "MASK" else "OPAQUE",
      )
    )

    val report = ImportReport(
      sourceFormat = SourceFormat.BLOCKBENCH,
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
      name = modelName,
      sourceFormat = SourceFormat.BLOCKBENCH,
      sourceFileName = fileName,
      parts = parts,
      materials = materials,
      textures = textures,
      bones = bones,
      nodes = nodes,
      importReport = report,
    )
  }

  private fun appendBbElement(
    eObj: JsonObject,
    scale: Float,
    texWidth: Float,
    texHeight: Float,
    vertsOut: MutableList<Vertex>,
    trisOut: MutableList<Triangle>,
  ) {
    val from = eObj.optArray("from")?.items ?: return
    val to = eObj.optArray("to")?.items ?: return
    if (from.size < 3 || to.size < 3) return
    val minPx = Vec3(num(from[0]), num(from[1]), num(from[2]))
    val maxPx = Vec3(num(to[0]), num(to[1]), num(to[2]))
    val sizePx = maxPx - minPx

    val originArr = eObj.optArray("origin")?.items
    val rotArr = eObj.optArray("rotation")?.items
    val transform = if (originArr != null && originArr.size >= 3 && rotArr != null && rotArr.size >= 3) {
      val pivot = Vec3(num(originArr[0]), num(originArr[1]), num(originArr[2])) * scale
      val rot = Vec3(num(rotArr[0]), num(rotArr[1]), num(rotArr[2]))
      Mat4.rotationAroundPivot(pivot, rot)
    } else {
      Mat4.identity()
    }

    BedrockGeometryImporter.appendBoxMesh(
      minPx = minPx,
      sizePx = sizePx,
      scaleToMeters = scale,
      transform = transform,
      texWidth = texWidth,
      texHeight = texHeight,
      uvObj = eObj.optObject("faces"),
      uvArr = eObj.optArray("uv_offset")?.items,
      vertsOut = vertsOut,
      trisOut = trisOut,
    )
  }

  private fun num(v: Any?): Float = ((v as? JsonNumber)?.value ?: 0.0).toFloat()
}
