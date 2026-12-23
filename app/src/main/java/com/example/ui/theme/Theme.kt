package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class SemanticStatusColors(
  val pass: Color,
  val passContainer: Color,
  val warn: Color,
  val warnContainer: Color,
  val fail: Color,
  val failContainer: Color,
  val info: Color,
  val infoContainer: Color,
  val border: Color,
)

private val DarkStatusColors = SemanticStatusColors(
  pass = StatusPass,
  passContainer = StatusPassContainer,
  warn = StatusWarn,
  warnContainer = StatusWarnContainer,
  fail = StatusFail,
  failContainer = StatusFailContainer,
  info = StatusInfo,
  infoContainer = StatusInfoContainer,
  border = SlateBorder,
)

private val LightStatusColors = SemanticStatusColors(
  pass = StatusPassLight,
  passContainer = StatusPassLightContainer,
  warn = StatusWarnLight,
  warnContainer = StatusWarnLightContainer,
  fail = StatusFailLight,
  failContainer = StatusFailLightContainer,
  info = SignalTealDark,
  infoContainer = SignalTealLightContainer,
  border = PorcelainBorder,
)

val LocalStatusColors = staticCompositionLocalOf { DarkStatusColors }

private val AramaDarkColorScheme = darkColorScheme(
  primary = SignalTeal,
  onPrimary = ObsidianBg,
  primaryContainer = SignalTealDim,
  onPrimaryContainer = SignalTealBright,
  secondary = StatusInfo,
  onSecondary = ObsidianBg,
  secondaryContainer = StatusInfoContainer,
  onSecondaryContainer = TextLightPrimary,
  tertiary = StatusWarn,
  onTertiary = ObsidianBg,
  tertiaryContainer = StatusWarnContainer,
  onTertiaryContainer = StatusWarn,
  error = StatusFail,
  onError = Color.White,
  errorContainer = StatusFailContainer,
  onErrorContainer = StatusFail,
  background = ObsidianBg,
  onBackground = TextLightPrimary,
  surface = SlateSurface,
  onSurface = TextLightPrimary,
  surfaceVariant = SlateSurfaceElevated,
  onSurfaceVariant = TextLightSecondary,
  surfaceContainerLowest = ObsidianBg,
  surfaceContainerLow = SlateSurface,
  surfaceContainer = SlateSurfaceElevated,
  surfaceContainerHigh = SlateSurfaceHighest,
  surfaceContainerHighest = SlateSurfaceHighest,
  outline = SlateBorder,
  outlineVariant = Color(0xFF1D2B3F),
)

private val AramaLightColorScheme = lightColorScheme(
  primary = SignalTealDark,
  onPrimary = Color.White,
  primaryContainer = SignalTealLightContainer,
  onPrimaryContainer = Color(0xFF042F2E),
  secondary = Color(0xFF0369A1),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFE0F2FE),
  onSecondaryContainer = Color(0xFF082F49),
  tertiary = StatusWarnLight,
  onTertiary = Color.White,
  tertiaryContainer = StatusWarnLightContainer,
  onTertiaryContainer = Color(0xFF451A03),
  error = StatusFailLight,
  onError = Color.White,
  errorContainer = StatusFailLightContainer,
  onErrorContainer = Color(0xFF4C0519),
  background = PorcelainBg,
  onBackground = TextDarkPrimary,
  surface = PorcelainSurface,
  onSurface = TextDarkPrimary,
  surfaceVariant = PorcelainSurfaceElevated,
  onSurfaceVariant = TextDarkSecondary,
  surfaceContainerLowest = PorcelainSurface,
  surfaceContainerLow = Color(0xFFF8FAFC),
  surfaceContainer = PorcelainSurfaceElevated,
  surfaceContainerHigh = Color(0xFFE2E8F0),
  surfaceContainerHighest = Color(0xFFCBD5E1),
  outline = PorcelainBorder,
  outlineVariant = Color(0xFFE2E8F0),
)

private val AramaShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AramaTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) AramaDarkColorScheme else AramaLightColorScheme
  val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors

  CompositionLocalProvider(LocalStatusColors provides statusColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AramaTypography,
      shapes = AramaShapes,
      content = content,
    )
  }
}

val MaterialTheme.statusColors: SemanticStatusColors
  @Composable
  @ReadOnlyComposable
  get() = LocalStatusColors.current
