package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Pause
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.HelperTipCard
import com.example.ui.components.PillBadge
import com.example.ui.theme.AcidLime
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepLimeContainer
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.SkyCyan
import com.example.ui.theme.WarmAmber
import com.mineskin4d.core.model.AnimationMode
import com.mineskin4d.core.model.Axis3D
import com.mineskin4d.core.model.BoneAnimationTrack
import com.mineskin4d.core.model.MinecraftDefaultAnimation
import com.mineskin4d.core.model.MotionPreset
import com.mineskin4d.core.model.ParticleAttachment
import com.mineskin4d.core.model.ParticlePreset
import com.mineskin4d.core.model.SkinProject
import com.mineskin4d.core.model.Vec3
import kotlin.math.roundToInt

@Composable
fun AnimationWorkbenchPanel(
  project: SkinProject,
  animationPlaying: Boolean,
  animationSpeed: Float,
  manualAnimTimeSec: Float?,
  onTogglePlaying: (Boolean) -> Unit,
  onSetSpeed: (Float) -> Unit,
  onSetManualAnimTime: (Float?) -> Unit,
  onSetAnimationMode: (AnimationMode) -> Unit,
  onSetDefaultMinecraftAnim: (MinecraftDefaultAnimation) -> Unit,
  onAutoPopulateCustomClip: () -> Unit,
  onUpsertTrack: (BoneAnimationTrack) -> Unit,
  onRecordKeyframe: (boneId: String, timeSec: Float, rotDeg: Vec3) -> Unit,
) {
  val bones = project.model.bones
  var selectedBoneId by remember(bones.size) { mutableStateOf(bones.firstOrNull()?.id) }
  var keyframeTimeSec by remember { mutableFloatStateOf(0f) }
  val activeClip = project.customAnimations.firstOrNull { it.id == project.activeCustomAnimationId }
    ?: project.customAnimations.firstOrNull()
  val timelineMax = (activeClip?.lengthSec ?: 2.0f).coerceAtLeast(0.5f)
  val scrubVal = (manualAnimTimeSec ?: 0f).coerceIn(0f, timelineMax)

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
          Text("Animation Mode", style = MaterialTheme.typography.titleSmall)
          PillBadge(
            text = if (project.animationMode == AnimationMode.CUSTOM) "CUSTOM 4D" else "MINECRAFT DEFAULT",
            containerColor = if (project.animationMode == AnimationMode.CUSTOM) DeepLimeContainer else DeepVioletContainer,
            contentColor = if (project.animationMode == AnimationMode.CUSTOM) AcidLime else ElectricViolet,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          AnimationMode.entries.forEach { mode ->
            FilterChip(
              selected = project.animationMode == mode,
              onClick = { onSetAnimationMode(mode) },
              label = { Text(mode.label) },
              modifier = Modifier.weight(1f).testTag("anim_mode_${mode.name.lowercase()}"),
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilledTonalButton(onClick = {
            val nextPlay = !animationPlaying
            if (nextPlay) onSetManualAnimTime(null)
            onTogglePlaying(nextPlay)
          }) {
            Icon(
              if (animationPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
              contentDescription = if (animationPlaying) "Pause" else "Play",
            )
            Spacer(Modifier.width(4.dp))
            Text(if (animationPlaying) "Playing" else "Paused")
          }
          Column(modifier = Modifier.weight(1f)) {
            Text("Preview Speed: ${"%.1f".format(animationSpeed)}x", style = MaterialTheme.typography.labelSmall)
            Slider(
              value = animationSpeed,
              onValueChange = onSetSpeed,
              valueRange = 0.2f..2.5f,
            )
          }
        }
        Column {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(
              if (manualAnimTimeSec != null) "Timeline Scrub: ${"%.2f".format(scrubVal)}s / ${"%.1f".format(timelineMax)}s"
              else "Timeline Scrubber (drag to inspect frame)",
              style = MaterialTheme.typography.labelSmall,
              color = if (manualAnimTimeSec != null) SkyCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (manualAnimTimeSec != null) {
              OutlinedButton(onClick = {
                onSetManualAnimTime(null)
                onTogglePlaying(true)
              }) {
                Text("Resume Loop", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
          Slider(
            value = scrubVal,
            onValueChange = { t ->
              onTogglePlaying(false)
              onSetManualAnimTime(t)
              keyframeTimeSec = t
            },
            valueRange = 0f..timelineMax,
          )
        }
      }
    }

    if (project.animationMode == AnimationMode.MINECRAFT_DEFAULT) {
      HelperTipCard(
        title = "Minecraft Normal Player Animations",
        body = "Default skins use standard Minecraft animations (Idle, Walk, Run, Jump, Attack, Sneak, Wing Glide). Switch to Custom Animation above to animate wings, wheels, spikes, or swords with custom tracks.",
      )
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Standard Animation Preview", style = MaterialTheme.typography.titleSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            MinecraftDefaultAnimation.entries.forEach { anim ->
              FilterChip(
                selected = project.defaultMinecraftAnim == anim,
                onClick = { onSetDefaultMinecraftAnim(anim) },
                label = { Text(anim.label) },
              )
            }
          }
        }
      }
    } else {
      HelperTipCard(
        title = "Custom Bone Animation Builder",
        body = "Pick any bone (like wings, wheels, sword, spikes) to flap, spin 360°, slash, or record timed keyframes. Exported inside Experimental Resource Pack animations/.",
        accent = WarmAmber,
      )

      Button(
        onClick = onAutoPopulateCustomClip,
        modifier = Modifier.fillMaxWidth().testTag("auto_animate_bones_button"),
      ) {
        Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Auto-Animate Wings / Wheels / Sword / Spikes")
      }

      if (bones.isEmpty()) {
        Text("No skeleton bones yet. Run Guided Auto-Rig in the Rig tab first.", style = MaterialTheme.typography.bodySmall)
      } else {
        val editBone = bones.firstOrNull { it.id == selectedBoneId } ?: bones.first()
        val currentTrack = activeClip?.tracks?.firstOrNull { it.boneId == editBone.id }
          ?: BoneAnimationTrack(boneId = editBone.id)

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Text("Target Bone: ${editBone.name}", style = MaterialTheme.typography.titleSmall)
              PillBadge("${activeClip?.tracks?.size ?: 0} TRACKS", DeepCyanContainer, SkyCyan)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
              bones.forEach { bone ->
                val hasTrack = activeClip?.tracks?.any { it.boneId == bone.id && (it.preset != MotionPreset.STATIC || it.keyframes.isNotEmpty()) } == true
                FilterChip(
                  selected = bone.id == editBone.id,
                  onClick = { selectedBoneId = bone.id },
                  label = { Text(if (hasTrack) "${bone.name} •" else bone.name) },
                )
              }
            }

            Text("Motion Preset", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
              MotionPreset.entries.forEach { preset ->
                FilterChip(
                  selected = currentTrack.preset == preset,
                  onClick = { onUpsertTrack(currentTrack.copy(preset = preset)) },
                  label = { Text(preset.label) },
                )
              }
            }

            Text("Axis", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Axis3D.entries.forEach { ax ->
                FilterChip(
                  selected = currentTrack.axis == ax,
                  onClick = { onUpsertTrack(currentTrack.copy(axis = ax)) },
                  label = { Text(ax.label) },
                )
              }
            }

            Text("Amplitude: ${currentTrack.amplitudeDeg.roundToInt()}° • Speed: ${"%.1f".format(currentTrack.speed)}x", style = MaterialTheme.typography.labelSmall)
            Slider(
              value = currentTrack.amplitudeDeg.coerceIn(-90f, 180f),
              onValueChange = { amp -> onUpsertTrack(currentTrack.copy(amplitudeDeg = amp)) },
              valueRange = -90f..180f,
            )
            Slider(
              value = currentTrack.speed.coerceIn(0.2f, 4.0f),
              onValueChange = { spd -> onUpsertTrack(currentTrack.copy(speed = spd)) },
              valueRange = 0.2f..4.0f,
            )

            Text("Keyframe Recorder (${currentTrack.keyframes.size} saved)", style = MaterialTheme.typography.labelMedium)
            Text("Timeline Timestamp: ${"%.2f".format(keyframeTimeSec)}s", style = MaterialTheme.typography.labelSmall)
            Slider(
              value = keyframeTimeSec,
              onValueChange = { keyframeTimeSec = it },
              valueRange = 0f..(activeClip?.lengthSec ?: 2.0f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { onRecordKeyframe(editBone.id, keyframeTimeSec, editBone.rotationDeg) },
                modifier = Modifier.weight(1f),
              ) {
                Text("Key Current Rotation")
              }
              if (currentTrack.keyframes.isNotEmpty()) {
                OutlinedButton(
                  onClick = { onUpsertTrack(currentTrack.copy(keyframes = emptyList())) },
                ) {
                  Text("Clear Keys")
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun ParticlesWorkbenchPanel(
  project: SkinProject,
  onAddParticle: (boneId: String, preset: ParticlePreset, name: String) -> Unit,
  onUpdateParticle: (String, (ParticleAttachment) -> ParticleAttachment) -> Unit,
  onRemoveParticle: (String) -> Unit,
) {
  val bones = project.model.bones
  var targetBoneId by remember(bones.size) { mutableStateOf(bones.firstOrNull()?.id) }
  var selectedPreset by remember { mutableStateOf(ParticlePreset.CUSTOM_SPARKLE) }
  var customName by remember { mutableStateOf("") }

  val colorSwatches = remember {
    listOf(
      0xFF9D6CFF.toInt(),
      0xFF38BDF8.toInt(),
      0xFFFF7A18.toInt(),
      0xFFA3E635.toInt(),
      0xFFE056FD.toInt(),
      0xFFF8FAFC.toInt(),
    )
  }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    HelperTipCard(
      title = "Bone Particle Emitters",
      body = "Attach glowing vanilla or custom Bedrock particles to any bone (sword tip, wings, wheels, head aura). Live 3D particles render in the viewport and export in Experimental Resource Packs.",
    )

    if (bones.isEmpty()) {
      Text("Run Guided Auto-Rig in the Rig tab first so particles have a bone to attach to.", style = MaterialTheme.typography.bodySmall)
    } else {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Add Particle Emitter", style = MaterialTheme.typography.titleSmall)
          Text("Attach to Bone:", style = MaterialTheme.typography.labelMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            bones.forEach { bone ->
              FilterChip(
                selected = bone.id == targetBoneId,
                onClick = { targetBoneId = bone.id },
                label = { Text(bone.name) },
              )
            }
          }

          Text("Particle Type:", style = MaterialTheme.typography.labelMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ParticlePreset.entries.forEach { preset ->
              FilterChip(
                selected = selectedPreset == preset,
                onClick = { selectedPreset = preset },
                label = { Text(preset.label) },
              )
            }
          }

          OutlinedTextField(
            value = customName,
            onValueChange = { customName = it },
            label = { Text("Emitter Name (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          Button(
            onClick = {
              val bId = targetBoneId ?: bones.first().id
              onAddParticle(bId, selectedPreset, customName)
              customName = ""
            },
            modifier = Modifier.fillMaxWidth().testTag("add_particle_button"),
          ) {
            Icon(Icons.Outlined.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Put Particle on Selected Bone")
          }
        }
      }
    }

    val boneById = remember(bones) { bones.associateBy { it.id } }
    if (project.particleAttachments.isEmpty()) {
      Text("No particle emitters attached yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
      project.particleAttachments.forEach { pa ->
        val boneName = boneById[pa.boneId]?.name ?: pa.boneId
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
          border = if (pa.enabled) BorderStroke(1.dp, Color(pa.colorArgb).copy(alpha = 0.7f)) else null,
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
              Column(modifier = Modifier.weight(1f)) {
                Text(pa.name, style = MaterialTheme.typography.titleSmall)
                Text(
                  "Bone: $boneName • ${pa.particleIdentifier}",
                  style = MaterialTheme.typography.labelSmall,
                  color = SkyCyan,
                )
              }
              Switch(
                checked = pa.enabled,
                onCheckedChange = { en -> onUpdateParticle(pa.id) { it.copy(enabled = en) } },
              )
              IconButton(onClick = { onRemoveParticle(pa.id) }) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove particle")
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Text("Color:", style = MaterialTheme.typography.labelSmall)
              colorSwatches.forEach { argb ->
                Box(
                  modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .clickable { onUpdateParticle(pa.id) { it.copy(colorArgb = argb) } },
                )
              }
            }

            Text("Rate: ${pa.ratePerSec.roundToInt()}/s • Size: ${"%.2f".format(pa.particleSize)} • Offset Y: ${"%.2f".format(pa.offset.y)}m", style = MaterialTheme.typography.labelSmall)
            Slider(
              value = pa.ratePerSec.coerceIn(4f, 24f),
              onValueChange = { r -> onUpdateParticle(pa.id) { it.copy(ratePerSec = r) } },
              valueRange = 4f..24f,
            )
            Slider(
              value = pa.particleSize.coerceIn(0.03f, 0.2f),
              onValueChange = { sz -> onUpdateParticle(pa.id) { it.copy(particleSize = sz) } },
              valueRange = 0.03f..0.2f,
            )
            Slider(
              value = pa.offset.y.coerceIn(-0.6f, 0.8f),
              onValueChange = { oy -> onUpdateParticle(pa.id) { it.copy(offset = it.offset.copy(y = oy)) } },
              valueRange = -0.6f..0.8f,
            )
          }
        }
      }
    }
  }
}
