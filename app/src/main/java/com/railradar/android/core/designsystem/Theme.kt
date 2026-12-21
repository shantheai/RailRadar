package com.railradar.android.core.designsystem

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.delay

enum class LightingMode {
  NIGHT_CAB,
  DAYLIGHT_ATLAS,
  AUTO_IST,
  SYSTEM,
}

@Immutable
data class RailRadarExtendedColors(
  val isDark: Boolean,
  val glassFill: Color,
  val glassFillFallback: Color,
  val glassStroke: Color,
  val glassSpecular: Color,
  val accentSignal: Color,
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
  glassSpecular = RailRadarColors.LightGlassSpecular,
  accentSignal = RailRadarColors.LightAccentSignal,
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
  glassSpecular = RailRadarColors.DarkGlassSpecular,
  accentSignal = RailRadarColors.DarkAccentSignal,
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
  primaryContainer = RailRadarColors.LightPrimaryContainer,
  onPrimaryContainer = RailRadarColors.LightOnPrimaryContainer,
  secondary = RailRadarColors.LightPrimary,
  onSecondary = RailRadarColors.LightOnPrimary,
  secondaryContainer = RailRadarColors.LightPrimaryContainer,
  onSecondaryContainer = RailRadarColors.LightPrimary,
  tertiary = RailRadarColors.LightAccentSignal,
  onTertiary = Color.White,
  background = RailRadarColors.LightSurface,
  onBackground = RailRadarColors.LightOnSurface,
  surface = RailRadarColors.LightSurface,
  onSurface = RailRadarColors.LightOnSurface,
  surfaceVariant = RailRadarColors.LightSurfaceSubtle,
  onSurfaceVariant = RailRadarColors.LightOnSurfaceMuted,
  surfaceContainerLow = RailRadarColors.LightSurfaceElevated,
  surfaceContainer = RailRadarColors.LightSurface,
  surfaceContainerHigh = RailRadarColors.LightSurfaceSubtle,
  outline = RailRadarColors.LightGlassStroke,
  error = RailRadarColors.LightStatusDelayed,
)

private val NightCabColorScheme = darkColorScheme(
  primary = RailRadarColors.DarkPrimary,
  onPrimary = RailRadarColors.DarkOnPrimary,
  primaryContainer = RailRadarColors.DarkPrimaryContainer,
  onPrimaryContainer = RailRadarColors.DarkOnPrimaryContainer,
  secondary = RailRadarColors.DarkPrimary,
  onSecondary = RailRadarColors.DarkOnPrimary,
  secondaryContainer = RailRadarColors.DarkSurfaceSubtle,
  onSecondaryContainer = RailRadarColors.DarkPrimary,
  tertiary = RailRadarColors.DarkAccentSignal,
  onTertiary = RailRadarColors.DarkSurface,
  background = RailRadarColors.DarkSurface,
  onBackground = RailRadarColors.DarkOnSurface,
  surface = RailRadarColors.DarkSurface,
  onSurface = RailRadarColors.DarkOnSurface,
  surfaceVariant = RailRadarColors.DarkSurfaceSubtle,
  onSurfaceVariant = RailRadarColors.DarkOnSurfaceMuted,
  surfaceContainerLow = RailRadarColors.DarkSurfaceElevated,
  surfaceContainer = RailRadarColors.DarkSurface,
  surfaceContainerHigh = RailRadarColors.DarkSurfaceSubtle,
  outline = RailRadarColors.DarkGlassStroke,
  error = RailRadarColors.DarkStatusDelayed,
)

val RailRadarShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
)

object MotionTokens {
  const val STATE_CHANGE_MS = 120
  const val SHEET_ENTRY_MS = 240
  const val CAB_CAMERA_MS = 420
}

val LocalRailRadarColors = staticCompositionLocalOf { NightCabExtended }
val LocalReducedMotion = staticCompositionLocalOf { false }

object IstAtmosphere {
  private val istZone = ZoneId.of("Asia/Kolkata")

  fun isNightInIst(now: ZonedDateTime = ZonedDateTime.now(istZone)): Boolean {
    val minutes = now.hour * 60 + now.minute
    val month = now.monthValue
    val sunriseMinutes = if (month in 4..9) 5 * 60 + 45 else 6 * 60 + 30
    val sunsetMinutes = if (month in 4..9) 18 * 60 + 45 else 17 * 60 + 45
    return minutes < sunriseMinutes || minutes >= sunsetMinutes
  }

  fun formattedIstClock(now: ZonedDateTime = ZonedDateTime.now(istZone)): String {
    return String.format(Locale.US, "%02d:%02d IST", now.hour, now.minute)
  }

  fun formattedIstShort(now: ZonedDateTime = ZonedDateTime.now(istZone)): String {
    return String.format(Locale.US, "%02d:%02d", now.hour, now.minute)
  }
}

@Composable
fun rememberAnimatorDurationScale(): Float {
  val context = LocalContext.current
  var scale by remember(context) {
    mutableFloatStateOf(
      runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
      }.getOrDefault(1f),
    )
  }

  DisposableEffect(context) {
    val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean) {
        scale = runCatching {
          Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
      }
    }
    runCatching {
      context.contentResolver.registerContentObserver(uri, false, observer)
    }
    onDispose {
      runCatching {
        context.contentResolver.unregisterContentObserver(observer)
      }
    }
  }
  return scale
}

@Composable
fun RailRadarTheme(
  lightingMode: LightingMode = LightingMode.NIGHT_CAB,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val autoIstNight by produceState(initialValue = IstAtmosphere.isNightInIst(), key1 = lightingMode) {
    if (lightingMode == LightingMode.AUTO_IST) {
      while (true) {
        value = IstAtmosphere.isNightInIst()
        delay(60_000L)
      }
    }
  }
  val isNight = if (lightingMode == LightingMode.AUTO_IST) autoIstNight else resolveIsNight(lightingMode, systemDark)
  val animatorScale = rememberAnimatorDurationScale()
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

fun resolveIsNight(lightingMode: LightingMode, systemDark: Boolean): Boolean =
  when (lightingMode) {
    LightingMode.NIGHT_CAB -> true
    LightingMode.DAYLIGHT_ATLAS -> false
    LightingMode.AUTO_IST -> IstAtmosphere.isNightInIst()
    LightingMode.SYSTEM -> systemDark
  }
