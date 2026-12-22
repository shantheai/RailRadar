package com.railradar.android.feature.radar

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AirlineSeatReclineNormal
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Water
import androidx.compose.material.icons.outlined.WbCloudy
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.IstAtmosphere
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.designsystem.LiquidGlassSurface
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.RailRadarColors
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.CrossingAlert
import com.railradar.android.domain.model.FollowCameraAngle
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.PassingPlaceInfo
import com.railradar.android.domain.model.RailPhotoItem
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.RealMapStyle
import com.railradar.android.domain.model.TelemetryFreshness
import com.railradar.android.domain.model.TracksideSpotterSummary
import com.railradar.android.domain.model.TrainDetail
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.domain.model.WeatherSnapshot
import com.railradar.android.domain.model.WindowSeatSide
import com.railradar.android.domain.usecase.ComputeEtaUseCase
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
private data class FollowHudPalette(
  val isDark: Boolean,
  val glass: Color,
  val glassStrong: Color,
  val border: Color,
  val fg: Color,
  val fgMuted: Color,
  val fgSubtle: Color,
  val accent: Color,
  val onAccent: Color,
  val ok: Color,
  val warn: Color,
  val danger: Color,
  val trackBg: Color,
)

private fun buildHudPalette(isDark: Boolean): FollowHudPalette = if (isDark) {
  FollowHudPalette(
    isDark = true,
    glass = Color(0xCC0A0F1A),
    glassStrong = Color(0xE60A0F1A),
    border = Color(0x33FFFFFF),
    fg = Color(0xFFF8FAFC),
    fgMuted = Color(0xFFCBD5E1),
    fgSubtle = Color(0xFF94A3B8),
    accent = RailRadarColors.DarkPrimary,
    onAccent = Color(0xFF0A0F1A),
    ok = RailRadarColors.DarkStatusOnTime,
    warn = RailRadarColors.DarkStatusMinorDelay,
    danger = RailRadarColors.DarkStatusDelayed,
    trackBg = Color(0x40FFFFFF),
  )
} else {
  FollowHudPalette(
    isDark = false,
    glass = Color(0xE0F8FAFC),
    glassStrong = Color(0xF2FFFFFF),
    border = Color(0x240F172A),
    fg = Color(0xFF0F172A),
    fgMuted = Color(0xFF334155),
    fgSubtle = Color(0xFF64748B),
    accent = RailRadarColors.LightPrimary,
    onAccent = Color.White,
    ok = RailRadarColors.LightStatusOnTime,
    warn = RailRadarColors.LightStatusMinorDelay,
    danger = RailRadarColors.LightStatusDelayed,
    trackBg = Color(0x260F172A),
  )
}

@Composable
fun UnifiedFollowHud(
  train: LiveTrainTelemetry?,
  detail: TrainDetail?,
  replayLandmark: RailwayLandmark?,
  passingPlace: PassingPlaceInfo,
  mapStyle: RealMapStyle,
  activeAngle: FollowCameraAngle,
  windowSeatSide: WindowSeatSide = WindowSeatSide.LEFT,
  isSoundMuted: Boolean = false,
  weather: WeatherSnapshot = WeatherSnapshot(),
  photoItem: RailPhotoItem? = null,
  showPhotoModal: Boolean = false,
  routeScrubberRatio: Float? = null,
  crossingAlert: CrossingAlert? = null,
  isLiveJourneyActive: Boolean = false,
  isNight: Boolean,
  onBack: () -> Unit,
  onSwitchToAtlas: () -> Unit,
  onOpenRouteSheet: () -> Unit,
  onSelectAngle: (FollowCameraAngle) -> Unit,
  onSelectWindowSide: (WindowSeatSide) -> Unit = {},
  onToggleSoundMuted: () -> Unit = {},
  onTriggerHorn: () -> Unit = {},
  onScrubRoute: (Float) -> Unit = {},
  onResetRouteScrubber: () -> Unit = {},
  onTogglePhotoModal: (Boolean) -> Unit = {},
  onSelectMapStyle: (RealMapStyle) -> Unit,
  onToggleLighting: (LightingMode) -> Unit,
  onSelectLightingPreset: (String) -> Unit = {},
  onToggleCabDriverView: (Boolean) -> Unit = {},
  onReplayPlayback: (playing: Boolean, speedMult: Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = remember(isNight) { buildHudPalette(isNight) }
  val etaUseCase = remember { ComputeEtaUseCase() }
  var isPlaying by remember(replayLandmark?.id) { mutableStateOf(true) }
  var speedMult by remember(replayLandmark?.id) { mutableIntStateOf(1) }
  var lightingCycle by remember { mutableStateOf("AUTO") }
  var isZenMode by remember { mutableStateOf(false) }
  var isCabView by remember { mutableStateOf(false) }

  // Reset driver-eye cab overlay whenever camera leaves LOCO mode.
  LaunchedEffect(activeAngle) {
    if (activeAngle != FollowCameraAngle.LOCO && isCabView) {
      isCabView = false
      onToggleCabDriverView(false)
    }
  }

  BackHandler {
    when {
      isZenMode -> isZenMode = false
      activeAngle == FollowCameraAngle.LOCO && isCabView -> {
        isCabView = false
        onToggleCabDriverView(false)
      }
      else -> onBack()
    }
  }

  val isReplay = replayLandmark != null
  val title = replayLandmark?.name ?: train?.trainName ?: "Train"
  val subtitle = if (replayLandmark != null) {
    "${replayLandmark.region} · ${replayLandmark.elevationMeters} m ASL · Real 3D Terrain"
  } else if (train != null) {
    "${train.trainNumber} · ${train.originCode} → ${train.destinationCode}"
  } else ""

  val freshness = train?.freshness ?: TelemetryFreshness.DEMO
  val freshnessBadgeLabel = when (freshness) {
    TelemetryFreshness.LIVE -> "Live"
    TelemetryFreshness.STALE -> "Stale"
    TelemetryFreshness.ESTIMATED -> "Est"
    TelemetryFreshness.DEMO -> "DEMO"
    TelemetryFreshness.UNAVAILABLE -> "—"
  }
  val freshnessBadgeColor = when (freshness) {
    TelemetryFreshness.LIVE -> palette.ok
    TelemetryFreshness.UNAVAILABLE -> palette.danger
    TelemetryFreshness.STALE -> palette.warn
    else -> palette.accent
  }

  val lightingIcon = when (lightingCycle) {
    "DAY" -> Icons.Outlined.WbSunny
    "SUNSET" -> Icons.Outlined.WbTwilight
    "NIGHT" -> Icons.Outlined.DarkMode
    else -> Icons.Outlined.BrightnessAuto
  }
  val lightingLabel = when (lightingCycle) {
    "DAY" -> "Day"
    "SUNSET" -> "Dusk"
    "NIGHT" -> "Night"
    else -> "Auto"
  }
  val lightingTint = when (lightingCycle) {
    "SUNSET" -> Color(0xFFFB923C)
    "DAY" -> if (palette.isDark) Color(0xFFFBBF24) else palette.accent
    "NIGHT" -> Color(0xFF93C5FD)
    else -> palette.accent
  }

  val estimatedMps = remember(detail?.maxSpeedKmh, train?.rakeType) {
    when {
      detail != null && detail.maxSpeedKmh > 0 -> detail.maxSpeedKmh
      train?.rakeType?.name?.contains("VANDE", ignoreCase = true) == true -> 130
      train?.rakeType?.name?.contains("RAJDHANI", ignoreCase = true) == true -> 130
      train?.rakeType?.name?.contains("SHATABDI", ignoreCase = true) == true -> 130
      train?.rakeType?.name?.contains("FREIGHT", ignoreCase = true) == true -> 100
      else -> 110
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    // 1. Photorealistic Window Seat Frame Overlay (behind interactive HUD controls)
    if (activeAngle == FollowCameraAngle.WINDOW) {
      WindowSeatFrameOverlay(
        isDark = palette.isDark,
        modifier = Modifier.fillMaxSize(),
      )
    }

    // 2. Interactive Cab Driver Cockpit Windshield + Animated Wipers (LOCO + Cab View)
    if (activeAngle == FollowCameraAngle.LOCO && isCabView) {
      CabWindshieldOverlay(
        rainIntensity = weather.rainIntensity,
        modifier = Modifier.fillMaxSize(),
      )
    }

    // 3. Minimal Zen-mode restore button when chrome is hidden
    AnimatedVisibility(
      visible = isZenMode,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(150)),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .statusBarsPadding()
        .padding(12.dp),
    ) {
      Surface(
        onClick = { isZenMode = false },
        shape = RoundedCornerShape(14.dp),
        color = palette.glassStrong,
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 6.dp,
        modifier = Modifier.heightIn(min = 48.dp).testTag("follow_hud_show_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Visibility,
            contentDescription = "Show HUD controls",
            tint = palette.accent,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Show HUD",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.fg,
          )
        }
      }
    }

    // 4. Full Theme-Aware Floating HUD Chrome (hidden in Zen Mode)
    AnimatedVisibility(
      visible = !isZenMode,
      enter = fadeIn(tween(200)),
      exit = fadeOut(tween(160)),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // Top Floating Header Cluster (compact 2-row frosted glass)
        Column(
          modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          // Row 1: Back · Train Identity (single freshness pill) · Photo · Route · Lighting Cycle · Zen
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              onClick = onBack,
              shape = CircleShape,
              color = palette.glassStrong,
              border = BorderStroke(1.dp, palette.border),
              shadowElevation = 4.dp,
              modifier = Modifier.size(48.dp).testTag("follow_hud_back_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                  contentDescription = "Exit 3D follow",
                  tint = palette.fg,
                  modifier = Modifier.size(20.dp),
                )
              }
            }

            Surface(
              shape = RoundedCornerShape(16.dp),
              color = palette.glassStrong,
              border = BorderStroke(1.dp, palette.border),
              shadowElevation = 4.dp,
              modifier = Modifier.weight(1f),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = palette.fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                  if (!isReplay) {
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = freshnessBadgeColor.copy(alpha = if (palette.isDark) 0.22f else 0.14f),
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                      ) {
                        Box(
                          modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(freshnessBadgeColor),
                        )
                        Text(
                          text = freshnessBadgeLabel,
                          style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                          ),
                          color = freshnessBadgeColor,
                        )
                      }
                    }
                  }
                }
                Text(
                  text = subtitle,
                  style = TelemetryNumericStyle.copy(fontSize = 10.sp),
                  color = palette.fgMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            // 4-State Lighting Preset Cycler (Auto / Day / Dusk / Night)
            Surface(
              onClick = {
                val nextPreset = when (lightingCycle) {
                  "AUTO" -> "DAY"
                  "DAY" -> "SUNSET"
                  "SUNSET" -> "NIGHT"
                  else -> "AUTO"
                }
                lightingCycle = nextPreset
                onSelectLightingPreset(nextPreset)
                onToggleLighting(
                  when (nextPreset) {
                    "DAY" -> LightingMode.DAYLIGHT_ATLAS
                    "SUNSET" -> LightingMode.NIGHT_CAB
                    "NIGHT" -> LightingMode.NIGHT_CAB
                    else -> LightingMode.AUTO_IST
                  },
                )
              },
              shape = RoundedCornerShape(14.dp),
              color = palette.glassStrong,
              border = BorderStroke(1.dp, palette.border),
              shadowElevation = 4.dp,
              modifier = Modifier.heightIn(min = 48.dp).testTag("follow_hud_lighting_toggle"),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
              ) {
                Icon(
                  imageVector = lightingIcon,
                  contentDescription = "Cycle lighting preset ($lightingLabel)",
                  tint = lightingTint,
                  modifier = Modifier.size(17.dp),
                )
                Text(
                  text = lightingLabel,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                  color = palette.fgMuted,
                )
              }
            }

            // Zen / Hide-Controls Toggle
            Surface(
              onClick = { isZenMode = true },
              shape = CircleShape,
              color = palette.glassStrong,
              border = BorderStroke(1.dp, palette.border),
              shadowElevation = 4.dp,
              modifier = Modifier.size(48.dp).testTag("follow_hud_zen_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Outlined.VisibilityOff,
                  contentDescription = "Hide HUD controls for full view",
                  tint = palette.fgMuted,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }

          // Row 2: Single scrollable contextual chip strip (Route, Photo, Cab, Passing, Weather, GPS, Map Layers, Horn, Mute)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (!isReplay) {
              Surface(
                onClick = onOpenRouteSheet,
                shape = RoundedCornerShape(12.dp),
                color = palette.glassStrong,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                modifier = Modifier.heightIn(min = 38.dp).testTag("follow_hud_route_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    Icons.Outlined.Route,
                    contentDescription = "Route & Coaches",
                    tint = palette.accent,
                    modifier = Modifier.size(15.dp),
                  )
                  Text(
                    "Route",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.fg,
                  )
                }
              }

              Surface(
                onClick = { onTogglePhotoModal(true) },
                shape = RoundedCornerShape(11.dp),
                color = palette.glassStrong,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.size(38.dp).testTag("follow_hud_photo_thumb"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  if (photoItem != null && photoItem.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                      model = photoItem.thumbnailUrl,
                      contentDescription = "Open photo of ${photoItem.title}",
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)),
                    )
                  } else {
                    Icon(
                      Icons.Outlined.PhotoCamera,
                      contentDescription = "View locomotive photo",
                      tint = palette.accent,
                      modifier = Modifier.size(17.dp),
                    )
                  }
                }
              }
            }

            if (activeAngle == FollowCameraAngle.LOCO) {
              Surface(
                onClick = {
                  val next = !isCabView
                  isCabView = next
                  onToggleCabDriverView(next)
                },
                shape = RoundedCornerShape(12.dp),
                color = if (isCabView) palette.accent else palette.glass,
                border = BorderStroke(1.dp, if (isCabView) palette.accent else palette.border),
                modifier = Modifier.heightIn(min = 38.dp).testTag("follow_hud_cab_toggle"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.AirlineSeatReclineNormal,
                    contentDescription = "Toggle driver cab eye view",
                    tint = if (isCabView) palette.onAccent else palette.accent,
                    modifier = Modifier.size(15.dp),
                  )
                  Text(
                    text = if (isCabView) "Driver Cab" else "Cab View",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isCabView) palette.onAccent else palette.fg,
                  )
                }
              }
            }

            if (passingPlace.hasAny) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.glass,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("passing_place_ticker"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  Icon(
                    imageVector = if (passingPlace.waterName.isNotBlank()) Icons.Outlined.Water else Icons.Outlined.Place,
                    contentDescription = null,
                    tint = if (passingPlace.waterName.isNotBlank()) Color(0xFF0EA5E9) else palette.accent,
                    modifier = Modifier.size(14.dp),
                  )
                  val label = buildString {
                    if (passingPlace.placeName.isNotBlank()) append("Passing ${passingPlace.placeName}")
                    if (passingPlace.placeName.isNotBlank() && passingPlace.waterName.isNotBlank()) append(" · ")
                    if (passingPlace.waterName.isNotBlank()) append("Crossing ${passingPlace.waterName}")
                  }
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            if (!isReplay) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.glass,
                border = BorderStroke(
                  1.dp,
                  if (weather.fogDensity > 0.25f || weather.rainIntensity > 0.2f) {
                    Color(0xFF38BDF8).copy(alpha = 0.65f)
                  } else {
                    palette.border
                  },
                ),
                modifier = Modifier.testTag("follow_hud_weather_chip"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.WbCloudy,
                    contentDescription = null,
                    tint = if (weather.rainIntensity > 0.2f) Color(0xFF0EA5E9) else palette.accent,
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = weather.chipText,
                    style = TelemetryNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = palette.fg,
                    maxLines = 1,
                  )
                }
              }
            }

            if (isLiveJourneyActive) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.ok.copy(alpha = 0.20f),
                border = BorderStroke(1.dp, palette.ok.copy(alpha = 0.55f)),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(Icons.Outlined.GpsFixed, contentDescription = null, tint = palette.ok, modifier = Modifier.size(13.dp))
                  Text(
                    text = "On Board GPS",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = palette.ok,
                  )
                }
              }
            }

            // Segmented quick style switcher (Sat / Map / 3D)
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = palette.glass,
              border = BorderStroke(1.dp, palette.border),
            ) {
              Row(
                modifier = Modifier.padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                RealMapStyle.entries.forEach { st ->
                  val selected = st == mapStyle
                  val shortLabel = when (st) {
                    RealMapStyle.SATELLITE_3D -> "Sat"
                    RealMapStyle.STREET_ATLAS -> "Map"
                    RealMapStyle.TERRAIN_3D -> "3D"
                  }
                  Surface(
                    onClick = { onSelectMapStyle(st) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) palette.accent else Color.Transparent,
                  ) {
                    Text(
                      text = shortLabel,
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = if (selected) palette.onAccent else palette.fgMuted,
                      modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                  }
                }
              }
            }

            // Compact audio action buttons (Horn + Mute)
            Surface(
              onClick = onTriggerHorn,
              shape = CircleShape,
              color = palette.glass,
              border = BorderStroke(1.dp, palette.border),
              modifier = Modifier.size(38.dp).testTag("follow_hud_horn_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Outlined.Campaign,
                  contentDescription = "Sound locomotive horn",
                  tint = palette.accent,
                  modifier = Modifier.size(17.dp),
                )
              }
            }

            Surface(
              onClick = onToggleSoundMuted,
              shape = CircleShape,
              color = if (isSoundMuted) palette.glass else palette.accent.copy(alpha = 0.22f),
              border = BorderStroke(1.dp, if (isSoundMuted) palette.border else palette.accent),
              modifier = Modifier.size(38.dp).testTag("follow_hud_sound_toggle"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isSoundMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                  contentDescription = if (isSoundMuted) "Unmute 3D soundscape" else "Mute 3D soundscape",
                  tint = if (isSoundMuted) palette.fgSubtle else palette.accent,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
          }

          // Active oncoming train crossing alert pill
          if (!isReplay && crossingAlert != null && crossingAlert.distanceKm <= 5.0) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (palette.isDark) Color(0xE01E293B) else Color(0xF5FFFBEB),
              border = BorderStroke(1.dp, palette.accent),
              modifier = Modifier.testTag("follow_hud_crossing_pill"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                Text(
                  text = String.format(
                    Locale.US,
                    "3D Crossing: %s roaring past · %.1f km · %d km/h closing",
                    crossingAlert.otherTrainNumber,
                    crossingAlert.distanceKm,
                    crossingAlert.closingSpeedKmh,
                  ),
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = palette.fg,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        // Window Seat Left / Right Toggle Chip (visible in WINDOW mode)
        if (activeAngle == FollowCameraAngle.WINDOW) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.glassStrong,
            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.65f)),
            shadowElevation = 6.dp,
            modifier = Modifier
              .align(Alignment.CenterStart)
              .padding(start = 16.dp, bottom = 56.dp)
              .testTag("window_seat_toggle"),
          ) {
            Column(modifier = Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              WindowSeatSide.entries.forEach { side ->
                val active = side == windowSeatSide
                Surface(
                  onClick = { onSelectWindowSide(side) },
                  shape = RoundedCornerShape(10.dp),
                  color = if (active) palette.accent else Color.Transparent,
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("window_side_${side.name.lowercase(Locale.US)}"),
                ) {
                  Text(
                    text = if (side == WindowSeatSide.LEFT) "L Seat" else "R Seat",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (active) palette.onAccent else palette.fg,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }
        }

        // Bottom Floating Instrument Dock (Cab Desk + Scrubber + Telemetry + Horizontal 7-Mode Camera Bar)
        Column(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          // Driver Desk Telemetry Cluster when in Cab View
          if (activeAngle == FollowCameraAngle.LOCO && isCabView && !isReplay) {
            CabDriverConsoleBar(
              speedKmh = train?.speedKmh ?: 0,
              maxSpeedKmh = estimatedMps,
              isHalted = (train?.speedKmh ?: 0) <= 2 || train?.isNotRunning == true,
              hasCrossing = crossingAlert != null && crossingAlert.distanceKm <= 5.0,
              palette = palette,
              onTriggerHorn = onTriggerHorn,
            )
          }

          Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.glassStrong,
            border = BorderStroke(1.dp, palette.border),
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              // Interactive Route Progress Scrubber
              if (!isReplay && train != null) {
                val sliderValue = (routeScrubberRatio ?: train.routeProgressRatio).coerceIn(0f, 1f)
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = train.originCode.ifBlank { "ORG" },
                    style = TelemetryNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = palette.fgSubtle,
                  )
                  Slider(
                    value = sliderValue,
                    onValueChange = onScrubRoute,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                      thumbColor = palette.accent,
                      activeTrackColor = palette.accent,
                      inactiveTrackColor = palette.trackBg,
                    ),
                    modifier = Modifier
                      .weight(1f)
                      .height(28.dp)
                      .testTag("follow_route_scrubber"),
                  )
                  Text(
                    text = train.destinationCode.ifBlank { "DST" },
                    style = TelemetryNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = palette.fgSubtle,
                  )
                  if (routeScrubberRatio != null) {
                    Surface(
                      onClick = onResetRouteScrubber,
                      shape = RoundedCornerShape(8.dp),
                      color = palette.ok.copy(alpha = 0.22f),
                      border = BorderStroke(1.dp, palette.ok),
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("follow_scrubber_live_now"),
                    ) {
                      Text(
                        text = "Live Now",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = palette.ok,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                      )
                    }
                  }
                }
              }

              // Primary Speed & Next-Halt Telemetry Row (single freshness pill lives in top bar only)
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  if (replayLandmark != null) {
                    Text(
                      text = replayLandmark.corridorName,
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = palette.accent,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = replayLandmark.engineeringFact,
                      style = MaterialTheme.typography.bodySmall,
                      color = palette.fgMuted,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  } else if (train != null) {
                    val isArrived = train.exceptionType == TrainExceptionType.TERMINATED
                    val speedValueText = when {
                      routeScrubberRatio != null -> "${(routeScrubberRatio * 100).toInt()}%"
                      train.isNotRunning || isArrived -> "0"
                      else -> "${train.speedKmh}"
                    }
                    val speedUnitText = when {
                      routeScrubberRatio != null -> "Preview"
                      train.isNotRunning -> "km/h · Not Running"
                      isArrived -> "km/h · Arrived"
                      else -> "km/h"
                    }
                    val nextInfo = when {
                      routeScrubberRatio != null -> "Scrubbing corridor · tap Live Now"
                      train.isNotRunning -> "Stabled · ${train.nextStationCode} (PF ${train.platformNumber ?: "—"})"
                      isArrived -> "Terminated at ${train.destinationCode}"
                      else -> "Next ${train.nextStationCode} · ETA ${etaUseCase.formatEtaIst(train.nextStationEtaMillis)}"
                    }
                    Row(
                      verticalAlignment = Alignment.Bottom,
                      horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                      Text(
                        text = speedValueText,
                        style = TelemetryNumericStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
                        color = if (train.isNotRunning) palette.danger else if (isArrived || routeScrubberRatio != null) palette.ok else palette.accent,
                      )
                      Text(
                        text = speedUnitText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.fgMuted,
                        modifier = Modifier.padding(bottom = 3.dp),
                      )
                      Text(
                        text = if (train.isVerifiedTrack) "· OSM Rail" else "· Est Track",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = if (train.isVerifiedTrack) palette.ok else palette.fgSubtle,
                        modifier = Modifier.padding(bottom = 3.dp),
                      )
                    }
                    Text(
                      text = "$nextInfo · ${IstAtmosphere.formattedIstShort()} IST",
                      style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                      color = palette.fgMuted,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }

                if (isReplay) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                      onClick = {
                        isPlaying = !isPlaying
                        onReplayPlayback(isPlaying, speedMult)
                      },
                      shape = CircleShape,
                      color = palette.accent,
                      modifier = Modifier.size(48.dp).testTag("follow_play_pause_button"),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                          contentDescription = if (isPlaying) "Pause" else "Play",
                          tint = palette.onAccent,
                        )
                      }
                    }
                    Surface(
                      onClick = {
                        speedMult = when (speedMult) {
                          1 -> 2
                          2 -> 5
                          else -> 1
                        }
                        onReplayPlayback(isPlaying, speedMult)
                      },
                      shape = RoundedCornerShape(12.dp),
                      color = if (palette.isDark) Color(0xFF1B2538) else Color(0xFFE2E8F0),
                      border = BorderStroke(1.dp, palette.border),
                      modifier = Modifier.heightIn(min = 48.dp).testTag("follow_speed_multiplier_button"),
                    ) {
                      Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                          text = "${speedMult}x",
                          style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                          color = palette.fg,
                        )
                      }
                    }
                  }
                } else if (train != null) {
                  DelaySignalBadge(delayMinutes = train.delayMinutes)
                }
              }

              HorizontalDivider(thickness = 0.5.dp, color = palette.border)

              // Sleek Horizontal 7-Mode Camera Dock
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .testTag("follow_camera_rail"),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                FollowCameraAngle.entries.forEach { angle ->
                  val selected = angle == activeAngle
                  val icon = when (angle) {
                    FollowCameraAngle.TAIL -> Icons.Outlined.Videocam
                    FollowCameraAngle.LOCO -> Icons.Outlined.Train
                    FollowCameraAngle.WINDOW -> Icons.Outlined.Window
                    FollowCameraAngle.TRACKSIDE -> Icons.Outlined.ViewCarousel
                    FollowCameraAngle.ORBIT360 -> Icons.Outlined.Autorenew
                    FollowCameraAngle.DRONE -> Icons.Outlined.Flight
                    FollowCameraAngle.MAP -> Icons.Outlined.Map
                  }
                  Box(
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(
                        if (selected) {
                          palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                        } else {
                          Color.Transparent
                        },
                      )
                      .clickable {
                        if (angle == FollowCameraAngle.MAP) {
                          onSwitchToAtlas()
                        } else {
                          if (angle != FollowCameraAngle.LOCO && isCabView) {
                            isCabView = false
                            onToggleCabDriverView(false)
                          }
                          onSelectAngle(angle)
                        }
                      }
                      .padding(horizontal = 10.dp, vertical = 6.dp)
                      .testTag("follow_cam_${angle.name.lowercase(Locale.US)}"),
                    contentAlignment = Alignment.Center,
                  ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                      Icon(
                        imageVector = icon,
                        contentDescription = angle.label,
                        tint = if (selected) palette.accent else palette.fgMuted,
                        modifier = Modifier.size(18.dp),
                      )
                      Text(
                        text = angle.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                          fontSize = 10.sp,
                          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) palette.accent else palette.fgMuted,
                        maxLines = 1,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    if (showPhotoModal && photoItem != null) {
      PhotoSpecsDialog(
        photo = photoItem,
        onDismiss = { onTogglePhotoModal(false) },
      )
    }
  }
}

@Composable
private fun WindowSeatFrameOverlay(
  isDark: Boolean,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val padX = w * 0.042f
    val padTop = h * 0.155f
    val padBottom = h * 0.22f
    val innerRect = Rect(
      left = padX,
      top = padTop,
      right = (w - padX).coerceAtLeast(padX + 10f),
      bottom = (h - padBottom).coerceAtLeast(padTop + 10f),
    )
    val corner = CornerRadius(32.dp.toPx(), 32.dp.toPx())

    // Outer cabin interior wall bezel cutout using EvenOdd (no offscreen buffer needed)
    val maskPath = Path().apply {
      fillType = PathFillType.EvenOdd
      addRect(Rect(0f, 0f, w, h))
      addRoundRect(RoundRect(innerRect, corner))
    }
    drawPath(
      path = maskPath,
      color = if (isDark) Color(0xBD060A12) else Color(0xA6111827),
    )

    // Thick dark rubber window gasket rim
    drawRoundRect(
      color = Color(0xFF0A0F1A),
      topLeft = innerRect.topLeft,
      size = innerRect.size,
      cornerRadius = corner,
      style = Stroke(width = 14.dp.toPx()),
    )

    // Subtle inner brushed aluminum seal highlight
    val sealInset = 5.dp.toPx()
    drawRoundRect(
      color = Color.White.copy(alpha = 0.20f),
      topLeft = Offset(innerRect.left + sealInset, innerRect.top + sealInset),
      size = Size(
        (innerRect.width - sealInset * 2f).coerceAtLeast(1f),
        (innerRect.height - sealInset * 2f).coerceAtLeast(1f),
      ),
      cornerRadius = CornerRadius(27.dp.toPx(), 27.dp.toPx()),
      style = Stroke(width = 1.5.dp.toPx()),
    )

    // Subtle diagonal glass sky reflection streaks
    val sheenPath = Path().apply {
      moveTo(innerRect.left + innerRect.width * 0.14f, innerRect.top)
      lineTo(innerRect.left + innerRect.width * 0.28f, innerRect.top)
      lineTo(innerRect.left + innerRect.width * 0.08f, innerRect.bottom)
      lineTo(innerRect.left, innerRect.bottom)
      close()
    }
    drawPath(
      path = sheenPath,
      brush = Brush.linearGradient(
        colors = listOf(Color.White.copy(alpha = 0.055f), Color.Transparent),
        start = Offset(innerRect.left, innerRect.top),
        end = Offset(innerRect.left + innerRect.width * 0.3f, innerRect.bottom),
      ),
    )

    // Subtle lower brushed windowsill ledge gradient
    drawRect(
      brush = Brush.verticalGradient(
        colors = listOf(Color(0xFF1E293B).copy(alpha = 0.85f), Color(0xFF0A0F1A).copy(alpha = 0.92f)),
        startY = innerRect.bottom - 2.dp.toPx(),
        endY = (innerRect.bottom + 18.dp.toPx()).coerceAtMost(h),
      ),
      topLeft = Offset(innerRect.left - 8.dp.toPx(), innerRect.bottom - 2.dp.toPx()),
      size = Size(innerRect.width + 16.dp.toPx(), 20.dp.toPx()),
    )
  }
}

@Composable
private fun CabWindshieldOverlay(
  rainIntensity: Float,
  modifier: Modifier = Modifier,
) {
  val isRaining = rainIntensity > 0.15f
  val wipeDurationMs = if (rainIntensity > 0.6f) 780 else 1150
  val transition = rememberInfiniteTransition(label = "cab_wipers")
  val sweepPhase by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = wipeDurationMs, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "wiper_sweep",
  )
  val activePhase = if (isRaining) sweepPhase else 0.08f

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height

    // Top sun-visor cab brow vignette
    drawRect(
      brush = Brush.verticalGradient(
        colors = listOf(Color(0xB8060A12), Color.Transparent),
        startY = 0f,
        endY = h * 0.16f,
      ),
      size = Size(w, h * 0.16f),
    )

    // Side A-pillar subtle steel framing
    val pillarW = w * 0.045f
    drawRect(
      brush = Brush.horizontalGradient(
        colors = listOf(Color(0xCC060A12), Color.Transparent),
        startX = 0f,
        endX = pillarW,
      ),
      size = Size(pillarW, h),
    )
    drawRect(
      brush = Brush.horizontalGradient(
        colors = listOf(Color.Transparent, Color(0xCC060A12)),
        startX = w - pillarW,
        endX = w,
      ),
      topLeft = Offset(w - pillarW, 0f),
      size = Size(pillarW, h),
    )

    // Center cab windshield mullion (subtle glass reflection bar)
    drawLine(
      color = Color(0xFF0F172A).copy(alpha = 0.55f),
      start = Offset(w * 0.5f, 0f),
      end = Offset(w * 0.5f, h * 0.72f),
      strokeWidth = 6.dp.toPx(),
    )

    // Twin articulated windshield wipers pivoted near dashboard cowl
    val pivotY = h * 0.68f
    val armLen = h * 0.25f
    val pivots = listOf(w * 0.28f, w * 0.72f)
    val startDeg = -152.0
    val endDeg = -28.0
    val deg = startDeg + (endDeg - startDeg) * activePhase
    val rad = deg * PI / 180.0

    pivots.forEach { px ->
      val tipX = px + (cos(rad) * armLen).toFloat()
      val tipY = pivotY + (sin(rad) * armLen).toFloat()
      val midX = px + (cos(rad) * armLen * 0.55).toFloat()
      val midY = pivotY + (sin(rad) * armLen * 0.55).toFloat()
      // Wiper arm
      drawLine(
        color = Color(0xFF0A0F1A).copy(alpha = 0.78f),
        start = Offset(px, pivotY),
        end = Offset(midX, midY),
        strokeWidth = 4.dp.toPx(),
        cap = StrokeCap.Round,
      )
      // Rubber blade aligned slightly perpendicular
      drawLine(
        color = Color(0xFF1E293B).copy(alpha = 0.88f),
        start = Offset(midX, midY),
        end = Offset(tipX, tipY),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round,
      )
      // Highlight edge on blade
      drawLine(
        color = Color.White.copy(alpha = 0.14f),
        start = Offset(midX + 1.5f, midY),
        end = Offset(tipX + 1.5f, tipY),
        strokeWidth = 1.dp.toPx(),
      )
    }
  }
}

@Composable
private fun CabDriverConsoleBar(
  speedKmh: Int,
  maxSpeedKmh: Int,
  isHalted: Boolean,
  hasCrossing: Boolean,
  palette: FollowHudPalette,
  onTriggerHorn: () -> Unit,
) {
  val mps = maxSpeedKmh.coerceAtLeast(80)
  val speedFraction = (speedKmh.toFloat() / mps.toFloat()).coerceIn(0f, 1f)
  val notchLabel = when {
    isHalted -> "IDLE"
    speedFraction < 0.12f -> "N1"
    speedFraction < 0.25f -> "N2"
    speedFraction < 0.38f -> "N3"
    speedFraction < 0.50f -> "N4"
    speedFraction < 0.63f -> "N5"
    speedFraction < 0.76f -> "N6"
    speedFraction < 0.88f -> "N7"
    else -> "N8"
  }
  val signalColor = when {
    isHalted -> palette.danger
    hasCrossing || speedKmh < 45 -> Color(0xFFFACC15)
    else -> palette.ok
  }
  val signalText = when {
    isHalted -> "RED"
    hasCrossing || speedKmh < 45 -> "YY"
    else -> "CLR"
  }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color(0xDC070C16),
    border = BorderStroke(1.dp, Color(0x38F59E0B)),
    shadowElevation = 6.dp,
    modifier = Modifier.fillMaxWidth().testTag("cab_driver_console"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Live Cab Signal Aspect
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
          modifier = Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(signalColor),
        )
        Text(
          text = signalText,
          style = TelemetryNumericStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
          color = signalColor,
        )
      }

      // Speed vs MPS gauge bar
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "CAB · $speedKmh / $mps km/h",
            style = TelemetryNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = Color(0xFFF8FAFC),
          )
          Text(
            text = "NOTCH $notchLabel",
            style = TelemetryNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = RailRadarColors.DarkPrimary,
          )
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0x33FFFFFF)),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth(speedFraction.coerceAtLeast(0.02f))
              .height(6.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(
                Brush.horizontalGradient(
                  colors = listOf(Color(0xFF10B981), Color(0xFFF59E0B)),
                ),
              ),
          )
        }
      }

      Spacer(modifier = Modifier.width(2.dp))

      // Tactile Horn Trigger
      Surface(
        onClick = onTriggerHorn,
        shape = RoundedCornerShape(10.dp),
        color = RailRadarColors.DarkPrimary.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, RailRadarColors.DarkPrimary),
        modifier = Modifier.heightIn(min = 38.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Campaign,
            contentDescription = "Sound cab horn",
            tint = RailRadarColors.DarkPrimary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "HORN",
            style = TelemetryNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.ExtraBold),
            color = RailRadarColors.DarkPrimary,
          )
        }
      }
    }
  }
}

@Composable
fun PhotoSpecsDialog(
  photo: RailPhotoItem,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val dialogBg = if (ext.isDark) Color(0xFF0A0F1A) else Color(0xFFFFFFFF)
  val titleFg = if (ext.isDark) Color.White else Color(0xFF0F172A)
  val mutedFg = ext.onSurfaceMuted
  val specsBg = if (ext.isDark) Color(0xFF131D2E) else Color(0xFFF1F5F9)
  val accentFg = if (ext.isDark) RailRadarColors.DarkPrimary else RailRadarColors.LightPrimary

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = dialogBg,
      border = BorderStroke(1.dp, ext.glassStroke),
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp)
        .testTag("photo_specs_modal"),
    ) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              photo.title,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = titleFg,
            )
            Text(photo.subtitle, style = MaterialTheme.typography.bodySmall, color = mutedFg)
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Outlined.Close, contentDescription = "Close photo", tint = titleFg)
          }
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp, max = 320.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (ext.isDark) Color(0xFF111827) else Color(0xFFE2E8F0)),
          contentAlignment = Alignment.Center,
        ) {
          val modelUrl = photo.fullUrl.ifBlank { photo.thumbnailUrl }
          if (modelUrl.isNotBlank()) {
            AsyncImage(
              model = modelUrl,
              contentDescription = photo.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxWidth().heightIn(min = 210.dp, max = 320.dp),
            )
          } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = accentFg, modifier = Modifier.size(36.dp))
              Text("Photo loads online from Wikimedia Commons", style = MaterialTheme.typography.bodySmall, color = mutedFg)
            }
          }
        }

        if (photo.specs.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = specsBg,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = photo.specs,
              style = TelemetryNumericStyle.copy(fontSize = 11.sp),
              color = accentFg,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }

        Text(
          text = "Attribution: ${photo.attribution}",
          style = MaterialTheme.typography.labelSmall,
          color = mutedFg,
        )
      }
    }
  }
}

@Composable
fun LayerSwitcherPopover(
  currentStyle: RealMapStyle,
  showPassportOverlay: Boolean,
  showDelayOverlay: Boolean,
  passportCount: Int,
  passportKm: Int,
  onSelectStyle: (RealMapStyle) -> Unit,
  onTogglePassport: () -> Unit,
  onToggleDelay: () -> Unit,
  onOpenSettings: () -> Unit,
  onDismiss: () -> Unit,
  satelliteProvider: String = "EOX",
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onDismiss)
  val ext = LocalRailRadarColors.current
  LiquidGlassSurface(
    shape = RoundedCornerShape(18.dp),
    modifier = modifier.width(248.dp).testTag("layer_switcher_popover"),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("Real 3D Map Layers", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        IconButton(onClick = onDismiss) {
          Icon(Icons.Outlined.Close, contentDescription = "Close layers", modifier = Modifier.size(18.dp))
        }
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RealMapStyle.entries.forEach { st ->
          val selected = st == currentStyle
          val icon = when (st) {
            RealMapStyle.SATELLITE_3D -> Icons.Outlined.SatelliteAlt
            RealMapStyle.STREET_ATLAS -> Icons.Outlined.Map
            RealMapStyle.TERRAIN_3D -> Icons.Outlined.Landscape
          }
          Surface(
            onClick = { onSelectStyle(st) },
            shape = RoundedCornerShape(12.dp),
            color = if (selected) MaterialTheme.colorScheme.primary else ext.surfaceElevated,
            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else ext.glassStroke),
            modifier = Modifier.weight(1f).heightIn(min = 54.dp).testTag("map_style_${st.name.lowercase(Locale.US)}"),
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
              modifier = Modifier.padding(4.dp),
            ) {
              Icon(
                icon,
                contentDescription = st.label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = when (st) {
                  RealMapStyle.SATELLITE_3D -> "Sat 3D"
                  RealMapStyle.STREET_ATLAS -> "Atlas"
                  RealMapStyle.TERRAIN_3D -> "Relief"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
              )
            }
          }
        }
      }
      if (currentStyle == RealMapStyle.SATELLITE_3D) {
        val isEsri = satelliteProvider.equals("ESRI", ignoreCase = true)
        val satNotice = if (isEsri) {
          "Dev preview: Esri World Imagery requires a licensed key for public release."
        } else {
          "Satellite imagery: Sentinel-2 cloudless by EOxCloudless (CC BY 4.0)."
        }
        Text(
          text = satNotice,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = if (isEsri) ext.statusMinorDelay else ext.onSurfaceMuted,
        )
      }
      HorizontalDivider(color = ext.glassStroke)
      Row(
        modifier = Modifier.fillMaxWidth().clickable { onTogglePassport() }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
          Icon(Icons.Outlined.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
          Column {
            Text("Rail Passport Routes", style = MaterialTheme.typography.labelMedium)
            Text(
              text = if (passportCount > 0) "$passportCount logged · $passportKm km" else "No journeys yet",
              style = MaterialTheme.typography.labelSmall,
              color = ext.onSurfaceMuted,
            )
          }
        }
        Switch(checked = showPassportOverlay, onCheckedChange = { onTogglePassport() })
      }
      Row(
        modifier = Modifier.fillMaxWidth().clickable { onToggleDelay() }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
          Icon(Icons.Outlined.Whatshot, contentDescription = null, tint = ext.statusMinorDelay, modifier = Modifier.size(18.dp))
          Column {
            Text("Station Delay Heatmap", style = MaterialTheme.typography.labelMedium)
            Text("Congestion by live delay", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
          }
        }
        Switch(checked = showDelayOverlay, onCheckedChange = { onToggleDelay() })
      }
      TextButton(
        onClick = {
          onDismiss()
          onOpenSettings()
        },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
        Text("  Feed & Display Settings")
      }
    }
  }
}

@Composable
fun NetworkTimeScrubberBar(
  scrubbedHour: Float?,
  onScrubHour: (Float) -> Unit,
  onResetLive: () -> Unit,
  isPlaying: Boolean = false,
  speedMult: Int = 60,
  onTogglePlay: () -> Unit = {},
  onSelectSpeed: (Int) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  val rawHour = scrubbedHour ?: remember {
    val now = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Kolkata"))
    now.hour + now.minute / 60f
  }
  val displayHour = rawHour.coerceIn(0f, 23.98f)
  val hh = displayHour.toInt().coerceIn(0, 23)
  val mm = ((displayHour - hh) * 60).toInt().coerceIn(0, 59)
  val label = if (scrubbedHour == null) "LIVE IST" else String.format(Locale.US, "%02d:%02d IST", hh, mm)

  LiquidGlassSurface(
    shape = RoundedCornerShape(16.dp),
    modifier = modifier.fillMaxWidth().testTag("time_scrubber_bar"),
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "24h Network Time · $label",
          style = TelemetryNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
          color = if (scrubbedHour == null) ext.statusOnTime else MaterialTheme.colorScheme.primary,
        )
        if (scrubbedHour != null) {
          TextButton(onClick = onResetLive) {
            Text("Back to Live", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
      Slider(
        value = displayHour,
        onValueChange = onScrubHour,
        valueRange = 0f..23.98f,
        colors = SliderDefaults.colors(
          thumbColor = MaterialTheme.colorScheme.primary,
          activeTrackColor = MaterialTheme.colorScheme.primary,
        ),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          onClick = onTogglePlay,
          shape = RoundedCornerShape(10.dp),
          color = if (isPlaying) MaterialTheme.colorScheme.primary else ext.surfaceElevated,
          border = BorderStroke(1.dp, ext.glassStroke),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("map_time_play_toggle"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
              contentDescription = if (isPlaying) "Pause time playback" else "Play time playback",
              tint = if (isPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = if (isPlaying) "Pause" else "Play",
              style = MaterialTheme.typography.labelSmall,
              color = if (isPlaying) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        listOf(1, 10, 60, 300).forEach { mult ->
          val active = speedMult == mult
          Surface(
            onClick = { onSelectSpeed(mult) },
            shape = RoundedCornerShape(10.dp),
            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else ext.surfaceElevated,
            border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else ext.glassStroke),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("map_time_speed_${mult}x"),
          ) {
            Text(
              text = "${mult}x",
              style = TelemetryNumericStyle.copy(fontSize = 11.sp),
              color = if (active) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracksideSpotterSheet(
  summary: TracksideSpotterSummary,
  onSelectTrain: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
          Text("Trackside Spotter", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
          Text(
            text = String.format(Locale.US, "%.4f°N, %.4f°E · Within 45 km", summary.point.latitude, summary.point.longitude),
            style = TelemetryNumericStyle.copy(fontSize = 11.sp),
            color = ext.onSurfaceMuted,
          )
        }
      }

      if (summary.passingNow.isEmpty() && summary.approachingNext.isEmpty() && summary.justPassed.isEmpty()) {
        Text(
          "No active trains detected within 45 km of this coordinate.",
          style = MaterialTheme.typography.bodySmall,
          color = ext.onSurfaceMuted,
          modifier = Modifier.padding(vertical = 12.dp),
        )
      }

      SpotterSection("Passing Now (≤4.5 km)", summary.passingNow, onSelectTrain)
      SpotterSection("Approaching Next", summary.approachingNext, onSelectTrain)
      SpotterSection("Just Passed", summary.justPassed, onSelectTrain)
    }
  }
}

@Composable
private fun SpotterSection(
  title: String,
  trains: List<LiveTrainTelemetry>,
  onSelectTrain: (String) -> Unit,
) {
  if (trains.isEmpty()) return
  val ext = LocalRailRadarColors.current
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
    trains.forEach { tr ->
      Surface(
        onClick = { onSelectTrain(tr.trainNumber) },
        shape = RoundedCornerShape(12.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.glassStroke),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "${tr.trainNumber} · ${tr.trainName}",
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            val rowBadge = when (tr.freshness) {
              com.railradar.android.domain.model.TelemetryFreshness.LIVE -> "✓ Live"
              com.railradar.android.domain.model.TelemetryFreshness.STALE -> "⏱ Stale"
              com.railradar.android.domain.model.TelemetryFreshness.ESTIMATED -> "≈ Est"
              com.railradar.android.domain.model.TelemetryFreshness.DEMO -> "DEMO"
              com.railradar.android.domain.model.TelemetryFreshness.UNAVAILABLE -> "—"
            }
            Text(
              "${tr.speedKmh} km/h · Next ${tr.nextStationCode} · $rowBadge",
              style = TelemetryNumericStyle.copy(fontSize = 11.sp),
              color = ext.onSurfaceMuted,
            )
          }
          DelaySignalBadge(delayMinutes = tr.delayMinutes)
        }
      }
    }
  }
}
