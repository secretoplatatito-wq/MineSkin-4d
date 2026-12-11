package com.mineskin4d.core.model

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec2(val u: Float, val v: Float)

data class Vec3(val x: Float, val y: Float, val z: Float) {
  operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
  operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
  operator fun times(scalar: Float) = Vec3(x * scalar, y * scalar, z * scalar)
  operator fun div(scalar: Float) = Vec3(x / scalar, y / scalar, z / scalar)

  fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

  fun cross(other: Vec3): Vec3 =
    Vec3(
      y * other.z - z * other.y,
      z * other.x - x * other.z,
      x * other.y - y * other.x,
    )

  fun lengthSquared(): Float = x * x + y * y + z * z

  fun length(): Float = sqrt(lengthSquared())

  fun normalized(): Vec3 {
    val len = length()
    return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
  }

  companion object {
    val ZERO = Vec3(0f, 0f, 0f)
    val ONE = Vec3(1f, 1f, 1f)
  }
}

data class Quat(val x: Float, val y: Float, val z: Float, val w: Float) {
  companion object {
    val IDENTITY = Quat(0f, 0f, 0f, 1f)

    fun fromEulerDegrees(rxDeg: Float, ryDeg: Float, rzDeg: Float): Quat {
      val rx = Math.toRadians(rxDeg.toDouble()).toFloat() * 0.5f
      val ry = Math.toRadians(ryDeg.toDouble()).toFloat() * 0.5f
      val rz = Math.toRadians(rzDeg.toDouble()).toFloat() * 0.5f
      val cx = cos(rx)
      val sx = sin(rx)
      val cy = cos(ry)
      val sy = sin(ry)
      val cz = cos(rz)
      val sz = sin(rz)
      return Quat(
        x = sx * cy * cz - cx * sy * sz,
        y = cx * sy * cz + sx * cy * sz,
        z = cx * cy * sz - sx * sy * cz,
        w = cx * cy * cz + sx * sy * sz,
      )
    }
  }
}

/** Column-major 4x4 transform matrix. */
data class Mat4(val values: FloatArray) {
  init {
    require(values.size == 16) { "Mat4 requires 16 floats" }
  }

  fun transformPoint(v: Vec3): Vec3 {
    val x = values[0] * v.x + values[4] * v.y + values[8] * v.z + values[12]
    val y = values[1] * v.x + values[5] * v.y + values[9] * v.z + values[13]
    val z = values[2] * v.x + values[6] * v.y + values[10] * v.z + values[14]
    val w = values[3] * v.x + values[7] * v.y + values[11] * v.z + values[15]
    return if (abs(w) > 1e-6f && abs(w - 1f) > 1e-6f) Vec3(x / w, y / w, z / w) else Vec3(x, y, z)
  }

  fun transformDirection(v: Vec3): Vec3 {
    val x = values[0] * v.x + values[4] * v.y + values[8] * v.z
    val y = values[1] * v.x + values[5] * v.y + values[9] * v.z
    val z = values[2] * v.x + values[6] * v.y + values[10] * v.z
    return Vec3(x, y, z).normalized()
  }

  operator fun times(other: Mat4): Mat4 {
    val out = FloatArray(16)
    for (col in 0 until 4) {
      for (row in 0 until 4) {
        var sum = 0f
        for (k in 0 until 4) {
          sum += values[k * 4 + row] * other.values[col * 4 + k]
        }
        out[col * 4 + row] = sum
      }
    }
    return Mat4(out)
  }

  override fun equals(other: Any?): Boolean = other is Mat4 && values.contentEquals(other.values)
  override fun hashCode(): Int = values.contentHashCode()

  companion object {
    fun identity(): Mat4 =
      Mat4(
        floatArrayOf(
          1f, 0f, 0f, 0f,
          0f, 1f, 0f, 0f,
          0f, 0f, 1f, 0f,
          0f, 0f, 0f, 1f,
        )
      )

    fun translation(t: Vec3): Mat4 =
      Mat4(
        floatArrayOf(
          1f, 0f, 0f, 0f,
          0f, 1f, 0f, 0f,
          0f, 0f, 1f, 0f,
          t.x, t.y, t.z, 1f,
        )
      )

    fun trs(translation: Vec3, rotation: Quat, scale: Vec3): Mat4 {
      val x2 = rotation.x + rotation.x
      val y2 = rotation.y + rotation.y
      val z2 = rotation.z + rotation.z
      val xx = rotation.x * x2
      val xy = rotation.x * y2
      val xz = rotation.x * z2
      val yy = rotation.y * y2
      val yz = rotation.y * z2
      val zz = rotation.z * z2
      val wx = rotation.w * x2
      val wy = rotation.w * y2
      val wz = rotation.w * z2

      return Mat4(
        floatArrayOf(
          (1f - (yy + zz)) * scale.x,
          (xy + wz) * scale.x,
          (xz - wy) * scale.x,
          0f,
          (xy - wz) * scale.y,
          (1f - (xx + zz)) * scale.y,
          (yz + wx) * scale.y,
          0f,
          (xz + wy) * scale.z,
          (yz - wx) * scale.z,
          (1f - (xx + yy)) * scale.z,
          0f,
          translation.x,
          translation.y,
          translation.z,
          1f,
        )
      )
    }

    fun rotationAroundPivot(pivot: Vec3, eulerDeg: Vec3): Mat4 {
      val toOrigin = translation(pivot * -1f)
      val rot = trs(Vec3.ZERO, Quat.fromEulerDegrees(eulerDeg.x, eulerDeg.y, eulerDeg.z), Vec3.ONE)
      val back = translation(pivot)
      return back * rot * toOrigin
    }
  }
}

data class BoundingBox(val min: Vec3, val max: Vec3) {
  val size: Vec3 get() = max - min
  val center: Vec3 get() = Vec3((min.x + max.x) * 0.5f, (min.y + max.y) * 0.5f, (min.z + max.z) * 0.5f)
  val isValid: Boolean get() = min.x <= max.x && min.y <= max.y && min.z <= max.z

  companion object {
    fun fromPoints(points: Iterable<Vec3>): BoundingBox {
      var minX = Float.POSITIVE_INFINITY
      var minY = Float.POSITIVE_INFINITY
      var minZ = Float.POSITIVE_INFINITY
      var maxX = Float.NEGATIVE_INFINITY
      var maxY = Float.NEGATIVE_INFINITY
      var maxZ = Float.NEGATIVE_INFINITY
      var any = false
      for (p in points) {
        any = true
        minX = min(minX, p.x)
        minY = min(minY, p.y)
        minZ = min(minZ, p.z)
        maxX = max(maxX, p.x)
        maxY = max(maxY, p.y)
        maxZ = max(maxZ, p.z)
      }
      return if (!any) BoundingBox(Vec3.ZERO, Vec3.ZERO)
      else BoundingBox(Vec3(minX, minY, minZ), Vec3(maxX, maxY, maxZ))
    }
  }
}

data class SkinWeight(
  val boneIndex: Int,
  val weight: Float,
)

data class Vertex(
  val position: Vec3,
  val normal: Vec3 = Vec3(0f, 1f, 0f),
  val uv: Vec2 = Vec2(0f, 0f),
  val skinWeights: List<SkinWeight> = emptyList(),
)

data class Triangle(
  val i0: Int,
  val i1: Int,
  val i2: Int,
  val materialIndex: Int = 0,
)

enum class BedrockBoneType(
  val id: String,
  val displayName: String,
  val defaultParent: String?,
  val isStandardHumanoid: Boolean = false,
) {
  ROOT("root", "Root", null, isStandardHumanoid = true),
  BODY("body", "Body / Torso", "root", isStandardHumanoid = true),
  HEAD("head", "Head", "body", isStandardHumanoid = true),
  RIGHT_ARM("rightArm", "Right Arm", "body", isStandardHumanoid = true),
  LEFT_ARM("leftArm", "Left Arm", "body", isStandardHumanoid = true),
  RIGHT_LEG("rightLeg", "Right Leg", "root", isStandardHumanoid = true),
  LEFT_LEG("leftLeg", "Left Leg", "root", isStandardHumanoid = true),
  WING_LEFT("wingLeft", "Left Wing", "body"),
  WING_RIGHT("wingRight", "Right Wing", "body"),
  WHEEL("wheel", "Wheel / Rotor", "root"),
  SPIKE("spike", "Spike / Horn", "body"),
  SWORD("sword", "Sword / Weapon", "rightArm"),
  SHIELD("shield", "Shield / Offhand", "leftArm"),
  TAIL("tail", "Tail", "body"),
  CAPE("cape", "Cape / Cloak", "body"),
  ACCESSORY("accessory", "Accessory", "body"),
  CUSTOM("custom", "Custom Bone", "body");

  companion object {
    fun fromId(id: String?): BedrockBoneType? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
  }
}

data class MeshPart(
  val id: String,
  val name: String,
  val vertices: List<Vertex>,
  val triangles: List<Triangle>,
  val materialId: String? = null,
  val visible: Boolean = true,
  val assignedBoneId: String? = null,
  val sourceNodeName: String? = null,
  val previewTintArgb: Int = 0xFF9D6CFF.toInt(),
) {
  val bounds: BoundingBox by lazy { BoundingBox.fromPoints(vertices.map { it.position }) }
  val hasSkinWeights: Boolean by lazy { vertices.any { it.skinWeights.isNotEmpty() } }
}

data class TextureAsset(
  val id: String,
  val name: String,
  val width: Int,
  val height: Int,
  val argbPixels: IntArray,
  val sourceRelativePath: String? = null,
  val hasTransparency: Boolean = false,
  val isMissingFallback: Boolean = false,
) {
  override fun equals(other: Any?): Boolean =
    other is TextureAsset && id == other.id && width == other.width && height == other.height && argbPixels.contentEquals(other.argbPixels)

  override fun hashCode(): Int = id.hashCode() * 31 + argbPixels.contentHashCode()
}

data class MaterialAsset(
  val id: String,
  val name: String,
  val baseColorArgb: Int = 0xFFD9DFF2.toInt(),
  val textureId: String? = null,
  val alphaMode: String = "OPAQUE",
  val doubleSided: Boolean = false,
)

data class Bone(
  val id: String,
  val name: String,
  val parentId: String? = null,
  val pivot: Vec3 = Vec3.ZERO,
  val rotationDeg: Vec3 = Vec3.ZERO,
  val targetBedrockBone: BedrockBoneType = BedrockBoneType.CUSTOM,
  val sourceArmatureBone: String? = null,
)

data class SceneNode(
  val id: String,
  val name: String,
  val parentId: String? = null,
  val localTransform: Mat4 = Mat4.identity(),
  val meshPartIds: List<String> = emptyList(),
  val boneId: String? = null,
)

enum class SourceFormat(val label: String, val extensions: List<String>) {
  GLB("glTF Binary (.glb)", listOf("glb")),
  GLTF("glTF 2.0 (.gltf)", listOf("gltf")),
  OBJ("Wavefront OBJ (.obj + .mtl)", listOf("obj")),
  BEDROCK_GEO("Bedrock Geometry (.geo.json)", listOf("json", "geo.json")),
  BLOCKBENCH("Blockbench (.bbmodel)", listOf("bbmodel")),
  ZIP("Project / Resource Archive (.zip / .mcpack)", listOf("zip", "mcpack")),
  IMAGE("Skin Texture (.png / .jpg)", listOf("png", "jpg", "jpeg")),
  TEMPLATE("Built-in Starter Template", listOf("template")),
}

data class ImportDiagnostic(
  val severity: ValidationSeverity,
  val code: String,
  val message: String,
  val detail: String = "",
)

data class ImportReport(
  val sourceFormat: SourceFormat,
  val fileName: String,
  val partCount: Int,
  val triangleCount: Int,
  val vertexCount: Int,
  val materialCount: Int,
  val textureCount: Int,
  val boneCount: Int,
  val hasSkinWeights: Boolean,
  val diagnostics: List<ImportDiagnostic>,
)

data class ModelAsset(
  val id: String,
  val name: String,
  val sourceFormat: SourceFormat,
  val sourceFileName: String,
  val parts: List<MeshPart>,
  val materials: List<MaterialAsset>,
  val textures: List<TextureAsset>,
  val bones: List<Bone>,
  val nodes: List<SceneNode>,
  val importReport: ImportReport,
) {
  val bounds: BoundingBox
    get() {
      val pts = parts.filter { it.visible }.flatMap { it.vertices }.map { it.position }
      return BoundingBox.fromPoints(pts)
    }

  val totalTriangles: Int get() = parts.sumOf { it.triangles.size }
  val totalVertices: Int get() = parts.sumOf { it.vertices.size }
}

data class RigMapping(
  val partToBoneId: Map<String, String> = emptyMap(),
  val sourceToTargetBone: Map<String, String> = emptyMap(),
  val notes: List<String> = emptyList(),
)

enum class ProfilePreset(
  val title: String,
  val badge: String,
  val description: String,
) {
  STANDARD_3D(
    title = "Standard / 3D",
    badge = "3D",
    description = "Conservative cuboid resolution and 64x64/128x128 texture targets for broad mobile compatibility.",
  ),
  ENHANCED_4D(
    title = "Enhanced / 4D",
    badge = "4D",
    description = "Balanced multi-part cuboid detail with accessory bones and 256x256 texture atlas.",
  ),
  ADVANCED_8D(
    title = "Advanced / 8D",
    badge = "8D",
    description = "High-density voxelization with strict performance & experimental compatibility warnings.",
  ),
  CUSTOM(
    title = "Custom Profile",
    badge = "PRO",
    description = "User-configured voxel grid, greedy merge, UV scale, and cube budget.",
  ),
}

data class ConversionProfile(
  val preset: ProfilePreset = ProfilePreset.ENHANCED_4D,
  val voxelResolutionPerUnit: Int = 10,
  val textureResolution: Int = 256,
  val greedyCubeMerge: Boolean = true,
  val maxRecommendedCubes: Int = 350,
  val targetGeometryFormatVersion: String = "1.12.0",
  val pixelArtNearestFilter: Boolean = true,
  val useFlatColorFallbackWhenMissingTexture: Boolean = true,
  val preserveSourceTextureDetails: Boolean = true,
  val unitScaleToBedrockPixels: Float = 16f,
  val colorQuantizeStep: Int = 16,
  val surfaceDetailLevel: Int = 2, // 0=Palette Only, 1=Low (2px), 2=Auto/Balanced (up to 4px), 3=High (up to 8px)
  val optimizeToBudget: Boolean = false,
) {
  companion object {
    fun forPreset(preset: ProfilePreset): ConversionProfile =
      when (preset) {
        ProfilePreset.STANDARD_3D ->
          ConversionProfile(
            preset = preset,
            voxelResolutionPerUnit = 6,
            textureResolution = 128,
            greedyCubeMerge = true,
            maxRecommendedCubes = 160,
            targetGeometryFormatVersion = "1.12.0",
            colorQuantizeStep = 24,
            surfaceDetailLevel = 1,
          )
        ProfilePreset.ENHANCED_4D ->
          ConversionProfile(
            preset = preset,
            voxelResolutionPerUnit = 10,
            textureResolution = 256,
            greedyCubeMerge = true,
            maxRecommendedCubes = 350,
            targetGeometryFormatVersion = "1.12.0",
            colorQuantizeStep = 16,
            surfaceDetailLevel = 2,
          )
        ProfilePreset.ADVANCED_8D ->
          ConversionProfile(
            preset = preset,
            voxelResolutionPerUnit = 16,
            textureResolution = 512,
            greedyCubeMerge = true,
            maxRecommendedCubes = 750,
            targetGeometryFormatVersion = "1.21.0",
            colorQuantizeStep = 12,
            surfaceDetailLevel = 3,
          )
        ProfilePreset.CUSTOM ->
          ConversionProfile(
            preset = ProfilePreset.CUSTOM,
            voxelResolutionPerUnit = 12,
            textureResolution = 256,
            greedyCubeMerge = true,
            maxRecommendedCubes = 450,
            targetGeometryFormatVersion = "1.21.0",
            colorQuantizeStep = 16,
            surfaceDetailLevel = 2,
            optimizeToBudget = true,
          )
      }
  }
}

data class BedrockFaceUv(
  val uv: Pair<Float, Float>,
  val uvSize: Pair<Float, Float>,
)

data class BedrockUvSpec(
  val boxUv: Pair<Float, Float>? = null,
  val perFace: Map<String, BedrockFaceUv> = emptyMap(),
)

data class BedrockCube(
  val origin: Vec3,
  val size: Vec3,
  val pivot: Vec3? = null,
  val rotation: Vec3? = null,
  val inflate: Float = 0f,
  val mirror: Boolean = false,
  val uv: BedrockUvSpec = BedrockUvSpec(boxUv = 0f to 0f),
)

data class BedrockBone(
  val name: String,
  val parent: String? = null,
  val pivot: Vec3 = Vec3.ZERO,
  val rotation: Vec3 = Vec3.ZERO,
  val cubes: List<BedrockCube> = emptyList(),
)

data class BedrockGeometry(
  val formatVersion: String = "1.12.0",
  val identifier: String = "geometry.mineskin.custom_player",
  val textureWidth: Int = 256,
  val textureHeight: Int = 256,
  val visibleBoundsWidth: Float = 2f,
  val visibleBoundsHeight: Float = 2.5f,
  val visibleBoundsOffset: Vec3 = Vec3(0f, 1.25f, 0f),
  val bones: List<BedrockBone> = emptyList(),
) {
  val totalCubes: Int get() = bones.sumOf { it.cubes.size }
}

enum class ComplexityRating(val label: String) {
  LOW("Low (Mobile Friendly)"),
  MODERATE("Moderate"),
  HIGH("High (May lag on low-end devices)"),
  EXTREME("Extreme (Exceeds recommended budget)"),
}

data class ConversionReport(
  val sourceTriangles: Int,
  val outputCubes: Int,
  val outputBones: Int,
  val textureWidth: Int,
  val textureHeight: Int,
  val complexityRating: ComplexityRating,
  val simplifiedParts: List<String>,
  val warnings: List<String>,
  val deterministicHash: String,
)

enum class ExportRoute(
  val title: String,
  val badge: String,
  val fileExtension: String,
  val isExperimental: Boolean,
  val summary: String,
) {
  STANDARD_SKIN_PACK(
    title = "Standard Bedrock Skin Pack",
    badge = "OFFICIAL ROUTE",
    fileExtension = "mcpack",
    isExperimental = false,
    summary = "Exports manifest.json + skins.json + skin PNG using standard geometry.humanoid.custom / customSlim.",
  ),
  EXPERIMENTAL_PLAYER_RESOURCE_PACK(
    title = "Experimental Custom Player Resource Pack",
    badge = "EXPERIMENTAL",
    fileExtension = "mcpack",
    isExperimental = true,
    summary = "Overrides minecraft:player client entity & geometry locally. Not a Dressing Room skin; global local override.",
  ),
  SOURCE_PROJECT_BUNDLE(
    title = "MineSkin Source Project Bundle",
    badge = "BACKUP / ARCHIVE",
    fileExtension = "zip",
    isExperimental = false,
    summary = "Archives project JSON, generated Bedrock geometry, baked textures, validation report, and optional source files.",
  ),
}

data class ExportFileEntry(
  val relativePath: String,
  val bytes: ByteArray,
) {
  override fun equals(other: Any?): Boolean =
    other is ExportFileEntry && relativePath == other.relativePath && bytes.contentEquals(other.bytes)

  override fun hashCode(): Int = relativePath.hashCode() * 31 + bytes.contentHashCode()
}

data class ExportPackage(
  val route: ExportRoute,
  val fileName: String,
  val files: List<ExportFileEntry>,
  val installGuide: List<String>,
  val rollbackGuide: List<String>,
)

enum class ValidationSeverity { PASS, WARNING, ERROR }

enum class FixTarget(val label: String) {
  NONE("Inspect"),
  OUTLINER("Open Outliner"),
  SEGMENTATION("Open Segmentation"),
  RIGGING("Open Rigging"),
  ANIMATION("Open Animation"),
  PARTICLES("Open Particles"),
  TEXTURE_UV("Open Texture & UV"),
  CONVERSION("Open Conversion"),
  COMPATIBILITY("Open Compatibility"),
}

data class ValidationIssue(
  val severity: ValidationSeverity,
  val file: String,
  val field: String,
  val title: String,
  val explanation: String,
  val fixTarget: FixTarget = FixTarget.NONE,
)

enum class ProjectStatus(val label: String) {
  DRAFT("Draft"),
  SEGMENTED("Segmented"),
  RIGGED("Rigged"),
  CONVERTED("Converted"),
  VALIDATED("Validated"),
  ARCHIVED("Archived"),
}

enum class AnimationMode(val label: String) {
  MINECRAFT_DEFAULT("Minecraft Default"),
  CUSTOM("Custom Animation"),
}

enum class MinecraftDefaultAnimation(val label: String) {
  REST("Rest Pose"),
  IDLE("Idle Breathe"),
  WALK("Walk Cycle"),
  RUN("Run Cycle"),
  JUMP("Jump / Airborne"),
  ARM_SWING("Attack / Arm Swing"),
  SNEAK("Sneak Crouch"),
  FLY_GLIDE("Elytra / Wing Glide"),
}

enum class Axis3D(val label: String) {
  X("X (Pitch)"),
  Y("Y (Yaw)"),
  Z("Z (Roll)"),
}

enum class MotionPreset(val label: String) {
  STATIC("Keyframe / Static"),
  FLAP_WINGS("Flap Wings"),
  SPIN_WHEELS("Spin Wheels (360°)"),
  SWORD_SLASH("Sword Slash"),
  PULSE_SPIKES("Pulse / Flare Spikes"),
  SWAY_TAIL_CAPE("Sway Tail / Cape"),
  BOB_HOVER("Hover / Bob"),
}

data class BoneKeyframe(
  val timeSec: Float,
  val rotationDeg: Vec3 = Vec3.ZERO,
  val positionOffset: Vec3 = Vec3.ZERO,
)

data class BoneAnimationTrack(
  val boneId: String,
  val preset: MotionPreset = MotionPreset.STATIC,
  val axis: Axis3D = Axis3D.X,
  val speed: Float = 1.0f,
  val amplitudeDeg: Float = 28f,
  val phaseOffsetDeg: Float = 0f,
  val keyframes: List<BoneKeyframe> = emptyList(),
)

data class CustomAnimationClip(
  val id: String,
  val name: String,
  val loop: Boolean = true,
  val lengthSec: Float = 2.0f,
  val tracks: List<BoneAnimationTrack> = emptyList(),
)

enum class ParticlePreset(
  val label: String,
  val bedrockId: String,
  val defaultColorArgb: Int,
  val isCustomJson: Boolean = false,
) {
  CUSTOM_SPARKLE("Custom Sparkle / Aura", "mineskin:custom_sparkle", 0xFF9D6CFF.toInt(), isCustomJson = true),
  FLAME("Vanilla Flame", "minecraft:flame_particle", 0xFFFF7A18.toInt()),
  SOUL_FLAME("Soul Flame", "minecraft:soul_flame_particle", 0xFF38BDF8.toInt()),
  END_ROD("End Rod Glow", "minecraft:endrod", 0xFFF8FAFC.toInt()),
  CRIT_SPARK("Critical Spark", "minecraft:critical_hit_emitter", 0xFFFBBF24.toInt()),
  DRAGON_BREATH("Dragon Trail", "minecraft:dragon_breath_trail", 0xFFE056FD.toInt()),
}

data class ParticleAttachment(
  val id: String,
  val name: String,
  val boneId: String,
  val preset: ParticlePreset = ParticlePreset.CUSTOM_SPARKLE,
  val particleIdentifier: String = preset.bedrockId,
  val isCustomJson: Boolean = preset.isCustomJson,
  val offset: Vec3 = Vec3.ZERO,
  val colorArgb: Int = preset.defaultColorArgb,
  val ratePerSec: Float = 14f,
  val particleSize: Float = 0.08f,
  val speed: Float = 0.65f,
  val enabled: Boolean = true,
)

data class SkinProject(
  val schemaVersion: Int = 2,
  val id: String,
  val name: String,
  val createdAtEpochMs: Long,
  val updatedAtEpochMs: Long,
  val status: ProjectStatus = ProjectStatus.DRAFT,
  val archived: Boolean = false,
  val slimModel: Boolean = false,
  val includeSourceInBundle: Boolean = false,
  val model: ModelAsset,
  val rigMapping: RigMapping = RigMapping(),
  val conversionProfile: ConversionProfile = ConversionProfile.forPreset(ProfilePreset.ENHANCED_4D),
  val convertedGeometry: BedrockGeometry? = null,
  val bakedAtlasTexture: TextureAsset? = null,
  val conversionReport: ConversionReport? = null,
  val animationMode: AnimationMode = AnimationMode.MINECRAFT_DEFAULT,
  val defaultMinecraftAnim: MinecraftDefaultAnimation = MinecraftDefaultAnimation.IDLE,
  val customAnimations: List<CustomAnimationClip> = emptyList(),
  val activeCustomAnimationId: String? = null,
  val particleAttachments: List<ParticleAttachment> = emptyList(),
)

enum class CompatibilityStatus(val label: String) {
  DOCUMENTED("Documented"),
  TESTED_BY_MINESKIN("Tested by MineSkin"),
  EXPERIMENTAL("Experimental"),
  KNOWN_ISSUE_REPORTED("Known issue reported"),
  UNSUPPORTED("Unsupported"),
  UNKNOWN("Unknown"),
}

enum class MinecraftPlatform(val label: String) {
  ANDROID("Android"),
  WINDOWS("Windows"),
  IOS("iOS / iPadOS"),
  CONSOLE("Console (Closed Platform)"),
}

data class CompatibilityRecord(
  val normalizedVersion: String,
  val displayVersion: String,
  val releaseDate: String,
  val releaseTitle: String,
  val standardSkinPackStatus: CompatibilityStatus,
  val experimentalResourcePackStatus: CompatibilityStatus,
  val geometrySchemaStatus: CompatibilityStatus,
  val gameRenderingStatus: CompatibilityStatus,
  val notes: String,
  val sourceTitle: String,
  val sourceUrl: String,
  val lastCheckedDate: String,
)

data class BedrockTestReport(
  val id: String,
  val recordedAtEpochMs: Long,
  val bedrockVersionInput: String,
  val normalizedVersion: String,
  val platform: MinecraftPlatform,
  val route: ExportRoute,
  val profilePreset: ProfilePreset,
  val renderResult: String,
  val animationResult: String,
  val heldItemResult: String,
  val transparencyResult: String,
  val notesOrErrorLog: String,
)

data class CompatibilityAssessment(
  val inputVersion: String,
  val normalizedVersion: String,
  val platform: MinecraftPlatform,
  val route: ExportRoute,
  val overallStatus: CompatibilityStatus,
  val routeCapabilities: List<String>,
  val warnings: List<String>,
  val matchedRecord: CompatibilityRecord?,
)
