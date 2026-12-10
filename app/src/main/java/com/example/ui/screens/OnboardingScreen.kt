package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.PillBadge
import com.example.ui.components.StudioAtmosphereBox
import com.example.ui.theme.AcidLime
import com.example.ui.theme.DeepLimeContainer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.WarmAmber

@Composable
fun OnboardingScreen(
  onContinue: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var reveal by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { reveal = true }

  StudioAtmosphereBox(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(20.dp)
        .widthIn(max = 640.dp)
        .align(Alignment.Center),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Spacer(Modifier.height(12.dp))
      AnimatedVisibility(
        visible = reveal,
        enter = fadeIn() + slideInVertically { -24 },
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            PillBadge("INDEPENDENT CREATOR TOOL", DeepVioletContainer, ElectricViolet)
            PillBadge("LOCAL / OFFLINE", DeepLimeContainer, AcidLime)
          }
          Text(
            text = "MineSkin 4D",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "Import 3D models, segment connected meshes into body parts, map Bedrock bones, bake textures, and export validated Minecraft Bedrock packages.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(210.dp)
          .clip(RoundedCornerShape(24.dp)),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_onboarding_hero_1796882064316),
          contentDescription = "MineSkin 4D 3D rigging and voxel conversion preview",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }

      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("What MineSkin 4D Can Export", style = MaterialTheme.typography.titleMedium, color = SkyCyan)
          CapabilityRow(
            icon = Icons.Outlined.CheckCircle,
            tint = AcidLime,
            text = "Standard Bedrock Skin Packs (.mcpack) with validated manifest.json, skins.json (humanoid.custom / customSlim), and baked 64x64 skin PNG.",
          )
          CapabilityRow(
            icon = Icons.Outlined.CheckCircle,
            tint = AcidLime,
            text = "Experimental Custom Player Resource Packs (.mcpack) with cube-based player.geo.json and minecraft:player client_entity override.",
          )
          CapabilityRow(
            icon = Icons.Outlined.CheckCircle,
            tint = AcidLime,
            text = "Portable Source Project Bundles (.zip) with optional user-consented source model archives.",
          )
        }
      }

      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Important Technical Limits", style = MaterialTheme.typography.titleMedium, color = WarmAmber)
          CapabilityRow(
            icon = Icons.Outlined.WarningAmber,
            tint = WarmAmber,
            text = "“3D”, “4D”, and “8D” are MineSkin complexity presets, not official Mojang file formats. Standard skin packs cannot hold custom geometry.",
          )
          CapabilityRow(
            icon = Icons.Outlined.WarningAmber,
            tint = WarmAmber,
            text = "Experimental player resource packs affect local player rendering globally and are not Dressing Room skins. MineSkin never patches APKs, memory, or Marketplace caches.",
          )
          CapabilityRow(
            icon = Icons.Outlined.WarningAmber,
            tint = WarmAmber,
            text = "Not affiliated with or endorsed by Mojang or Microsoft. All processing stays offline on your device.",
          )
        }
      }

      Button(
        onClick = onContinue,
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .testTag("onboarding_continue_button"),
      ) {
        Text("Enter Studio Dashboard", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.size(8.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun CapabilityRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: androidx.compose.ui.graphics.Color,
  text: String,
) {
  Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp).padding(top = 2.dp))
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
