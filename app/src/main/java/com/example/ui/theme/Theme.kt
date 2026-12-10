package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MineSkinDarkColorScheme = darkColorScheme(
  primary = ElectricViolet,
  onPrimary = Color(0xFF150930),
  primaryContainer = DeepVioletContainer,
  onPrimaryContainer = Color(0xFFE7DAFF),
  secondary = SkyCyan,
  onSecondary = Color(0xFF042336),
  secondaryContainer = DeepCyanContainer,
  onSecondaryContainer = Color(0xFFCCEEFF),
  tertiary = CyberMagenta,
  onTertiary = Color(0xFF2D0438),
  tertiaryContainer = DeepMagentaContainer,
  onTertiaryContainer = Color(0xFFFBD8FF),
  background = ObsidianBg,
  onBackground = TextPrimaryDark,
  surface = CharcoalSurface,
  onSurface = TextPrimaryDark,
  surfaceVariant = CharcoalSurfaceHigh,
  onSurfaceVariant = TextSecondaryDark,
  surfaceContainerLowest = CharcoalSurfaceLow,
  surfaceContainerLow = CharcoalSurface,
  surfaceContainer = CharcoalSurfaceHigh,
  surfaceContainerHigh = CharcoalSurfaceHighest,
  outline = HairlineOutline,
  outlineVariant = HairlineOutlineVariant,
  error = CoralRed,
  onError = Color(0xFF390712),
  errorContainer = DeepCoralContainer,
  onErrorContainer = Color(0xFFFFD9DF),
)

private val MineSkinLightColorScheme = lightColorScheme(
  primary = VioletPrimaryLight,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFEDE7F6),
  onPrimaryContainer = Color(0xFF250B56),
  secondary = CyanSecondaryLight,
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFE0F2FE),
  onSecondaryContainer = Color(0xFF082F49),
  tertiary = MagentaTertiaryLight,
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFFAE8FF),
  onTertiaryContainer = Color(0xFF4A044E),
  background = LightBg,
  onBackground = TextPrimaryLight,
  surface = LightSurface,
  onSurface = TextPrimaryLight,
  surfaceVariant = LightSurfaceHigh,
  onSurfaceVariant = TextSecondaryLight,
  outline = LightOutline,
  outlineVariant = Color(0xFFE2E6F2),
  error = Color(0xFFE11D48),
  onError = Color.White,
  errorContainer = Color(0xFFFFE4E6),
  onErrorContainer = Color(0xFF4C0519),
)

val MineSkinShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun MineSkinTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  // Dark-first visual identity by default, with clean light-mode support when explicitly toggled
  val colorScheme = if (darkTheme) MineSkinDarkColorScheme else MineSkinLightColorScheme
  MaterialTheme(
    colorScheme = colorScheme,
    typography = MineSkinTypography,
    shapes = MineSkinShapes,
    content = content,
  )
}
