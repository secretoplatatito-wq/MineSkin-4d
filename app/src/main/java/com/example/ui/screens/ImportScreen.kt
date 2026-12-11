package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.ActiveProgressCard
import com.example.ui.components.HelperTipCard
import com.example.ui.components.PillBadge
import com.example.ui.components.StudioAtmosphereBox
import com.example.ui.components.ValidationIssueCard
import com.example.ui.theme.AcidLime
import com.example.ui.theme.DeepLimeContainer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.WarmAmber
import com.example.viewmodel.ActiveTaskProgress
import com.mineskin4d.core.model.FixTarget
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.SourceFormat
import com.mineskin4d.core.model.ValidationIssue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
  activeTask: ActiveTaskProgress?,
  lastImportedProject: SkinProject?,
  onSelectUris: (List<android.net.Uri>) -> Unit,
  onCancelImport: () -> Unit,
  onOpenInStudio: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val picker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments(),
  ) { uris ->
    if (uris.isNotEmpty()) {
      onSelectUris(uris)
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    topBar = {
      TopAppBar(
        title = { Text("Import 3D Model") },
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
        ActiveProgressCard(task = activeTask, onCancel = onCancelImport)

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Android Storage Access Framework", style = MaterialTheme.typography.titleMedium)
            Text(
              "MineSkin 4D reads only the files you explicitly select—no broad storage permissions are requested, and your original files are preserved untouched.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = { picker.launch(arrayOf("*/*")) },
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("saf_pick_model_button"),
            ) {
              Icon(Icons.Outlined.FolderOpen, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text("Select Model & Texture Files")
            }
          }
        }

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Verified Supported Formats", style = MaterialTheme.typography.titleMedium)
            FormatRow(SourceFormat.GLB.label, "Preferred self-contained meshes, PBR base colors, textures, skin joints, and glTF animations.")
            FormatRow(SourceFormat.GLTF.label, "Select the .gltf along with its .bin and texture PNG/JPG files together (includes skeletal animations).")
            FormatRow(SourceFormat.OBJ.label, "Multi-select .obj + PNG/JPG textures (and optional .mtl) together, or apply textures later inside the Texture tab. Supports 15+ part meshes with auto joint bones.")
            FormatRow(SourceFormat.BEDROCK_GEO.label, "Inspect and round-trip Bedrock 1.12+ / 1.26.40 cube geometries.")
            FormatRow(SourceFormat.BLOCKBENCH.label, "Reads .bbmodel outliner bone groups, cubes, and embedded PNG textures.")
            FormatRow(SourceFormat.ZIP.label, "Opens MineSkin Route C bundles (full state restore), Bedrock .mcpack archives, or zipped OBJ/GLB + texture sets.")
            FormatRow(SourceFormat.IMAGE.label, "Maps a 64x64 skin PNG or character image onto a rigged humanoid ready for 3D/4D editing.")
          }
        }

        HelperTipCard(
          title = "Roblox & Multi-Part Character Exports",
          body = "Export your avatar or character you have permission to use from Roblox Studio / Blender as .glb or .obj + PNG texture(s), then multi-select them above—or upload your PNG texture directly inside the Studio Texture tab.",
          accent = WarmAmber,
        )

        lastImportedProject?.let { proj ->
          val report = proj.model.importReport
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillBadge("IMPORT REPORT", DeepLimeContainer, AcidLime)
                PillBadge(report.sourceFormat.name, DeepVioletContainer, ElectricViolet)
              }
              Text(proj.name, style = MaterialTheme.typography.titleMedium)
              Text(
                "Parts: ${report.partCount} • Triangles: ${report.triangleCount} • Textures: ${report.textureCount} • Bones: ${report.boneCount}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              report.diagnostics.forEach { d ->
                ValidationIssueCard(
                  issue = ValidationIssue(
                    severity = d.severity,
                    file = report.fileName,
                    field = d.code,
                    title = d.message,
                    explanation = d.detail.ifBlank { "Detected during ${report.sourceFormat.label} parsing." },
                    fixTarget = FixTarget.NONE,
                  )
                )
              }
              Button(
                onClick = onOpenInStudio,
                modifier = Modifier.fillMaxWidth().testTag("import_open_studio_button"),
              ) {
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Open in 3D Studio")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FormatRow(title: String, detail: String) {
  Column(modifier = Modifier.padding(vertical = 2.dp)) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = ElectricViolet)
    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
