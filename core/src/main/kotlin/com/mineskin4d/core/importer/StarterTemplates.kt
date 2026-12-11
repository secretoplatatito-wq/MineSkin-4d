package com.mineskin4d.core.importer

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

/**
 * Built-in starter model templates so creators can immediately explore viewport controls,
 * connected-mesh segmentation, and Bedrock rigging before importing their own files.
 */
object StarterTemplates {

  fun createIronSentinelRigged(): ModelAsset {
    val tex = buildCheckerPaletteTexture(
      id = "tex_sentinel",
      name = "sentinel_plate.png",
      primaryArgb = 0xFFC7CEDB.toInt(),
      accentArgb = 0xFF5EEAD4.toInt(),
      trimArgb = 0xFF7C3AED.toInt(),
    )
    val mat = MaterialAsset("mat_sentinel", "Sentinel Alloy", baseColorArgb = 0xFFC7CEDB.toInt(), textureId = tex.id)

    val bones = listOf(
      Bone("bone_root", "root", null, Vec3(0f, 0f, 0f), Vec3.ZERO, BedrockBoneType.ROOT),
      Bone("bone_body", "body", "bone_root", Vec3(0f, 0.75f, 0f), Vec3.ZERO, BedrockBoneType.BODY),
      Bone("bone_head", "head", "bone_body", Vec3(0f, 1.50f, 0f), Vec3.ZERO, BedrockBoneType.HEAD),
      Bone("bone_rightArm", "rightArm", "bone_body", Vec3(-0.38f, 1.44f, 0f), Vec3.ZERO, BedrockBoneType.RIGHT_ARM),
      Bone("bone_leftArm", "leftArm", "bone_body", Vec3(0.38f, 1.44f, 0f), Vec3.ZERO, BedrockBoneType.LEFT_ARM),
      Bone("bone_rightLeg", "rightLeg", "bone_root", Vec3(-0.14f, 0.75f, 0f), Vec3.ZERO, BedrockBoneType.RIGHT_LEG),
      Bone("bone_leftLeg", "leftLeg", "bone_root", Vec3(0.14f, 0.75f, 0f), Vec3.ZERO, BedrockBoneType.LEFT_LEG),
    )

    val parts = listOf(
      boxPart("part_head", "Head Visor", Vec3(-0.22f, 1.50f, -0.22f), Vec3(0.44f, 0.44f, 0.44f), "bone_head", mat.id, 0xFF38BDF8.toInt()),
      boxPart("part_torso", "Armored Torso", Vec3(-0.30f, 0.78f, -0.18f), Vec3(0.60f, 0.72f, 0.36f), "bone_body", mat.id, 0xFF9D6CFF.toInt()),
      boxPart("part_rarm", "Right Heavy Arm", Vec3(-0.50f, 0.68f, -0.13f), Vec3(0.20f, 0.78f, 0.26f), "bone_rightArm", mat.id, 0xFFA3E635.toInt()),
      boxPart("part_larm", "Left Heavy Arm", Vec3(0.30f, 0.68f, -0.13f), Vec3(0.20f, 0.78f, 0.26f), "bone_leftArm", mat.id, 0xFFE056FD.toInt()),
      boxPart("part_rleg", "Right Leg", Vec3(-0.26f, 0.0f, -0.13f), Vec3(0.22f, 0.76f, 0.26f), "bone_rightLeg", mat.id, 0xFFFBBF24.toInt()),
      boxPart("part_lleg", "Left Leg", Vec3(0.04f, 0.0f, -0.13f), Vec3(0.22f, 0.76f, 0.26f), "bone_leftLeg", mat.id, 0xFF34D399.toInt()),
    )

    val nodes = parts.mapIndexed { idx, p ->
      SceneNode("node_$idx", p.name, meshPartIds = listOf(p.id), boneId = p.assignedBoneId)
    }

    return ModelAsset(
      id = UUID.randomUUID().toString(),
      name = "Iron Sentinel (Starter Template)",
      sourceFormat = SourceFormat.TEMPLATE,
      sourceFileName = "iron_sentinel.template",
      parts = parts,
      materials = listOf(mat),
      textures = listOf(tex),
      bones = bones,
      nodes = nodes,
      importReport = ImportReport(
        sourceFormat = SourceFormat.TEMPLATE,
        fileName = "iron_sentinel.template",
        partCount = parts.size,
        triangleCount = parts.sumOf { it.triangles.size },
        vertexCount = parts.sumOf { it.vertices.size },
        materialCount = 1,
        textureCount = 1,
        boneCount = bones.size,
        hasSkinWeights = false,
        diagnostics = listOf(
          ImportDiagnostic(
            ValidationSeverity.PASS,
            "STARTER_TEMPLATE",
            "Loaded built-in Iron Sentinel starter template with pre-mapped Bedrock bones.",
          )
        ),
      ),
    )
  }

  /**
   * A single connected mesh combining torso, head, arms, and legs into ONE MeshPart
   * so users can practice brush selection, cut-plane slicing, and anatomical separation.
   */
  fun createSingleMeshMascot(): ModelAsset {
    val tex = buildCheckerPaletteTexture(
      id = "tex_mascot",
      name = "unified_mascot.png",
      primaryArgb = 0xFF8B5CF6.toInt(),
      accentArgb = 0xFF38BDF8.toInt(),
      trimArgb = 0xFFF472B6.toInt(),
    )
    val mat = MaterialAsset("mat_mascot", "Unified Mascot Material", baseColorArgb = 0xFF8B5CF6.toInt(), textureId = tex.id)

    val verts = mutableListOf<Vertex>()
    val tris = mutableListOf<Triangle>()

    // Append torso, head, arms, legs into one connected/merged mesh part
    appendBox(verts, tris, Vec3(-0.24f, 0.75f, -0.14f), Vec3(0.48f, 0.72f, 0.28f), 0f, 0f, 0.5f, 0.5f)
    appendBox(verts, tris, Vec3(-0.20f, 1.47f, -0.20f), Vec3(0.40f, 0.40f, 0.40f), 0.5f, 0f, 1f, 0.5f)
    appendBox(verts, tris, Vec3(-0.46f, 0.78f, -0.11f), Vec3(0.22f, 0.68f, 0.22f), 0f, 0.5f, 0.5f, 1f)
    appendBox(verts, tris, Vec3(0.24f, 0.78f, -0.11f), Vec3(0.22f, 0.68f, 0.22f), 0f, 0.5f, 0.5f, 1f)
    appendBox(verts, tris, Vec3(-0.23f, 0.0f, -0.11f), Vec3(0.21f, 0.75f, 0.22f), 0.5f, 0.5f, 1f, 1f)
    appendBox(verts, tris, Vec3(0.02f, 0.0f, -0.11f), Vec3(0.21f, 0.75f, 0.22f), 0.5f, 0.5f, 1f, 1f)

    val mergedPart = MeshPart(
      id = "part_unified",
      name = "CombinedMascotMesh",
      vertices = verts,
      triangles = tris,
      materialId = mat.id,
      previewTintArgb = 0xFF9D6CFF.toInt(),
    )

    return ModelAsset(
      id = UUID.randomUUID().toString(),
      name = "Unsegmented Mascot (Practice Split)",
      sourceFormat = SourceFormat.TEMPLATE,
      sourceFileName = "unsegmented_mascot.template",
      parts = listOf(mergedPart),
      materials = listOf(mat),
      textures = listOf(tex),
      bones = emptyList(),
      nodes = listOf(SceneNode("node_0", "CombinedMascotMesh", meshPartIds = listOf(mergedPart.id))),
      importReport = ImportReport(
        sourceFormat = SourceFormat.TEMPLATE,
        fileName = "unsegmented_mascot.template",
        partCount = 1,
        triangleCount = tris.size,
        vertexCount = verts.size,
        materialCount = 1,
        textureCount = 1,
        boneCount = 0,
        hasSkinWeights = false,
        diagnostics = listOf(
          ImportDiagnostic(
            ValidationSeverity.WARNING,
            "SINGLE_MESH_UNRIGGED",
            "This starter template is intentionally one unrigged mesh. Use Connected Components, Cut Plane, or Brush Selection in Segmentation to split it.",
          )
        ),
      ),
    )
  }

  private fun boxPart(
    id: String,
    name: String,
    min: Vec3,
    size: Vec3,
    boneId: String,
    matId: String,
    tint: Int,
  ): MeshPart {
    val verts = mutableListOf<Vertex>()
    val tris = mutableListOf<Triangle>()
    appendBox(verts, tris, min, size, 0f, 0f, 1f, 1f)
    return MeshPart(
      id = id,
      name = name,
      vertices = verts,
      triangles = tris,
      materialId = matId,
      assignedBoneId = boneId,
      previewTintArgb = tint,
    )
  }

  private fun appendBox(
    verts: MutableList<Vertex>,
    tris: MutableList<Triangle>,
    min: Vec3,
    size: Vec3,
    u0: Float,
    v0: Float,
    u1: Float,
    v1: Float,
  ) {
    val x0 = min.x
    val y0 = min.y
    val z0 = min.z
    val x1 = min.x + size.x
    val y1 = min.y + size.y
    val z1 = min.z + size.z

    fun quad(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, n: Vec3) {
      val b = verts.size
      verts += Vertex(p0, n, Vec2(u0, v0))
      verts += Vertex(p1, n, Vec2(u1, v0))
      verts += Vertex(p2, n, Vec2(u1, v1))
      verts += Vertex(p3, n, Vec2(u0, v1))
      tris += Triangle(b, b + 1, b + 2)
      tris += Triangle(b, b + 2, b + 3)
    }

    quad(Vec3(x0, y1, z0), Vec3(x1, y1, z0), Vec3(x1, y0, z0), Vec3(x0, y0, z0), Vec3(0f, 0f, -1f))
    quad(Vec3(x1, y1, z1), Vec3(x0, y1, z1), Vec3(x0, y0, z1), Vec3(x1, y0, z1), Vec3(0f, 0f, 1f))
    quad(Vec3(x1, y1, z0), Vec3(x1, y1, z1), Vec3(x1, y0, z1), Vec3(x1, y0, z0), Vec3(1f, 0f, 0f))
    quad(Vec3(x0, y1, z1), Vec3(x0, y1, z0), Vec3(x0, y0, z0), Vec3(x0, y0, z1), Vec3(-1f, 0f, 0f))
    quad(Vec3(x0, y1, z1), Vec3(x1, y1, z1), Vec3(x1, y1, z0), Vec3(x0, y1, z0), Vec3(0f, 1f, 0f))
    quad(Vec3(x0, y0, z0), Vec3(x1, y0, z0), Vec3(x1, y0, z1), Vec3(x0, y0, z1), Vec3(0f, -1f, 0f))
  }

  private fun buildCheckerPaletteTexture(
    id: String,
    name: String,
    primaryArgb: Int,
    accentArgb: Int,
    trimArgb: Int,
  ): TextureAsset {
    val w = 64
    val h = 64
    val pixels = IntArray(w * h)
    for (y in 0 until h) {
      for (x in 0 until w) {
        val px = when {
          y < 16 && x < 32 -> primaryArgb
          y < 16 -> accentArgb
          x % 8 == 0 || y % 8 == 0 -> trimArgb
          ((x / 4) + (y / 4)) % 2 == 0 -> primaryArgb
          else -> accentArgb
        }
        pixels[y * w + x] = px
      }
    }
    return TextureAsset(id = id, name = name, width = w, height = h, argbPixels = pixels, hasTransparency = false)
  }

  /**
   * Builds a rigged 6-part humanoid model from a standalone PNG/JPG texture.
   * When the image matches a 64x64 or 64x32 Minecraft skin sheet, standard Bedrock UV regions
   * are mapped to Head, Body, Right Arm, Left Arm, Right Leg, and Left Leg; otherwise UVs span [0, 1].
   */
  fun createTexturedHumanoid(
    texture: TextureAsset,
    slim: Boolean = false,
    projectName: String = texture.name.substringBeforeLast('.').ifBlank { "Imported Skin" },
  ): ModelAsset {
    val isMcSheet = texture.width == 64 && (texture.height == 64 || texture.height == 32)
    val is64x64 = texture.width == 64 && texture.height == 64
    val mat = MaterialAsset(
      id = "mat_imported_tex",
      name = texture.name,
      baseColorArgb = 0xFFFFFFFF.toInt(),
      textureId = texture.id,
      alphaMode = if (texture.hasTransparency) "MASK" else "OPAQUE",
    )

    val bones = listOf(
      Bone("bone_root", "root", null, Vec3(0f, 0f, 0f), Vec3.ZERO, BedrockBoneType.ROOT),
      Bone("bone_body", "body", "bone_root", Vec3(0f, 0.75f, 0f), Vec3.ZERO, BedrockBoneType.BODY),
      Bone("bone_head", "head", "bone_body", Vec3(0f, 1.50f, 0f), Vec3.ZERO, BedrockBoneType.HEAD),
      Bone("bone_rightArm", "rightArm", "bone_body", Vec3(-0.375f, 1.38f, 0f), Vec3.ZERO, BedrockBoneType.RIGHT_ARM),
      Bone("bone_leftArm", "leftArm", "bone_body", Vec3(0.375f, 1.38f, 0f), Vec3.ZERO, BedrockBoneType.LEFT_ARM),
      Bone("bone_rightLeg", "rightLeg", "bone_root", Vec3(-0.125f, 0.75f, 0f), Vec3.ZERO, BedrockBoneType.RIGHT_LEG),
      Bone("bone_leftLeg", "leftLeg", "bone_root", Vec3(0.125f, 0.75f, 0f), Vec3.ZERO, BedrockBoneType.LEFT_LEG),
    )

    fun mcPart(
      id: String,
      name: String,
      min: Vec3,
      size: Vec3,
      boneId: String,
      tint: Int,
      uvX: Int,
      uvY: Int,
      bw: Int,
      bh: Int,
      bd: Int,
    ): MeshPart {
      if (!isMcSheet) return boxPart(id, name, min, size, boneId, mat.id, tint)
      val verts = mutableListOf<Vertex>()
      val tris = mutableListOf<Triangle>()
      val tw = texture.width.toFloat()
      val th = texture.height.toFloat()

      fun faceQuad(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, n: Vec3, px: Int, py: Int, pw: Int, ph: Int) {
        val u0 = px / tw
        val v0 = py / th
        val u1 = (px + pw) / tw
        val v1 = (py + ph) / th
        val b = verts.size
        verts += Vertex(p0, n, Vec2(u0, v0))
        verts += Vertex(p1, n, Vec2(u1, v0))
        verts += Vertex(p2, n, Vec2(u1, v1))
        verts += Vertex(p3, n, Vec2(u0, v1))
        tris += Triangle(b, b + 1, b + 2)
        tris += Triangle(b, b + 2, b + 3)
      }

      val x0 = min.x; val y0 = min.y; val z0 = min.z
      val x1 = min.x + size.x; val y1 = min.y + size.y; val z1 = min.z + size.z
      // Top, Bottom, Right, Front, Left, Back in standard MC skin layout
      faceQuad(Vec3(x0, y1, z0), Vec3(x1, y1, z0), Vec3(x1, y1, z1), Vec3(x0, y1, z1), Vec3(0f, 1f, 0f), uvX + bd, uvY, bw, bd)
      faceQuad(Vec3(x0, y0, z1), Vec3(x1, y0, z1), Vec3(x1, y0, z0), Vec3(x0, y0, z0), Vec3(0f, -1f, 0f), uvX + bd + bw, uvY, bw, bd)
      faceQuad(Vec3(x0, y1, z1), Vec3(x0, y1, z0), Vec3(x0, y0, z0), Vec3(x0, y0, z1), Vec3(-1f, 0f, 0f), uvX, uvY + bd, bd, bh)
      faceQuad(Vec3(x1, y1, z1), Vec3(x0, y1, z1), Vec3(x0, y0, z1), Vec3(x1, y0, z1), Vec3(0f, 0f, 1f), uvX + bd, uvY + bd, bw, bh)
      faceQuad(Vec3(x1, y1, z0), Vec3(x1, y1, z1), Vec3(x1, y0, z1), Vec3(x1, y0, z0), Vec3(1f, 0f, 0f), uvX + bd + bw, uvY + bd, bd, bh)
      faceQuad(Vec3(x0, y1, z0), Vec3(x1, y1, z0), Vec3(x1, y0, z0), Vec3(x0, y0, z0), Vec3(0f, 0f, -1f), uvX + bd + bw + bd, uvY + bd, bw, bh)

      return MeshPart(id, name, verts, tris, mat.id, assignedBoneId = boneId, previewTintArgb = tint)
    }

    val armW = if (slim) 3 else 4
    val armMeters = if (slim) 0.1875f else 0.25f
    val parts = listOf(
      mcPart("part_head", "Head", Vec3(-0.25f, 1.50f, -0.25f), Vec3(0.50f, 0.50f, 0.50f), "bone_head", 0xFF38BDF8.toInt(), 0, 0, 8, 8, 8),
      mcPart("part_body", "Body", Vec3(-0.25f, 0.75f, -0.125f), Vec3(0.50f, 0.75f, 0.25f), "bone_body", 0xFF9D6CFF.toInt(), 16, 16, 8, 12, 4),
      mcPart("part_rarm", "Right Arm", Vec3(-0.25f - armMeters, 0.75f, -0.125f), Vec3(armMeters, 0.75f, 0.25f), "bone_rightArm", 0xFFA3E635.toInt(), 40, 16, armW, 12, 4),
      mcPart(
        "part_larm",
        "Left Arm",
        Vec3(0.25f, 0.75f, -0.125f),
        Vec3(armMeters, 0.75f, 0.25f),
        "bone_leftArm",
        0xFFE056FD.toInt(),
        if (is64x64) 32 else 40,
        if (is64x64) 48 else 16,
        armW,
        12,
        4,
      ),
      mcPart("part_rleg", "Right Leg", Vec3(-0.25f, 0f, -0.125f), Vec3(0.25f, 0.75f, 0.25f), "bone_rightLeg", 0xFFFBBF24.toInt(), 0, 16, 4, 12, 4),
      mcPart(
        "part_lleg",
        "Left Leg",
        Vec3(0f, 0f, -0.125f),
        Vec3(0.25f, 0.75f, 0.25f),
        "bone_leftLeg",
        0xFF34D399.toInt(),
        if (is64x64) 16 else 0,
        if (is64x64) 48 else 16,
        4,
        12,
        4,
      ),
    )

    val nodes = parts.mapIndexed { idx, p ->
      SceneNode("node_$idx", p.name, meshPartIds = listOf(p.id), boneId = p.assignedBoneId)
    }

    return ModelAsset(
      id = UUID.randomUUID().toString(),
      name = projectName,
      sourceFormat = SourceFormat.IMAGE,
      sourceFileName = texture.name,
      parts = parts,
      materials = listOf(mat),
      textures = listOf(texture),
      bones = bones,
      nodes = nodes,
      importReport = ImportReport(
        sourceFormat = SourceFormat.IMAGE,
        fileName = texture.name,
        partCount = parts.size,
        triangleCount = parts.sumOf { it.triangles.size },
        vertexCount = parts.sumOf { it.vertices.size },
        materialCount = 1,
        textureCount = 1,
        boneCount = bones.size,
        hasSkinWeights = false,
        diagnostics = listOf(
          ImportDiagnostic(
            ValidationSeverity.PASS,
            if (isMcSheet) "MINECRAFT_SKIN_SHEET" else "TEXTURE_WRAPPED_HUMANOID",
            if (isMcSheet) {
              "Detected ${texture.width}x${texture.height} Minecraft skin texture and mapped standard UV regions to a rigged 3D humanoid."
            } else {
              "Wrapped ${texture.width}x${texture.height} image onto a rigged 3D humanoid base. Use UV tools in the Texture tab to adjust mapping."
            },
          )
        ),
      ),
    )
  }
}
