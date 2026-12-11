package com.mineskin4d.core.importer

import com.mineskin4d.core.model.ImportDiagnostic
import com.mineskin4d.core.model.ImportReport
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
import com.mineskin4d.core.texture.PngCodec
import java.util.UUID
import kotlin.math.roundToInt

object ObjMtlImporter {
  private val PART_PALETTE = intArrayOf(
    0xFF9D6CFF.toInt(),
    0xFF38BDF8.toInt(),
    0xFFA3E635.toInt(),
    0xFFE056FD.toInt(),
    0xFFFBBF24.toInt(),
  )

  fun importBytes(
    fileName: String,
    objBytes: ByteArray,
    resourceResolver: ExternalResourceResolver = ExternalResourceResolver { null },
    fallbackImageDecoder: ImageBytesDecoder = ImageBytesDecoder { raw, _ -> PngCodec.decodeRgba(raw) },
    companionTextures: List<Pair<String, ByteArray>> = emptyList(),
  ): ModelAsset {
    val diagnostics = mutableListOf<ImportDiagnostic>()
    val text = String(objBytes, Charsets.UTF_8)

    val positions = mutableListOf<Vec3>()
    val texCoords = mutableListOf<Vec2>()
    val normals = mutableListOf<Vec3>()

    val materialsByName = linkedMapOf<String, MaterialAsset>()
    val textures = mutableListOf<TextureAsset>()
    val texturePathToId = mutableMapOf<String, String>()

    fun decodeAndRegisterTexture(texName: String, texBytes: ByteArray, sourceRef: String?): String? {
      val key = (sourceRef ?: texName).lowercase()
      texturePathToId[key]?.let { return it }
      val decoded = PngCodec.decodeRgba(texBytes) ?: fallbackImageDecoder.decode(texBytes, texName) ?: return null
      val id = "tex_${textures.size}"
      textures += TextureAsset(
        id = id,
        name = texName.substringAfterLast('/').substringAfterLast('\\'),
        width = decoded.width,
        height = decoded.height,
        argbPixels = decoded.argbPixels,
        sourceRelativePath = sourceRef ?: texName,
        hasTransparency = decoded.hasTransparency,
      )
      texturePathToId[key] = id
      return id
    }

    fun loadMtl(rawMtlRef: String) {
      val mtlPath = rawMtlRef.trim().trim('"', '\'')
      val mtlBytes = resourceResolver.resolve(mtlPath)
        ?: resourceResolver.resolve(mtlPath.substringAfterLast('/').substringAfterLast('\\'))
      if (mtlBytes == null) {
        diagnostics += ImportDiagnostic(
          ValidationSeverity.WARNING,
          "MISSING_MTL",
          "OBJ references material library '$mtlPath' which was not selected.",
          "Companion PNG/JPG textures will still be linked if available, or you can upload a texture in the Studio Texture tab.",
        )
        return
      }
      var currentMatName: String? = null
      var currentArgb = 0xFFD9DFF2.toInt()
      var currentAlpha = 255
      var currentTexId: String? = null
      var currentAlphaMode = "OPAQUE"

      fun commitMat() {
        val name = currentMatName ?: return
        val rgb = currentArgb and 0x00FFFFFF
        materialsByName[name] = MaterialAsset(
          id = "mat_${materialsByName.size}",
          name = name,
          baseColorArgb = (currentAlpha shl 24) or rgb,
          textureId = currentTexId,
          alphaMode = currentAlphaMode,
        )
      }

      String(mtlBytes, Charsets.UTF_8).lineSequence().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return@forEach
        val tokens = line.split(Regex("\\s+"))
        when (tokens[0]) {
          "newmtl" -> {
            commitMat()
            currentMatName = tokens.drop(1).joinToString(" ").ifBlank { "material_${materialsByName.size}" }
            currentArgb = 0xFFD9DFF2.toInt()
            currentAlpha = 255
            currentTexId = null
            currentAlphaMode = "OPAQUE"
          }
          "Kd" -> if (tokens.size >= 4) {
            val r = ((tokens[1].toFloatOrNull() ?: 0.8f) * 255f).roundToInt().coerceIn(0, 255)
            val g = ((tokens[2].toFloatOrNull() ?: 0.8f) * 255f).roundToInt().coerceIn(0, 255)
            val b = ((tokens[3].toFloatOrNull() ?: 0.8f) * 255f).roundToInt().coerceIn(0, 255)
            currentArgb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
          }
          "d" -> if (tokens.size >= 2) {
            val d = tokens[1].toFloatOrNull() ?: 1f
            currentAlpha = (d * 255f).roundToInt().coerceIn(0, 255)
            if (d < 0.99f) currentAlphaMode = "BLEND"
          }
          "Tr" -> if (tokens.size >= 2) {
            val tr = tokens[1].toFloatOrNull() ?: 0f
            currentAlpha = ((1f - tr) * 255f).roundToInt().coerceIn(0, 255)
            if (tr > 0.01f) currentAlphaMode = "BLEND"
          }
          "map_Kd", "map_kd", "map_Ka" -> if (tokens.size >= 2) {
            val texRef = extractMtlTexturePath(tokens.drop(1))
            if (texRef.isNotBlank()) {
              val existingId = texturePathToId[texRef.lowercase()]
              if (existingId != null) {
                currentTexId = existingId
              } else {
                val baseName = texRef.substringAfterLast('/').substringAfterLast('\\')
                val texBytes = resourceResolver.resolve(texRef)
                  ?: resourceResolver.resolve(baseName)
                  ?: companionTextures.firstOrNull { (cn, _) ->
                    val cBase = cn.substringAfterLast('/').substringAfterLast('\\')
                    cBase.equals(baseName, ignoreCase = true) ||
                      cBase.substringBeforeLast('.').equals(baseName.substringBeforeLast('.'), ignoreCase = true)
                  }?.second
                if (texBytes == null) {
                  diagnostics += ImportDiagnostic(
                    ValidationSeverity.WARNING,
                    "MISSING_OBJ_TEXTURE",
                    "This OBJ references a texture file ('$texRef') that was not selected. You can attach it in the Studio Texture tab.",
                  )
                } else {
                  val registeredId = decodeAndRegisterTexture(baseName, texBytes, texRef)
                  if (registeredId != null) {
                    currentTexId = registeredId
                    if (textures.lastOrNull()?.hasTransparency == true) currentAlphaMode = "MASK"
                  }
                }
              }
            }
          }
        }
      }
      commitMat()
    }

    data class GroupBucket(
      val name: String,
      val materialName: String,
      val vertices: MutableList<Vertex> = mutableListOf(),
      val triangles: MutableList<Triangle> = mutableListOf(),
      val vertexCache: MutableMap<Triple<Int, Int, Int>, Int> = mutableMapOf(),
    )

    val buckets = linkedMapOf<String, GroupBucket>()
    var currentObject = fileName.substringBeforeLast('.')
    var currentMaterial = "default"
    var missingNormalSeen = false

    fun currentBucket(): GroupBucket {
      val key = "${currentObject}__${currentMaterial}"
      return buckets.getOrPut(key) {
        val display = if (currentMaterial == "default") currentObject else "${currentObject}_$currentMaterial"
        GroupBucket(name = display, materialName = currentMaterial)
      }
    }

    fun resolveIdx(raw: Int, size: Int): Int = if (raw > 0) raw - 1 else size + raw

    text.lineSequence().forEach { rawLine ->
      val line = rawLine.trim()
      if (line.isEmpty() || line.startsWith("#")) return@forEach
      val tokens = line.split(Regex("\\s+"))
      when (tokens[0]) {
        "mtllib" -> if (tokens.size >= 2) loadMtl(tokens.drop(1).joinToString(" "))
        "o", "g" -> {
          val next = tokens.drop(1).joinToString("_").ifBlank { currentObject }
          currentObject = next
        }
        "usemtl" -> {
          currentMaterial = tokens.drop(1).joinToString(" ").ifBlank { "default" }
        }
        "v" -> if (tokens.size >= 4) {
          positions += Vec3(
            tokens[1].toFloatOrNull() ?: 0f,
            tokens[2].toFloatOrNull() ?: 0f,
            tokens[3].toFloatOrNull() ?: 0f,
          )
        }
        "vt" -> if (tokens.size >= 3) {
          texCoords += Vec2(
            tokens[1].toFloatOrNull() ?: 0f,
            1f - (tokens[2].toFloatOrNull() ?: 0f), // Convert OBJ bottom-left V to top-left UV
          )
        }
        "vn" -> if (tokens.size >= 4) {
          normals += Vec3(
            tokens[1].toFloatOrNull() ?: 0f,
            tokens[2].toFloatOrNull() ?: 1f,
            tokens[3].toFloatOrNull() ?: 0f,
          ).normalized()
        }
        "f" -> if (tokens.size >= 4) {
          val bucket = currentBucket()
          val faceIndices = mutableListOf<Int>()
          for (tIdx in 1 until tokens.size) {
            val parts = tokens[tIdx].split('/')
            val vRaw = parts.getOrNull(0)?.toIntOrNull() ?: continue
            val vtRaw = parts.getOrNull(1)?.toIntOrNull()
            val vnRaw = parts.getOrNull(2)?.toIntOrNull()

            val vi = resolveIdx(vRaw, positions.size)
            val vti = vtRaw?.let { resolveIdx(it, texCoords.size) } ?: -1
            val vni = vnRaw?.let { resolveIdx(it, normals.size) } ?: -1
            if (vi !in positions.indices) continue
            if (vni !in normals.indices) missingNormalSeen = true

            val key = Triple(vi, vti, vni)
            val vertIdx = bucket.vertexCache.getOrPut(key) {
              val idx = bucket.vertices.size
              bucket.vertices += Vertex(
                position = positions[vi],
                normal = normals.getOrNull(vni) ?: Vec3(0f, 1f, 0f),
                uv = texCoords.getOrNull(vti) ?: Vec2(0f, 0f),
              )
              idx
            }
            faceIndices += vertIdx
          }
          // Fan triangulate polygons
          for (k in 1 until faceIndices.size - 1) {
            bucket.triangles += Triangle(faceIndices[0], faceIndices[k], faceIndices[k + 1], 0)
          }
        }
      }
    }

    if (materialsByName.isEmpty()) {
      materialsByName["default"] = MaterialAsset(id = "mat_default", name = "Default Material")
    } else {
      // Ensure every material referenced by a bucket exists even if usemtl name was missing from .mtl
      for (b in buckets.values) {
        if (b.materialName !in materialsByName) {
          materialsByName[b.materialName] = MaterialAsset(
            id = "mat_${materialsByName.size}",
            name = b.materialName,
          )
        }
      }
    }

    // Companion texture auto-binding fallback: if user picked PNG/JPG alongside OBJ without working MTL links
    if (companionTextures.isNotEmpty()) {
      val registeredCompanions = companionTextures.mapNotNull { (cName, cBytes) ->
        decodeAndRegisterTexture(cName, cBytes, cName)?.let { cName to it }
      }
      if (registeredCompanions.isNotEmpty()) {
        for ((matName, mat) in materialsByName.toMap()) {
          if (mat.textureId == null) {
            val matchedId = registeredCompanions.firstOrNull { (cName, _) ->
              cName.substringBeforeLast('.').contains(matName, ignoreCase = true) ||
                matName.contains(cName.substringBeforeLast('.'), ignoreCase = true)
            }?.second ?: if (registeredCompanions.size == 1) registeredCompanions.first().second else null
            if (matchedId != null) {
              materialsByName[matName] = mat.copy(textureId = matchedId)
            }
          }
        }
      }
    }

    val parts = buckets.values.filter { it.triangles.isNotEmpty() }.mapIndexed { idx, bucket ->
      if (missingNormalSeen) {
        recomputeFlatNormals(bucket.vertices, bucket.triangles)
      }
      val mat = materialsByName[bucket.materialName] ?: materialsByName.values.first()
      MeshPart(
        id = "part_$idx",
        name = bucket.name,
        vertices = bucket.vertices,
        triangles = bucket.triangles,
        materialId = mat.id,
        sourceNodeName = bucket.name,
        previewTintArgb = PART_PALETTE[idx % PART_PALETTE.size],
      )
    }

    if (parts.isEmpty()) {
      throw IllegalArgumentException("No valid mesh faces found in OBJ file $fileName")
    }

    val nodes = parts.mapIndexed { idx, part ->
      SceneNode(
        id = "node_$idx",
        name = part.name,
        meshPartIds = listOf(part.id),
      )
    }

    val report = ImportReport(
      sourceFormat = SourceFormat.OBJ,
      fileName = fileName,
      partCount = parts.size,
      triangleCount = parts.sumOf { it.triangles.size },
      vertexCount = parts.sumOf { it.vertices.size },
      materialCount = materialsByName.size,
      textureCount = textures.size,
      boneCount = 0,
      hasSkinWeights = false,
      diagnostics = diagnostics,
    )

    return ModelAsset(
      id = UUID.randomUUID().toString(),
      name = fileName.substringBeforeLast('.'),
      sourceFormat = SourceFormat.OBJ,
      sourceFileName = fileName,
      parts = parts,
      materials = materialsByName.values.toList(),
      textures = textures,
      bones = emptyList(),
      nodes = nodes,
      importReport = report,
    )
  }

  /** Strips standard MTL map options (-s, -o, -t, -bm, -clamp, -blendu, -blendv, etc.) and quotes. */
  private fun extractMtlTexturePath(args: List<String>): String {
    if (args.isEmpty()) return ""
    var i = 0
    while (i < args.size) {
      val tok = args[i]
      when (tok) {
        "-s", "-o", "-t" -> i += 4 // option + 3 floats (x y z) — skip cautiously if fewer numbers
        "-bm", "-mm" -> i += 2
        "-blendu", "-blendv", "-clamp", "-cc", "-imfchan", "-type" -> i += 2
        else -> {
          return args.subList(i, args.size).joinToString(" ").trim().trim('"', '\'')
        }
      }
    }
    return args.last().trim().trim('"', '\'')
  }
}
