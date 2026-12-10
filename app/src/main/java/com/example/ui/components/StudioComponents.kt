package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AcidLime
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyberMagenta
import com.example.ui.theme.DeepAmberContainer
import com.example.ui.theme.DeepCoralContainer
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepLimeContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.WarmAmber
import com.example.viewmodel.ActiveTaskProgress
import com.mineskin4d.core.model.CompatibilityStatus
import com.mineskin4d.core.model.FixTarget
import com.mineskin4d.core.model.ValidationIssue
import com.mineskin4d.core.model.ValidationSeverity

@Composable
fun StudioAtmosphereBox(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val bg = MaterialTheme.colorScheme.background
  val violet = ElectricViolet.copy(alpha = 0.14f)
  val cyan = SkyCyan.copy(alpha = 0.10f)
  Box(
    modifier = modifier
      .background(bg)
      .drawBehind {
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(violet, Color.Transparent),
            center = Offset(size.width * 0.15f, size.height * 0.12f),
            radius = size.maxDimension * 0.55f,
          ),
          center = Offset(size.width * 0.15f, size.height * 0.12f),
          radius = size.maxDimension * 0.55f,
        )
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(cyan, Color.Transparent),
            center = Offset(size.width * 0.88f, size.height * 0.78f),
            radius = size.maxDimension * 0.5f,
          ),
          center = Offset(size.width * 0.88f, size.height * 0.78f),
          radius = size.maxDimension * 0.5f,
        )
      },
  ) {
    content()
  }
}

@Composable
fun PillBadge(
  text: String,
  containerColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = containerColor,
    contentColor = contentColor,
    shape = RoundedCornerShape(999.dp),
    modifier = modifier,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
fun CompatibilityBadge(status: CompatibilityStatus, modifier: Modifier = Modifier) {
  val (bg, fg) = when (status) {
    CompatibilityStatus.TESTED_BY_MINESKIN -> DeepLimeContainer to AcidLime
    CompatibilityStatus.DOCUMENTED -> DeepCyanContainer to SkyCyan
    CompatibilityStatus.EXPERIMENTAL -> DeepAmberContainer to WarmAmber
    CompatibilityStatus.KNOWN_ISSUE_REPORTED -> DeepCoralContainer to CoralRed
    CompatibilityStatus.UNSUPPORTED -> DeepCoralContainer to CoralRed
    CompatibilityStatus.UNKNOWN -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
  }
  PillBadge(text = status.label, containerColor = bg, contentColor = fg, modifier = modifier)
}

@Composable
fun ActiveProgressCard(
  task: ActiveTaskProgress?,
  onCancel: () -> Unit,
) {
  AnimatedVisibility(visible = task != null) {
    if (task != null) {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(task.title, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onCancel) {
              Text("Cancel")
            }
          }
          Text(task.stage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.height(10.dp))
          LinearProgressIndicator(
            progress = { task.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
          )
        }
      }
    }
  }
}

@Composable
fun ValidationIssueCard(
  issue: ValidationIssue,
  onFixClick: ((FixTarget) -> Unit)? = null,
) {
  val (icon, accent, container) = when (issue.severity) {
    ValidationSeverity.PASS -> Triple(Icons.Outlined.CheckCircle, AcidLime, DeepLimeContainer)
    ValidationSeverity.WARNING -> Triple(Icons.Outlined.WarningAmber, WarmAmber, DeepAmberContainer)
    ValidationSeverity.ERROR -> Triple(Icons.Outlined.ErrorOutline, CoralRed, DeepCoralContainer)
  }
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = container, shape = RoundedCornerShape(10.dp)) {
          Icon(
            imageVector = icon,
            contentDescription = issue.severity.name,
            tint = accent,
            modifier = Modifier.padding(6.dp).size(18.dp),
          )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(issue.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
          Text(
            "${issue.file} • ${issue.field}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        PillBadge(text = issue.severity.name, containerColor = container, contentColor = accent)
      }
      Spacer(Modifier.height(8.dp))
      Text(issue.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      if (issue.fixTarget != FixTarget.NONE && onFixClick != null) {
        Spacer(Modifier.height(8.dp))
        Button(
          onClick = { onFixClick(issue.fixTarget) },
          modifier = Modifier.align(Alignment.End),
        ) {
          Text(issue.fixTarget.label)
        }
      }
    }
  }
}

@Composable
fun HelperTipCard(
  title: String,
  body: String,
  accent: Color = SkyCyan,
) {
  Surface(
    color = accent.copy(alpha = 0.08f),
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = Icons.Outlined.Info,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(18.dp).padding(top = 2.dp),
      )
      Spacer(Modifier.width(10.dp))
      Column {
        Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
        Spacer(Modifier.height(2.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}

@Composable
fun DismissibleBanner(
  message: String?,
  onDismiss: () -> Unit,
) {
  AnimatedVisibility(visible = message != null) {
    if (message != null) {
      Surface(
        color = CyberMagenta.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, CyberMagenta.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        ) {
          Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = onDismiss) {
            Icon(Icons.Outlined.Close, contentDescription = "Dismiss message")
          }
        }
      }
    }
  }
}
