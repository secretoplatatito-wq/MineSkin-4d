package com.mineskin4d.core.rigging

import com.mineskin4d.core.model.AnimationMode
import com.mineskin4d.core.model.Axis3D
import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.Bone
import com.mineskin4d.core.model.BoneAnimationTrack
import com.mineskin4d.core.model.BoneKeyframe
import com.mineskin4d.core.model.BoundingBox
import com.mineskin4d.core.model.CustomAnimationClip
import com.mineskin4d.core.model.FixTarget
import com.mineskin4d.core.model.Mat4
import com.mineskin4d.core.model.MeshPart
import com.mineskin4d.core.model.MinecraftDefaultAnimation
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.MotionPreset
import com.mineskin4d.core.model.RigMapping
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.ValidationIssue
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.segmentation.MeshSegmenter
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class PosePreviewMode(val label: String) {
  REST("Rest Pose"),
  IDLE("Idle Breathe"),
  WALK("Walk Cycle"),
  RUN("Run Cycle"),
  JUMP("Jump"),
  ARM_SWING("Arm Swing"),
}

object RigEngine {

  /** Creates a standard Bedrock humanoid bone hierarchy positioned proportionally to [bounds]. */
  fun createDefaultHumanoidBones(bounds: BoundingBox): List<Bone> {
    val h = bounds.size.y.coerceAtLeast(1.0f)
    val minY = bounds.min.y
    val cx = bounds.center.x
    val cz = bounds.center.z
    val armX = (bounds.size.x * 0.34f).coerceAtLeast(0.25f)
    val legX = (bounds.size.x * 0.14f).coerceAtLeast(0.11f)

    return listOf(
      Bone("bone_root", "root", null, Vec3(cx, minY, cz), Vec3.ZERO, BedrockBoneType.ROOT),
      Bone("bone_body", "body", "bone_root", Vec3(cx, minY + h * 0.42f, cz), Vec3.ZERO, BedrockBoneType.BODY),
      Bone("bone_head", "head", "bone_body", Vec3(cx, minY + h * 0.78f, cz), Vec3.ZERO, BedrockBoneType.HEAD),
      Bone("bone_rightArm", "rightArm", "bone_body", Vec3(cx - armX, minY + h * 0.74f, cz), Vec3.ZERO, BedrockBoneType.RIGHT_ARM),
      Bone("bone_leftArm", "leftArm", "bone_body", Vec3(cx + armX, minY + h * 0.74f, cz), Vec3.ZERO, BedrockBoneType.LEFT_ARM),
      Bone("bone_rightLeg", "rightLeg", "bone_root", Vec3(cx - legX, minY + h * 0.42f, cz), Vec3.ZERO, BedrockBoneType.RIGHT_LEG),
      Bone("bone_leftLeg", "leftLeg", "bone_root", Vec3(cx + legX, minY + h * 0.42f, cz), Vec3.ZERO, BedrockBoneType.LEFT_LEG),
    )
  }

  /** Computes an ergonomic joint pivot from [part] bounds and bone role (wing hinge, wheel axle, sword grip, etc.). */
  fun computeSmartPivotForPart(part: MeshPart, type: BedrockBoneType): Vec3 {
    val b = part.bounds
    return when (type) {
      BedrockBoneType.HEAD -> Vec3(b.center.x, b.min.y, b.center.z)
      BedrockBoneType.RIGHT_ARM, BedrockBoneType.LEFT_ARM -> Vec3(b.center.x, b.max.y - b.size.y * 0.14f, b.center.z)
      BedrockBoneType.RIGHT_LEG, BedrockBoneType.LEFT_LEG -> Vec3(b.center.x, b.max.y - b.size.y * 0.08f, b.center.z)
      BedrockBoneType.WING_LEFT -> Vec3(b.min.x, b.center.y, b.max.z)
      BedrockBoneType.WING_RIGHT -> Vec3(b.max.x, b.center.y, b.max.z)
      BedrockBoneType.WHEEL -> b.center
      BedrockBoneType.SWORD, BedrockBoneType.SHIELD -> Vec3(b.center.x, b.min.y + b.size.y * 0.2f, b.center.z)
      BedrockBoneType.CAPE -> Vec3(b.center.x, b.max.y, b.center.z)
      BedrockBoneType.TAIL -> Vec3(b.center.x, b.center.y, b.max.z)
      else -> b.center
    }
  }

  /** Creates a uniquely named child bone with smart pivot & parent for any accessory/mechanical part. */
  fun createChildBoneForPart(
    existingBones: List<Bone>,
    part: MeshPart,
    boneType: BedrockBoneType,
    preferredName: String? = null,
    explicitParentId: String? = null,
  ): Bone {
    val usedNames = existingBones.map { it.name.lowercase() }.toHashSet()
    val rawBase = (preferredName ?: part.name)
      .lowercase()
      .replace(Regex("[^a-z0-9]+"), "_")
      .trim('_')
      .ifBlank { boneType.id }
      .let { if (it.first().isDigit()) "${boneType.id}_$it" else it }
    var candidate = rawBase
    var suffix = 2
    while (candidate.lowercase() in usedNames) {
      candidate = "${rawBase}_$suffix"
      suffix++
    }
    val parentId = explicitParentId
      ?: boneType.defaultParent?.let { parentBedrock ->
        existingBones.firstOrNull { it.targetBedrockBone.id == parentBedrock }?.id
      }
      ?: existingBones.firstOrNull { it.targetBedrockBone == BedrockBoneType.BODY }?.id
      ?: existingBones.firstOrNull()?.id

    return Bone(
      id = "bone_${UUID.randomUUID().toString().take(8)}",
      name = candidate,
      parentId = parentId,
      pivot = computeSmartPivotForPart(part, boneType),
      targetBedrockBone = boneType,
    )
  }

  /**
   * Ensures a ModelAsset has standard Bedrock bones, automatically creates dedicated child joint bones
   * for wings, wheels, spikes, swords, tails, capes, or extra parts on 15+ part models,
   * and maps unmapped parts using spatial + name suggestions.
   */
  fun autoGuidedRig(model: ModelAsset, autoCreatePartBones: Boolean = true): Pair<ModelAsset, RigMapping> {
    val mutableBones = (if (model.bones.isEmpty()) {
      createDefaultHumanoidBones(model.bounds)
    } else {
      model.bones
    }).toMutableList()

    val bounds = model.bounds
    val mappingNotes = mutableListOf<String>()
    val partToBone = mutableMapOf<String, String>()

    val updatedParts = model.parts.map { part ->
      val existingBone = part.assignedBoneId?.let { id -> mutableBones.firstOrNull { it.id == id } }
      if (existingBone != null) {
        partToBone[part.id] = existingBone.id
        part
      } else {
        val suggestion = MeshSegmenter.suggestPartAssignment(part, bounds)
        val shouldSpawnDedicated = autoCreatePartBones && (
          !suggestion.suggestedBone.isStandardHumanoid ||
            (model.parts.size > 12 && suggestion.suggestedBone == BedrockBoneType.BODY && "torso" !in part.name.lowercase() && "body" !in part.name.lowercase())
          )
        val targetBone = if (shouldSpawnDedicated) {
          val spawnType = if (suggestion.suggestedBone.isStandardHumanoid) BedrockBoneType.ACCESSORY else suggestion.suggestedBone
          createChildBoneForPart(mutableBones, part, spawnType).also { mutableBones += it }
        } else {
          mutableBones.firstOrNull { it.targetBedrockBone == suggestion.suggestedBone }
            ?: mutableBones.firstOrNull { it.targetBedrockBone == BedrockBoneType.BODY }
            ?: mutableBones.first()
        }
        partToBone[part.id] = targetBone.id
        mappingNotes += "${part.name} -> ${targetBone.name} (${suggestion.confidenceLabel}: ${suggestion.rationale})"
        part.copy(assignedBoneId = targetBone.id)
      }
    }

    val sourceToTarget = mutableBones.associate { (it.sourceArmatureBone ?: it.name) to it.targetBedrockBone.id }
    val updatedModel = model.copy(bones = mutableBones, parts = updatedParts)
    return updatedModel to RigMapping(partToBone, sourceToTarget, mappingNotes)
  }

  fun validateRig(model: ModelAsset): List<ValidationIssue> {
    val issues = mutableListOf<ValidationIssue>()
    val bones = model.bones
    if (bones.isEmpty()) {
      issues += ValidationIssue(
        ValidationSeverity.ERROR,
        "rig",
        "bones",
        "No skeleton bones defined",
        "Use Guided Auto-Rig or add Bedrock bones (head, body, arms, legs) before exporting.",
        FixTarget.RIGGING,
      )
      return issues
    }

    val byId = bones.associateBy { it.id }
    val seenNames = mutableSetOf<String>()
    for (bone in bones) {
      if (!seenNames.add(bone.name.lowercase())) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          "geometry.json",
          "bones[${bone.name}]",
          "Duplicate bone name '${bone.name}'",
          "Bedrock geometry requires every bone name to be unique.",
          FixTarget.RIGGING,
        )
      }
      if (bone.parentId != null && bone.parentId !in byId) {
        issues += ValidationIssue(
          ValidationSeverity.ERROR,
          "geometry.json",
          "bones[${bone.name}].parent",
          "Invalid parent reference on '${bone.name}'",
          "Parent bone '${bone.parentId}' does not exist.",
          FixTarget.RIGGING,
        )
      }
      if (bone.pivot.length() > 8f) {
        issues += ValidationIssue(
          ValidationSeverity.WARNING,
          "geometry.json",
          "bones[${bone.name}].pivot",
          "Extreme pivot offset on '${bone.name}'",
          "Pivot (${bone.pivot.x}, ${bone.pivot.y}, ${bone.pivot.z}) is far from origin and may swing off-screen.",
          FixTarget.RIGGING,
        )
      }
      // Cycle check
      val visited = mutableSetOf(bone.id)
      var curr = bone.parentId
      while (curr != null) {
        if (!visited.add(curr)) {
          issues += ValidationIssue(
            ValidationSeverity.ERROR,
            "geometry.json",
            "bones[${bone.name}].parent",
            "Bone hierarchy cycle detected at '${bone.name}'",
            "A bone cannot be an ancestor of itself.",
            FixTarget.RIGGING,
          )
          break
        }
        curr = byId[curr]?.parentId
      }
    }

    val unassigned = model.parts.filter { it.assignedBoneId == null || it.assignedBoneId !in byId }
    if (unassigned.isNotEmpty()) {
      issues += ValidationIssue(
        ValidationSeverity.WARNING,
        "rig",
        "parts",
        "${unassigned.size} mesh part(s) unassigned",
        "Unassigned parts (${unassigned.joinToString { it.name }}) will default to 'body' on conversion.",
        FixTarget.RIGGING,
      )
    }

    val requiredTypes = listOf(BedrockBoneType.HEAD, BedrockBoneType.BODY)
    val coveredTypes = model.parts.mapNotNull { p -> byId[p.assignedBoneId]?.targetBedrockBone }.toSet()
    for (req in requiredTypes) {
      if (req !in coveredTypes) {
        issues += ValidationIssue(
          ValidationSeverity.WARNING,
          "rig",
          req.id,
          "No mesh assigned to ${req.displayName}",
          "Humanoids usually assign geometry to '${req.id}'. Verify your segmentation and bone mapping.",
          FixTarget.SEGMENTATION,
        )
      }
    }

    if (model.parts.any { it.hasSkinWeights }) {
      issues += ValidationIssue(
        ValidationSeverity.WARNING,
        "rig",
        "skinWeights",
        "Weighted armature converted to rigid bone groups",
        "Bedrock cube geometry does not evaluate smooth vertex skin weights; vertices follow their primary bone.",
        FixTarget.RIGGING,
      )
    }

    if (issues.isEmpty()) {
      issues += ValidationIssue(
        ValidationSeverity.PASS,
        "rig",
        "hierarchy",
        "Rig hierarchy valid (${bones.size} bones)",
        "All bone names, parent links, and part assignments passed validation.",
      )
    }
    return issues
  }

  /** Generates a smart default CustomAnimationClip tailored to every humanoid & mechanical bone in the rig. */
  fun autoGenerateCustomAnimationClip(bones: List<Bone>, name: String = "Custom 4D Motion"): CustomAnimationClip {
    val tracks = bones.mapNotNull { bone ->
      when (bone.targetBedrockBone) {
        BedrockBoneType.WING_LEFT -> BoneAnimationTrack(bone.id, MotionPreset.FLAP_WINGS, Axis3D.Y, speed = 1.6f, amplitudeDeg = 34f, phaseOffsetDeg = 0f)
        BedrockBoneType.WING_RIGHT -> BoneAnimationTrack(bone.id, MotionPreset.FLAP_WINGS, Axis3D.Y, speed = 1.6f, amplitudeDeg = -34f, phaseOffsetDeg = 0f)
        BedrockBoneType.WHEEL -> BoneAnimationTrack(bone.id, MotionPreset.SPIN_WHEELS, Axis3D.X, speed = 2.0f, amplitudeDeg = 360f)
        BedrockBoneType.SPIKE -> BoneAnimationTrack(bone.id, MotionPreset.PULSE_SPIKES, Axis3D.Z, speed = 2.2f, amplitudeDeg = 16f)
        BedrockBoneType.SWORD -> BoneAnimationTrack(bone.id, MotionPreset.SWORD_SLASH, Axis3D.X, speed = 1.3f, amplitudeDeg = 42f)
        BedrockBoneType.TAIL, BedrockBoneType.CAPE -> BoneAnimationTrack(bone.id, MotionPreset.SWAY_TAIL_CAPE, Axis3D.X, speed = 1.4f, amplitudeDeg = 20f)
        BedrockBoneType.HEAD -> BoneAnimationTrack(bone.id, MotionPreset.BOB_HOVER, Axis3D.Y, speed = 1.0f, amplitudeDeg = 10f)
        else -> null
      }
    }
    return CustomAnimationClip(
      id = "anim_${UUID.randomUUID().toString().take(8)}",
      name = name,
      loop = true,
      lengthSec = 2.0f,
      tracks = tracks,
    )
  }

  /** Computes world transforms for each bone ID at [phaseSeconds] for simple pose preview modes. */
  fun evaluatePoseTransforms(
    bones: List<Bone>,
    mode: PosePreviewMode,
    phaseSeconds: Float,
  ): Map<String, Mat4> {
    val mapped = when (mode) {
      PosePreviewMode.REST -> MinecraftDefaultAnimation.REST
      PosePreviewMode.IDLE -> MinecraftDefaultAnimation.IDLE
      PosePreviewMode.WALK -> MinecraftDefaultAnimation.WALK
      PosePreviewMode.RUN -> MinecraftDefaultAnimation.RUN
      PosePreviewMode.JUMP -> MinecraftDefaultAnimation.JUMP
      PosePreviewMode.ARM_SWING -> MinecraftDefaultAnimation.ARM_SWING
    }
    return evaluateMinecraftDefaultTransforms(bones, mapped, phaseSeconds)
  }

  /** Evaluates either Minecraft Default animations OR Custom Animation clips for live 3D workbench playback. */
  fun evaluateProjectTransforms(
    project: SkinProject,
    phaseSeconds: Float,
    forcePoseMode: PosePreviewMode? = null,
  ): Map<String, Mat4> {
    val bones = project.model.bones
    if (bones.isEmpty()) return emptyMap()
    if (forcePoseMode != null && forcePoseMode != PosePreviewMode.REST && project.animationMode == AnimationMode.MINECRAFT_DEFAULT) {
      return evaluatePoseTransforms(bones, forcePoseMode, phaseSeconds)
    }
    if (project.animationMode == AnimationMode.MINECRAFT_DEFAULT) {
      return evaluateMinecraftDefaultTransforms(bones, project.defaultMinecraftAnim, phaseSeconds)
    }
    val clip = project.customAnimations.firstOrNull { it.id == project.activeCustomAnimationId }
      ?: project.customAnimations.firstOrNull()
      ?: return evaluateMinecraftDefaultTransforms(bones, project.defaultMinecraftAnim, phaseSeconds)
    return evaluateCustomClipTransforms(bones, clip, phaseSeconds)
  }

  fun evaluateMinecraftDefaultTransforms(
    bones: List<Bone>,
    anim: MinecraftDefaultAnimation,
    phaseSeconds: Float,
  ): Map<String, Mat4> {
    return solveBoneWorldMatrices(bones) { bone ->
      val animRot = when (anim) {
        MinecraftDefaultAnimation.REST -> Vec3.ZERO
        MinecraftDefaultAnimation.IDLE -> when (bone.targetBedrockBone) {
          BedrockBoneType.HEAD -> Vec3(sin(phaseSeconds * 1.6f) * 3f, sin(phaseSeconds * 0.9f) * 5f, 0f)
          BedrockBoneType.RIGHT_ARM -> Vec3(0f, 0f, -3f - sin(phaseSeconds * 1.8f) * 2.5f)
          BedrockBoneType.LEFT_ARM -> Vec3(0f, 0f, 3f + sin(phaseSeconds * 1.8f) * 2.5f)
          BedrockBoneType.WING_LEFT -> Vec3(0f, 8f + sin(phaseSeconds * 1.8f) * 4f, 0f)
          BedrockBoneType.WING_RIGHT -> Vec3(0f, -8f - sin(phaseSeconds * 1.8f) * 4f, 0f)
          BedrockBoneType.CAPE, BedrockBoneType.TAIL -> Vec3(6f + sin(phaseSeconds * 2.0f) * 4f, 0f, 0f)
          else -> Vec3.ZERO
        }
        MinecraftDefaultAnimation.WALK -> {
          val swing = sin(phaseSeconds * 5.0f) * 32f
          when (bone.targetBedrockBone) {
            BedrockBoneType.RIGHT_ARM -> Vec3(swing, 0f, 0f)
            BedrockBoneType.LEFT_ARM -> Vec3(-swing, 0f, 0f)
            BedrockBoneType.RIGHT_LEG -> Vec3(-swing * 0.9f, 0f, 0f)
            BedrockBoneType.LEFT_LEG -> Vec3(swing * 0.9f, 0f, 0f)
            BedrockBoneType.HEAD -> Vec3(0f, sin(phaseSeconds * 2.5f) * 6f, 0f)
            BedrockBoneType.WING_LEFT -> Vec3(0f, 12f + sin(phaseSeconds * 5.0f) * 6f, 0f)
            BedrockBoneType.WING_RIGHT -> Vec3(0f, -12f - sin(phaseSeconds * 5.0f) * 6f, 0f)
            BedrockBoneType.WHEEL -> Vec3((phaseSeconds * 180f) % 360f, 0f, 0f)
            BedrockBoneType.CAPE, BedrockBoneType.TAIL -> Vec3(14f + sin(phaseSeconds * 5.0f) * 6f, 0f, 0f)
            else -> Vec3.ZERO
          }
        }
        MinecraftDefaultAnimation.RUN -> {
          val swing = sin(phaseSeconds * 9.5f) * 58f
          when (bone.targetBedrockBone) {
            BedrockBoneType.BODY -> Vec3(14f, 0f, 0f)
            BedrockBoneType.RIGHT_ARM -> Vec3(swing, 0f, -8f)
            BedrockBoneType.LEFT_ARM -> Vec3(-swing, 0f, 8f)
            BedrockBoneType.RIGHT_LEG -> Vec3(-swing * 1.05f, 0f, 0f)
            BedrockBoneType.LEFT_LEG -> Vec3(swing * 1.05f, 0f, 0f)
            BedrockBoneType.HEAD -> Vec3(-8f, sin(phaseSeconds * 4.5f) * 5f, 0f)
            BedrockBoneType.WING_LEFT -> Vec3(0f, 22f + sin(phaseSeconds * 9.5f) * 14f, 0f)
            BedrockBoneType.WING_RIGHT -> Vec3(0f, -22f - sin(phaseSeconds * 9.5f) * 14f, 0f)
            BedrockBoneType.WHEEL -> Vec3((phaseSeconds * 360f) % 360f, 0f, 0f)
            BedrockBoneType.CAPE, BedrockBoneType.TAIL -> Vec3(28f + sin(phaseSeconds * 9.5f) * 10f, 0f, 0f)
            else -> Vec3.ZERO
          }
        }
        MinecraftDefaultAnimation.JUMP -> {
          val apex = abs(sin(phaseSeconds * 3.8f))
          when (bone.targetBedrockBone) {
            BedrockBoneType.RIGHT_ARM -> Vec3(-18f - apex * 95f, 0f, -16f)
            BedrockBoneType.LEFT_ARM -> Vec3(-18f - apex * 95f, 0f, 16f)
            BedrockBoneType.RIGHT_LEG -> Vec3(-12f - apex * 24f, 0f, 0f)
            BedrockBoneType.LEFT_LEG -> Vec3(10f + apex * 20f, 0f, 0f)
            BedrockBoneType.WING_LEFT -> Vec3(0f, 15f + apex * 32f, 12f)
            BedrockBoneType.WING_RIGHT -> Vec3(0f, -15f - apex * 32f, -12f)
            BedrockBoneType.CAPE, BedrockBoneType.TAIL -> Vec3(24f + apex * 22f, 0f, 0f)
            else -> Vec3.ZERO
          }
        }
        MinecraftDefaultAnimation.ARM_SWING -> {
          val swing = sin(phaseSeconds * 4.2f) * 48f
          when (bone.targetBedrockBone) {
            BedrockBoneType.RIGHT_ARM -> Vec3(-swing.coerceAtLeast(-15f) - 25f, 0f, -6f)
            BedrockBoneType.LEFT_ARM -> Vec3(swing * 0.25f, 0f, 4f)
            BedrockBoneType.SWORD -> Vec3(-swing * 0.35f, 0f, 0f)
            else -> Vec3.ZERO
          }
        }
        MinecraftDefaultAnimation.SNEAK -> when (bone.targetBedrockBone) {
          BedrockBoneType.BODY -> Vec3(24f, 0f, 0f)
          BedrockBoneType.RIGHT_ARM -> Vec3(-12f, 0f, -4f)
          BedrockBoneType.LEFT_ARM -> Vec3(-12f, 0f, 4f)
          BedrockBoneType.RIGHT_LEG -> Vec3(-14f, 0f, 0f)
          BedrockBoneType.LEFT_LEG -> Vec3(-14f, 0f, 0f)
          else -> Vec3.ZERO
        }
        MinecraftDefaultAnimation.FLY_GLIDE -> {
          val flap = sin(phaseSeconds * 6.5f) * 28f
          when (bone.targetBedrockBone) {
            BedrockBoneType.BODY -> Vec3(18f, 0f, 0f)
            BedrockBoneType.WING_LEFT -> Vec3(0f, 22f + flap, 10f)
            BedrockBoneType.WING_RIGHT -> Vec3(0f, -22f - flap, -10f)
            BedrockBoneType.CAPE -> Vec3(35f + flap * 0.4f, 0f, 0f)
            else -> Vec3.ZERO
          }
        }
      }
      animRot to Vec3.ZERO
    }
  }

  fun evaluateCustomClipTransforms(
    bones: List<Bone>,
    clip: CustomAnimationClip,
    phaseSeconds: Float,
  ): Map<String, Mat4> {
    val len = clip.lengthSec.coerceAtLeast(0.25f)
    val tClip = if (clip.loop) (phaseSeconds % len + len) % len else phaseSeconds.coerceIn(0f, len)
    val trackByBoneId = clip.tracks.associateBy { it.boneId }

    return solveBoneWorldMatrices(bones) { bone ->
      val track = trackByBoneId[bone.id]
      if (track == null) {
        Vec3.ZERO to Vec3.ZERO
      } else {
        evaluateTrackAt(track, tClip, phaseSeconds)
      }
    }
  }

  private fun evaluateTrackAt(track: BoneAnimationTrack, clipTime: Float, totalSeconds: Float): Pair<Vec3, Vec3> {
    var rot = Vec3.ZERO
    var pos = Vec3.ZERO

    if (track.keyframes.isNotEmpty()) {
      val sorted = track.keyframes.sortedBy { it.timeSec }
      val (kfRot, kfPos) = interpolateKeyframes(sorted, clipTime)
      rot += kfRot
      pos += kfPos
    }

    val t = totalSeconds * track.speed + (track.phaseOffsetDeg / 360f)
    val wave = sin(t * 3.1415927f * 2f)
    val procRot = when (track.preset) {
      MotionPreset.STATIC -> Vec3.ZERO
      MotionPreset.FLAP_WINGS -> axisVec(track.axis, wave * track.amplitudeDeg)
      MotionPreset.SPIN_WHEELS -> axisVec(track.axis, (t * 180f) % 360f)
      MotionPreset.SWORD_SLASH -> Vec3(
        -abs(wave) * track.amplitudeDeg,
        cos(t * 3.1415927f * 2f) * (track.amplitudeDeg * 0.25f),
        wave * 10f,
      )
      MotionPreset.PULSE_SPIKES -> {
        val pulse = (sin(t * 6.28318f) * 0.5f + 0.5f)
        pos += Vec3(0f, pulse * 0.04f, pulse * 0.04f)
        axisVec(track.axis, pulse * track.amplitudeDeg)
      }
      MotionPreset.SWAY_TAIL_CAPE -> Vec3(
        abs(wave) * (track.amplitudeDeg * 0.5f) + 8f,
        wave * (track.amplitudeDeg * 0.45f),
        0f,
      )
      MotionPreset.BOB_HOVER -> {
        pos += Vec3(0f, wave * 0.06f, 0f)
        axisVec(track.axis, wave * (track.amplitudeDeg * 0.35f))
      }
    }
    return (rot + procRot) to pos
  }

  private fun interpolateKeyframes(kfs: List<BoneKeyframe>, t: Float): Pair<Vec3, Vec3> {
    if (kfs.size == 1 || t <= kfs.first().timeSec) return kfs.first().rotationDeg to kfs.first().positionOffset
    if (t >= kfs.last().timeSec) return kfs.last().rotationDeg to kfs.last().positionOffset
    for (i in 0 until kfs.lastIndex) {
      val a = kfs[i]
      val b = kfs[i + 1]
      if (t in a.timeSec..b.timeSec) {
        val span = (b.timeSec - a.timeSec).coerceAtLeast(1e-4f)
        val alpha = ((t - a.timeSec) / span).coerceIn(0f, 1f)
        val r = a.rotationDeg + (b.rotationDeg - a.rotationDeg) * alpha
        val p = a.positionOffset + (b.positionOffset - a.positionOffset) * alpha
        return r to p
      }
    }
    return kfs.last().rotationDeg to kfs.last().positionOffset
  }

  private fun axisVec(axis: Axis3D, deg: Float): Vec3 = when (axis) {
    Axis3D.X -> Vec3(deg, 0f, 0f)
    Axis3D.Y -> Vec3(0f, deg, 0f)
    Axis3D.Z -> Vec3(0f, 0f, deg)
  }

  private fun solveBoneWorldMatrices(
    bones: List<Bone>,
    evaluator: (Bone) -> Pair<Vec3, Vec3>,
  ): Map<String, Mat4> {
    val byId = bones.associateBy { it.id }
    val localMats = HashMap<String, Mat4>()
    for (bone in bones) {
      val (animRot, animPos) = evaluator(bone)
      val totalEuler = bone.rotationDeg + animRot
      val rotMat = Mat4.rotationAroundPivot(bone.pivot, totalEuler)
      localMats[bone.id] = if (animPos != Vec3.ZERO) Mat4.translation(animPos) * rotMat else rotMat
    }

    val worldMats = HashMap<String, Mat4>()
    val visiting = HashSet<String>()
    fun worldFor(id: String): Mat4 {
      worldMats[id]?.let { return it }
      if (!visiting.add(id)) return Mat4.identity()
      val bone = byId[id] ?: return Mat4.identity()
      val local = localMats[id] ?: Mat4.identity()
      val parentMat = bone.parentId?.let { worldFor(it) } ?: Mat4.identity()
      val combined = parentMat * local
      visiting.remove(id)
      worldMats[id] = combined
      return combined
    }

    for (b in bones) worldFor(b.id)
    return worldMats
  }
}
