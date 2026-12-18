package com.example.core.designsystem

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import java.time.ZonedDateTime

enum class LightingMode {
  AUTO_IST,
  NIGHT_CAB,
  DAYLIGHT_ATLAS,
  SYSTEM,
}

@Immutable
data class RailRadarExtendedColors(
  val isDark: Boolean,
  val glassFill: Color,
  val glassFillFallback: Color,
  val glassStroke: Color,
  val statusOnTime: Color,
  val statusMinorDelay: Color,
  val statusDelayed: Color,
  val onSurfaceMuted: Color,
  val surfaceElevated: Color,
  val surfaceSubtle: Color,
)

private val DaylightExtended = RailRadarExtendedColors(
  isDark = false,
  glassFill = RailRadarColors.LightGlassFill,
  glassFillFallback = RailRadarColors.LightGlassFillFallback,
  glassStroke = RailRadarColors.LightGlassStroke,
  statusOnTime = RailRadarColors.LightStatusOnTime,
  statusMinorDelay = RailRadarColors.LightStatusMinorDelay,
  statusDelayed = RailRadarColors.LightStatusDelayed,
  onSurfaceMuted = RailRadarColors.LightOnSurfaceMuted,
  surfaceElevated = RailRadarColors.LightSurfaceElevated,
  surfaceSubtle = RailRadarColors.LightSurfaceSubtle,
)

private val NightCabExtended = RailRadarExtendedColors(
  isDark = true,
  glassFill = RailRadarColors.DarkGlassFill,
  glassFillFallback = RailRadarColors.DarkGlassFillFallback,
  glassStroke = RailRadarColors.DarkGlassStroke,
  statusOnTime = RailRadarColors.DarkStatusOnTime,
  statusMinorDelay = RailRadarColors.DarkStatusMinorDelay,
  statusDelayed = RailRadarColors.DarkStatusDelayed,
  onSurfaceMuted = RailRadarColors.DarkOnSurfaceMuted,
  surfaceElevated = RailRadarColors.DarkSurfaceElevated,
  surfaceSubtle = RailRadarColors.DarkSurfaceSubtle,
)

private val DaylightColorScheme = lightColorScheme(
  primary = RailRadarColors.LightPrimary,
  onPrimary = RailRadarColors.LightOnPrimary,
  background = RailRadarColors.LightSurface,
  onBackground = RailRadarColors.LightOnSurface,
  surface = RailRadarColors.LightSurface,
  onSurface = RailRadarColors.LightOnSurface,
  surfaceVariant = RailRadarColors.LightSurfaceSubtle,
  onSurfaceVariant = RailRadarColors.LightOnSurfaceMuted,
  outline = RailRadarColors.LightGlassStroke,
  error = RailRadarColors.LightStatusDelayed,
)

private val NightCabColorScheme = darkColorScheme(
  primary = RailRadarColors.DarkPrimary,
  onPrimary = RailRadarColors.DarkOnPrimary,
  background = RailRadarColors.DarkSurface,
  onBackground = RailRadarColors.DarkOnSurface,
  surface = RailRadarColors.DarkSurface,
  onSurface = RailRadarColors.DarkOnSurface,
  surfaceVariant = RailRadarColors.DarkSurfaceSubtle,
  onSurfaceVariant = RailRadarColors.DarkOnSurfaceMuted,
  outline = RailRadarColors.DarkGlassStroke,
  error = RailRadarColors.DarkStatusDelayed,
)

val RailRadarShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(22.dp),
)

object MotionTokens {
  const val STATE_CHANGE_MS = 120
  const val SHEET_ENTRY_MS = 260
  const val CAB_CAMERA_MS = 420
}

val LocalRailRadarColors = staticCompositionLocalOf { DaylightExtended }
val LocalReducedMotion = staticCompositionLocalOf { false }

object IstAtmosphere {
  private val istZone = ZoneId.of("Asia/Kolkata")

  fun isNightInIst(now: ZonedDateTime = ZonedDateTime.now(istZone)): Boolean {
    val minutes = now.hour * 60 + now.minute
    val month = now.monthValue
    // Approximate Indian standard sunrise/sunset shifts across summer and winter months
    val sunriseMinutes = if (month in 4..9) 5 * 60 + 45 else 6 * 60 + 30
    val sunsetMinutes = if (month in 4..9) 18 * 60 + 45 else 17 * 60 + 45
    return minutes < sunriseMinutes || minutes >= sunsetMinutes
  }

  fun formattedIstClock(now: ZonedDateTime = ZonedDateTime.now(istZone)): String {
    return String.format("%02d:%02d IST", now.hour, now.minute)
  }
}

@Composable
fun RailRadarTheme(
  lightingMode: LightingMode = LightingMode.AUTO_IST,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val isNight = when (lightingMode) {
    LightingMode.AUTO_IST -> IstAtmosphere.isNightInIst()
    LightingMode.NIGHT_CAB -> true
    LightingMode.DAYLIGHT_ATLAS -> false
    LightingMode.SYSTEM -> systemDark
  }
  val context = LocalContext.current
  val animatorScale = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
  }.getOrDefault(1f)
  val reducedMotion = animatorScale == 0f

  val colorScheme = if (isNight) NightCabColorScheme else DaylightColorScheme
  val extendedColors = if (isNight) NightCabExtended else DaylightExtended

  CompositionLocalProvider(
    LocalRailRadarColors provides extendedColors,
    LocalReducedMotion provides reducedMotion,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = RailRadarTypography,
      shapes = RailRadarShapes,
      content = content,
    )
  }
}
