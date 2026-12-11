package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FilterCenterFocus
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.HelperTipCard
import com.example.ui.components.PillBadge
import com.example.ui.components.ValidationIssueCard
import com.example.ui.theme.AcidLime
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepLimeContainer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.WarmAmber
import com.example.viewport.SelectionToolMode
import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.Bone
import com.mineskin4d.core.model.ConversionProfile
import com.mineskin4d.core.model.ProfilePreset
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.TextureAsset
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.rigging.PosePreviewMode
import com.mineskin4d.core.rigging.RigEngine
import com.mineskin4d.core.segmentation.CutPlane
import com.mineskin4d.core.segmentation.CutPreviewResult
import com.mineskin4d.core.segmentation.MeshSegmenter
import com.mineskin4d.core.texture.TextureAtlasBaker
import kotlin.math.roundToInt

@Composable
fun OutlinerPanel(
  project: SkinProject,
  selectedPartId: String?,
  onSelectPart: (String) -> Unit,
  onToggleVisible: (String) -> Unit,
  onIsolate: (String) -> Unit,
  onRename: (String, String) -> Unit,
  onDuplicate: (String) -> Unit,
  onMergeNext: (String) -> Unit,
  onDelete: (String) -> Unit,
) {
  var renamePartId by remember { mutableStateOf<String?>(null) }
  var renameValue by remember { mutableStateOf("") }
  val bonesById = remember(project.model.bones) { project.model.bones.associateBy { it.id } }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text("Scene Outliner (${project.model.parts.size} parts • ${project.model.bones.size} bones)", style = MaterialTheme.typography.titleSmall)
    project.model.parts.forEach { part ->
      val selected = part.id == selectedPartId
      val assignedBone = part.assignedBoneId?.let { bonesById[it]?.name } ?: "Unassigned"
      Card(
        colors = CardDefaults.cardColors(
          containerColor = if (selected) DeepVioletContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = if (selected) BorderStroke(1.dp, ElectricViolet) else null,
        modifier = Modifier.fillMaxWidth().clickable { onSelectPart(part.id) },
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(part.name, style = MaterialTheme.typography.titleSmall)
              Text(
                "${part.triangles.size} tris • Bone: $assignedBone",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(onClick = { onToggleVisible(part.id) }) {
              Icon(
                if (part.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                contentDescription = "Toggle visibility",
              )
            }
            IconButton(onClick = { onIsolate(part.id) }) {
              Icon(Icons.Outlined.FilterCenterFocus, contentDescription = "Isolate part")
            }
            IconButton(onClick = { renamePartId = part.id; renameValue = part.name }) {
              Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = "Rename part")
            }
            IconButton(onClick = { onDuplicate(part.id) }) {
              Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate part")
            }
            if (project.model.parts.size > 1) {
              IconButton(onClick = { onMergeNext(part.id) }) {
                Icon(Icons.AutoMirrored.Outlined.MergeType, contentDescription = "Merge with next part")
              }
              IconButton(onClick = { onDelete(part.id) }) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete part")
              }
            }
          }
        }
      }
    }
  }

  renamePartId?.let { pid ->
    AlertDialog(
      onDismissRequest = { renamePartId = null },
      title = { Text("Rename Mesh Part") },
      text = {
        OutlinedTextField(
          value = renameValue,
          onValueChange = { renameValue = it },
          label = { Text("Part Name") },
          singleLine = true,
        )
      },
      confirmButton = {
        Button(onClick = { onRename(pid, renameValue); renamePartId = null }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { renamePartId = null }) { Text("Cancel") } },
    )
  }
}

@Composable
fun SegmentationPanel(
  project: SkinProject,
  selectedPartId: String?,
  selectedTriangles: Set<Int>,
  toolMode: SelectionToolMode,
  cutPreviewResult: CutPreviewResult?,
  onSetToolMode: (SelectionToolMode) -> Unit,
  onClearSelection: () -> Unit,
  onApplySymmetry: () -> Unit,
  onSplitConnectedComponents: () -> Unit,
  onSplitByMaterial: () -> Unit,
  onSeparateTriangles: (String) -> Unit,
  onPreviewCutPlane: (CutPlane?, Boolean) -> Unit,
  onCommitCutPlane: () -> Unit,
) {
  val part = project.model.parts.firstOrNull { it.id == selectedPartId } ?: project.model.parts.firstOrNull()
  var newPartName by remember(part?.id) { mutableStateOf("${part?.name ?: "part"}_piece") }
  var cutAxis by remember { mutableIntStateOf(1) } // 0=X, 1=Y, 2=Z
  var cutOffset by remember(part?.id) { mutableFloatStateOf(part?.bounds?.center?.y ?: 1.0f) }
  var generateCap by remember { mutableStateOf(true) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    HelperTipCard(
      title = "Single-Mesh Separation",
      body = "If moving one limb moves the whole model, separate connected islands first or paint/slice triangles with Brush, Flood Region, or Cut Plane.",
    )

    part?.let { p ->
      val suggestion = remember(p.id, project.model.bounds) {
        MeshSegmenter.suggestPartAssignment(p, project.model.bounds)
      }
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Active Part: ${p.name}", style = MaterialTheme.typography.titleSmall)
          Text(
            "${suggestion.confidenceLabel}: ${suggestion.suggestedBone.displayName} — ${suggestion.rationale}",
            style = MaterialTheme.typography.bodySmall,
            color = SkyCyan,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = onSplitConnectedComponents,
              modifier = Modifier.weight(1f).testTag("split_islands_button"),
            ) {
              Icon(Icons.Outlined.Layers, null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Split Islands")
            }
            OutlinedButton(
              onClick = onSplitByMaterial,
              modifier = Modifier.weight(1f),
            ) {
              Text("Split by Material")
            }
          }
        }
      }

      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Face Selection Tools (${selectedTriangles.size} tris selected)", style = MaterialTheme.typography.titleSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            FilterChip(
              selected = toolMode == SelectionToolMode.BRUSH_FACES,
              onClick = { onSetToolMode(SelectionToolMode.BRUSH_FACES) },
              label = { Text("Brush Faces") },
            )
            FilterChip(
              selected = toolMode == SelectionToolMode.FLOOD_REGION,
              onClick = { onSetToolMode(SelectionToolMode.FLOOD_REGION) },
              label = { Text("Flood Island") },
            )
            FilterChip(
              selected = toolMode == SelectionToolMode.ORBIT_PICK_PART,
              onClick = { onSetToolMode(SelectionToolMode.ORBIT_PICK_PART) },
              label = { Text("Orbit Camera") },
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onApplySymmetry, enabled = selectedTriangles.isNotEmpty()) {
              Text("Mirror X")
            }
            OutlinedButton(onClick = onClearSelection, enabled = selectedTriangles.isNotEmpty()) {
              Text("Clear")
            }
          }
          OutlinedTextField(
            value = newPartName,
            onValueChange = { newPartName = it },
            label = { Text("New Separated Part Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Button(
            onClick = { onSeparateTriangles(newPartName) },
            enabled = selectedTriangles.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("separate_faces_button"),
          ) {
            Icon(Icons.Outlined.ContentCut, null)
            Spacer(Modifier.width(8.dp))
            Text("Separate Selected Region")
          }
        }
      }

      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Manual Cut Plane (Live Preview)", style = MaterialTheme.typography.titleSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("X Axis" to 0, "Y Axis" to 1, "Z Axis" to 2).forEach { (label, axis) ->
              FilterChip(
                selected = cutAxis == axis,
                onClick = {
                  cutAxis = axis
                  val c = p.bounds.center
                  cutOffset = when (axis) { 0 -> c.x; 1 -> c.y; else -> c.z }
                },
                label = { Text(label) },
              )
            }
          }
          val minRange = when (cutAxis) { 0 -> p.bounds.min.x; 1 -> p.bounds.min.y; else -> p.bounds.min.z }
          val maxRange = when (cutAxis) { 0 -> p.bounds.max.x; 1 -> p.bounds.max.y; else -> p.bounds.max.z }
          val safeMax = if (maxRange - minRange < 0.05f) minRange + 0.1f else maxRange
          Text("Plane Position: ${"%.2f".format(cutOffset)} m", style = MaterialTheme.typography.labelMedium)
          Slider(
            value = cutOffset.coerceIn(minRange, safeMax),
            onValueChange = { next ->
              cutOffset = next
              val origin = when (cutAxis) {
                0 -> Vec3(next, p.bounds.center.y, p.bounds.center.z)
                1 -> Vec3(p.bounds.center.x, next, p.bounds.center.z)
                else -> Vec3(p.bounds.center.x, p.bounds.center.y, next)
              }
              val normal = when (cutAxis) {
                0 -> Vec3(1f, 0f, 0f)
                1 -> Vec3(0f, 1f, 0f)
                else -> Vec3(0f, 0f, 1f)
              }
              onPreviewCutPlane(CutPlane(origin, normal), generateCap)
            },
            valueRange = minRange..safeMax,
          )
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Generate Planar Cap Faces", style = MaterialTheme.typography.bodySmall)
            Switch(checked = generateCap, onCheckedChange = { generateCap = it })
          }
          cutPreviewResult?.let { res ->
            Text(
              "Preview: ${res.cutEdgeCount} boundary edges • ${res.capTrianglesAdded} cap tris",
              style = MaterialTheme.typography.labelSmall,
              color = AcidLime,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = { onPreviewCutPlane(null, generateCap) },
              modifier = Modifier.weight(1f),
            ) { Text("Hide Plane") }
            Button(
              onClick = onCommitCutPlane,
              enabled = cutPreviewResult != null && (cutPreviewResult.frontPart != null && cutPreviewResult.backPart != null),
              modifier = Modifier.weight(1f).testTag("commit_cut_button"),
            ) { Text("Apply Cut") }
          }
        }
      }
    }
  }
}

@Composable
fun RiggingPanel(
  project: SkinProject,
  selectedPartId: String?,
  poseMode: PosePreviewMode,
  onSetPoseMode: (PosePreviewMode) -> Unit,
  onRunGuidedAutoRig: () -> Unit,
  onAssignPartToBone: (String, String) -> Unit,
  onUpdateBone: (String, (Bone) -> Bone) -> Unit,
  onAddCustomBone: (String, BedrockBoneType, String?) -> Unit,
  onSnapBonePivotToPart: (String, String?) -> Unit,
  onDeleteBone: (String) -> Unit,
) {
  var selectedBoneId by remember(project.model.bones.size) {
    mutableStateOf(project.model.bones.firstOrNull()?.id)
  }
  var customBoneName by remember { mutableStateOf("") }
  var selectedNewBoneType by remember { mutableStateOf(BedrockBoneType.ACCESSORY) }
  var selectedNewParentId by remember { mutableStateOf<String?>(null) }
  var boneSearch by remember { mutableStateOf("") }
  val activePart = project.model.parts.firstOrNull { it.id == selectedPartId } ?: project.model.parts.firstOrNull()
  val rigIssues = remember(project.model) { RigEngine.validateRig(project.model) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Button(
        onClick = onRunGuidedAutoRig,
        modifier = Modifier.weight(1f).testTag("guided_autorig_button"),
      ) {
        Icon(Icons.Outlined.AutoFixHigh, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Auto-Rig + Create Joint Bones")
      }
    }

    Text("Quick Pose Preview", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
      PosePreviewMode.entries.forEach { mode ->
        FilterChip(
          selected = poseMode == mode,
          onClick = { onSetPoseMode(mode) },
          label = { Text(mode.label) },
        )
      }
    }

    if (activePart != null && project.model.bones.isNotEmpty()) {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Assign '${activePart.name}' to Bone", style = MaterialTheme.typography.titleSmall)
          OutlinedTextField(
            value = boneSearch,
            onValueChange = { boneSearch = it },
            label = { Text("Search target bone") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          val matchingBones = project.model.bones.filter {
            boneSearch.isBlank() || it.name.contains(boneSearch, ignoreCase = true)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            matchingBones.forEach { b ->
              FilterChip(
                selected = activePart.assignedBoneId == b.id,
                onClick = {
                  onAssignPartToBone(activePart.id, b.id)
                  selectedBoneId = b.id
                },
                label = { Text(b.name) },
              )
            }
          }
        }
      }
    }

    val editingBone = project.model.bones.firstOrNull { it.id == selectedBoneId }
    if (editingBone != null) {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Joint & Pivot: ${editingBone.name}", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              PillBadge(editingBone.targetBedrockBone.id, DeepCyanContainer, SkyCyan)
              if (project.model.bones.size > 1 && !editingBone.targetBedrockBone.isStandardHumanoid) {
                IconButton(onClick = { onDeleteBone(editingBone.id) }) {
                  Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete bone")
                }
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            project.model.bones.forEach { b ->
              FilterChip(
                selected = b.id == editingBone.id,
                onClick = { selectedBoneId = b.id },
                label = { Text(b.name) },
              )
            }
          }
          Text("Parent Joint:", style = MaterialTheme.typography.labelSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            FilterChip(
              selected = editingBone.parentId == null,
              onClick = { onUpdateBone(editingBone.id) { it.copy(parentId = null) } },
              label = { Text("(None / Root)") },
            )
            project.model.bones.filter { it.id != editingBone.id }.forEach { p ->
              FilterChip(
                selected = editingBone.parentId == p.id,
                onClick = { onUpdateBone(editingBone.id) { it.copy(parentId = p.id) } },
                label = { Text(p.name) },
              )
            }
          }

          Text("Pivot X (${"%.2f".format(editingBone.pivot.x)}) / Y (${"%.2f".format(editingBone.pivot.y)}) / Z (${"%.2f".format(editingBone.pivot.z)})", style = MaterialTheme.typography.labelSmall)
          Slider(
            value = editingBone.pivot.x.coerceIn(-1.5f, 1.5f),
            onValueChange = { v -> onUpdateBone(editingBone.id) { it.copy(pivot = it.pivot.copy(x = v)) } },
            valueRange = -1.5f..1.5f,
          )
          Slider(
            value = editingBone.pivot.y.coerceIn(-0.5f, 2.5f),
            onValueChange = { v -> onUpdateBone(editingBone.id) { it.copy(pivot = it.pivot.copy(y = v)) } },
            valueRange = -0.5f..2.5f,
          )
          Slider(
            value = editingBone.pivot.z.coerceIn(-1.5f, 1.5f),
            onValueChange = { v -> onUpdateBone(editingBone.id) { it.copy(pivot = it.pivot.copy(z = v)) } },
            valueRange = -1.5f..1.5f,
          )

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = { onSnapBonePivotToPart(editingBone.id, activePart?.id) },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Outlined.MyLocation, null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Snap Joint Pivot")
            }
            OutlinedButton(onClick = { onUpdateBone(editingBone.id) { it.copy(rotationDeg = Vec3.ZERO) } }) {
              Text("Reset Rot")
            }
          }

          Text("Rest Rotation X: ${editingBone.rotationDeg.x.roundToInt()}° • Y: ${editingBone.rotationDeg.y.roundToInt()}°", style = MaterialTheme.typography.labelSmall)
          Slider(
            value = editingBone.rotationDeg.x.coerceIn(-180f, 180f),
            onValueChange = { v -> onUpdateBone(editingBone.id) { it.copy(rotationDeg = it.rotationDeg.copy(x = v)) } },
            valueRange = -180f..180f,
          )
          Slider(
            value = editingBone.rotationDeg.y.coerceIn(-180f, 180f),
            onValueChange = { v -> onUpdateBone(editingBone.id) { it.copy(rotationDeg = it.rotationDeg.copy(y = v)) } },
            valueRange = -180f..180f,
          )
        }
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Create New Wing / Wheel / Spike / Sword Joint Bone", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
          listOf(
            BedrockBoneType.WING_LEFT,
            BedrockBoneType.WING_RIGHT,
            BedrockBoneType.WHEEL,
            BedrockBoneType.SPIKE,
            BedrockBoneType.SWORD,
            BedrockBoneType.SHIELD,
            BedrockBoneType.TAIL,
            BedrockBoneType.CAPE,
            BedrockBoneType.ACCESSORY,
            BedrockBoneType.CUSTOM,
          ).forEach { bType ->
            FilterChip(
              selected = selectedNewBoneType == bType,
              onClick = {
                selectedNewBoneType = bType
                if (customBoneName.isBlank()) customBoneName = bType.id
              },
              label = { Text(bType.displayName) },
            )
          }
        }
        if (project.model.bones.isNotEmpty()) {
          Text("Attach to Parent Bone:", style = MaterialTheme.typography.labelSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            FilterChip(
              selected = selectedNewParentId == null,
              onClick = { selectedNewParentId = null },
              label = { Text("Auto (${selectedNewBoneType.defaultParent ?: "root"})") },
            )
            project.model.bones.forEach { b ->
              FilterChip(
                selected = selectedNewParentId == b.id,
                onClick = { selectedNewParentId = b.id },
                label = { Text(b.name) },
              )
            }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = customBoneName,
            onValueChange = { customBoneName = it },
            label = { Text("Joint / Bone Name") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = {
              onAddCustomBone(customBoneName, selectedNewBoneType, selectedNewParentId)
              customBoneName = ""
            },
            modifier = Modifier.testTag("create_child_bone_button"),
          ) { Text("Create & Assign") }
        }
      }
    }

    rigIssues.forEach { issue ->
      ValidationIssueCard(issue = issue)
    }
  }
}

private enum class TextureUploadTarget {
  ALL_SKIN,
  SELECTED_PART,
  SPECIFIC_MATERIAL,
}

@Composable
fun TextureUvPanel(
  project: SkinProject,
  selectedPartId: String?,
  standardSkin64: TextureAsset?,
  onToggleSlimModel: (Boolean) -> Unit,
  onUpdateProfile: (ConversionProfile) -> Unit,
  onApplyTextureUri: (uri: Uri, targetPartId: String?, targetMaterialId: String?) -> Unit,
  onFlipUvsVertical: (targetPartId: String?) -> Unit,
) {
  val issues = remember(project.model) { TextureAtlasBaker.inspectUvAndTextures(project.model) }
  val activePart = project.model.parts.firstOrNull { it.id == selectedPartId } ?: project.model.parts.firstOrNull()
  var pendingTarget by remember { mutableStateOf(TextureUploadTarget.ALL_SKIN) }
  var pendingMaterialId by remember { mutableStateOf<String?>(null) }

  val photoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      when (pendingTarget) {
        TextureUploadTarget.ALL_SKIN -> onApplyTextureUri(uri, null, null)
        TextureUploadTarget.SELECTED_PART -> onApplyTextureUri(uri, activePart?.id, null)
        TextureUploadTarget.SPECIFIC_MATERIAL -> onApplyTextureUri(uri, null, pendingMaterialId)
      }
    }
  }

  val docImagePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      when (pendingTarget) {
        TextureUploadTarget.ALL_SKIN -> onApplyTextureUri(uri, null, null)
        TextureUploadTarget.SELECTED_PART -> onApplyTextureUri(uri, activePart?.id, null)
        TextureUploadTarget.SPECIFIC_MATERIAL -> onApplyTextureUri(uri, null, pendingMaterialId)
      }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Upload & Apply Skin Texture", style = MaterialTheme.typography.titleSmall)
        Text(
          "Put a PNG/JPG texture onto your entire 3D skin or a single selected part (e.g., Roblox shirt/face atlas, wing texture, sword blade).",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = {
              pendingTarget = TextureUploadTarget.ALL_SKIN
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            modifier = Modifier.weight(1f).testTag("upload_texture_all_button"),
          ) {
            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Put on Full Skin")
          }
          FilledTonalButton(
            onClick = {
              pendingTarget = TextureUploadTarget.SELECTED_PART
              photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            enabled = activePart != null,
            modifier = Modifier.weight(1f).testTag("upload_texture_part_button"),
          ) {
            Text(activePart?.let { "Put on ${it.name.take(10)}" } ?: "Selected Part")
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = {
              pendingTarget = TextureUploadTarget.ALL_SKIN
              docImagePicker.launch(arrayOf("image/*"))
            },
            modifier = Modifier.weight(1f).testTag("browse_texture_file_button"),
          ) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Browse Image File")
          }
          OutlinedButton(
            onClick = { onFlipUvsVertical(null) },
            modifier = Modifier.weight(1f).testTag("flip_uvs_v_button"),
          ) {
            Icon(Icons.Outlined.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Flip V UVs")
          }
        }
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Materials & Texture Links (${project.model.textures.size} loaded)", style = MaterialTheme.typography.titleSmall)
        project.model.materials.forEach { mat ->
          val linkedTex = project.model.textures.firstOrNull { it.id == mat.textureId }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
              Text(mat.name, style = MaterialTheme.typography.bodyMedium)
              Text(
                if (linkedTex != null) "${linkedTex.name} (${linkedTex.width}x${linkedTex.height})" else "Flat base color (${mat.alphaMode})",
                style = MaterialTheme.typography.labelSmall,
                color = if (linkedTex != null) AcidLime else WarmAmber,
              )
            }
            OutlinedButton(onClick = {
              pendingTarget = TextureUploadTarget.SPECIFIC_MATERIAL
              pendingMaterialId = mat.id
              docImagePicker.launch(arrayOf("image/*"))
            }) {
              Text("Assign PNG")
            }
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Pixel-Art Nearest Filtering", style = MaterialTheme.typography.bodySmall)
          Switch(
            checked = project.conversionProfile.pixelArtNearestFilter,
            onCheckedChange = { onUpdateProfile(project.conversionProfile.copy(pixelArtNearestFilter = it)) },
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Slim Arms (Alex 3px) for Standard Skin", style = MaterialTheme.typography.bodySmall)
          Switch(checked = project.slimModel, onCheckedChange = onToggleSlimModel)
        }
      }
    }

    project.bakedAtlasTexture?.let { baked ->
      TexturePreviewCard(title = "Converted Cuboid Atlas (${baked.width}x${baked.height})", texture = baked)
    }
    project.model.textures.forEach { srcTex ->
      TexturePreviewCard(title = "Model Texture: ${srcTex.name} (${srcTex.width}x${srcTex.height})", texture = srcTex)
    }
    if (standardSkin64 != null) {
      TexturePreviewCard(title = "Standard 64x64 Bedrock Skin Bake", texture = standardSkin64)
    }

    issues.forEach { issue ->
      ValidationIssueCard(issue = issue)
    }
  }
}

@Composable
private fun TexturePreviewCard(title: String, texture: TextureAsset) {
  val bmp = remember(texture) {
    Bitmap.createBitmap(texture.argbPixels, texture.width, texture.height, Bitmap.Config.ARGB_8888)
  }
  Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = title,
        filterQuality = FilterQuality.None,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxWidth().height(160.dp),
      )
    }
  }
}

@Composable
fun ConversionPanel(
  project: SkinProject,
  onUpdateProfile: (ConversionProfile) -> Unit,
  onRunConversion: () -> Unit,
  onOpenExport: () -> Unit,
) {
  val profile = project.conversionProfile
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    HelperTipCard(
      title = "3D / 4D / 8D Quality Presets",
      body = "Converts any OBJ/GLB mesh (15+ parts, wings, wheels, spikes, swords) into Minecraft Bedrock cuboid geometry + detailed surface-projected texture atlas.",
      accent = WarmAmber,
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
      ProfilePreset.entries.forEach { preset ->
        FilterChip(
          selected = profile.preset == preset,
          onClick = { onUpdateProfile(ConversionProfile.forPreset(preset)) },
          label = { Text("${preset.badge} • ${preset.title.substringBefore(" /")}") },
        )
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(profile.preset.title, style = MaterialTheme.typography.titleSmall, color = ElectricViolet)
        Text(profile.preset.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
          "Voxel Density: ${profile.voxelResolutionPerUnit}/m • Texture: ${profile.textureResolution}px • Cube Budget: ${profile.maxRecommendedCubes} • Schema: v${profile.targetGeometryFormatVersion}",
          style = MaterialTheme.typography.labelSmall,
          color = SkyCyan,
        )
        Slider(
          value = profile.voxelResolutionPerUnit.toFloat(),
          onValueChange = { v ->
            onUpdateProfile(profile.copy(preset = ProfilePreset.CUSTOM, voxelResolutionPerUnit = v.roundToInt().coerceIn(4, 20)))
          },
          valueRange = 4f..20f,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Preserve Source Texture Details on Cuboids", style = MaterialTheme.typography.bodySmall)
          Switch(
            checked = profile.preserveSourceTextureDetails,
            onCheckedChange = { onUpdateProfile(profile.copy(preserveSourceTextureDetails = it)) },
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Greedy 3D Cuboid Merging", style = MaterialTheme.typography.bodySmall)
          Switch(
            checked = profile.greedyCubeMerge,
            onCheckedChange = { onUpdateProfile(profile.copy(greedyCubeMerge = it)) },
          )
        }
      }
    }

    Button(
      onClick = onRunConversion,
      modifier = Modifier.fillMaxWidth().height(50.dp).testTag("convert_bedrock_button"),
    ) {
      Text("Convert to Bedrock Cuboid Geometry")
    }

    project.conversionReport?.let { rep ->
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillBadge("CONVERTED", DeepLimeContainer, AcidLime)
            PillBadge("SHA ${rep.deterministicHash}", DeepCyanContainer, SkyCyan)
          }
          Text(
            "Source: ${rep.sourceTriangles} tris -> Output: ${rep.outputCubes} cuboids across ${rep.outputBones} bones",
            style = MaterialTheme.typography.titleSmall,
          )
          Text("Complexity: ${rep.complexityRating.label}", style = MaterialTheme.typography.bodySmall, color = WarmAmber)
          rep.warnings.forEach { w ->
            Text("• $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          FilledTonalButton(
            onClick = onOpenExport,
            modifier = Modifier.fillMaxWidth().testTag("proceed_export_button"),
          ) {
            Text("Validate & Export Package")
          }
        }
      }
    }
  }
}
