package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.DismissibleBanner
import com.example.ui.screens.CompatibilityCenterScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditorStudioScreen
import com.example.ui.screens.ExportValidationScreen
import com.example.ui.screens.ImportScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MineSkinTheme
import com.example.viewmodel.EditorTab
import com.example.viewmodel.MineSkinViewModel
import com.mineskin4d.core.model.FixTarget

object Routes {
  const val ONBOARDING = "onboarding"
  const val DASHBOARD = "dashboard"
  const val IMPORT = "import"
  const val STUDIO = "studio"
  const val EXPORT = "export"
  const val COMPATIBILITY = "compatibility"
  const val SETTINGS = "settings"
}

private data class TopLevelNavItem(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val vm: MineSkinViewModel = viewModel()
      val prefs by vm.preferences.collectAsStateWithLifecycle()
      MineSkinTheme(darkTheme = prefs.darkTheme) {
        MineSkinAppShell(vm = vm)
      }
    }
  }
}

@Composable
fun MineSkinAppShell(vm: MineSkinViewModel) {
  val navController = rememberNavController()
  val haptics = LocalHapticFeedback.current

  val prefs by vm.preferences.collectAsStateWithLifecycle()
  val projects by vm.projects.collectAsStateWithLifecycle()
  val currentProject by vm.currentProject.collectAsStateWithLifecycle()
  val convertedPreview by vm.convertedPreviewModel.collectAsStateWithLifecycle()
  val showConverted by vm.showConvertedInViewport.collectAsStateWithLifecycle()
  val selectedPartId by vm.selectedPartId.collectAsStateWithLifecycle()
  val selectedTriangles by vm.selectedTriangles.collectAsStateWithLifecycle()
  val cutPlanePreview by vm.cutPlanePreview.collectAsStateWithLifecycle()
  val cutPreviewResult by vm.cutPreviewResult.collectAsStateWithLifecycle()
  val activeEditorTab by vm.activeEditorTab.collectAsStateWithLifecycle()
  val canUndo by vm.canUndo.collectAsStateWithLifecycle()
  val canRedo by vm.canRedo.collectAsStateWithLifecycle()
  val activeTask by vm.activeTask.collectAsStateWithLifecycle()
  val lastImportProj by vm.importDiagnosticProject.collectAsStateWithLifecycle()
  val exportRoute by vm.exportRoute.collectAsStateWithLifecycle()
  val exportPkg by vm.exportPackage.collectAsStateWithLifecycle()
  val validationIssues by vm.validationIssues.collectAsStateWithLifecycle()
  val bannerMsg by vm.bannerMessage.collectAsStateWithLifecycle()
  val testReports by vm.testReports.collectAsStateWithLifecycle()
  val standardSkin64 by vm.previewStandardSkin64.collectAsStateWithLifecycle()

  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route

  val topLevelItems = remember {
    listOf(
      TopLevelNavItem(Routes.DASHBOARD, "Projects", Icons.Filled.Folder, Icons.Outlined.Folder, "nav_projects"),
      TopLevelNavItem(Routes.STUDIO, "Studio", Icons.Filled.ViewInAr, Icons.Outlined.ViewInAr, "nav_studio"),
      TopLevelNavItem(Routes.COMPATIBILITY, "Compat", Icons.Filled.Shield, Icons.Outlined.Shield, "nav_compat"),
      TopLevelNavItem(Routes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
    )
  }

  val showTopLevelNav = currentRoute in setOf(Routes.DASHBOARD, Routes.COMPATIBILITY, Routes.SETTINGS)

  fun triggerHaptic() {
    if (prefs.hapticsEnabled) {
      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 720.dp && showTopLevelNav

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      bottomBar = {
        if (showTopLevelNav && !useNavRail) {
          NavigationBar(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            topLevelItems.forEach { item ->
              val selected = currentRoute == item.route
              val enabled = item.route != Routes.STUDIO || currentProject != null
              NavigationBarItem(
                selected = selected,
                enabled = enabled,
                onClick = {
                  if (!selected) {
                    navController.navigate(item.route) {
                      launchSingleTop = true
                    }
                  }
                },
                icon = {
                  Icon(
                    if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                  )
                },
                label = { Text(item.label) },
                modifier = Modifier.testTag(item.tag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useNavRail) {
          NavigationRail {
            topLevelItems.forEach { item ->
              val selected = currentRoute == item.route
              val enabled = item.route != Routes.STUDIO || currentProject != null
              NavigationRailItem(
                selected = selected,
                enabled = enabled,
                onClick = {
                  if (!selected) {
                    navController.navigate(item.route) { launchSingleTop = true }
                  }
                },
                icon = {
                  Icon(
                    if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                  )
                },
                label = { Text(item.label) },
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
          DismissibleBanner(message = bannerMsg, onDismiss = vm::clearBanner)

          val startDest = if (prefs.onboardingCompleted) Routes.DASHBOARD else Routes.ONBOARDING
          NavHost(
            navController = navController,
            startDestination = startDest,
            modifier = Modifier.weight(1f).fillMaxSize(),
          ) {
            composable(Routes.ONBOARDING) {
              OnboardingScreen(
                onContinue = {
                  vm.completeOnboarding()
                  navController.navigate(Routes.DASHBOARD) {
                    popUpTo(Routes.ONBOARDING) { inclusive = true }
                  }
                },
              )
            }

            composable(Routes.DASHBOARD) {
              DashboardScreen(
                projects = projects,
                thumbnailLookup = vm::getProjectThumbnailFile,
                onOpenImport = { navController.navigate(Routes.IMPORT) },
                onCreateStarterTemplate = { rigged ->
                  triggerHaptic()
                  vm.createStarterProject(rigged)
                  navController.navigate(Routes.STUDIO)
                },
                onOpenProject = { id ->
                  vm.openProject(id) { navController.navigate(Routes.STUDIO) }
                },
                onRenameProject = vm::renameProject,
                onDuplicateProject = vm::duplicateProject,
                onToggleArchiveProject = vm::toggleArchiveProject,
                onDeleteProject = vm::deleteProject,
                onOpenCompatibility = { navController.navigate(Routes.COMPATIBILITY) },
              )
            }

            composable(Routes.IMPORT) {
              ImportScreen(
                activeTask = activeTask,
                lastImportedProject = lastImportProj,
                onSelectUris = { uris ->
                  vm.importFromUris(uris) {}
                },
                onCancelImport = vm::cancelActiveTask,
                onOpenInStudio = { navController.navigate(Routes.STUDIO) },
                onBack = { navController.popBackStack() },
              )
            }

            composable(Routes.STUDIO) {
              EditorStudioScreen(
                project = currentProject,
                convertedPreviewModel = convertedPreview,
                showConverted = showConverted,
                selectedPartId = selectedPartId,
                selectedTriangles = selectedTriangles,
                cutPlanePreview = cutPlanePreview,
                cutPreviewResult = cutPreviewResult,
                activeTab = activeEditorTab,
                canUndo = canUndo,
                canRedo = canRedo,
                activeTask = activeTask,
                standardSkin64 = standardSkin64,
                onBack = { navController.navigate(Routes.DASHBOARD) { launchSingleTop = true } },
                onUndo = { triggerHaptic(); vm.undo() },
                onRedo = { triggerHaptic(); vm.redo() },
                onSetTab = vm::setEditorTab,
                onToggleConverted = vm::setShowConvertedInViewport,
                onSelectPart = vm::selectPart,
                onPickTriangles = vm::addPickedTriangles,
                onClearTriangleSelection = vm::clearTriangleSelection,
                onApplySymmetry = vm::applySymmetrySelection,
                onSplitConnectedComponents = { triggerHaptic(); vm.splitSelectedPartConnectedComponents() },
                onSplitByMaterial = { triggerHaptic(); vm.splitSelectedPartByMaterial() },
                onSeparateTriangles = { name -> triggerHaptic(); vm.separateSelectedTriangles(name) },
                onPreviewCutPlane = vm::previewCutPlane,
                onCommitCutPlane = { triggerHaptic(); vm.commitCutPlane() },
                onToggleVisible = vm::togglePartVisible,
                onIsolatePart = vm::isolatePart,
                onRenamePart = vm::renamePart,
                onDuplicatePart = vm::duplicatePart,
                onMergeNext = vm::mergePartWithNext,
                onDeletePart = vm::deletePart,
                onRunGuidedAutoRig = { triggerHaptic(); vm.runGuidedAutoRig() },
                onAssignPartToBone = vm::assignPartToBone,
                onUpdateBone = vm::updateBone,
                onAddCustomBone = vm::addCustomBone,
                onSnapBonePivotToPart = vm::snapBonePivotToPart,
                onDeleteBone = vm::deleteBone,
                onSetAnimationMode = vm::setAnimationMode,
                onSetDefaultMinecraftAnim = vm::setDefaultMinecraftAnim,
                onAutoPopulateCustomClip = { triggerHaptic(); vm.autoPopulateCustomClip() },
                onUpsertTrack = vm::upsertBoneAnimationTrack,
                onRecordKeyframe = { boneId, t, rot -> triggerHaptic(); vm.addBoneKeyframe(boneId, t, rot) },
                onAddParticle = { boneId, preset, name -> triggerHaptic(); vm.addParticleAttachment(boneId, preset, name) },
                onUpdateParticle = vm::updateParticleAttachment,
                onRemoveParticle = vm::removeParticleAttachment,
                onApplyTextureUri = vm::applyTextureFromUri,
                onFlipUvsVertical = { partId -> triggerHaptic(); vm.flipUvsVertical(partId) },
                onTransformUvs = { partId, ou, ov, su, sv, rot ->
                  triggerHaptic()
                  vm.transformPartUvs(partId, ou, ov, su, sv, rot)
                },
                onPaintTexturePixel = vm::paintTexturePixel,
                onExportTexturePng = vm::exportTexturePngToSafUri,
                onToggleSlimModel = vm::toggleSlimModel,
                onUpdateProfile = vm::updateConversionProfile,
                onRunConversion = { triggerHaptic(); vm.bakeAtlasAndConvert() },
                onCancelTask = vm::cancelActiveTask,
                onOpenExport = { navController.navigate(Routes.EXPORT) },
              )
            }

            composable(Routes.EXPORT) {
              val compat = remember(currentProject?.id, exportRoute, prefs.preferredBedrockVersion, prefs.preferredPlatform, testReports) {
                vm.assessCompatibility(prefs.preferredBedrockVersion, prefs.preferredPlatform, exportRoute)
              }
              ExportValidationScreen(
                project = currentProject,
                selectedRoute = exportRoute,
                exportPackage = exportPkg,
                validationIssues = validationIssues,
                compatibilityAssessment = compat,
                activeTask = activeTask,
                onSelectRoute = vm::prepareExport,
                onToggleIncludeSource = vm::toggleIncludeSourceInBundle,
                onWriteSafUri = vm::writeExportToSafUri,
                onBuildShareUri = vm::buildShareFileUri,
                onFixTarget = { target ->
                  when (target) {
                    FixTarget.OUTLINER -> { vm.setEditorTab(EditorTab.OUTLINER); navController.popBackStack() }
                    FixTarget.SEGMENTATION -> { vm.setEditorTab(EditorTab.SEGMENT); navController.popBackStack() }
                    FixTarget.RIGGING -> { vm.setEditorTab(EditorTab.RIG); navController.popBackStack() }
                    FixTarget.ANIMATION -> { vm.setEditorTab(EditorTab.ANIM); navController.popBackStack() }
                    FixTarget.PARTICLES -> { vm.setEditorTab(EditorTab.PARTICLES); navController.popBackStack() }
                    FixTarget.TEXTURE_UV -> { vm.setEditorTab(EditorTab.TEXTURE); navController.popBackStack() }
                    FixTarget.CONVERSION -> { vm.setEditorTab(EditorTab.CONVERT); navController.popBackStack() }
                    FixTarget.COMPATIBILITY -> navController.navigate(Routes.COMPATIBILITY)
                    FixTarget.NONE -> Unit
                  }
                },
                onOpenCompatibility = { navController.navigate(Routes.COMPATIBILITY) },
                onCancelTask = vm::cancelActiveTask,
                onBack = { navController.popBackStack() },
              )
            }

            composable(Routes.COMPATIBILITY) {
              CompatibilityCenterScreen(
                preferences = prefs,
                testReports = testReports,
                onUpdateDefaultTarget = { ver, plat ->
                  vm.updatePreferences { it.copy(preferredBedrockVersion = ver, preferredPlatform = plat) }
                },
                onRecordTestReport = vm::recordTestReport,
                onBack = { navController.popBackStack() },
              )
            }

            composable(Routes.SETTINGS) {
              SettingsScreen(
                preferences = prefs,
                onUpdatePreferences = vm::updatePreferences,
                onPreviewSound = { cue -> vm.soundEngine.play(cue, prefs) },
                onClearAllLocalData = vm::clearAllLocalData,
                onOpenOnboarding = { navController.navigate(Routes.ONBOARDING) },
              )
            }
          }
        }
      }
    }
  }
}
