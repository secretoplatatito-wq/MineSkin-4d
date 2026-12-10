package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.ActiveProgressCard
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.HelperTipCard
import com.example.ui.components.PillBadge
import com.example.ui.components.StudioAtmosphereBox
import com.example.ui.components.ValidationIssueCard
import com.example.ui.theme.CoralRed
import com.example.ui.theme.DeepAmberContainer
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.WarmAmber
import com.example.viewmodel.ActiveTaskProgress
import com.mineskin4d.core.model.CompatibilityAssessment
import com.mineskin4d.core.model.ExportPackage
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.FixTarget
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.ValidationIssue
import com.mineskin4d.core.model.ValidationSeverity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportValidationScreen(
  project: SkinProject?,
  selectedRoute: ExportRoute,
  exportPackage: ExportPackage?,
  validationIssues: List<ValidationIssue>,
  compatibilityAssessment: CompatibilityAssessment?,
  activeTask: ActiveTaskProgress?,
  onSelectRoute: (ExportRoute) -> Unit,
  onToggleIncludeSource: (Boolean) -> Unit,
  onWriteSafUri: (android.net.Uri) -> Unit,
  onBuildShareUri: () -> android.net.Uri?,
  onFixTarget: (FixTarget) -> Unit,
  onOpenCompatibility: () -> Unit,
  onCancelTask: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val context = LocalContext.current
  var showUnsupportedMethodsInfo by remember { mutableStateOf(false) }

  val createDocLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
  ) { uri ->
    if (uri != null) onWriteSafUri(uri)
  }

  LaunchedEffect(project?.id, selectedRoute, project?.includeSourceInBundle) {
    if (project != null) onSelectRoute(selectedRoute)
  }

  val hasErrors = validationIssues.any { it.severity == ValidationSeverity.ERROR }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    topBar = {
      TopAppBar(
        title = { Text("Export & Validation") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          IconButton(onClick = onOpenCompatibility) {
            Icon(Icons.Outlined.Shield, contentDescription = "Compatibility Center", tint = SkyCyan)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
      )
    },
  ) { innerPadding ->
    StudioAtmosphereBox(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        ActiveProgressCard(task = activeTask, onCancel = onCancelTask)

        if (project == null) {
          Text("Open or import a project first to export.")
          return@Column
        }

        Text("1. Choose Export Route", style = MaterialTheme.typography.titleMedium)
        ExportRoute.entries.forEach { route ->
          val active = route == selectedRoute
          Card(
            colors = CardDefaults.cardColors(
              containerColor = if (active) DeepVioletContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceContainer,
            ),
            border = BorderStroke(
              1.dp,
              when {
                active && route.isExperimental -> WarmAmber
                active -> ElectricViolet
                else -> MaterialTheme.colorScheme.outlineVariant
              },
            ),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSelectRoute(route) }
              .testTag("export_route_${route.name.lowercase()}"),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(route.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                PillBadge(
                  text = route.badge,
                  containerColor = if (route.isExperimental) DeepAmberContainer else DeepCyanContainer,
                  contentColor = if (route.isExperimental) WarmAmber else SkyCyan,
                )
              }
              Text(route.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }

        if (selectedRoute == ExportRoute.SOURCE_PROJECT_BUNDLE) {
          Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth().padding(14.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Include Original Source Model Files", style = MaterialTheme.typography.titleSmall)
                Text(
                  "Only enable if you have redistribution rights to bundle original assets.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(checked = project.includeSourceInBundle, onCheckedChange = onToggleIncludeSource)
            }
          }
        }

        compatibilityAssessment?.let { assess ->
          Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Target Bedrock ${assess.normalizedVersion} (${assess.platform.label})", style = MaterialTheme.typography.titleSmall)
                CompatibilityBadge(assess.overallStatus)
              }
              assess.warnings.forEach { w ->
                Text("• $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              OutlinedButton(onClick = onOpenCompatibility, modifier = Modifier.align(Alignment.End)) {
                Text("Inspect Compatibility Matrix")
              }
            }
          }
        }

        Text("2. Pre-Export Validation Report (${validationIssues.size} checks)", style = MaterialTheme.typography.titleMedium)
        validationIssues.forEach { issue ->
          ValidationIssueCard(issue = issue, onFixClick = onFixTarget)
        }

        exportPackage?.let { pkg ->
          Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("3. Save or Open Package (${pkg.fileName})", style = MaterialTheme.typography.titleMedium)
              Text(
                "Archive entries (${pkg.files.size}): ${pkg.files.joinToString { it.relativePath }}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                  onClick = { createDocLauncher.launch(pkg.fileName) },
                  enabled = !hasErrors,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("save_mcpack_button"),
                ) {
                  Icon(Icons.Outlined.Download, null)
                  Spacer(Modifier.width(6.dp))
                  Text("Save File")
                }
                FilledTonalButton(
                  onClick = {
                    val uri = onBuildShareUri() ?: return@FilledTonalButton
                    val intent = Intent(Intent.ACTION_SEND).apply {
                      type = "application/octet-stream"
                      putExtra(Intent.EXTRA_STREAM, uri)
                      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Open or Share ${pkg.fileName}"))
                  },
                  enabled = !hasErrors,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("share_mcpack_button"),
                ) {
                  Icon(Icons.Outlined.Share, null)
                  Spacer(Modifier.width(6.dp))
                  Text("Share / Open")
                }
              }

              Text("Installation Guide", style = MaterialTheme.typography.titleSmall, color = SkyCyan)
              pkg.installGuide.forEachIndexed { idx, step ->
                Text("${idx + 1}. $step", style = MaterialTheme.typography.bodySmall)
              }
              Text("Rollback / Removal", style = MaterialTheme.typography.titleSmall, color = WarmAmber)
              pkg.rollbackGuide.forEach { step ->
                Text("• $step", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Unsupported Community Methods", style = MaterialTheme.typography.titleSmall, color = CoralRed)
              OutlinedButton(onClick = { showUnsupportedMethodsInfo = !showUnsupportedMethodsInfo }) {
                Text(if (showUnsupportedMethodsInfo) "Hide" else "Read Warning")
              }
            }
            if (showUnsupportedMethodsInfo) {
              HelperTipCard(
                title = "Why MineSkin Excludes Cache Replacement & Injectors",
                body = "Techniques involving replacing Marketplace files in premium_cache/skin_packs, patching APKs, or injecting code into running Minecraft memory are unofficial, can corrupt game data, break on updates, and violate platform protections. MineSkin 4D only generates reversible .mcpack and .zip exports via Android SAF.",
                accent = CoralRed,
              )
            }
          }
        }

        Spacer(Modifier.height(24.dp))
      }
    }
  }
}
