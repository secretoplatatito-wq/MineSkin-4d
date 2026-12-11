package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.ActiveProgressCard
import com.example.ui.components.PillBadge
import com.example.ui.theme.AcidLime
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepLimeContainer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SkyCyan
import com.example.viewmodel.ActiveTaskProgress
import com.example.viewmodel.EditorTab
import com.example.viewport.CameraPreset
import com.example.viewport.MineSkinViewport3D
import com.example.viewport.SelectionToolMode
import com.example.viewport.ViewportController
import com.example.viewport.ViewportDisplayOptions
import com.mineskin4d.core.model.AnimationMode
import com.mineskin4d.core.model.BedrockBoneType
import com.mineskin4d.core.model.Bone
import com.mineskin4d.core.model.BoneAnimationTrack
import com.mineskin4d.core.model.ConversionProfile
import com.mineskin4d.core.model.MinecraftDefaultAnimation
import com.mineskin4d.core.model.ParticleAttachment
import com.mineskin4d.core.model.ParticlePreset
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.TextureAsset
import com.mineskin4d.core.model.Vec3
import com.mineskin4d.core.segmentation.CutPlane
import com.mineskin4d.core.segmentation.CutPreviewResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorStudioScreen(
  project: SkinProject?,
  convertedPreviewModel: com.mineskin4d.core.model.ModelAsset?,
  showConverted: Boolean,
  selectedPartId: String?,
  selectedTriangles: Set<Int>,
  cutPlanePreview: CutPlane?,
  cutPreviewResult: CutPreviewResult?,
  activeTab: EditorTab,
  canUndo: Boolean,
  canRedo: Boolean,
  activeTask: ActiveTaskProgress?,
  standardSkin64: TextureAsset?,
  onBack: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onSetTab: (EditorTab) -> Unit,
  onToggleConverted: (Boolean) -> Unit,
  onSelectPart: (String) -> Unit,
  onPickTriangles: (String, Set<Int>, Boolean) -> Unit,
  onClearTriangleSelection: () -> Unit,
  onApplySymmetry: () -> Unit,
  onSplitConnectedComponents: () -> Unit,
  onSplitByMaterial: () -> Unit,
  onSeparateTriangles: (String) -> Unit,
  onPreviewCutPlane: (CutPlane?, Boolean) -> Unit,
  onCommitCutPlane: () -> Unit,
  onToggleVisible: (String) -> Unit,
  onIsolatePart: (String) -> Unit,
  onRenamePart: (String, String) -> Unit,
  onDuplicatePart: (String) -> Unit,
  onMergeNext: (String) -> Unit,
  onDeletePart: (String) -> Unit,
  onRunGuidedAutoRig: () -> Unit,
  onAssignPartToBone: (String, String) -> Unit,
  onUpdateBone: (String, (Bone) -> Bone) -> Unit,
  onAddCustomBone: (String, BedrockBoneType, String?) -> Unit,
  onSnapBonePivotToPart: (String, String?) -> Unit,
  onDeleteBone: (String) -> Unit,
  onSetAnimationMode: (AnimationMode) -> Unit,
  onSetDefaultMinecraftAnim: (MinecraftDefaultAnimation) -> Unit,
  onAutoPopulateCustomClip: () -> Unit,
  onUpsertTrack: (BoneAnimationTrack) -> Unit,
  onRecordKeyframe: (String, Float, Vec3) -> Unit,
  onAddParticle: (String, ParticlePreset, String) -> Unit,
  onUpdateParticle: (String, (ParticleAttachment) -> ParticleAttachment) -> Unit,
  onRemoveParticle: (String) -> Unit,
  onApplyTextureUri: (Uri, String?, String?) -> Unit,
  onFlipUvsVertical: (String?) -> Unit,
  onTransformUvs: (String?, Float, Float, Float, Float, Float) -> Unit,
  onPaintTexturePixel: (String?, Float, Float, Int, Int, Boolean) -> Unit,
  onExportTexturePng: (TextureAsset, Uri) -> Unit,
  onToggleSlimModel: (Boolean) -> Unit,
  onUpdateProfile: (ConversionProfile) -> Unit,
  onRunConversion: () -> Unit,
  onCancelTask: () -> Unit,
  onOpenExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)

  if (project == null) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("No active project loaded.")
    }
    return
  }

  val controller = remember { ViewportController() }
  var displayOptions by remember { mutableStateOf(ViewportDisplayOptions()) }
  var toolMode by remember { mutableStateOf(SelectionToolMode.ORBIT_PICK_PART) }

  val activeModel = if (showConverted && convertedPreviewModel != null) convertedPreviewModel else project.model

  LaunchedEffect(project.id) {
    controller.applyPreset(CameraPreset.ISOMETRIC, project.model)
  }

  LaunchedEffect(cutPlanePreview) {
    displayOptions = displayOptions.copy(cutPlanePreview = cutPlanePreview)
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(project.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(
              if (showConverted && convertedPreviewModel != null) "Converted Bedrock Cuboid Preview" else "3D Skin Workbench Mesh",
              style = MaterialTheme.typography.labelSmall,
              color = if (showConverted) AcidLime else ElectricViolet,
            )
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Dashboard")
          }
        },
        actions = {
          IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("editor_undo_button")) {
            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
          }
          IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("editor_redo_button")) {
            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
          }
          TextButton(onClick = onOpenExport, modifier = Modifier.testTag("editor_export_button")) {
            Icon(Icons.Outlined.Download, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Export")
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      )
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      ActiveProgressCard(task = activeTask, onCancel = onCancelTask)

      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        val viewportPane: @Composable (Modifier) -> Unit = { vpMod ->
          Box(modifier = vpMod.background(Color(0xFF0B0C12))) {
            MineSkinViewport3D(
              model = activeModel,
              project = project,
              selectedPartId = selectedPartId,
              selectedTriangles = selectedTriangles,
              displayOptions = displayOptions,
              toolMode = toolMode,
              controller = controller,
              onPartSelected = onSelectPart,
              onTrianglesPicked = { partId, tris ->
                onPickTriangles(partId, tris, toolMode == SelectionToolMode.FLOOD_REGION)
              },
              modifier = Modifier.fillMaxSize(),
            )

            // Top viewport mode pill bar (Original vs Converted + Camera Presets)
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .horizontalScroll(rememberScrollState()),
            ) {
              if (convertedPreviewModel != null) {
                FilterChip(
                  selected = !showConverted,
                  onClick = { onToggleConverted(false) },
                  label = { Text("Original") },
                )
                FilterChip(
                  selected = showConverted,
                  onClick = { onToggleConverted(true) },
                  label = { Text("Converted") },
                )
              }
              CameraPreset.entries.forEach { preset ->
                Surface(
                  onClick = { controller.applyPreset(preset, activeModel) },
                  shape = RoundedCornerShape(999.dp),
                  color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                ) {
                  Text(
                    preset.name.take(3),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
              Surface(
                onClick = { controller.applyPreset(CameraPreset.ISOMETRIC, activeModel) },
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
              ) {
                Icon(
                  Icons.Outlined.RestartAlt,
                  contentDescription = "Reset Camera",
                  modifier = Modifier.padding(6.dp),
                )
              }
            }

            // Bottom viewport display overlay chips
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .horizontalScroll(rememberScrollState()),
            ) {
              OverlayChip("Wire", displayOptions.showWireframe) { displayOptions = displayOptions.copy(showWireframe = !displayOptions.showWireframe) }
              OverlayChip("Bones", displayOptions.showBones) { displayOptions = displayOptions.copy(showBones = !displayOptions.showBones) }
              OverlayChip("Tex", displayOptions.showTextures) { displayOptions = displayOptions.copy(showTextures = !displayOptions.showTextures) }
              OverlayChip("UV", displayOptions.showUvOverlay) { displayOptions = displayOptions.copy(showUvOverlay = !displayOptions.showUvOverlay) }
              OverlayChip("Particles", displayOptions.showParticles) { displayOptions = displayOptions.copy(showParticles = !displayOptions.showParticles) }
              OverlayChip(
                if (displayOptions.animationPlaying) "Pause" else "Play",
                displayOptions.animationPlaying,
              ) {
                val nextPlay = !displayOptions.animationPlaying
                displayOptions = displayOptions.copy(
                  animationPlaying = nextPlay,
                  manualAnimTimeSec = if (nextPlay) null else displayOptions.manualAnimTimeSec,
                )
              }
              OverlayChip("Box", displayOptions.showBoundingBox) { displayOptions = displayOptions.copy(showBoundingBox = !displayOptions.showBoundingBox) }
              OverlayChip("Norm", displayOptions.showNormals) { displayOptions = displayOptions.copy(showNormals = !displayOptions.showNormals) }
              OverlayChip("Grid", displayOptions.showGrid) { displayOptions = displayOptions.copy(showGrid = !displayOptions.showGrid) }
              OverlayChip("Ortho", displayOptions.orthographic) { displayOptions = displayOptions.copy(orthographic = !displayOptions.orthographic) }
              OverlayChip("Pan", toolMode == SelectionToolMode.PAN_CAMERA) {
                toolMode = if (toolMode == SelectionToolMode.PAN_CAMERA) SelectionToolMode.ORBIT_PICK_PART else SelectionToolMode.PAN_CAMERA
              }
            }

            Surface(
              color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(2.dp),
              ) {
                PillBadge(
                  text = if (project.animationMode == AnimationMode.CUSTOM) "CUSTOM 4D" else "MC ANIM",
                  containerColor = if (project.animationMode == AnimationMode.CUSTOM) DeepCyanContainer else DeepVioletContainer,
                  contentColor = if (project.animationMode == AnimationMode.CUSTOM) SkyCyan else ElectricViolet,
                )
                PillBadge(
                  text = if (showConverted) "CONVERTED" else "${activeModel.parts.size} PARTS",
                  containerColor = if (showConverted) DeepLimeContainer else DeepVioletContainer,
                  contentColor = if (showConverted) AcidLime else ElectricViolet,
                )
              }
            }
          }
        }

        val inspectorPane: @Composable (Modifier) -> Unit = { insMod ->
          Column(modifier = insMod.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            PrimaryScrollableTabRow(
              selectedTabIndex = activeTab.ordinal,
              edgePadding = 8.dp,
            ) {
              EditorTab.entries.forEach { tab ->
                Tab(
                  selected = activeTab == tab,
                  onClick = { onSetTab(tab) },
                  text = { Text(tab.label, maxLines = 1, style = MaterialTheme.typography.labelLarge) },
                  modifier = Modifier.testTag("editor_tab_${tab.name.lowercase()}"),
                )
              }
            }

            Column(
              modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            ) {
              when (activeTab) {
                EditorTab.OUTLINER -> OutlinerPanel(
                  project = project,
                  selectedPartId = selectedPartId,
                  onSelectPart = onSelectPart,
                  onToggleVisible = onToggleVisible,
                  onIsolate = onIsolatePart,
                  onRename = onRenamePart,
                  onDuplicate = onDuplicatePart,
                  onMergeNext = onMergeNext,
                  onDelete = onDeletePart,
                )
                EditorTab.SEGMENT -> SegmentationPanel(
                  project = project,
                  selectedPartId = selectedPartId,
                  selectedTriangles = selectedTriangles,
                  toolMode = toolMode,
                  cutPreviewResult = cutPreviewResult,
                  onSetToolMode = { toolMode = it },
                  onClearSelection = onClearTriangleSelection,
                  onApplySymmetry = onApplySymmetry,
                  onSplitConnectedComponents = onSplitConnectedComponents,
                  onSplitByMaterial = onSplitByMaterial,
                  onSeparateTriangles = onSeparateTriangles,
                  onPreviewCutPlane = onPreviewCutPlane,
                  onCommitCutPlane = onCommitCutPlane,
                )
                EditorTab.RIG -> RiggingPanel(
                  project = project,
                  selectedPartId = selectedPartId,
                  poseMode = displayOptions.poseMode,
                  onSetPoseMode = { mode -> displayOptions = displayOptions.copy(poseMode = mode) },
                  onRunGuidedAutoRig = onRunGuidedAutoRig,
                  onAssignPartToBone = onAssignPartToBone,
                  onUpdateBone = onUpdateBone,
                  onAddCustomBone = onAddCustomBone,
                  onSnapBonePivotToPart = onSnapBonePivotToPart,
                  onDeleteBone = onDeleteBone,
                )
                EditorTab.ANIM -> AnimationWorkbenchPanel(
                  project = project,
                  animationPlaying = displayOptions.animationPlaying,
                  animationSpeed = displayOptions.animationSpeed,
                  manualAnimTimeSec = displayOptions.manualAnimTimeSec,
                  onTogglePlaying = { playing ->
                    displayOptions = displayOptions.copy(
                      animationPlaying = playing,
                      manualAnimTimeSec = if (playing) null else displayOptions.manualAnimTimeSec,
                    )
                  },
                  onSetSpeed = { speed -> displayOptions = displayOptions.copy(animationSpeed = speed) },
                  onSetManualAnimTime = { t -> displayOptions = displayOptions.copy(manualAnimTimeSec = t) },
                  onSetAnimationMode = onSetAnimationMode,
                  onSetDefaultMinecraftAnim = onSetDefaultMinecraftAnim,
                  onAutoPopulateCustomClip = onAutoPopulateCustomClip,
                  onUpsertTrack = onUpsertTrack,
                  onRecordKeyframe = onRecordKeyframe,
                )
                EditorTab.PARTICLES -> ParticlesWorkbenchPanel(
                  project = project,
                  onAddParticle = onAddParticle,
                  onUpdateParticle = onUpdateParticle,
                  onRemoveParticle = onRemoveParticle,
                )
                EditorTab.TEXTURE -> TextureUvPanel(
                  project = project,
                  selectedPartId = selectedPartId,
                  standardSkin64 = standardSkin64,
                  onToggleSlimModel = onToggleSlimModel,
                  onUpdateProfile = onUpdateProfile,
                  onApplyTextureUri = onApplyTextureUri,
                  onFlipUvsVertical = onFlipUvsVertical,
                  onTransformUvs = onTransformUvs,
                  onPaintTexturePixel = onPaintTexturePixel,
                  onExportTexturePng = onExportTexturePng,
                )
                EditorTab.CONVERT -> ConversionPanel(
                  project = project,
                  onUpdateProfile = onUpdateProfile,
                  onRunConversion = onRunConversion,
                  onOpenExport = onOpenExport,
                )
              }
              Spacer(Modifier.height(24.dp))
            }
          }
        }

        if (isWide) {
          Row(modifier = Modifier.fillMaxSize()) {
            viewportPane(Modifier.weight(1.1f).fillMaxHeight())
            inspectorPane(Modifier.weight(0.9f).fillMaxHeight())
          }
        } else {
          Column(modifier = Modifier.fillMaxSize()) {
            viewportPane(Modifier.fillMaxWidth().weight(0.46f))
            inspectorPane(Modifier.fillMaxWidth().weight(0.54f))
          }
        }
      }
    }
  }
}

@Composable
private fun OverlayChip(label: String, selected: Boolean, onClick: () -> Unit) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
  )
}
