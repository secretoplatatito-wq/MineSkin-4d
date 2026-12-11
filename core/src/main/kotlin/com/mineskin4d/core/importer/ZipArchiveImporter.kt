package com.mineskin4d.core.importer

import com.mineskin4d.core.json.JsonCodec
import com.mineskin4d.core.json.JsonObject
import com.mineskin4d.core.model.CustomAnimationClip
import com.mineskin4d.core.model.ImportDiagnostic
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.ProjectSerializer
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.TextureAsset
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.texture.PngCodec
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

sealed class ZipImportResult {
  data class RestoredProject(
    val project: SkinProject,
    val extractedFiles: Map<String, ByteArray>,
  ) : ZipImportResult()

  data class ImportedModel(
    val model: ModelAsset,
    val extractedAnimations: List<CustomAnimationClip>,
    val extractedFiles: Map<String, ByteArray>,
  ) : ZipImportResult()
}

object ZipArchiveImporter {
  private const val MAX_TOTAL_BYTES = 64 * 1024 * 1024

  fun importBytes(
    archiveName: String,
    zipBytes: ByteArray,
    fallbackImageDecoder: ImageBytesDecoder = ImageBytesDecoder { raw, _ -> PngCodec.decodeRgba(raw) },
  ): ZipImportResult {
    val entries = linkedMapOf<String, ByteArray>()
    var totalRead = 0
    ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val rawPath = entry.name.replace("\\", "/").trimStart('/')
          if (!rawPath.contains("..") && !rawPath.startsWith("__MACOSX/")) {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
              val n = zis.read(buf)
              if (n <= 0) break
              totalRead += n
              if (totalRead > MAX_TOTAL_BYTES) {
                throw IllegalArgumentException("Archive '$archiveName' exceeds 64 MB uncompressed safety limit.")
              }
              out.write(buf, 0, n)
            }
            entries[rawPath] = out.toByteArray()
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    if (entries.isEmpty()) {
      throw IllegalArgumentException("Archive '$archiveName' contains no readable files.")
    }

    // 1. Check for full restorable MineSkin project.json
    val projectJsonEntry = entries.entries.firstOrNull { (path, _) ->
      path.equals("project.json", ignoreCase = true) || path.endsWith("/project.json", ignoreCase = true)
    }
    if (projectJsonEntry != null) {
      val parsedProject = runCatching {
        val text = String(projectJsonEntry.value, Charsets.UTF_8)
        val obj = JsonCodec.parse(text) as? JsonObject
        if (obj != null && obj.optObject("model") != null && obj.optString("id") != null) {
          ProjectSerializer.fromJson(text)
        } else null
      }.getOrNull()
      if (parsedProject != null) {
        return ZipImportResult.RestoredProject(parsedProject, entries)
      }
    }

    // Build path + basename resolver across extracted archive entries
    val resolver = ExternalResourceResolver { relUri ->
      val normalized = relUri.replace("\\", "/").trimStart('/')
      val base = normalized.substringAfterLast('/')
      entries[normalized]
        ?: entries.entries.firstOrNull { it.key.equals(normalized, ignoreCase = true) }?.value
        ?: entries.entries.firstOrNull { it.key.endsWith("/$normalized", ignoreCase = true) }?.value
        ?: entries.entries.firstOrNull { it.key.substringAfterLast('/').equals(base, ignoreCase = true) }?.value
    }

    val companionImages = entries.entries
      .filter { (path, _) ->
        val low = path.lowercase()
        low.endsWith(".png") || low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".webp")
      }
      .map { it.key.substringAfterLast('/') to it.value }

    // 2. Locate primary model entry inside archive (preferring source/ or geometry over manifest/skins metadata)
    val glbEntry = entries.entries.firstOrNull { it.key.lowercase().endsWith(".glb") }
    val gltfEntry = entries.entries.firstOrNull { it.key.lowercase().endsWith(".gltf") }
    val bbEntry = entries.entries.firstOrNull { it.key.lowercase().endsWith(".bbmodel") }
    val objEntry = entries.entries.firstOrNull { it.key.lowercase().endsWith(".obj") }
    val geoEntry = entries.entries.firstOrNull { (path, bytes) ->
      val low = path.lowercase()
      if (low.endsWith(".geo.json")) return@firstOrNull true
      if (!low.endsWith(".json")) return@firstOrNull false
      if (low.endsWith("manifest.json") || low.endsWith("skins.json") || low.endsWith("project.json")) return@firstOrNull false
      val snippet = String(bytes.take(2048).toByteArray(), Charsets.UTF_8)
      "minecraft:geometry" in snippet || "\"bones\"" in snippet
    }

    val archiveDiag = ImportDiagnostic(
      ValidationSeverity.PASS,
      "ARCHIVE_EXTRACTED",
      "Extracted ${entries.size} file(s) from archive '$archiveName'.",
    )

    val (model, anims) = when {
      glbEntry != null -> {
        val res = GlbGltfImporter.importBytesWithAnimations(glbEntry.key.substringAfterLast('/'), glbEntry.value, resolver, fallbackImageDecoder)
        res.model to res.animations
      }
      gltfEntry != null -> {
        val res = GlbGltfImporter.importBytesWithAnimations(gltfEntry.key.substringAfterLast('/'), gltfEntry.value, resolver, fallbackImageDecoder)
        res.model to res.animations
      }
      bbEntry != null -> {
        BlockbenchImporter.importBytes(bbEntry.key.substringAfterLast('/'), bbEntry.value) to emptyList()
      }
      objEntry != null -> {
        ObjMtlImporter.importBytes(
          fileName = objEntry.key.substringAfterLast('/'),
          objBytes = objEntry.value,
          resourceResolver = resolver,
          fallbackImageDecoder = fallbackImageDecoder,
          companionTextures = companionImages,
        ) to emptyList()
      }
      geoEntry != null -> {
        val companionTex = companionImages.firstOrNull { (n, _) -> !n.contains("pack_icon", ignoreCase = true) }
          ?.let { (n, b) ->
            (PngCodec.decodeRgba(b) ?: fallbackImageDecoder.decode(b, n))?.let { d ->
              TextureAsset("tex_archive", n, d.width, d.height, d.argbPixels, n, d.hasTransparency)
            }
          }
        BedrockGeometryImporter.importBytes(geoEntry.key.substringAfterLast('/'), geoEntry.value, companionTex) to emptyList()
      }
      companionImages.isNotEmpty() -> {
        // Bedrock Standard Skin Pack .mcpack or texture pack: pick the skin PNG & create rigged humanoid
        val skinCandidate = companionImages.firstOrNull { (n, _) ->
          val low = n.lowercase()
          !low.contains("pack_icon")
        } ?: companionImages.first()
        val decoded = PngCodec.decodeRgba(skinCandidate.second)
          ?: fallbackImageDecoder.decode(skinCandidate.second, skinCandidate.first)
          ?: throw IllegalArgumentException("Could not decode texture '${skinCandidate.first}' inside '$archiveName'.")
        val tex = TextureAsset(
          id = "tex_archive_skin",
          name = skinCandidate.first,
          width = decoded.width,
          height = decoded.height,
          argbPixels = decoded.argbPixels,
          sourceRelativePath = skinCandidate.first,
          hasTransparency = decoded.hasTransparency,
        )
        StarterTemplates.createTexturedHumanoid(tex, projectName = archiveName.substringBeforeLast('.')) to emptyList()
      }
      else -> throw IllegalArgumentException(
        "No supported 3D model (.glb, .gltf, .obj, .bbmodel, .geo.json), project.json, or skin PNG found inside '$archiveName'."
      )
    }

    val updatedModel = model.copy(
      importReport = model.importReport.copy(
        diagnostics = listOf(archiveDiag) + model.importReport.diagnostics,
      )
    )
    return ZipImportResult.ImportedModel(updatedModel, anims, entries)
  }
}
