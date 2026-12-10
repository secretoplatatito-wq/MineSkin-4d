package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mineskin4d.core.model.MinecraftPlatform
import com.mineskin4d.core.model.ProfilePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "mineskin_prefs")

data class UserPreferences(
  val onboardingCompleted: Boolean = false,
  val darkTheme: Boolean = true,
  val masterSfxEnabled: Boolean = true,
  val sfxVolume: Float = 0.65f,
  val sfxImportEnabled: Boolean = true,
  val sfxEditEnabled: Boolean = true,
  val sfxExportEnabled: Boolean = true,
  val hapticsEnabled: Boolean = true,
  val preferredBedrockVersion: String = "26.70",
  val preferredPlatform: MinecraftPlatform = MinecraftPlatform.ANDROID,
  val defaultPreset: ProfilePreset = ProfilePreset.ENHANCED_4D,
)

class PreferencesRepository(private val context: Context) {
  private object Keys {
    val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    val DARK_THEME = booleanPreferencesKey("dark_theme")
    val MASTER_SFX = booleanPreferencesKey("master_sfx")
    val SFX_VOLUME = floatPreferencesKey("sfx_volume")
    val SFX_IMPORT = booleanPreferencesKey("sfx_import")
    val SFX_EDIT = booleanPreferencesKey("sfx_edit")
    val SFX_EXPORT = booleanPreferencesKey("sfx_export")
    val HAPTICS = booleanPreferencesKey("haptics")
    val BEDROCK_VERSION = stringPreferencesKey("bedrock_version")
    val PLATFORM = stringPreferencesKey("platform")
    val PRESET = stringPreferencesKey("default_preset")
  }

  val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
    UserPreferences(
      onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
      darkTheme = prefs[Keys.DARK_THEME] ?: true,
      masterSfxEnabled = prefs[Keys.MASTER_SFX] ?: true,
      sfxVolume = prefs[Keys.SFX_VOLUME] ?: 0.65f,
      sfxImportEnabled = prefs[Keys.SFX_IMPORT] ?: true,
      sfxEditEnabled = prefs[Keys.SFX_EDIT] ?: true,
      sfxExportEnabled = prefs[Keys.SFX_EXPORT] ?: true,
      hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
      preferredBedrockVersion = prefs[Keys.BEDROCK_VERSION] ?: "26.70",
      preferredPlatform = prefs[Keys.PLATFORM]?.let { runCatching { MinecraftPlatform.valueOf(it) }.getOrNull() }
        ?: MinecraftPlatform.ANDROID,
      defaultPreset = prefs[Keys.PRESET]?.let { runCatching { ProfilePreset.valueOf(it) }.getOrNull() }
        ?: ProfilePreset.ENHANCED_4D,
    )
  }

  suspend fun update(transform: (UserPreferences) -> UserPreferences) {
    context.dataStore.edit { prefs ->
      val current = UserPreferences(
        onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
        darkTheme = prefs[Keys.DARK_THEME] ?: true,
        masterSfxEnabled = prefs[Keys.MASTER_SFX] ?: true,
        sfxVolume = prefs[Keys.SFX_VOLUME] ?: 0.65f,
        sfxImportEnabled = prefs[Keys.SFX_IMPORT] ?: true,
        sfxEditEnabled = prefs[Keys.SFX_EDIT] ?: true,
        sfxExportEnabled = prefs[Keys.SFX_EXPORT] ?: true,
        hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
        preferredBedrockVersion = prefs[Keys.BEDROCK_VERSION] ?: "26.70",
        preferredPlatform = prefs[Keys.PLATFORM]?.let { runCatching { MinecraftPlatform.valueOf(it) }.getOrNull() }
          ?: MinecraftPlatform.ANDROID,
        defaultPreset = prefs[Keys.PRESET]?.let { runCatching { ProfilePreset.valueOf(it) }.getOrNull() }
          ?: ProfilePreset.ENHANCED_4D,
      )
      val next = transform(current)
      prefs[Keys.ONBOARDING_DONE] = next.onboardingCompleted
      prefs[Keys.DARK_THEME] = next.darkTheme
      prefs[Keys.MASTER_SFX] = next.masterSfxEnabled
      prefs[Keys.SFX_VOLUME] = next.sfxVolume
      prefs[Keys.SFX_IMPORT] = next.sfxImportEnabled
      prefs[Keys.SFX_EDIT] = next.sfxEditEnabled
      prefs[Keys.SFX_EXPORT] = next.sfxExportEnabled
      prefs[Keys.HAPTICS] = next.hapticsEnabled
      prefs[Keys.BEDROCK_VERSION] = next.preferredBedrockVersion
      prefs[Keys.PLATFORM] = next.preferredPlatform.name
      prefs[Keys.PRESET] = next.defaultPreset.name
    }
  }
}
