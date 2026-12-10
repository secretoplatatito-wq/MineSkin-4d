package com.mineskin4d.core.rigging

import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.Bone
import com.mineskin4d.core.model.BoundingBox
import com.mineskin4d.core.model.Mat4
import com.mineskin4d.core.model.ModelAsset
import com.mineskin4d.core.model.RigMapping
import com.mineskin4d.core.model.ValidationIssue
import com.mineskin4d.core.model.ValidationSeverity
import com.mineskin4d.core.model.FixTarget
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.segmentation.MeshSegmenter
import kotlin.math.sin

enum class PosePreviewMode(val label: String) {
  REST("Rest Pose"),
  IDLE("Idle Breathe"),
  WALK("Walk Cycle"),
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

  /** Ensures a ModelAsset has standard Bedrock bones and maps unmapped parts using spatial suggestions. */
  fun autoGuidedRig(model: ModelAsset): Pair<ModelAsset, RigMapping> {
    val baseBones = if (model.bones.isEmpty()) {
      createDefaultHumanoidBones(model.bounds)
    } else {
      model.bones
    }
    val boneByType = baseBones.associateBy { it.targetBedrockBone }
    val bounds = model.bounds
    val mappingNotes = mutableListOf<String>()
    val partToBone = mutableMapOf<String, String>()

    val updatedParts = model.parts.map { part ->
      val existingBone = part.assignedBoneId?.let { id -> baseBones.firstOrNull { it.id == id } }
      if (existingBone != null) {
        partToBone[part.id] = existingBone.id
        part
      } else {
        val suggestion = MeshSegmenter.suggestPartAssignment(part, bounds)
        val targetBone = boneByType[suggestion.suggestedBone]
          ?: baseBones.firstOrNull { it.targetBedrockBone == BedrockBoneType.BODY }
          ?: baseBones.first()
        partToBone[part.id] = targetBone.id
        mappingNotes += "${part.name} -> ${targetBone.name} (${suggestion.confidenceLabel}: ${suggestion.rationale})"
        part.copy(assignedBoneId = targetBone.id)
      }
    }

    val sourceToTarget = baseBones.associate { (it.sourceArmatureBone ?: it.name) to it.targetBedrockBone.id }
    val updatedModel = model.copy(bones = baseBones, parts = updatedParts)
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

  /** Computes world transforms for each bone ID at [phaseSeconds] for viewport pose preview. */
  fun evaluatePoseTransforms(
    bones: List<Bone>,
    mode: PosePreviewMode,
    phaseSeconds: Float,
  ): Map<String, Mat4> {
    val byId = bones.associateBy { it.id }
    val localMats = HashMap<String, Mat4>()

    for (bone in bones) {
      val animRot = when (mode) {
        PosePreviewMode.REST -> Vec3.ZERO
        PosePreviewMode.IDLE -> when (bone.targetBedrockBone) {
          BedrockBoneType.HEAD -> Vec3(sin(phaseSeconds * 1.6f) * 3f, sin(phaseSeconds * 0.9f) * 5f, 0f)
          BedrockBoneType.RIGHT_ARM -> Vec3(0f, 0f, -3f - sin(phaseSeconds * 1.8f) * 2.5f)
          BedrockBoneType.LEFT_ARM -> Vec3(0f, 0f, 3f + sin(phaseSeconds * 1.8f) * 2.5f)
          else -> Vec3.ZERO
        }
        PosePreviewMode.WALK -> {
          val swing = sin(phaseSeconds * 5.0f) * 32f
          when (bone.targetBedrockBone) {
            BedrockBoneType.RIGHT_ARM -> Vec3(swing, 0f, 0f)
            BedrockBoneType.LEFT_ARM -> Vec3(-swing, 0f, 0f)
            BedrockBoneType.RIGHT_LEG -> Vec3(-swing * 0.9f, 0f, 0f)
            BedrockBoneType.LEFT_LEG -> Vec3(swing * 0.9f, 0f, 0f)
            BedrockBoneType.HEAD -> Vec3(0f, sin(phaseSeconds * 2.5f) * 6f, 0f)
            else -> Vec3.ZERO
          }
        }
        PosePreviewMode.ARM_SWING -> {
          val swing = sin(phaseSeconds * 4.2f) * 48f
          when (bone.targetBedrockBone) {
            BedrockBoneType.RIGHT_ARM -> Vec3(-swing.coerceAtLeast(-15f) - 25f, 0f, -6f)
            BedrockBoneType.LEFT_ARM -> Vec3(swing * 0.25f, 0f, 4f)
            else -> Vec3.ZERO
          }
        }
      }
      val totalEuler = bone.rotationDeg + animRot
      localMats[bone.id] = Mat4.rotationAroundPivot(bone.pivot, totalEuler)
    }

    val worldMats = HashMap<String, Mat4>()
    val visiting = HashSet<String>()
    fun worldFor(id: String): Mat4 {
      worldMats[id]?.let { return it }
      if (!visiting.add(id)) return Mat4.identity() // cycle guard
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
