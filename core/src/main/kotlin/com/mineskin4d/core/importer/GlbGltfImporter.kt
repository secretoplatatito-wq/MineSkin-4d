package com.mineskin4d.core.importer

import com.mineskin4d.core.json.JsonArray
import com.mineskin4d.core.json.JsonCodec
import com.mineskin4d.core.json.JsonNumber
import com.mineskin4d.core.json.JsonObject
import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.Bone
import com.mineskin4d.core.model.BoneAnimationTrack
import com.mineskin4d.core.model.BoneKeyframe
import com.mineskin4d.core.model.CustomAnimationClip
import com.mineskin4d.core.model.ImportDiagnostic
import com.mineskin4d.core.model.ImportReport
import com.mineskin4d.core.model.Mat4
import com.mineskin4d.core.model.MaterialAsset
import com.mineskin4d.core.model.MeshPart
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.MotionPreset
import com.mineskin4d.core.model.Quat
import com.mineskin4d.core.model.SceneNode
import com.mineskin4d.core.model.SkinWeight
import com.mineskin4d.core.model.SourceFormat
import com.mineskin4d.core.model.TextureAsset
import com.mineskin4d.core.model.Triangle
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.model.Vec2
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.model.Vertex
import com.mineskin4d.core.texture.DecodedImage
import com.mineskin4d.core.texture.PngCodec
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.UUID
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt

fun interface ExternalResourceResolver {
  fun resolve(relativeUri: String): ByteArray?
}

fun interface ImageBytesDecoder {
  fun decode(bytes: ByteArray, hintName: String): DecodedImage?
}

data class GlbImportResult(
  val model: ModelAsset,
  val animations: List<CustomAnimationClip> = emptyList(),
)

object GlbGltfImporter {
  private const val GLTF_MAGIC = 0x46546C67
  private const val CHUNK_JSON = 0x4E4F534A
  private const val CHUNK_BIN = 0x004E4942

  private val PART_PALETTE = intArrayOf(
    0xFF9D6CFF.toInt(),
    0xFF38BDF8.toInt(),
    0xFFA3E635.toInt(),
    0xFFE056FD.toInt(),
    0xFFFBBF24.toInt(),
    0xFF34D399.toInt(),
  )

  fun importBytes(
    fileName: String,
    bytes: ByteArray,
    resourceResolver: ExternalResourceResolver = ExternalResourceResolver { null },
    fallbackImageDecoder: ImageBytesDecoder = ImageBytesDecoder { raw, _ -> PngCodec.decodeRgba(raw) },
  ): ModelAsset = importBytesWithAnimations(fileName, bytes, resourceResolver, fallbackImageDecoder).model

  fun importBytesWithAnimations(
    fileName: String,
    bytes: ByteArray,
    resourceResolver: ExternalResourceResolver = ExternalResourceResolver { null },
    fallbackImageDecoder: ImageBytesDecoder = ImageBytesDecoder { raw, _ -> PngCodec.decodeRgba(raw) },
  ): GlbImportResult {
    val diagnostics = mutableListOf<ImportDiagnostic>()
    val isGlb = bytes.size >= 12 && ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int == GLTF_MAGIC

    val jsonText: String
    val binChunk: ByteArray?
    val format: SourceFormat

    if (isGlb) {
      format = SourceFormat.GLB
      val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
      bb.getInt() // magic
      val version = bb.getInt()
      if (version != 2) {
        diagnostics += ImportDiagnostic(
          ValidationSeverity.WARNING,
          "GLB_VERSION",
          "glTF version $version detected (expected 2).",
        )
      }
      bb.getInt() // total length
      var parsedJson: String? = null
      var parsedBin: ByteArray? = null
      while (bb.remaining() >= 8) {
        val chunkLen = bb.getInt()
        val chunkType = bb.getInt()
        if (chunkLen < 0 || chunkLen > bb.remaining()) {
          throw IllegalArgumentException("Malformed GLB chunk header in $fileName")
        }
        val chunkData = ByteArray(chunkLen)
        bb.get(chunkData)
        when (chunkType) {
          CHUNK_JSON -> parsedJson = String(chunkData, Charsets.UTF_8)
          CHUNK_BIN -> parsedBin = chunkData
        }
      }
      jsonText = parsedJson ?: throw IllegalArgumentException("GLB missing JSON chunk")
      binChunk = parsedBin
    } else {
      format = SourceFormat.GLTF
      jsonText = String(bytes, Charsets.UTF_8)
      binChunk = null
    }

    val root = JsonCodec.parse(jsonText) as? JsonObject
      ?: throw IllegalArgumentException("glTF root is not a JSON object")

    // Load buffers
    val buffersArray = root.optArray("buffers")?.items.orEmpty()
    val buffers = buffersArray.mapIndexed { idx, elem ->
      val obj = elem as? JsonObject
      val uri = obj?.optString("uri")
      when {
        uri == null && idx == 0 && binChunk != null -> binChunk
        uri != null && uri.startsWith("data:") -> decodeDataUri(uri)
        uri != null -> resourceResolver.resolve(uri) ?: run {
          diagnostics += ImportDiagnostic(
            ValidationSeverity.ERROR,
            "MISSING_BIN_BUFFER",
            "Missing external glTF buffer '$uri'. Select the .bin file alongside the .gltf or use a self-contained .glb.",
          )
          ByteArray(0)
        }
        else -> ByteArray(0)
      }
    }

    val bufferViews = root.optArray("bufferViews")?.items.orEmpty().mapNotNull { it as? JsonObject }
    val accessors = root.optArray("accessors")?.items.orEmpty().mapNotNull { it as? JsonObject }

    // Load images & textures
    val imagesJson = root.optArray("images")?.items.orEmpty().mapNotNull { it as? JsonObject }
    val texturesJson = root.optArray("textures")?.items.orEmpty().mapNotNull { it as? JsonObject }
    val loadedTextures = mutableListOf<TextureAsset>()
    val imageIndexToTexture = mutableMapOf<Int, TextureAsset>()

    imagesJson.forEachIndexed { imgIdx, imgObj ->
      val imgName = imgObj.optString("name")?.takeIf { it.isNotBlank() } ?: "texture_$imgIdx"
      val uri = imgObj.optString("uri")
      val bvIdx = imgObj.optInt("bufferView")
      val rawImageBytes: ByteArray? = when {
        bvIdx != null -> readBufferViewBytes(bvIdx, bufferViews, buffers)
        uri != null && uri.startsWith("data:") -> decodeDataUri(uri)
        uri != null -> resourceResolver.resolve(uri)
        else -> null
      }
      if (rawImageBytes == null) {
        diagnostics += ImportDiagnostic(
          ValidationSeverity.WARNING,
          "MISSING_TEXTURE",
          "Texture '$imgName' could not be resolved (${uri ?: "embedded"}).",
        )
      } else {
        val decoded = PngCodec.decodeRgba(rawImageBytes) ?: fallbackImageDecoder.decode(rawImageBytes, imgName)
        if (decoded != null) {
          val tex = TextureAsset(
            id = "tex_$imgIdx",
            name = imgName,
            width = decoded.width,
            height = decoded.height,
            argbPixels = decoded.argbPixels,
            sourceRelativePath = uri,
            hasTransparency = decoded.hasTransparency,
          )
          loadedTextures += tex
          imageIndexToTexture[imgIdx] = tex
        } else {
          diagnostics += ImportDiagnostic(
            ValidationSeverity.WARNING,
            "UNSUPPORTED_IMAGE",
            "Image '$imgName' format could not be decoded.",
          )
        }
      }
    }

    // Load materials
    val materialsJson = root.optArray("materials")?.items.orEmpty().mapNotNull { it as? JsonObject }
    val materials = materialsJson.mapIndexed { matIdx, matObj ->
      val pbr = matObj.optObject("pbrMetallicRoughness")
      val factorArr = pbr?.optArray("baseColorFactor")?.items
      val baseArgb = if (factorArr != null && factorArr.size >= 3) {
        val r = (((factorArr[0] as? JsonNumber)?.value ?: 1.0) * 255.0).roundToInt().coerceIn(0, 255)
        val g = (((factorArr[1] as? JsonNumber)?.value ?: 1.0) * 255.0).roundToInt().coerceIn(0, 255)
        val b = (((factorArr[2] as? JsonNumber)?.value ?: 1.0) * 255.0).roundToInt().coerceIn(0, 255)
        val a = if (factorArr.size >= 4) (((factorArr[3] as? JsonNumber)?.value ?: 1.0) * 255.0).roundToInt().coerceIn(0, 255) else 255
        (a shl 24) or (r shl 16) or (g shl 8) or b
      } else {
        0xFFD9DFF2.toInt()
      }
      val texIndex = pbr?.optObject("baseColorTexture")?.optInt("index")
      val imgIndex = texIndex?.let { texturesJson.getOrNull(it)?.optInt("source") }
      val texId = imgIndex?.let { imageIndexToTexture[it]?.id }
      MaterialAsset(
        id = "mat_$matIdx",
        name = matObj.optString("name")?.takeIf { it.isNotBlank() } ?: "material_$matIdx",
        baseColorArgb = baseArgb,
        textureId = texId,
        alphaMode = matObj.optString("alphaMode") ?: "OPAQUE",
        doubleSided = matObj.optBool("doubleSided") ?: false,
      )
    }.ifEmpty {
      listOf(MaterialAsset(id = "mat_default", name = "Default Material"))
    }

    // Parse nodes & skins
    val nodesJson = root.optArray("nodes")?.items.orEmpty().mapNotNull { it as? JsonObject }
    val meshesJson = root.optArray("meshes")?.items.orEmpty().mapNotNull { it as? JsonObject }
    val skinsJson = root.optArray("skins")?.items.orEmpty().mapNotNull { it as? JsonObject }

    // Build parent index map for nodes
    val nodeParent = IntArray(nodesJson.size) { -1 }
    nodesJson.forEachIndexed { idx, obj ->
      obj.optArray("children")?.items?.forEach { childVal ->
        val childIdx = (childVal as? JsonNumber)?.value?.toInt() ?: -1
        if (childIdx in nodesJson.indices) nodeParent[childIdx] = idx
      }
    }

    fun localMatrix(nodeObj: JsonObject): Mat4 {
      val matrixArr = nodeObj.optArray("matrix")?.items
      if (matrixArr != null && matrixArr.size == 16) {
        val floats = FloatArray(16) { i -> ((matrixArr[i] as? JsonNumber)?.value ?: 0.0).toFloat() }
        return Mat4(floats)
      }
      val tArr = nodeObj.optArray("translation")?.items
      val rArr = nodeObj.optArray("rotation")?.items
      val sArr = nodeObj.optArray("scale")?.items
      val t = if (tArr != null && tArr.size >= 3) Vec3(num(tArr[0]), num(tArr[1]), num(tArr[2])) else Vec3.ZERO
      val r = if (rArr != null && rArr.size >= 4) Quat(num(rArr[0]), num(rArr[1]), num(rArr[2]), num(rArr[3])) else Quat.IDENTITY
      val s = if (sArr != null && sArr.size >= 3) Vec3(num(sArr[0]), num(sArr[1]), num(sArr[2])) else Vec3.ONE
      return Mat4.trs(t, r, s)
    }

    val worldTransforms = Array(nodesJson.size) { Mat4.identity() }
    val computed = BooleanArray(nodesJson.size)
    fun worldMatrix(idx: Int): Mat4 {
      if (idx !in nodesJson.indices) return Mat4.identity()
      if (computed[idx]) return worldTransforms[idx]
      val local = localMatrix(nodesJson[idx])
      val parentIdx = nodeParent[idx]
      val wm = if (parentIdx >= 0) worldMatrix(parentIdx) * local else local
      worldTransforms[idx] = wm
      computed[idx] = true
      return wm
    }
    for (i in nodesJson.indices) worldMatrix(i)

    // Extract bones from skin joints if present
    val bones = mutableListOf<Bone>()
    val jointNodeToBoneId = mutableMapOf<Int, String>()
    if (skinsJson.isNotEmpty()) {
      val skin = skinsJson.first()
      val joints = skin.optArray("joints")?.items.orEmpty().mapNotNull { (it as? JsonNumber)?.value?.toInt() }
      joints.forEachIndexed { jIdx, nodeIdx ->
        val nodeName = nodesJson.getOrNull(nodeIdx)?.optString("name")?.takeIf { it.isNotBlank() } ?: "bone_$jIdx"
        val boneId = "bone_$jIdx"
        jointNodeToBoneId[nodeIdx] = boneId
        val pivot = worldMatrix(nodeIdx).transformPoint(Vec3.ZERO)
        bones += Bone(
          id = boneId,
          name = nodeName,
          parentId = null, // wired below
          pivot = pivot,
          targetBedrockBone = guessBedrockBoneType(nodeName),
          sourceArmatureBone = nodeName,
        )
      }
      // Wire parents
      for (i in bones.indices) {
        val jointNode = joints[i]
        var p = nodeParent[jointNode]
        while (p >= 0 && p !in jointNodeToBoneId) {
          p = nodeParent[p]
        }
        if (p >= 0) {
          bones[i] = bones[i].copy(parentId = jointNodeToBoneId[p])
        }
      }
    }

    // Build mesh parts by traversing scene nodes with meshes (or fallback to all meshes)
    val parts = mutableListOf<MeshPart>()
    val sceneNodes = mutableListOf<SceneNode>()
    val seenNames = mutableSetOf<String>()

    fun processMesh(meshIdx: Int, nodeIdx: Int?, worldMat: Mat4, nodeName: String) {
      val meshObj = meshesJson.getOrNull(meshIdx) ?: return
      val baseName = meshObj.optString("name")?.takeIf { it.isNotBlank() } ?: nodeName
      val prims = meshObj.optArray("primitives")?.items.orEmpty().mapNotNull { it as? JsonObject }
      val partIdsForNode = mutableListOf<String>()

      prims.forEachIndexed { pIdx, prim ->
        val mode = prim.optInt("mode") ?: 4
        if (mode != 4) {
          diagnostics += ImportDiagnostic(
            ValidationSeverity.WARNING,
            "NON_TRIANGLE_PRIMITIVE",
            "Mesh '$baseName' primitive $pIdx uses mode $mode (only triangle meshes are imported).",
          )
          return@forEachIndexed
        }
        val attrs = prim.optObject("attributes") ?: return@forEachIndexed
        val posAccIdx = attrs.optInt("POSITION") ?: return@forEachIndexed
        val positions = readVec3Accessor(posAccIdx, accessors, bufferViews, buffers)
        if (positions.isEmpty()) return@forEachIndexed

        val normals = attrs.optInt("NORMAL")?.let { readVec3Accessor(it, accessors, bufferViews, buffers) }
        val uvs = attrs.optInt("TEXCOORD_0")?.let { readVec2Accessor(it, accessors, bufferViews, buffers) }
        val joints0 = attrs.optInt("JOINTS_0")?.let { readVec4IntAccessor(it, accessors, bufferViews, buffers) }
        val weights0 = attrs.optInt("WEIGHTS_0")?.let { readVec4FloatAccessor(it, accessors, bufferViews, buffers) }

        val indices = prim.optInt("indices")?.let { readScalarIntAccessor(it, accessors, bufferViews, buffers) }
          ?: (0 until positions.size).toList()

        val vertices = positions.mapIndexed { vIdx, p ->
          val wp = worldMat.transformPoint(p)
          val wn = normals?.getOrNull(vIdx)?.let { worldMat.transformDirection(it) } ?: Vec3(0f, 1f, 0f)
          val uv = uvs?.getOrNull(vIdx) ?: Vec2(0f, 0f)
          val sw = if (joints0 != null && weights0 != null && vIdx < joints0.size && vIdx < weights0.size) {
            val j = joints0[vIdx]
            val w = weights0[vIdx]
            (0 until 4).mapNotNull { k ->
              if (w[k] > 0.01f) SkinWeight(j[k], w[k]) else null
            }
          } else {
            emptyList()
          }
          Vertex(position = wp, normal = wn, uv = uv, skinWeights = sw)
        }.toMutableList()

        val triangles = mutableListOf<Triangle>()
        val matIdx = prim.optInt("material") ?: 0
        var i = 0
        while (i + 2 < indices.size) {
          val i0 = indices[i]
          val i1 = indices[i + 1]
          val i2 = indices[i + 2]
          if (i0 in vertices.indices && i1 in vertices.indices && i2 in vertices.indices) {
            triangles += Triangle(i0, i1, i2, matIdx)
          }
          i += 3
        }

        if (normals == null) {
          recomputeFlatNormals(vertices, triangles)
        }

        var uniqueName = if (prims.size > 1) "${baseName}_$pIdx" else baseName
        if (!seenNames.add(uniqueName)) {
          diagnostics += ImportDiagnostic(
            ValidationSeverity.WARNING,
            "DUPLICATE_PART_NAME",
            "Duplicate mesh name '$uniqueName' renamed automatically.",
          )
          uniqueName = "${uniqueName}_${parts.size}"
          seenNames.add(uniqueName)
        }

        val partId = "part_${parts.size}"
        partIdsForNode += partId
        parts += MeshPart(
          id = partId,
          name = uniqueName,
          vertices = vertices,
          triangles = triangles,
          materialId = materials.getOrNull(matIdx)?.id ?: materials.first().id,
          sourceNodeName = nodeName,
          previewTintArgb = PART_PALETTE[parts.size % PART_PALETTE.size],
        )
      }

      if (nodeIdx != null) {
        sceneNodes += SceneNode(
          id = "node_$nodeIdx",
          name = nodeName,
          parentId = if (nodeParent[nodeIdx] >= 0) "node_${nodeParent[nodeIdx]}" else null,
          localTransform = localMatrix(nodesJson[nodeIdx]),
          meshPartIds = partIdsForNode,
          boneId = jointNodeToBoneId[nodeIdx],
        )
      }
    }

    if (nodesJson.isNotEmpty()) {
      nodesJson.forEachIndexed { nodeIdx, nodeObj ->
        val nName = nodeObj.optString("name")?.takeIf { it.isNotBlank() } ?: "node_$nodeIdx"
        val meshIdx = nodeObj.optInt("mesh")
        if (meshIdx != null) {
          processMesh(meshIdx, nodeIdx, worldMatrix(nodeIdx), nName)
        } else {
          sceneNodes += SceneNode(
            id = "node_$nodeIdx",
            name = nName,
            parentId = if (nodeParent[nodeIdx] >= 0) "node_${nodeParent[nodeIdx]}" else null,
            localTransform = localMatrix(nodeObj),
            boneId = jointNodeToBoneId[nodeIdx],
          )
        }
      }
    } else {
      meshesJson.forEachIndexed { meshIdx, _ ->
        processMesh(meshIdx, null, Mat4.identity(), "mesh_$meshIdx")
      }
    }

    if (parts.isEmpty()) {
      throw IllegalArgumentException("No valid triangle mesh geometry found in $fileName")
    }

    val totalTris = parts.sumOf { it.triangles.size }
    if (totalTris > 40_000) {
      diagnostics += ImportDiagnostic(
        ValidationSeverity.WARNING,
        "HIGH_TRIANGLE_COUNT",
        "Model contains $totalTris triangles. Use Standard/3D or Enhanced/4D voxelization to keep mobile Bedrock performance safe.",
      )
    }
    val hasWeights = parts.any { it.hasSkinWeights }
    if (hasWeights) {
      diagnostics += ImportDiagnostic(
        ValidationSeverity.WARNING,
        "SKIN_WEIGHTS_DETECTED",
        "Source model uses smooth skin weights. Bedrock cube bones are rigid; weighted vertices will be grouped to their dominant bone.",
      )
    }

    // Parse glTF animations if present
    val animationsJson = root.optArray("animations")?.items.orEmpty().mapNotNull { it as? JsonObject }
    val importedClips = mutableListOf<CustomAnimationClip>()
    animationsJson.forEachIndexed { animIdx, animObj ->
      val animName = animObj.optString("name")?.takeIf { it.isNotBlank() } ?: "glTF Animation ${animIdx + 1}"
      val samplers = animObj.optArray("samplers")?.items.orEmpty().mapNotNull { it as? JsonObject }
      val channels = animObj.optArray("channels")?.items.orEmpty().mapNotNull { it as? JsonObject }
      val boneFrames = linkedMapOf<String, MutableMap<Float, Pair<Vec3?, Vec3?>>>() // boneId -> time -> (rotDeg, posOff)
      var maxTime = 0.5f

      for (ch in channels) {
        val samplerIdx = ch.optInt("sampler") ?: continue
        val sampler = samplers.getOrNull(samplerIdx) ?: continue
        val target = ch.optObject("target") ?: continue
        val targetNode = target.optInt("node") ?: continue
        val path = target.optString("path") ?: continue
        val nObj = nodesJson.getOrNull(targetNode)
        val nName = nObj?.optString("name")?.takeIf { it.isNotBlank() } ?: "node_$targetNode"
        val targetBoneId = jointNodeToBoneId[targetNode]
          ?: bones.firstOrNull { it.name == nName }?.id
          ?: run {
            val newBoneId = "bone_node_$targetNode"
            val pivot = worldMatrix(targetNode).transformPoint(Vec3.ZERO)
            bones += Bone(
              id = newBoneId,
              name = nName,
              parentId = null,
              pivot = pivot,
              targetBedrockBone = guessBedrockBoneType(nName),
              sourceArmatureBone = nName,
            )
            jointNodeToBoneId[targetNode] = newBoneId
            for (pIdx in parts.indices) {
              if (parts[pIdx].assignedBoneId == null && parts[pIdx].sourceNodeName == nName) {
                parts[pIdx] = parts[pIdx].copy(assignedBoneId = newBoneId)
              }
            }
            newBoneId
          }

        val inputAcc = sampler.optInt("input") ?: continue
        val outputAcc = sampler.optInt("output") ?: continue
        val times = readScalarFloatAccessor(inputAcc, accessors, bufferViews, buffers)
        if (times.isEmpty()) continue

        val mapForBone = boneFrames.getOrPut(targetBoneId) { linkedMapOf() }
        when (path) {
          "rotation" -> {
            val quats = readVec4FloatAccessor(outputAcc, accessors, bufferViews, buffers)
            val count = minOf(times.size, quats.size)
            for (k in 0 until count) {
              val t = times[k].coerceAtLeast(0f)
              if (t > maxTime) maxTime = t
              val q = quats[k]
              val euler = quatToEulerDegrees(q[0], q[1], q[2], q[3])
              val prev = mapForBone[t]
              mapForBone[t] = euler to prev?.second
            }
          }
          "translation" -> {
            val vecs = readVec3Accessor(outputAcc, accessors, bufferViews, buffers)
            val count = minOf(times.size, vecs.size)
            for (k in 0 until count) {
              val t = times[k].coerceAtLeast(0f)
              if (t > maxTime) maxTime = t
              val prev = mapForBone[t]
              mapForBone[t] = prev?.first to vecs[k]
            }
          }
        }
      }

      val tracks = boneFrames.map { (boneId, frameMap) ->
        val kfs = frameMap.entries.sortedBy { it.key }.map { (t, pair) ->
          BoneKeyframe(
            timeSec = t,
            rotationDeg = pair.first ?: Vec3.ZERO,
            positionOffset = pair.second ?: Vec3.ZERO,
          )
        }
        BoneAnimationTrack(
          boneId = boneId,
          preset = MotionPreset.STATIC,
          keyframes = kfs,
        )
      }
      if (tracks.isNotEmpty()) {
        importedClips += CustomAnimationClip(
          id = "gltf_anim_${animIdx}_${UUID.randomUUID().toString().take(6)}",
          name = animName,
          loop = true,
          lengthSec = maxTime.coerceIn(0.25f, 30f),
          tracks = tracks,
        )
      }
    }

    if (importedClips.isNotEmpty()) {
      diagnostics += ImportDiagnostic(
        ValidationSeverity.PASS,
        "GLTF_ANIMATIONS_IMPORTED",
        "Imported ${importedClips.size} skeletal animation clip(s) from ${if (isGlb) "GLB" else "glTF"}.",
      )
    }

    val report = ImportReport(
      sourceFormat = format,
      fileName = fileName,
      partCount = parts.size,
      triangleCount = totalTris,
      vertexCount = parts.sumOf { it.vertices.size },
      materialCount = materials.size,
      textureCount = loadedTextures.size,
      boneCount = bones.size,
      hasSkinWeights = hasWeights,
      diagnostics = diagnostics,
    )

    val model = ModelAsset(
      id = UUID.randomUUID().toString(),
      name = fileName.substringBeforeLast('.'),
      sourceFormat = format,
      sourceFileName = fileName,
      parts = parts,
      materials = materials,
      textures = loadedTextures,
      bones = bones,
      nodes = sceneNodes,
      importReport = report,
    )
    return GlbImportResult(model, importedClips)
  }

  internal fun guessBedrockBoneType(name: String): BedrockBoneType {
    val n = name.lowercase()
    return when {
      "root" in n || "pelvis" in n || "hips" in n -> BedrockBoneType.ROOT
      "head" in n || "neck" in n || "skull" in n -> BedrockBoneType.HEAD
      ("left" in n || n.endsWith("_l") || ".l" in n) && ("arm" in n || "hand" in n || "shoulder" in n || "forearm" in n) -> BedrockBoneType.LEFT_ARM
      ("right" in n || n.endsWith("_r") || ".r" in n) && ("arm" in n || "hand" in n || "shoulder" in n || "forearm" in n) -> BedrockBoneType.RIGHT_ARM
      ("left" in n || n.endsWith("_l") || ".l" in n) && ("leg" in n || "foot" in n || "thigh" in n || "calf" in n || "shin" in n) -> BedrockBoneType.LEFT_LEG
      ("right" in n || n.endsWith("_r") || ".r" in n) && ("leg" in n || "foot" in n || "thigh" in n || "calf" in n || "shin" in n) -> BedrockBoneType.RIGHT_LEG
      "torso" in n || "spine" in n || "chest" in n || "body" in n || "upper" in n -> BedrockBoneType.BODY
      else -> BedrockBoneType.ACCESSORY
    }
  }

  private fun num(v: Any?): Float = ((v as? JsonNumber)?.value ?: 0.0).toFloat()

  private fun decodeDataUri(uri: String): ByteArray {
    val comma = uri.indexOf(',')
    if (comma < 0) return ByteArray(0)
    val payload = uri.substring(comma + 1)
    return Base64.getDecoder().decode(payload)
  }

  private fun readBufferViewBytes(
    bvIndex: Int,
    bufferViews: List<JsonObject>,
    buffers: List<ByteArray>,
  ): ByteArray? {
    val bv = bufferViews.getOrNull(bvIndex) ?: return null
    val bufIdx = bv.optInt("buffer") ?: 0
    val buf = buffers.getOrNull(bufIdx) ?: return null
    val offset = bv.optInt("byteOffset") ?: 0
    val len = bv.optInt("byteLength") ?: 0
    if (offset < 0 || len <= 0 || offset + len > buf.size) return null
    return buf.copyOfRange(offset, offset + len)
  }

  private data class AccessorReader(
    val buffer: ByteArray,
    val startOffset: Int,
    val stride: Int,
    val count: Int,
    val componentType: Int,
    val normalized: Boolean,
  ) {
    fun readComponentAsFloat(elemIdx: Int, compIdx: Int): Float {
      val compSize = componentByteSize(componentType)
      val off = startOffset + elemIdx * stride + compIdx * compSize
      if (off + compSize > buffer.size) return 0f
      val bb = ByteBuffer.wrap(buffer, off, compSize).order(ByteOrder.LITTLE_ENDIAN)
      return when (componentType) {
        5126 -> bb.float
        5120 -> if (normalized) (bb.get() / 127f).coerceIn(-1f, 1f) else bb.get().toFloat()
        5121 -> {
          val v = bb.get().toInt() and 0xFF
          if (normalized) v / 255f else v.toFloat()
        }
        5122 -> if (normalized) (bb.short / 32767f).coerceIn(-1f, 1f) else bb.short.toFloat()
        5123 -> {
          val v = bb.short.toInt() and 0xFFFF
          if (normalized) v / 65535f else v.toFloat()
        }
        5125 -> (bb.int.toLong() and 0xFFFFFFFFL).toFloat()
        else -> 0f
      }
    }

    fun readComponentAsInt(elemIdx: Int, compIdx: Int): Int {
      val compSize = componentByteSize(componentType)
      val off = startOffset + elemIdx * stride + compIdx * compSize
      if (off + compSize > buffer.size) return 0
      val bb = ByteBuffer.wrap(buffer, off, compSize).order(ByteOrder.LITTLE_ENDIAN)
      return when (componentType) {
        5120 -> bb.get().toInt()
        5121 -> bb.get().toInt() and 0xFF
        5122 -> bb.short.toInt()
        5123 -> bb.short.toInt() and 0xFFFF
        5125 -> bb.int
        5126 -> bb.float.toInt()
        else -> 0
      }
    }
  }

  private fun componentByteSize(componentType: Int): Int =
    when (componentType) {
      5120, 5121 -> 1
      5122, 5123 -> 2
      5125, 5126 -> 4
      else -> 4
    }

  private fun componentCount(type: String): Int =
    when (type) {
      "SCALAR" -> 1
      "VEC2" -> 2
      "VEC3" -> 3
      "VEC4" -> 4
      "MAT2" -> 4
      "MAT3" -> 9
      "MAT4" -> 16
      else -> 1
    }

  private fun openAccessor(
    accIndex: Int,
    accessors: List<JsonObject>,
    bufferViews: List<JsonObject>,
    buffers: List<ByteArray>,
  ): AccessorReader? {
    val acc = accessors.getOrNull(accIndex) ?: return null
    val bvIdx = acc.optInt("bufferView") ?: return null
    val bv = bufferViews.getOrNull(bvIdx) ?: return null
    val bufIdx = bv.optInt("buffer") ?: 0
    val buf = buffers.getOrNull(bufIdx) ?: return null
    val count = acc.optInt("count") ?: 0
    val compType = acc.optInt("componentType") ?: 5126
    val type = acc.optString("type") ?: "SCALAR"
    val normalized = acc.optBool("normalized") ?: false
    val bvOffset = bv.optInt("byteOffset") ?: 0
    val accOffset = acc.optInt("byteOffset") ?: 0
    val naturalStride = componentCount(type) * componentByteSize(compType)
    val stride = bv.optInt("byteStride") ?: naturalStride
    return AccessorReader(buf, bvOffset + accOffset, stride, count, compType, normalized)
  }

  private fun readVec3Accessor(
    accIndex: Int,
    accessors: List<JsonObject>,
    bufferViews: List<JsonObject>,
    buffers: List<ByteArray>,
  ): List<Vec3> {
    val r = openAccessor(accIndex, accessors, bufferViews, buffers) ?: return emptyList()
    return List(r.count) { i ->
      Vec3(r.readComponentAsFloat(i, 0), r.readComponentAsFloat(i, 1), r.readComponentAsFloat(i, 2))
    }
  }

  private fun readVec2Accessor(
    accIndex: Int,
    accessors: List<JsonObject>,
    bufferViews: List<JsonObject>,
    buffers: List<ByteArray>,
  ): List<Vec2> {
    val r = openAccessor(accIndex, accessors, bufferViews, buffers) ?: return emptyList()
    return List(r.count) { i ->
      Vec2(r.readComponentAsFloat(i, 0), r.readComponentAsFloat(i, 1))
    }
  }

  private fun readVec4IntAccessor(
    accIndex: Int,
    accessors: List<JsonObject>,
    bufferViews: List<JsonObject>,
    buffers: List<ByteArray>,
  ): List<IntArray> {
    val r = openAccessor(accIndex, accessors, bufferViews, buffers) ?: return emptyList()
    return List(r.count) { i ->
      intArrayOf(
        r.readComponentAsInt(i, 0),
        r.readComponentAsInt(i, 1),
        r.readComponentAsInt(i, 2),
        r.readComponentAsInt(i, 3),
      )
    }
  }

  private fun readVec4FloatAccessor(
    accIndex: Int,
    accessors: List<JsonObject>,
    bufferViews: List<JsonObject>,
    buffers: List<ByteArray>,
  ): List<FloatArray> {
    val r = openAccessor(accIndex, accessors, bufferViews, buffers) ?: return emptyList()
    return List(r.count) { i ->
      floatArrayOf(
        r.readComponentAsFloat(i, 0),
        r.readComponentAsFloat(i, 1),
        r.readComponentAsFloat(i, 2),
        r.readComponentAsFloat(i, 3),
      )
    }
  }

  private fun readScalarIntAccessor(
    accIndex: Int,
    accessors: List<JsonObject>,
    bufferViews: List<JsonObject>,
    buffers: List<ByteArray>,
  ): List<Int> {
    val r = openAccessor(accIndex, accessors, bufferViews, buffers) ?: return emptyList()
    return List(r.count) { i -> r.readComponentAsInt(i, 0) }
  }

  private fun readScalarFloatAccessor(
    accIndex: Int,
    accessors: List<JsonObject>,
    bufferViews: List<JsonObject>,
    buffers: List<ByteArray>,
  ): List<Float> {
    val r = openAccessor(accIndex, accessors, bufferViews, buffers) ?: return emptyList()
    return List(r.count) { i -> r.readComponentAsFloat(i, 0) }
  }

  private fun quatToEulerDegrees(x: Float, y: Float, z: Float, w: Float): Vec3 {
    val sinrCosp = 2f * (w * x + y * z)
    val cosrCosp = 1f - 2f * (x * x + y * y)
    val rx = Math.toDegrees(atan2(sinrCosp.toDouble(), cosrCosp.toDouble())).toFloat()

    val sinp = (2f * (w * y - z * x)).coerceIn(-1f, 1f)
    val ry = Math.toDegrees(asin(sinp.toDouble())).toFloat()

    val sinyCosp = 2f * (w * z + x * y)
    val cosyCosp = 1f - 2f * (y * y + z * z)
    val rz = Math.toDegrees(atan2(sinyCosp.toDouble(), cosyCosp.toDouble())).toFloat()
    return Vec3(rx, ry, rz)
  }
}

internal fun recomputeFlatNormals(vertices: MutableList<Vertex>, triangles: List<Triangle>) {
  val accum = Array(vertices.size) { Vec3.ZERO }
  for (tri in triangles) {
    val p0 = vertices[tri.i0].position
    val p1 = vertices[tri.i1].position
    val p2 = vertices[tri.i2].position
    val fn = (p1 - p0).cross(p2 - p0)
    accum[tri.i0] = accum[tri.i0] + fn
    accum[tri.i1] = accum[tri.i1] + fn
    accum[tri.i2] = accum[tri.i2] + fn
  }
  for (i in vertices.indices) {
    val n = accum[i].normalized()
    vertices[i] = vertices[i].copy(normal = n)
  }
}
