package com.railradar.android.feature.radar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Badge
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
import androidx.compose.material.icons.outlined.Water
import androidx.compose.material.icons.outlined.WbCloudy
import androidx.compose.material.icons.outlined.WbSunny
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.railradar.android.domain.model.TracksideSpotterSummary
import com.railradar.android.domain.model.TrainDetail
import com.railradar.android.domain.model.WeatherSnapshot
import com.railradar.android.domain.model.WindowSeatSide
import com.railradar.android.domain.usecase.ComputeEtaUseCase
import java.util.Locale

private val HudObsidian = Color(0xD90A0F1A)
private val HudBorder = Color(0x2EFFFFFF)
private val SignalAmber = RailRadarColors.DarkPrimary
private val EmeraldOk = RailRadarColors.DarkStatusOnTime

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
  onReplayPlayback: (playing: Boolean, speedMult: Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val etaUseCase = remember { ComputeEtaUseCase() }
  var isPlaying by remember(replayLandmark?.id) { mutableStateOf(true) }
  var speedMult by remember(replayLandmark?.id) { mutableIntStateOf(1) }

  BackHandler(onBack = onBack)

  val isReplay = replayLandmark != null
  val title = replayLandmark?.name ?: train?.trainName ?: "Train"
  val subtitle = if (replayLandmark != null) {
    "${replayLandmark.region} · ${replayLandmark.elevationMeters} m ASL · Real 3D Terrain"
  } else if (train != null) {
    "${train.trainNumber} · ${train.originCode} → ${train.destinationCode}"
  } else ""

  val freshness = train?.freshness ?: com.railradar.android.domain.model.TelemetryFreshness.DEMO
  val freshnessBadgeLabel = when (freshness) {
    com.railradar.android.domain.model.TelemetryFreshness.LIVE -> "✓ Live"
    com.railradar.android.domain.model.TelemetryFreshness.STALE -> "⏱ Stale"
    com.railradar.android.domain.model.TelemetryFreshness.ESTIMATED -> "≈ Est"
    com.railradar.android.domain.model.TelemetryFreshness.DEMO -> "DEMO"
    com.railradar.android.domain.model.TelemetryFreshness.UNAVAILABLE -> "—"
  }
  val freshnessBadgeColor = when (freshness) {
    com.railradar.android.domain.model.TelemetryFreshness.LIVE -> EmeraldOk
    com.railradar.android.domain.model.TelemetryFreshness.UNAVAILABLE -> Color(0xFFF87171)
    com.railradar.android.domain.model.TelemetryFreshness.STALE -> SignalAmber
    else -> SignalAmber
  }

  Box(modifier = modifier.fillMaxSize()) {
    // Top Cab Telemetry Strip
    Column(
      modifier = Modifier
        .align(Alignment.TopCenter)
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          onClick = onBack,
          shape = CircleShape,
          color = HudObsidian,
          border = BorderStroke(1.dp, HudBorder),
          modifier = Modifier.size(48.dp).testTag("follow_hud_back_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit 3D follow", tint = Color.White)
          }
        }

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = HudObsidian,
          border = BorderStroke(1.dp, HudBorder),
          modifier = Modifier.weight(1f),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              if (!isReplay) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = freshnessBadgeColor.copy(alpha = 0.22f),
                ) {
                  Text(
                    text = freshnessBadgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = freshnessBadgeColor,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                  )
                }
              }
            }
            Text(
              text = subtitle,
              style = TelemetryNumericStyle.copy(fontSize = 11.sp),
              color = Color(0xFFCBD5E1),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (!isReplay) {
          // Photo Thumbnail Card (Wikimedia Commons + CC-BY-SA attribution)
          Surface(
            onClick = { onTogglePhotoModal(true) },
            shape = RoundedCornerShape(12.dp),
            color = HudObsidian,
            border = BorderStroke(1.dp, HudBorder),
            modifier = Modifier.size(48.dp).testTag("follow_hud_photo_thumb"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (photoItem != null && photoItem.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                  model = photoItem.thumbnailUrl,
                  contentDescription = "Open photo of ${photoItem.title}",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                )
              } else {
                Icon(
                  Icons.Outlined.PhotoCamera,
                  contentDescription = "View locomotive photo",
                  tint = SignalAmber,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }

          Surface(
            onClick = onOpenRouteSheet,
            shape = RoundedCornerShape(14.dp),
            color = HudObsidian,
            border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.55f)),
            modifier = Modifier.heightIn(min = 48.dp).testTag("follow_hud_route_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Outlined.Route, contentDescription = "Route & Coaches", tint = SignalAmber, modifier = Modifier.size(16.dp))
              Text("Route", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
          }
        }

        Surface(
          onClick = { onToggleLighting(if (isNight) LightingMode.DAYLIGHT_ATLAS else LightingMode.NIGHT_CAB) },
          shape = CircleShape,
          color = HudObsidian,
          border = BorderStroke(1.dp, HudBorder),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isNight) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
              contentDescription = "Toggle day or night",
              tint = SignalAmber,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      // Real "Passing Now" Place Ticker (from live OpenFreeMap vector tiles!) + 1-tap style chips
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        if (passingPlace.hasAny) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = HudObsidian,
            border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.45f)),
            modifier = Modifier.weight(1f, fill = false).testTag("passing_place_ticker"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = if (passingPlace.waterName.isNotBlank()) Icons.Outlined.Water else Icons.Outlined.Place,
                contentDescription = null,
                tint = if (passingPlace.waterName.isNotBlank()) Color(0xFF38BDF8) else SignalAmber,
                modifier = Modifier.size(15.dp),
              )
              val label = buildString {
                if (passingPlace.placeName.isNotBlank()) append("Passing ${passingPlace.placeName}")
                if (passingPlace.placeName.isNotBlank() && passingPlace.waterName.isNotBlank()) append(" · ")
                if (passingPlace.waterName.isNotBlank()) append("Crossing ${passingPlace.waterName}")
              }
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        } else {
          Box(Modifier.weight(1f))
        }

        // Quick 3-style pill switcher right inside 3D follow view
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.padding(start = 6.dp),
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
              shape = RoundedCornerShape(10.dp),
              color = if (selected) SignalAmber else HudObsidian,
              border = BorderStroke(1.dp, if (selected) SignalAmber else HudBorder),
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Text(
                text = shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (selected) Color(0xFF0A0F1A) else Color.White,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
              )
            }
          }
        }
      }

      // Secondary Telemetry Chips: Live Open-Meteo Weather, Soundscape Mute, Horn, GPS On-Board, & Crossing Alert
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (!isReplay) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = HudObsidian,
            border = BorderStroke(1.dp, if (weather.fogDensity > 0.25f || weather.rainIntensity > 0.2f) Color(0xFF38BDF8).copy(alpha = 0.65f) else HudBorder),
            modifier = Modifier.testTag("follow_hud_weather_chip"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.WbCloudy,
                contentDescription = null,
                tint = if (weather.rainIntensity > 0.2f) Color(0xFF38BDF8) else SignalAmber,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = weather.chipText,
                style = TelemetryNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
              )
            }
          }
        }

        if (isLiveJourneyActive) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = EmeraldOk.copy(alpha = 0.22f),
            border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.55f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Outlined.GpsFixed, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(13.dp))
              Text(
                text = "On Board GPS",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = EmeraldOk,
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f))

        Surface(
          onClick = onTriggerHorn,
          shape = CircleShape,
          color = HudObsidian,
          border = BorderStroke(1.dp, HudBorder),
          modifier = Modifier.size(48.dp).testTag("follow_hud_horn_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.Campaign,
              contentDescription = "Sound locomotive horn",
              tint = SignalAmber,
              modifier = Modifier.size(18.dp),
            )
          }
        }

        Surface(
          onClick = onToggleSoundMuted,
          shape = CircleShape,
          color = if (isSoundMuted) HudObsidian else SignalAmber.copy(alpha = 0.22f),
          border = BorderStroke(1.dp, if (isSoundMuted) HudBorder else SignalAmber),
          modifier = Modifier.size(48.dp).testTag("follow_hud_sound_toggle"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isSoundMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
              contentDescription = if (isSoundMuted) "Unmute 3D soundscape" else "Mute 3D soundscape",
              tint = if (isSoundMuted) Color(0xFF94A3B8) else SignalAmber,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      if (!isReplay && crossingAlert != null && crossingAlert.distanceKm <= 5.0) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xDD1E293B),
          border = BorderStroke(1.dp, SignalAmber),
          modifier = Modifier.testTag("follow_hud_crossing_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(15.dp))
            Text(
              text = String.format(
                Locale.US,
                "3D Crossing: %s roaring past · %.1f km · %d km/h closing",
                crossingAlert.otherTrainNumber,
                crossingAlert.distanceKm,
                crossingAlert.closingSpeedKmh,
              ),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = Color.White,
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
        color = HudObsidian,
        border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.65f)),
        modifier = Modifier
          .align(Alignment.CenterStart)
          .padding(start = 12.dp, bottom = 36.dp)
          .testTag("window_seat_toggle"),
      ) {
        Column(modifier = Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          WindowSeatSide.entries.forEach { side ->
            val active = side == windowSeatSide
            Surface(
              onClick = { onSelectWindowSide(side) },
              shape = RoundedCornerShape(10.dp),
              color = if (active) SignalAmber else Color.Transparent,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("window_side_${side.name.lowercase(Locale.US)}"),
            ) {
              Text(
                text = if (side == WindowSeatSide.LEFT) "L Seat" else "R Seat",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (active) Color(0xFF0A0F1A) else Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }
      }
    }

    // Right-Side Compact 7-Mode Camera Rail
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = HudObsidian,
      border = BorderStroke(1.dp, HudBorder),
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .padding(top = 136.dp, bottom = 112.dp, end = 10.dp)
        .testTag("follow_camera_rail"),
    ) {
      Column(
        modifier = Modifier
          .padding(vertical = 4.dp, horizontal = 2.dp)
          .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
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
              .size(48.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(if (selected) SignalAmber.copy(alpha = 0.22f) else Color.Transparent)
              .clickable {
                if (angle == FollowCameraAngle.MAP) {
                  onSwitchToAtlas()
                } else {
                  onSelectAngle(angle)
                }
              }
              .testTag("follow_cam_${angle.name.lowercase()}"),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(icon, contentDescription = angle.label, tint = if (selected) SignalAmber else Color.White, modifier = Modifier.size(18.dp))
              Text(
                text = angle.label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = if (selected) SignalAmber else Color(0xFFCBD5E1),
                maxLines = 1,
              )
            }
          }
        }
      }
    }

    // Bottom Slim Instrument Dock + Interactive Route Scrubber
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = HudObsidian,
      border = BorderStroke(1.dp, HudBorder),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        if (!isReplay && train != null) {
          val sliderValue = (routeScrubberRatio ?: train.routeProgressRatio).coerceIn(0f, 1f)
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = train.originCode.ifBlank { "ORG" },
              style = TelemetryNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
              color = Color(0xFF94A3B8),
            )
            Slider(
              value = sliderValue,
              onValueChange = onScrubRoute,
              valueRange = 0f..1f,
              colors = SliderDefaults.colors(
                thumbColor = SignalAmber,
                activeTrackColor = SignalAmber,
                inactiveTrackColor = Color(0x40FFFFFF),
              ),
              modifier = Modifier.weight(1f).testTag("follow_route_scrubber"),
            )
            Text(
              text = train.destinationCode.ifBlank { "DST" },
              style = TelemetryNumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
              color = Color(0xFF94A3B8),
            )
            if (routeScrubberRatio != null) {
              Surface(
                onClick = onResetRouteScrubber,
                shape = RoundedCornerShape(8.dp),
                color = EmeraldOk.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, EmeraldOk),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("follow_scrubber_live_now"),
              ) {
                Text(
                  text = "Live Now",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                  color = EmeraldOk,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
          }
        }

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
                color = SignalAmber,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = replayLandmark.engineeringFact,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFCBD5E1),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            } else if (train != null) {
              val isArrived = train.exceptionType == com.railradar.android.domain.model.TrainExceptionType.TERMINATED
              val speedText = when {
                routeScrubberRatio != null -> "Preview ${(routeScrubberRatio * 100).toInt()}%"
                train.isNotRunning -> "0 km/h · Not Running"
                isArrived -> "0 km/h · Arrived"
                else -> "${train.speedKmh} km/h"
              }
              val nextInfo = when {
                routeScrubberRatio != null -> "Scrubbing corridor preview · tap Live Now to resume"
                train.isNotRunning -> "Stabled · ${train.nextStationCode} (PF ${train.platformNumber ?: "—"})"
                isArrived -> "Terminated at ${train.destinationCode}"
                else -> "Next ${train.nextStationCode} · ETA ${etaUseCase.formatEtaIst(train.nextStationEtaMillis)}"
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  text = speedText,
                  style = TelemetryNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                  color = if (train.isNotRunning) Color(0xFFF87171) else if (isArrived || routeScrubberRatio != null) EmeraldOk else SignalAmber,
                )
                Text(
                  text = if (train.isVerifiedTrack) "· OSM Rail" else "· Est Track",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                  color = if (train.isVerifiedTrack) EmeraldOk else Color(0xFF94A3B8),
                )
              }
              Text(
                text = "$nextInfo · ${IstAtmosphere.formattedIstShort()} IST",
                style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                color = Color(0xFFCBD5E1),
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
                color = SignalAmber,
                modifier = Modifier.size(48.dp).testTag("follow_play_pause_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color(0xFF0A0F1A),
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
                color = Color(0xFF1B2538),
                border = BorderStroke(1.dp, HudBorder),
                modifier = Modifier.heightIn(min = 48.dp).testTag("follow_speed_multiplier_button"),
              ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                  Text(
                    text = "${speedMult}x",
                    style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                  )
                }
              }
            }
          } else {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = freshnessBadgeColor.copy(alpha = 0.18f),
              border = BorderStroke(1.dp, freshnessBadgeColor.copy(alpha = 0.45f)),
            ) {
              Text(
                text = freshnessBadgeLabel.uppercase(),
                style = TelemetryNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = freshnessBadgeColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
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
fun PhotoSpecsDialog(
  photo: RailPhotoItem,
  onDismiss: () -> Unit,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = Color(0xFF0A0F1A),
      border = BorderStroke(1.dp, HudBorder),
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
            Text(photo.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
            Text(photo.subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFCBD5E1))
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Outlined.Close, contentDescription = "Close photo", tint = Color.White)
          }
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 210.dp, max = 320.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF111827)),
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
              Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(36.dp))
              Text("Photo loads online from Wikimedia Commons", style = MaterialTheme.typography.bodySmall, color = Color(0xFF94A3B8))
            }
          }
        }

        if (photo.specs.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF131D2E),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = photo.specs,
              style = TelemetryNumericStyle.copy(fontSize = 11.sp),
              color = SignalAmber,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }

        Text(
          text = "Attribution: ${photo.attribution}",
          style = MaterialTheme.typography.labelSmall,
          color = Color(0xFF94A3B8),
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
