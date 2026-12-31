package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class NiviTacticalColors(
  val isDark: Boolean,
  val greenAccent: Color,
  val greenCardBg: Color,
  val greenOnCard: Color,
  val amberAccent: Color,
  val amberCardBg: Color,
  val amberOnCard: Color,
  val redAccent: Color,
  val redCardBg: Color,
  val redOnCard: Color,
  val cyanAccent: Color,
  val blueCardBg: Color,
  val blueOnCard: Color,
  val cardBorder: Color,
  val cardShadow: Dp,
)

private val LightTacticalColors = NiviTacticalColors(
  isDark = false,
  greenAccent = HudGreenBorder,
  greenCardBg = HudGreenPastelBg,
  greenOnCard = HudGreenPastelText,
  amberAccent = HudOrangeBorder,
  amberCardBg = HudOrangePastelBg,
  amberOnCard = HudOrangePastelText,
  redAccent = HudRedBorder,
  redCardBg = HudRedPastelBg,
  redOnCard = HudRedPastelText,
  cyanAccent = HudBlueBorder,
  blueCardBg = HudBluePastelBg,
  blueOnCard = HudBluePastelText,
  cardBorder = LightOutline,
  cardShadow = 0.dp,
)

private val DarkTacticalColors = NiviTacticalColors(
  isDark = true,
  greenAccent = HudGreenBorder,
  greenCardBg = HudGreenOledBg,
  greenOnCard = HudGreenOledText,
  amberAccent = HudOrangeBorder,
  amberCardBg = HudOrangeOledBg,
  amberOnCard = HudOrangeOledText,
  redAccent = HudRedBorder,
  redCardBg = HudRedOledBg,
  redOnCard = HudRedOledText,
  cyanAccent = HudBlueBorder,
  blueCardBg = HudBlueOledBg,
  blueOnCard = HudBlueOledText,
  cardBorder = DarkOutline,
  cardShadow = 0.dp,
)

val LocalNiviColors = staticCompositionLocalOf { LightTacticalColors }

private val NiviDarkColorScheme = darkColorScheme(
  primary = HudGreenBorder,
  onPrimary = Color(0xFF031B13),
  primaryContainer = HudGreenOledBg,
  onPrimaryContainer = HudGreenOledText,
  secondary = HudBlueBorder,
  onSecondary = Color(0xFF071326),
  secondaryContainer = HudBlueOledBg,
  onSecondaryContainer = HudBlueOledText,
  tertiary = HudOrangeBorder,
  onTertiary = Color(0xFF231003),
  tertiaryContainer = HudOrangeOledBg,
  onTertiaryContainer = HudOrangeOledText,
  background = DarkBackground,
  onBackground = DarkOnBackground,
  surface = DarkSurface,
  onSurface = DarkOnBackground,
  surfaceVariant = DarkSurfaceVariant,
  onSurfaceVariant = DarkOnSurfaceVariant,
  outline = DarkOutline,
  error = HudRedBorder,
  onError = Color.White,
  errorContainer = HudRedOledBg,
  onErrorContainer = HudRedOledText,
)

private val NiviLightColorScheme = lightColorScheme(
  primary = HudGreenBorder,
  onPrimary = Color.White,
  primaryContainer = HudGreenPastelBg,
  onPrimaryContainer = HudGreenPastelText,
  secondary = HudBlueBorder,
  onSecondary = Color.White,
  secondaryContainer = HudBluePastelBg,
  onSecondaryContainer = HudBluePastelText,
  tertiary = HudOrangeBorder,
  onTertiary = Color.White,
  tertiaryContainer = HudOrangePastelBg,
  onTertiaryContainer = HudOrangePastelText,
  background = LightBackground,
  onBackground = LightOnBackground,
  surface = LightSurface,
  onSurface = LightOnBackground,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = LightOnSurfaceVariant,
  outline = LightOutline,
  error = HudRedBorder,
  onError = Color.White,
  errorContainer = HudRedPastelBg,
  onErrorContainer = HudRedPastelText,
)

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) NiviDarkColorScheme else NiviLightColorScheme
  val tacticalColors = if (darkTheme) DarkTacticalColors else LightTacticalColors

  CompositionLocalProvider(LocalNiviColors provides tacticalColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = NiviTypography,
      content = content,
    )
  }
}
