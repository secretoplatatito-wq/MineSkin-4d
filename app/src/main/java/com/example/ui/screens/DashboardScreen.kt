package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ProjectMetaEntity
import com.example.ui.components.PillBadge
import com.example.ui.components.StudioAtmosphereBox
import com.example.ui.theme.AcidLime
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepLimeContainer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SkyCyan
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
  projects: List<ProjectMetaEntity>,
  thumbnailLookup: (String) -> File? = { null },
  onOpenImport: () -> Unit,
  onCreateStarterTemplate: (rigged: Boolean) -> Unit,
  onOpenProject: (String) -> Unit,
  onRenameProject: (String, String) -> Unit,
  onDuplicateProject: (String) -> Unit,
  onToggleArchiveProject: (String) -> Unit,
  onDeleteProject: (String) -> Unit,
  onOpenCompatibility: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showArchived by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<ProjectMetaEntity?>(null) }
  var renameInput by remember { mutableStateOf("") }

  val filtered = remember(projects, showArchived) {
    projects.filter { it.archived == showArchived }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = Color.Transparent,
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("MineSkin 4D", style = MaterialTheme.typography.titleLarge)
            Text("Local 3D Model & Bedrock Studio", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        },
        actions = {
          IconButton(
            onClick = onOpenCompatibility,
            modifier = Modifier.testTag("dashboard_compat_button"),
          ) {
            Icon(Icons.Outlined.Shield, contentDescription = "Compatibility Center", tint = SkyCyan)
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = onOpenImport,
        containerColor = ElectricViolet,
        contentColor = Color(0xFF150930),
        modifier = Modifier.testTag("dashboard_import_fab"),
      ) {
        Icon(Icons.Outlined.Add, contentDescription = "New Project / Import Model")
      }
    },
  ) { innerPadding ->
    StudioAtmosphereBox(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        item {
          QuickActionHeroCard(
            onImportClick = onOpenImport,
            onRiggedTemplate = { onCreateStarterTemplate(true) },
            onUnriggedTemplate = { onCreateStarterTemplate(false) },
          )
        }

        item {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = if (showArchived) "Archived Projects (${filtered.size})" else "Your Projects (${filtered.size})",
              style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = !showArchived,
                onClick = { showArchived = false },
                label = { Text("Active") },
              )
              FilterChip(
                selected = showArchived,
                onClick = { showArchived = true },
                label = { Text("Archived") },
              )
            }
          }
        }

        if (filtered.isEmpty()) {
          item {
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(28.dp),
              ) {
                Icon(
                  Icons.Outlined.ViewInAr,
                  contentDescription = null,
                  tint = ElectricViolet,
                  modifier = Modifier.size(42.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                  text = if (showArchived) "No archived projects" else "No projects yet",
                  style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  text = "Import a .glb, .gltf, .obj, .geo.json, or .bbmodel file via Android Storage Access Framework, or launch a built-in starter template above.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        } else {
          items(filtered, key = { it.id }) { proj ->
            ProjectCard(
              project = proj,
              thumbnailFile = thumbnailLookup(proj.id),
              onOpen = { onOpenProject(proj.id) },
              onRename = {
                renameTarget = proj
                renameInput = proj.name
              },
              onDuplicate = { onDuplicateProject(proj.id) },
              onToggleArchive = { onToggleArchiveProject(proj.id) },
              onDelete = { onDeleteProject(proj.id) },
            )
          }
        }

        item { Spacer(Modifier.height(72.dp)) }
      }
    }
  }

  renameTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { renameTarget = null },
      title = { Text("Rename Project") },
      text = {
        OutlinedTextField(
          value = renameInput,
          onValueChange = { renameInput = it },
          label = { Text("Project Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(onClick = {
          onRenameProject(target.id, renameInput)
          renameTarget = null
        }) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun QuickActionHeroCard(
  onImportClick: () -> Unit,
  onRiggedTemplate: () -> Unit,
  onUnriggedTemplate: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.35f)),
    shape = RoundedCornerShape(24.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillBadge("NEW PROJECT", DeepVioletContainer, ElectricViolet)
        PillBadge("GLB • OBJ • ZIP • MCPACK • PNG", DeepCyanContainer, SkyCyan)
      }
      Text("Start a Model Conversion", style = MaterialTheme.typography.titleLarge)
      Text(
        "Import your own 3D mesh, .mcpack/.zip bundle, or 64x64 skin PNG via Android's document picker, or load a starter template.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = onImportClick,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("new_import_button"),
      ) {
        Icon(Icons.Outlined.FolderOpen, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Import Model / Pack / Skin")
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(
          onClick = onRiggedTemplate,
          modifier = Modifier.weight(1f).testTag("starter_sentinel_button"),
        ) {
          Text("Starter: Iron Sentinel", maxLines = 1)
        }
        OutlinedButton(
          onClick = onUnriggedTemplate,
          modifier = Modifier.weight(1f).testTag("starter_mascot_button"),
        ) {
          Text("Starter: Practice Split", maxLines = 1)
        }
      }
    }
  }
}

@Composable
private fun ProjectCard(
  project: ProjectMetaEntity,
  thumbnailFile: File?,
  onOpen: () -> Unit,
  onRename: () -> Unit,
  onDuplicate: () -> Unit,
  onToggleArchive: () -> Unit,
  onDelete: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val dateStr = remember(project.updatedAtEpochMs) {
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(project.updatedAtEpochMs))
  }
  val thumbBitmap by produceState<Bitmap?>(initialValue = null, project.id, project.updatedAtEpochMs, thumbnailFile?.absolutePath) {
    value = withContext(Dispatchers.IO) {
      if (thumbnailFile != null && thumbnailFile.exists()) {
        BitmapFactory.decodeFile(thumbnailFile.absolutePath)
      } else null
    }
  }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onOpen)
      .testTag("project_card_${project.id}"),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        color = DeepVioletContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.size(56.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          val bmp = thumbBitmap
          if (bmp != null) {
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = "${project.name} 3D preview",
              filterQuality = FilterQuality.None,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(Icons.Outlined.ViewInAr, contentDescription = null, tint = ElectricViolet)
          }
        }
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(project.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
          "${project.sourceFileName} • ${project.partCount} parts • ${project.triangleCount} tris",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          PillBadge(project.status, DeepCyanContainer, SkyCyan)
          if (project.convertedCubes > 0) {
            PillBadge("${project.convertedCubes} cubes", DeepLimeContainer, AcidLime)
          }
          Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }

      Box {
        IconButton(onClick = { menuExpanded = true }) {
          Icon(Icons.Outlined.MoreVert, contentDescription = "Project options")
        }
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
          DropdownMenuItem(
            text = { Text("Rename") },
            leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
            onClick = { menuExpanded = false; onRename() },
          )
          DropdownMenuItem(
            text = { Text("Duplicate") },
            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
            onClick = { menuExpanded = false; onDuplicate() },
          )
          DropdownMenuItem(
            text = { Text(if (project.archived) "Restore" else "Archive") },
            leadingIcon = { Icon(if (project.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, null) },
            onClick = { menuExpanded = false; onToggleArchive() },
          )
          DropdownMenuItem(
            text = { Text("Delete") },
            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) },
            onClick = { menuExpanded = false; onDelete() },
          )
        }
      }
    }
  }
}
