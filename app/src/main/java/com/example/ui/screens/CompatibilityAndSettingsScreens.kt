package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import com.example.audio.SoundCue
import com.example.data.UserPreferences
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.HelperTipCard
import com.example.ui.components.StudioAtmosphereBox
import com.example.ui.theme.CoralRed
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.WarmAmber
import com.mineskin4d.core.compatibility.CompatibilityEngine
import com.mineskin4d.core.model.BedrockTestReport
import com.mineskin4d.core.model.ExportRoute
import com.mineskin4d.core.model.MinecraftPlatform
import com.mineskin4d.core.model.ProfilePreset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompatibilityCenterScreen(
  preferences: UserPreferences,
  testReports: List<BedrockTestReport>,
  onUpdateDefaultTarget: (version: String, platform: MinecraftPlatform) -> Unit,
  onRecordTestReport: (
    rawVersion: String,
    platform: MinecraftPlatform,
    route: ExportRoute,
    preset: ProfilePreset,
    renderResult: String,
    animationResult: String,
    heldItemResult: String,
    transparencyResult: String,
    notes: String,
  ) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val context = LocalContext.current

  var versionInput by remember(preferences.preferredBedrockVersion) {
    mutableStateOf(preferences.preferredBedrockVersion)
  }
  var selectedPlatform by remember(preferences.preferredPlatform) {
    mutableStateOf(preferences.preferredPlatform)
  }
  var selectedRoute by remember { mutableStateOf(ExportRoute.EXPERIMENTAL_PLAYER_RESOURCE_PACK) }

  var renderRes by remember { mutableStateOf("PASS") }
  var animRes by remember { mutableStateOf("PASS") }
  var heldRes by remember { mutableStateOf("WARN") }
  var alphaRes by remember { mutableStateOf("PASS") }
  var notesInput by remember { mutableStateOf("") }

  val assessment = remember(versionInput, selectedPlatform, selectedRoute, testReports) {
    CompatibilityEngine.assess(versionInput, selectedPlatform, selectedRoute, testReports)
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    topBar = {
      TopAppBar(
        title = { Text("Compatibility Center") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
        HelperTipCard(
          title = "Truthful Version & Route Matrix",
          body = "MineSkin does not read private Minecraft app data to guess your installed version. Select your platform and Bedrock version manually (e.g., 26.70 or 1.26.66).",
        )

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = versionInput,
              onValueChange = {
                versionInput = it
                onUpdateDefaultTarget(it, selectedPlatform)
              },
              label = { Text("Minecraft Bedrock Version (e.g. 26.70, 1.26.66)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("compat_version_input"),
            )
            Text(
              "Normalized ID: ${assessment.normalizedVersion} (displayed input: '${assessment.inputVersion}')",
              style = MaterialTheme.typography.labelSmall,
              color = SkyCyan,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
              listOf("26.70", "1.26.70", "26.66", "1.26.66", "1.21.50").forEach { preset ->
                FilterChip(
                  selected = versionInput == preset,
                  onClick = {
                    versionInput = preset
                    onUpdateDefaultTarget(preset, selectedPlatform)
                  },
                  label = { Text(preset) },
                )
              }
            }
            Text("Platform", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
              MinecraftPlatform.entries.forEach { p ->
                FilterChip(
                  selected = selectedPlatform == p,
                  onClick = {
                    selectedPlatform = p
                    onUpdateDefaultTarget(versionInput, p)
                  },
                  label = { Text(p.label) },
                )
              }
            }
            Text("Export Route", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
              ExportRoute.entries.forEach { r ->
                FilterChip(
                  selected = selectedRoute == r,
                  onClick = { selectedRoute = r },
                  label = { Text(r.title) },
                )
              }
            }
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Route Assessment", style = MaterialTheme.typography.titleSmall)
              CompatibilityBadge(assessment.overallStatus)
            }
            assessment.warnings.forEach { w ->
              Text("• $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }

        Text("Verified Reference Matrix (Checked 2026-12-10)", style = MaterialTheme.typography.titleMedium)
        CompatibilityEngine.seededRecords.forEach { rec ->
          Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(rec.displayVersion, style = MaterialTheme.typography.titleSmall, color = ElectricViolet)
              Text("Released: ${rec.releaseDate} • Checked: ${rec.lastCheckedDate}", style = MaterialTheme.typography.labelSmall)
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Column {
                  Text("Skin Pack", style = MaterialTheme.typography.labelSmall)
                  CompatibilityBadge(rec.standardSkinPackStatus)
                }
                Column {
                  Text("Player RP", style = MaterialTheme.typography.labelSmall)
                  CompatibilityBadge(rec.experimentalResourcePackStatus)
                }
                Column {
                  Text("Geometry", style = MaterialTheme.typography.labelSmall)
                  CompatibilityBadge(rec.geometrySchemaStatus)
                }
                Column {
                  Text("In-Game", style = MaterialTheme.typography.labelSmall)
                  CompatibilityBadge(rec.gameRenderingStatus)
                }
              }
              Text(rec.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              TextButton(
                onClick = {
                  runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rec.sourceUrl)))
                  }
                },
              ) {
                Text(rec.sourceTitle)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, null)
              }
            }
          }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Log Real Device Test Report", style = MaterialTheme.typography.titleMedium)
            Text(
              "An internal 3D preview is not evidence of in-game rendering. Record actual Bedrock results here:",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ResultSelectorRow("Model Render", renderRes) { renderRes = it }
            ResultSelectorRow("Animations", animRes) { animRes = it }
            ResultSelectorRow("Held Items", heldRes) { heldRes = it }
            ResultSelectorRow("Transparency", alphaRes) { alphaRes = it }
            OutlinedTextField(
              value = notesInput,
              onValueChange = { notesInput = it },
              label = { Text("Device / Content Log Notes") },
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = {
                onRecordTestReport(
                  versionInput,
                  selectedPlatform,
                  selectedRoute,
                  preferences.defaultPreset,
                  renderRes,
                  animRes,
                  heldRes,
                  alphaRes,
                  notesInput,
                )
                notesInput = ""
              },
              modifier = Modifier.fillMaxWidth().testTag("save_test_report_button"),
            ) {
              Text("Save Local Test Report")
            }
          }
        }

        if (testReports.isNotEmpty()) {
          Text("Recorded Local Test Reports (${testReports.size})", style = MaterialTheme.typography.titleMedium)
          testReports.forEach { rep ->
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(rep.recordedAtEpochMs))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${rep.normalizedVersion} • ${rep.platform.label} • ${rep.route.title}", style = MaterialTheme.typography.titleSmall)
                Text(
                  "Render: ${rep.renderResult} | Anim: ${rep.animationResult} | Held: ${rep.heldItemResult} | Alpha: ${rep.transparencyResult}",
                  style = MaterialTheme.typography.labelSmall,
                  color = SkyCyan,
                )
                if (rep.notesOrErrorLog.isNotBlank()) {
                  Text(rep.notesOrErrorLog, style = MaterialTheme.typography.bodySmall)
                }
                Text(ts, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
        Spacer(Modifier.height(24.dp))
      }
    }
  }
}

@Composable
private fun ResultSelectorRow(label: String, value: String, onSelect: (String) -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("PASS", "WARN", "FAIL").forEach { opt ->
        FilterChip(selected = value == opt, onClick = { onSelect(opt) }, label = { Text(opt) })
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  preferences: UserPreferences,
  onUpdatePreferences: ((UserPreferences) -> UserPreferences) -> Unit,
  onPreviewSound: (SoundCue) -> Unit,
  onClearAllLocalData: () -> Unit,
  onOpenOnboarding: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var confirmClear by remember { mutableStateOf(false) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    topBar = {
      TopAppBar(
        title = { Text("Settings & Diagnostics") },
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
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Appearance & Feedback", style = MaterialTheme.typography.titleMedium)
            SettingSwitchRow("Dark Studio Theme", preferences.darkTheme) { v ->
              onUpdatePreferences { it.copy(darkTheme = v) }
            }
            SettingSwitchRow("Haptic Feedback", preferences.hapticsEnabled) { v ->
              onUpdatePreferences { it.copy(hapticsEnabled = v) }
            }
          }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Original UI Sound Effects", style = MaterialTheme.typography.titleMedium)
            SettingSwitchRow("Master SFX Enabled", preferences.masterSfxEnabled) { v ->
              onUpdatePreferences { it.copy(masterSfxEnabled = v) }
            }
            Text("Volume: ${(preferences.sfxVolume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Slider(
              value = preferences.sfxVolume,
              onValueChange = { vol -> onUpdatePreferences { it.copy(sfxVolume = vol) } },
            )
            SettingSwitchRow("Import Complete Chime", preferences.sfxImportEnabled) { v ->
              onUpdatePreferences { it.copy(sfxImportEnabled = v) }
            }
            SettingSwitchRow("Split & Rig Snap Tone", preferences.sfxEditEnabled) { v ->
              onUpdatePreferences { it.copy(sfxEditEnabled = v) }
            }
            SettingSwitchRow("Export & Validation Cue", preferences.sfxExportEnabled) { v ->
              onUpdatePreferences { it.copy(sfxExportEnabled = v) }
            }
            FilledTonalButton(onClick = { onPreviewSound(SoundCue.IMPORT_COMPLETE) }) {
              Icon(Icons.AutoMirrored.Outlined.VolumeUp, null)
              Spacer(Modifier.width(8.dp))
              Text("Test Original UI Chime")
            }
          }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Privacy & Local Storage", style = MaterialTheme.typography.titleMedium, color = SkyCyan)
            Text(
              "MineSkin 4D runs 100% locally on your device. No ads, no analytics SDKs, no cloud uploads of your models or textures, and no Minecraft/Microsoft/Roblox login collection.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = { confirmClear = true },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralRed),
              border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.5f)),
            ) {
              Icon(Icons.Outlined.DeleteSweep, null)
              Spacer(Modifier.width(8.dp))
              Text("Delete All Local Projects & Reports")
            }
          }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("About MineSkin 4D & Licenses", style = MaterialTheme.typography.titleMedium)
            Text(
              "Version 1.0.0 • MIT Open Source License",
              style = MaterialTheme.typography.labelMedium,
              color = WarmAmber,
            )
            Text(
              "Independent third-party creator tool. Not affiliated with, endorsed by, or associated with Mojang AB, Microsoft Corporation, or Roblox Corporation.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              "Libraries: AndroidX Compose, Material 3, Room, DataStore, Navigation Compose, Coil, Space Grotesk / Plus Jakarta Sans / JetBrains Mono (SIL OFL).",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onOpenOnboarding) {
              Text("Replay Capabilities & Onboarding")
            }
          }
        }

        Spacer(Modifier.height(24.dp))
      }
    }
  }

  if (confirmClear) {
    AlertDialog(
      onDismissRequest = { confirmClear = false },
      title = { Text("Delete all local projects?") },
      text = { Text("This removes all saved projects, source copies, and local test reports from app storage.") },
      confirmButton = {
        Button(onClick = {
          onClearAllLocalData()
          confirmClear = false
        }) { Text("Delete All") }
      },
      dismissButton = {
        TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun SettingSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(title, style = MaterialTheme.typography.bodyMedium)
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
