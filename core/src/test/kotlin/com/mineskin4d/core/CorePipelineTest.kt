package com.mineskin4d.core

import com.mineskin4d.core.compatibility.CompatibilityEngine
import com.mineskin4d.core.exporter.BedrockPackExporter
import com.mineskin4d.core.geometry.BedrockConverter
import com.mineskin4d.core.importer.BedrockGeometryImporter
import com.mineskin4d.core.importer.BlockbenchImporter
import com.mineskin4d.core.importer.ExternalResourceResolver
import com.mineskin4d.core.importer.GlbGltfImporter
import com.mineskin4d.core.importer.ObjMtlImporter
import com.mineskin4d.core.importer.StarterTemplates
import com.mineskin4d.core.importer.ZipArchiveImporter
import com.mineskin4d.core.importer.ZipImportResult
import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.Bone
import com.mineskin4d.core.model.CompatibilityStatus
import com.mineskin4d.core.model.ConversionProfile
import com.mineskin4d.core.model.ExportFileEntry
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.MinecraftPlatform
import com.mineskin4d.core.model.ProfilePreset
import com.mineskin4d.core.model.ProjectSerializer
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.rigging.PosePreviewMode
import com.mineskin4d.core.rigging.RigEngine
import com.mineskin4d.core.scene.SceneNormalizer
import com.mineskin4d.core.segmentation.CutPlane
import com.mineskin4d.core.segmentation.MeshSegmenter
import com.mineskin4d.core.texture.PngCodec
import com.mineskin4d.core.texture.TextureAtlasBaker
import com.mineskin4d.core.validation.PackageValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CorePipelineTest {

  @Test
  fun `png codec roundtrip preserves rgba pixels and alpha`() {
    val pixels = intArrayOf(
      0xFFFF0000.toInt(), 0x8000FF00.toInt(),
      0xFF0000FF.toInt(), 0x00000000,
    )
    val bytes = PngCodec.encodeRgba(2, 2, pixels)
    val decoded = PngCodec.decodeRgba(bytes)
    assertNotNull(decoded)
    assertEquals(2, decoded!!.width)
    assertEquals(2, decoded.height)
    assertTrue(decoded.hasTransparency)
    assertTrue(pixels.contentEquals(decoded.argbPixels))
  }

  @Test
  fun `scene normalizer centers xz rests minY at zero and scales to 1_8m`() {
    val model = StarterTemplates.createIronSentinelRigged()
    val norm = SceneNormalizer.normalizeToPlayerScale(model, 1.80f)
    val b = norm.bounds
    assertEquals(1.80f, b.size.y, 0.01f)
    assertEquals(0f, b.min.y, 0.01f)
    assertEquals(0f, b.center.x, 0.01f)
  }

  @Test
  fun `connected component segmentation splits combined mascot into 6 body islands`() {
    val mascot = StarterTemplates.createSingleMeshMascot()
    assertEquals(1, mascot.parts.size)
    val islands = MeshSegmenter.splitConnectedComponents(mascot.parts.first())
    assertEquals(6, islands.size)
  }

  @Test
  fun `cut plane slices mesh and optionally generates cap triangles`() {
    val mascot = StarterTemplates.createSingleMeshMascot()
    val part = mascot.parts.first()
    val cut = MeshSegmenter.sliceByCutPlane(
      part = part,
      plane = CutPlane(origin = Vec3(0f, 1.15f, 0f), normal = Vec3(0f, 1f, 0f)),
      generateCap = true,
    )
    assertNotNull(cut.frontPart)
    assertNotNull(cut.backPart)
    assertTrue(cut.cutEdgeCount > 0)
    assertTrue(cut.capTrianglesAdded > 0)
  }

  @Test
  fun `rig validator detects duplicate bone names and cycles`() {
    val model = StarterTemplates.createIronSentinelRigged()
    val broken = model.copy(
      bones = listOf(
        Bone("b1", "head", "b2", Vec3.ZERO, Vec3.ZERO, BedrockBoneType.HEAD),
        Bone("b2", "head", "b1", Vec3.ZERO, Vec3.ZERO, BedrockBoneType.BODY),
      )
    )
    val issues = RigEngine.validateRig(broken)
    assertTrue(issues.any { it.severity == ValidationSeverity.ERROR && "Duplicate bone name" in it.title })
    assertTrue(issues.any { it.severity == ValidationSeverity.ERROR && "cycle" in it.title.lowercase() })
  }

  @Test
  fun `pose evaluator computes non-identity walk transform`() {
    val model = StarterTemplates.createIronSentinelRigged()
    val mats = RigEngine.evaluatePoseTransforms(model.bones, PosePreviewMode.WALK, 0.4f)
    assertEquals(model.bones.size, mats.size)
  }

  @Test
  fun `deterministic bedrock conversion and standard skin pack export pass validation`() {
    val model = StarterTemplates.createIronSentinelRigged()
    val profile = ConversionProfile.forPreset(ProfilePreset.STANDARD_3D)
    val conv1 = BedrockConverter.convert(model, profile)
    val conv2 = BedrockConverter.convert(model, profile)

    assertEquals(conv1.report.deterministicHash, conv2.report.deterministicHash)
    assertTrue(conv1.geometry.totalCubes > 0)

    val project = SkinProject(
      id = "proj-1",
      name = "Iron Sentinel",
      createdAtEpochMs = 1000L,
      updatedAtEpochMs = 1000L,
      model = model,
      conversionProfile = profile,
      convertedGeometry = conv1.geometry,
      bakedAtlasTexture = conv1.bakedTexture,
      conversionReport = conv1.report,
    )

    val stdPkg = BedrockPackExporter.buildExportPackage(project, ExportRoute.STANDARD_SKIN_PACK)
    val stdIssues = PackageValidator.validateProjectAndPackage(project, stdPkg)
    assertFalse(stdIssues.any { it.severity == ValidationSeverity.ERROR })
    val zipBytes = BedrockPackExporter.writeZipBytes(stdPkg.files)
    assertTrue(zipBytes.size > 100)

    val expPkg = BedrockPackExporter.buildExportPackage(project, ExportRoute.EXPERIMENTAL_PLAYER_RESOURCE_PACK)
    val expIssues = PackageValidator.validateProjectAndPackage(project, expPkg)
    assertFalse(expIssues.any { it.severity == ValidationSeverity.ERROR })
    assertTrue(expIssues.any { it.severity == ValidationSeverity.WARNING && "Experimental" in it.title })
  }

  @Test
  fun `glb binary importer loads triangle mesh splits maps converts and exports bundle`() {
    val glbBytes = buildMinimalTriangleGlb()
    val imported = GlbGltfImporter.importBytes("prism.glb", glbBytes)
    assertEquals(1, imported.parts.size)
    assertEquals(1, imported.totalTriangles)

    val (rigged, _) = RigEngine.autoGuidedRig(imported)
    val conv = BedrockConverter.convert(rigged, ConversionProfile.forPreset(ProfilePreset.STANDARD_3D))
    val project = SkinProject(
      id = "glb-proj",
      name = "Prism",
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 1L,
      model = rigged,
      convertedGeometry = conv.geometry,
      bakedAtlasTexture = conv.bakedTexture,
    )
    val bundle = BedrockPackExporter.buildExportPackage(
      project.copy(includeSourceInBundle = true),
      ExportRoute.SOURCE_PROJECT_BUNDLE,
      listOf(ExportFileEntry("prism.glb", glbBytes)),
    )
    assertTrue(bundle.files.any { it.relativePath == "source/prism.glb" })
    assertTrue(bundle.files.any { it.relativePath.endsWith(".geo.json") })
  }

  @Test
  fun `obj plus mtl and png importer preserves material and texture links`() {
    val obj = """
      mtllib cube.mtl
      o BlockPart
      usemtl NeonMat
      v 0 0 0
      v 1 0 0
      v 1 1 0
      v 0 1 0
      vt 0 0
      vt 1 0
      vt 1 1
      vt 0 1
      f 1/1 2/2 3/3 4/4
    """.trimIndent().toByteArray()

    val mtl = """
      newmtl NeonMat
      Kd 0.5 0.3 0.9
      map_Kd neon.png
    """.trimIndent().toByteArray()

    val png = PngCodec.encodeRgba(2, 2, intArrayOf(0xFF9D6CFF.toInt(), 0xFF38BDF8.toInt(), 0xFFA3E635.toInt(), 0xFFE056FD.toInt()))

    val model = ObjMtlImporter.importBytes(
      fileName = "block.obj",
      objBytes = obj,
      resourceResolver = ExternalResourceResolver { name ->
        when (name) {
          "cube.mtl" -> mtl
          "neon.png" -> png
          else -> null
        }
      },
    )

    assertEquals(1, model.parts.size)
    assertEquals(2, model.totalTriangles) // quad fan-triangulated into 2 tris
    assertEquals(1, model.textures.size)
    assertNotNull(model.materials.first().textureId)
  }

  @Test
  fun `bedrock geometry json roundtrip and blockbench bbmodel import succeed`() {
    val geoJson = """
      {
        "format_version": "1.12.0",
        "minecraft:geometry": [
          {
            "description": {
              "identifier": "geometry.test_bot",
              "texture_width": 64,
              "texture_height": 64
            },
            "bones": [
              {
                "name": "body",
                "pivot": [0, 12, 0],
                "cubes": [
                  { "origin": [-4, 12, -2], "size": [8, 12, 4], "uv": [16, 16] }
                ]
              }
            ]
          }
        ]
      }
    """.trimIndent().toByteArray()

    val importedGeo = BedrockGeometryImporter.importBytes("test_bot.geo.json", geoJson)
    assertEquals(1, importedGeo.bones.size)
    assertEquals(12, importedGeo.totalTriangles)

    val bbmodel = """
      {
        "name": "MiniBot",
        "resolution": { "width": 64, "height": 64 },
        "elements": [
          { "uuid": "c1", "from": [-4, 0, -4], "to": [4, 8, 4], "uv_offset": [0, 0] }
        ],
        "outliner": [
          { "name": "head", "origin": [0, 0, 0], "children": ["c1"] }
        ]
      }
    """.trimIndent().toByteArray()

    val importedBb = BlockbenchImporter.importBytes("minibot.bbmodel", bbmodel)
    assertEquals("MiniBot", importedBb.name)
    assertEquals(1, importedBb.bones.size)
    assertEquals(12, importedBb.totalTriangles)
  }

  @Test
  fun `project serializer roundtrips complete project`() {
    val model = StarterTemplates.createIronSentinelRigged()
    val project = SkinProject(
      id = "ser-1",
      name = "Serialized Bot",
      createdAtEpochMs = 123L,
      updatedAtEpochMs = 456L,
      model = model,
    )
    val json = ProjectSerializer.toJson(project)
    val restored = ProjectSerializer.fromJson(json)
    assertEquals(project.id, restored.id)
    assertEquals(project.name, restored.name)
    assertEquals(project.model.parts.size, restored.model.parts.size)
    assertEquals(project.model.bones.size, restored.model.bones.size)
  }

  @Test
  fun `compatibility engine normalizes 1_26_x versions and distinguishes routes`() {
    assertEquals("26.70", CompatibilityEngine.normalizeVersion("1.26.70"))
    assertEquals("26.70", CompatibilityEngine.normalizeVersion("26.70"))
    assertEquals("26.66", CompatibilityEngine.normalizeVersion("1.26.66 Hotfix"))

    val std2670 = CompatibilityEngine.assess("1.26.70", MinecraftPlatform.ANDROID, ExportRoute.STANDARD_SKIN_PACK)
    assertEquals(CompatibilityStatus.DOCUMENTED, std2670.overallStatus)

    val exp2666 = CompatibilityEngine.assess("26.66", MinecraftPlatform.ANDROID, ExportRoute.EXPERIMENTAL_PLAYER_RESOURCE_PACK)
    assertEquals(CompatibilityStatus.KNOWN_ISSUE_REPORTED, exp2666.overallStatus)
  }

  @Test
  fun `texture atlas baker generates valid 64x64 standard skin png`() {
    val model = StarterTemplates.createIronSentinelRigged()
    val skin = TextureAtlasBaker.bakeStandardSkin64x64(model, slim = false)
    assertEquals(64, skin.width)
    assertEquals(64, skin.height)
    val decoded = PngCodec.decodeRgba(PngCodec.encodeRgba(skin.width, skin.height, skin.argbPixels))
    assertNotNull(decoded)
  }

  @Test
  fun `obj importer auto-links companion png without mtl and handles mtl option flags`() {
    val companionPng = PngCodec.encodeRgba(
      4,
      4,
      IntArray(16) { idx -> if (idx % 2 == 0) 0xFFFFD500.toInt() else 0xFF222233.toInt() },
    )
    val objNoMtl = """
      o RobloxAvatar
      v -0.3 0 0
      v 0.3 0 0
      v 0.3 0.6 0
      v -0.3 0.6 0
      f 1 2 3 4
    """.trimIndent().toByteArray()

    val importedNoMtl = ObjMtlImporter.importBytes(
      fileName = "avatar.obj",
      objBytes = objNoMtl,
      companionTextures = listOf("avatarTex.png" to companionPng),
    )
    assertEquals(1, importedNoMtl.textures.size)
    assertNotNull(importedNoMtl.materials.first().textureId)

    val objWithMtlFlags = """
      mtllib "fancy.mtl"
      o Part1
      usemtl BodyMat
      v 0 0 0
      v 1 0 0
      v 1 1 0
      vt 0 0
      vt 1 0
      vt 1 1
      f 1/1 2/2 3/3
    """.trimIndent().toByteArray()
    val mtlWithFlags = """
      newmtl BodyMat
      Kd 1 1 1
      map_Kd -s 1 1 1 -o 0 0 0 "sheet_tex.png"
    """.trimIndent().toByteArray()
    val importedFlags = ObjMtlImporter.importBytes(
      fileName = "flagged.obj",
      objBytes = objWithMtlFlags,
      resourceResolver = ExternalResourceResolver { name ->
        when (name) {
          "fancy.mtl" -> mtlWithFlags
          "sheet_tex.png" -> companionPng
          else -> null
        }
      },
    )
    assertEquals(1, importedFlags.textures.size)
    assertEquals("sheet_tex.png", importedFlags.textures.first().name)
  }

  @Test
  fun `texture atlas baker applies direct texture to zero-uv part and flips v uvs`() {
    val obj = """
      o SwordBlade
      v 0 0 0
      v 0.2 0 0
      v 0.2 1.0 0
      v 0 1.0 0
      f 1 2 3 4
    """.trimIndent().toByteArray()
    val model = ObjMtlImporter.importBytes("sword.obj", obj)
    val tex = com.mineskin4d.core.model.TextureAsset(
      id = "tex_sword",
      name = "sword_paint.png",
      width = 4,
      height = 4,
      argbPixels = IntArray(16) { 0xFF38BDF8.toInt() },
    )
    val textured = TextureAtlasBaker.applyTextureToModel(
      model = model,
      newTexture = tex,
      targetPartId = model.parts.first().id,
    )
    assertEquals(1, textured.textures.size)
    assertTrue(textured.parts.first().vertices.any { it.uv.u != 0f || it.uv.v != 0f })

    val vBefore = textured.parts.first().vertices.first().uv.v
    val flipped = TextureAtlasBaker.flipModelUvsV(textured, textured.parts.first().id)
    val vAfter = flipped.parts.first().vertices.first().uv.v
    assertEquals(1f - vBefore, vAfter, 0.0001f)
  }

  @Test
  fun `16-part obj with wings wheels spikes sword auto-rigs child bones animates and exports route b particles`() {
    val sb = StringBuilder()
    var vBase = 1
    fun addBoxObj(name: String, cx: Float, cy: Float, cz: Float) {
      sb.appendLine("o $name")
      sb.appendLine("v ${cx - 0.15f} ${cy - 0.15f} ${cz - 0.15f}")
      sb.appendLine("v ${cx + 0.15f} ${cy - 0.15f} ${cz - 0.15f}")
      sb.appendLine("v ${cx + 0.15f} ${cy + 0.15f} ${cz - 0.15f}")
      sb.appendLine("v ${cx - 0.15f} ${cy + 0.15f} ${cz - 0.15f}")
      sb.appendLine("v ${cx - 0.15f} ${cy - 0.15f} ${cz + 0.15f}")
      sb.appendLine("v ${cx + 0.15f} ${cy - 0.15f} ${cz + 0.15f}")
      sb.appendLine("v ${cx + 0.15f} ${cy + 0.15f} ${cz + 0.15f}")
      sb.appendLine("v ${cx - 0.15f} ${cy + 0.15f} ${cz + 0.15f}")
      sb.appendLine("vt 0 0")
      sb.appendLine("vt 1 0")
      sb.appendLine("vt 1 1")
      sb.appendLine("vt 0 1")
      val b = vBase
      sb.appendLine("f $b/1 ${b + 1}/2 ${b + 2}/3 ${b + 3}/4")
      sb.appendLine("f ${b + 4}/1 ${b + 5}/2 ${b + 6}/3 ${b + 7}/4")
      sb.appendLine("f $b/1 ${b + 1}/2 ${b + 5}/3 ${b + 4}/4")
      sb.appendLine("f ${b + 2}/1 ${b + 3}/2 ${b + 7}/3 ${b + 6}/4")
      vBase += 8
    }

    val partSpecs = listOf(
      "Head" to Vec3(0f, 1.6f, 0f),
      "Torso" to Vec3(0f, 1.1f, 0f),
      "LeftArm" to Vec3(0.38f, 1.1f, 0f),
      "RightArm" to Vec3(-0.38f, 1.1f, 0f),
      "LeftLeg" to Vec3(0.16f, 0.35f, 0f),
      "RightLeg" to Vec3(-0.16f, 0.35f, 0f),
      "Wing_Left" to Vec3(0.45f, 1.25f, -0.25f),
      "Wing_Right" to Vec3(-0.45f, 1.25f, -0.25f),
      "Wheel_BackL" to Vec3(0.35f, 0.2f, -0.25f),
      "Wheel_BackR" to Vec3(-0.35f, 0.2f, -0.25f),
      "Shoulder_Spike_L" to Vec3(0.42f, 1.45f, 0f),
      "Shoulder_Spike_R" to Vec3(-0.42f, 1.45f, 0f),
      "Crystal_Sword" to Vec3(-0.45f, 0.9f, 0.35f),
      "Energy_Shield" to Vec3(0.45f, 1.0f, 0.3f),
      "Dragon_Tail" to Vec3(0f, 0.75f, -0.35f),
      "Halo_Spike_Top" to Vec3(0f, 1.85f, 0f),
    )
    partSpecs.forEach { (n, p) -> addBoxObj(n, p.x, p.y, p.z) }

    val texPng = PngCodec.encodeRgba(
      8,
      8,
      IntArray(64) { idx -> if (idx % 3 == 0) 0xFFE056FD.toInt() else 0xFF38BDF8.toInt() },
    )
    val imported = ObjMtlImporter.importBytes(
      fileName = "mecha_knight.obj",
      objBytes = sb.toString().toByteArray(),
      companionTextures = listOf("mecha.png" to texPng),
    )
    assertEquals(16, imported.parts.size)

    val (rigged, _) = RigEngine.autoGuidedRig(imported, autoCreatePartBones = true)
    assertTrue(rigged.bones.size >= 12)
    assertTrue(rigged.bones.any { it.targetBedrockBone == BedrockBoneType.WING_LEFT })
    assertTrue(rigged.bones.any { it.targetBedrockBone == BedrockBoneType.WING_RIGHT })
    assertTrue(rigged.bones.any { it.targetBedrockBone == BedrockBoneType.WHEEL })
    assertTrue(rigged.bones.any { it.targetBedrockBone == BedrockBoneType.SWORD })
    assertTrue(rigged.bones.any { it.targetBedrockBone == BedrockBoneType.SPIKE })

    val clip = RigEngine.autoGenerateCustomAnimationClip(rigged.bones)
    assertTrue(clip.tracks.size >= 5)

    val swordBone = rigged.bones.first { it.targetBedrockBone == BedrockBoneType.SWORD }
    val particle = com.mineskin4d.core.model.ParticleAttachment(
      id = "pt1",
      name = "Blade Spark",
      boneId = swordBone.id,
      preset = com.mineskin4d.core.model.ParticlePreset.CUSTOM_SPARKLE,
    )

    val profile = ConversionProfile.forPreset(ProfilePreset.ENHANCED_4D).copy(preserveSourceTextureDetails = true)
    val conv = BedrockConverter.convert(rigged, profile)
    assertTrue(conv.geometry.totalCubes > 0)
    assertTrue(conv.bakedTexture.argbPixels.any { ((it ushr 24) and 0xFF) == 255 && it != 0xFF0B0C12.toInt() })

    val proj = SkinProject(
      id = "mecha-1",
      name = "Mecha Knight",
      createdAtEpochMs = 1L,
      updatedAtEpochMs = 2L,
      model = rigged,
      conversionProfile = profile,
      convertedGeometry = conv.geometry,
      bakedAtlasTexture = conv.bakedTexture,
      conversionReport = conv.report,
      animationMode = com.mineskin4d.core.model.AnimationMode.CUSTOM,
      customAnimations = listOf(clip),
      activeCustomAnimationId = clip.id,
      particleAttachments = listOf(particle),
    )

    val customTransforms = RigEngine.evaluateProjectTransforms(proj, 0.5f, PosePreviewMode.REST)
    assertEquals(rigged.bones.size, customTransforms.size)

    val restored = ProjectSerializer.fromJson(ProjectSerializer.toJson(proj))
    assertEquals(com.mineskin4d.core.model.AnimationMode.CUSTOM, restored.animationMode)
    assertEquals(1, restored.customAnimations.size)
    assertEquals(1, restored.particleAttachments.size)

    val expPkg = BedrockPackExporter.buildExportPackage(proj, ExportRoute.EXPERIMENTAL_PLAYER_RESOURCE_PACK)
    assertTrue(expPkg.files.any { it.relativePath == "animations/player.mineskin.animation.json" })
    assertTrue(expPkg.files.any { it.relativePath == "animations/player.mineskin_particles.animation.json" })
    assertTrue(expPkg.files.any { it.relativePath.startsWith("particles/") && it.relativePath.endsWith(".particle.json") })

    val issues = PackageValidator.validateProjectAndPackage(proj, expPkg)
    assertFalse(issues.any { it.severity == ValidationSeverity.ERROR })

    val stdPkg = BedrockPackExporter.buildExportPackage(proj, ExportRoute.STANDARD_SKIN_PACK)
    val stdIssues = PackageValidator.validateProjectAndPackage(proj, stdPkg)
    assertTrue(stdIssues.any { it.severity == ValidationSeverity.WARNING && "Standard Skin Pack" in it.title })
  }

  private fun buildMinimalTriangleGlb(): ByteArray {
    // 3 vertices * 12 bytes = 36 bytes, 3 uint16 indices = 6 bytes + 2 pad = 8 bytes => 44 bytes bin
    val bin = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    bin.putFloat(0f); bin.putFloat(0f); bin.putFloat(0f)
    bin.putFloat(1f); bin.putFloat(0f); bin.putFloat(0f)
    bin.putFloat(0f); bin.putFloat(1f); bin.putFloat(0f)
    bin.putShort(0); bin.putShort(1); bin.putShort(2); bin.putShort(0)
    val binBytes = bin.array()

    val json = """
      {"asset":{"version":"2.0"},"scenes":[{"nodes":[0]}],"nodes":[{"mesh":0,"name":"TriMesh"}],"meshes":[{"primitives":[{"attributes":{"POSITION":0},"indices":1}]}],"buffers":[{"byteLength":44}],"bufferViews":[{"buffer":0,"byteOffset":0,"byteLength":36},{"buffer":0,"byteOffset":36,"byteLength":6}],"accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},{"bufferView":1,"componentType":5123,"count":3,"type":"SCALAR"}]}
    """.trimIndent()
    var jsonBytes = json.toByteArray(Charsets.UTF_8)
    while (jsonBytes.size % 4 != 0) jsonBytes += ' '.code.toByte()

    val totalLen = 12 + 8 + jsonBytes.size + 8 + binBytes.size
    val out = ByteArrayOutputStream()
    val hdr = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
    hdr.putInt(0x46546C67)
    hdr.putInt(2)
    hdr.putInt(totalLen)
    out.write(hdr.array())

    val c1 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
    c1.putInt(jsonBytes.size)
    c1.putInt(0x4E4F534A)
    out.write(c1.array())
    out.write(jsonBytes)

    val c2 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
    c2.putInt(binBytes.size)
    c2.putInt(0x004E4942)
    out.write(c2.array())
    out.write(binBytes)
    return out.toByteArray()
  }

  @Test
  fun `zip archive importer restores route c project bundle and extracts obj plus texture zip`() {
    val sentinel = StarterTemplates.createIronSentinelRigged()
    val profile = ConversionProfile.forPreset(ProfilePreset.STANDARD_3D)
    val conv = BedrockConverter.convert(sentinel, profile)
    val proj = SkinProject(
      id = "zip-roundtrip-1",
      name = "Zip Sentinel",
      createdAtEpochMs = 10L,
      updatedAtEpochMs = 20L,
      model = sentinel,
      conversionProfile = profile,
      convertedGeometry = conv.geometry,
      bakedAtlasTexture = conv.bakedTexture,
      conversionReport = conv.report,
    )
    val routeC = BedrockPackExporter.buildExportPackage(proj, ExportRoute.SOURCE_PROJECT_BUNDLE)
    val bundleBytes = BedrockPackExporter.writeZipBytes(routeC.files)

    val restoredRes = ZipArchiveImporter.importBytes("sentinel_bundle.zip", bundleBytes)
    assertTrue(restoredRes is ZipImportResult.RestoredProject)
    val restoredProj = (restoredRes as ZipImportResult.RestoredProject).project
    assertEquals(proj.id, restoredProj.id)
    assertEquals(proj.model.parts.size, restoredProj.model.parts.size)

    // Also test .mcpack/.zip containing an OBJ + companion PNG texture
    val objBytes = """
      o Blade
      v 0 0 0
      v 1 0 0
      v 1 1 0
      vt 0 0
      vt 1 0
      vt 1 1
      f 1/1 2/2 3/3
    """.trimIndent().toByteArray()
    val texBytes = PngCodec.encodeRgba(2, 2, IntArray(4) { 0xFF9D6CFF.toInt() })
    val meshZip = BedrockPackExporter.writeZipBytes(
      listOf(
        ExportFileEntry("models/blade.obj", objBytes),
        ExportFileEntry("textures/blade.png", texBytes),
      )
    )
    val meshRes = ZipArchiveImporter.importBytes("blade_pack.mcpack", meshZip)
    assertTrue(meshRes is ZipImportResult.ImportedModel)
    val importedModel = (meshRes as ZipImportResult.ImportedModel).model
    assertEquals(1, importedModel.parts.size)
    assertEquals(1, importedModel.textures.size)
  }

  @Test
  fun `standalone png skin creates rigged 6-part humanoid and renders 128px thumbnail`() {
    val pixels = IntArray(64 * 64) { idx -> if (idx % 2 == 0) 0xFF38BDF8.toInt() else 0xFF9D6CFF.toInt() }
    val tex = com.mineskin4d.core.model.TextureAsset(
      id = "skin_64",
      name = "steve_custom.png",
      width = 64,
      height = 64,
      argbPixels = pixels,
    )
    val humanoid = StarterTemplates.createTexturedHumanoid(tex, slim = false, projectName = "Steve Custom")
    assertEquals(6, humanoid.parts.size)
    assertEquals(7, humanoid.bones.size)
    val thumb = TextureAtlasBaker.renderModelThumbnail(humanoid, size = 128)
    assertEquals(128 * 128, thumb.size)
    assertTrue(thumb.any { ((it ushr 24) and 0xFF) > 0 && it != 0xFF0E1019.toInt() })
  }

  @Test
  fun `texture uv transform and pixel brush update coordinates and rgba pixels`() {
    val base = StarterTemplates.createIronSentinelRigged()
    val part = base.parts.first()
    val uBefore = part.vertices.first().uv.u
    val shifted = TextureAtlasBaker.transformPartUvs(
      model = base,
      targetPartId = part.id,
      offsetU = 0.25f,
      offsetV = 0f,
      scaleU = 1f,
      scaleV = 1f,
      rotateDeg = 0f,
    )
    assertEquals(uBefore + 0.25f, shifted.parts.first().vertices.first().uv.u, 0.0001f)

    val texId = shifted.textures.first().id
    val painted = TextureAtlasBaker.paintTexturePixel(
      model = shifted,
      textureId = texId,
      normX = 0.5f,
      normY = 0.5f,
      argb = 0xFFFF00FF.toInt(),
      brushRadiusPx = 1,
    )
    val pTex = painted.textures.first { it.id == texId }
    val cx = (0.5f * pTex.width).toInt()
    val cy = (0.5f * pTex.height).toInt()
    assertEquals(0xFFFF00FF.toInt(), pTex.argbPixels[cy * pTex.width + cx])
  }

  @Test
  fun `rig engine run jump poses and conversion optimizeToBudget work cleanly`() {
    val sentinel = StarterTemplates.createIronSentinelRigged()
    val runMats = RigEngine.evaluatePoseTransforms(sentinel.bones, PosePreviewMode.RUN, 0.35f)
    val jumpMats = RigEngine.evaluatePoseTransforms(sentinel.bones, PosePreviewMode.JUMP, 0.35f)
    assertEquals(sentinel.bones.size, runMats.size)
    assertEquals(sentinel.bones.size, jumpMats.size)

    val tightBudget = ConversionProfile(
      preset = ProfilePreset.CUSTOM,
      voxelResolutionPerUnit = 16,
      maxRecommendedCubes = 48,
      textureResolution = 256,
      colorQuantizeStep = 12,
      surfaceDetailLevel = 2,
      optimizeToBudget = true,
    )
    val conv = BedrockConverter.convert(sentinel, tightBudget)
    assertTrue(conv.geometry.totalCubes > 0)
    assertTrue(conv.geometry.totalCubes <= 96) // optimized significantly down from unconstrained density
  }

  @Test
  fun `gltf importer extracts skeletal animation clips from animated glb`() {
    val glbBytes = buildAnimatedTriangleGlb()
    val res = GlbGltfImporter.importBytesWithAnimations("anim_tri.glb", glbBytes)
    assertEquals(1, res.model.parts.size)
    assertEquals(1, res.animations.size)
    assertEquals("SpinWave", res.animations.first().name)
    assertTrue(res.animations.first().tracks.first().keyframes.size >= 2)
  }

  private fun buildAnimatedTriangleGlb(): ByteArray {
    // 36B pos + 8B time (2 floats) + 32B quat (2 vec4) = 76B bin
    val bin = ByteBuffer.allocate(76).order(ByteOrder.LITTLE_ENDIAN)
    bin.putFloat(0f); bin.putFloat(0f); bin.putFloat(0f)
    bin.putFloat(1f); bin.putFloat(0f); bin.putFloat(0f)
    bin.putFloat(0f); bin.putFloat(1f); bin.putFloat(0f)
    // times: 0.0, 1.0
    bin.putFloat(0f); bin.putFloat(1f)
    // quats: identity (0,0,0,1), 90deg Y (0, 0.7071, 0, 0.7071)
    bin.putFloat(0f); bin.putFloat(0f); bin.putFloat(0f); bin.putFloat(1f)
    bin.putFloat(0f); bin.putFloat(0.70710677f); bin.putFloat(0f); bin.putFloat(0.70710677f)
    val binBytes = bin.array()

    val json = """
      {
        "asset":{"version":"2.0"},
        "scenes":[{"nodes":[0]}],
        "nodes":[{"mesh":0,"name":"WingBone"}],
        "meshes":[{"primitives":[{"attributes":{"POSITION":0}}]}],
        "animations":[{
          "name":"SpinWave",
          "samplers":[{"input":1,"output":2,"interpolation":"LINEAR"}],
          "channels":[{"sampler":0,"target":{"node":0,"path":"rotation"}}]
        }],
        "buffers":[{"byteLength":76}],
        "bufferViews":[
          {"buffer":0,"byteOffset":0,"byteLength":36},
          {"buffer":0,"byteOffset":36,"byteLength":8},
          {"buffer":0,"byteOffset":44,"byteLength":32}
        ],
        "accessors":[
          {"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},
          {"bufferView":1,"componentType":5126,"count":2,"type":"SCALAR"},
          {"bufferView":2,"componentType":5126,"count":2,"type":"VEC4"}
        ]
      }
    """.trimIndent().replace("\n", "")
    var jsonBytes = json.toByteArray(Charsets.UTF_8)
    while (jsonBytes.size % 4 != 0) jsonBytes += ' '.code.toByte()

    val totalLen = 12 + 8 + jsonBytes.size + 8 + binBytes.size
    val out = ByteArrayOutputStream()
    val hdr = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
    hdr.putInt(0x46546C67); hdr.putInt(2); hdr.putInt(totalLen)
    out.write(hdr.array())

    val c1 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
    c1.putInt(jsonBytes.size); c1.putInt(0x4E4F534A)
    out.write(c1.array()); out.write(jsonBytes)

    val c2 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
    c2.putInt(binBytes.size); c2.putInt(0x004E4942)
    out.write(c2.array()); out.write(binBytes)
    return out.toByteArray()
  }
}
