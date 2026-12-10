package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class SoundCue {
  IMPORT_COMPLETE,
  SPLIT_APPLIED,
  EXPORT_COMPLETE,
  WARNING_ERROR,
}

/**
 * Original procedural UI tone synthesizer using Android AudioTrack on a background dispatcher.
 * Never autoplays on launch, uses zero copyrighted assets, and never blocks UI or conversion.
 */
class SoundEngine {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  fun play(cue: SoundCue, prefs: UserPreferences) {
    if (!prefs.masterSfxEnabled || prefs.sfxVolume <= 0.01f) return
    val enabled = when (cue) {
      SoundCue.IMPORT_COMPLETE -> prefs.sfxImportEnabled
      SoundCue.SPLIT_APPLIED -> prefs.sfxEditEnabled
      SoundCue.EXPORT_COMPLETE, SoundCue.WARNING_ERROR -> prefs.sfxExportEnabled
    }
    if (!enabled) return

    val volume = prefs.sfxVolume.coerceIn(0f, 1f)
    scope.launch {
      runCatching {
        val sampleRate = 22050
        val notesHz = when (cue) {
          SoundCue.IMPORT_COMPLETE -> floatArrayOf(523.25f, 659.25f, 783.99f) // C5-E5-G5
          SoundCue.SPLIT_APPLIED -> floatArrayOf(587.33f, 880.00f)          // D5-A5 crisp snap
          SoundCue.EXPORT_COMPLETE -> floatArrayOf(523.25f, 659.25f, 783.99f, 1046.50f)
          SoundCue.WARNING_ERROR -> floatArrayOf(349.23f, 311.13f)          // gentle alert
        }
        val noteSamples = (sampleRate * 0.075).toInt()
        val totalSamples = noteSamples * notesHz.size
        val pcm = ShortArray(totalSamples)

        for (nIdx in notesHz.indices) {
          val freq = notesHz[nIdx]
          val base = nIdx * noteSamples
          for (i in 0 until noteSamples) {
            val t = i.toFloat() / sampleRate.toFloat()
            val env = exp(-t * 18f) * (i.coerceAtMost(80) / 80f)
            val wave = sin(2.0 * PI * freq * t).toFloat() * 0.7f +
              sin(4.0 * PI * freq * t).toFloat() * 0.15f
            val sample = (wave * env * volume * 0.35f * Short.MAX_VALUE).toInt()
              .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcm[base + i] = sample.toShort()
          }
        }

        val bufBytes = pcm.size * 2
        val track = AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(bufBytes)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()

        track.write(pcm, 0, pcm.size)
        track.play()
        kotlinx.coroutines.delay((totalSamples * 1000L / sampleRate) + 40L)
        track.stop()
        track.release()
      }
    }
  }
}
