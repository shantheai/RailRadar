package com.railradar.android.feature.radar

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.ExceptionSignalBadge
import com.railradar.android.core.designsystem.IstAtmosphere
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.designsystem.LiquidGlassSurface
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.LocalReducedMotion
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.data.local.RailwayStoriesAndArchive
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.RealMapStyle
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.feature.explore.ExploreSection
import com.railradar.android.feature.traindetail.TrainDetailSheet
import com.railradar.android.map3d.UnifiedMapController
import java.util.Locale

private enum class HubTab(val label: String) {
  CORRIDORS("Live Corridors"),
  MY_STATION("My Station"),
  LOGBOOK("Logbook"),
}

private data class QuickJumpTarget(
  val code: String,
  val label: String,
  val point: GeoPoint,
  val zoom: Double,
)

private val QuickJumps = RailwayStoriesAndArchive.jumpCityHubs.map { (code, label, latLon) ->
  QuickJumpTarget(code, label, GeoPoint(latLon.first, latLon.second), 12.2)
}

@Composable
fun RadarScreen(
  viewModel: RadarViewModel,
  mapController: UnifiedMapController,
  onOpenStationBoard: (String) -> Unit,
  onNavigateToExplore: (ExploreSection) -> Unit,
  onOpenPassport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val ext = LocalRailRadarColors.current
  val reducedMotion = LocalReducedMotion.current
  var pendingRecenter by remember { mutableStateOf(false) }
  var selectedHubTab by remember { mutableIntStateOf(0) }
  var sheetExpanded by remember { mutableStateOf(false) }
  var dragAccumulator by remember { mutableFloatStateOf(0f) }
  var showCreditsDialog by remember { mutableStateOf(false) }
  var showAllLiveTrainsSheet by remember { mutableStateOf(false) }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { grants ->
    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    val recenter = pendingRecenter
    pendingRecenter = false
    viewModel.onLocationPermissionUpdated(granted = granted, autoCenter = recenter)
  }

  val gpsResolutionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      viewModel.centerOnMyLocation()
    }
  }

  var was3DSceneActive by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.uiEvents.collect { event ->
      when (event) {
        is RadarUiEvent.FlyToUserLocation -> {
          mapController.flyToUserLocation(event.point, reducedMotion)
        }
        is RadarUiEvent.FlyToPoint -> {
          mapController.flyToPoint(event.point, zoom = event.zoom, pitch = event.pitch, bearing = event.bearing, reducedMotion = reducedMotion)
        }
        is RadarUiEvent.RequestLocationSettings -> {
          val req = IntentSenderRequest.Builder(event.exception.resolution).build()
          gpsResolutionLauncher.launch(req)
        }
        is RadarUiEvent.OpenExactAlarmSettings -> {
          runCatching { context.startActivity(event.intent) }
        }
      }
    }
  }

  LaunchedEffect(state.statusBannerMessage) {
    if (state.statusBannerMessage != null) {
      kotlinx.coroutines.delay(3200L)
      viewModel.dismissStatusBanner()
    }
  }

  LaunchedEffect(state.is3DSceneActive, state.cameraMode, state.selectedTrainNumber) {
    val cam = state.cameraMode
    when {
      state.is3DSceneActive && cam is CameraMode.ScenicCabRide && state.selectedTrainNumber != null -> {
        was3DSceneActive = true
        mapController.enterFollowMode(state.followCameraAngle, switchToSatellite = true)
        mapController.setSoundMuted(state.isSoundMuted)
      }
      state.is3DSceneActive -> {
        was3DSceneActive = true
      }
      !state.is3DSceneActive && was3DSceneActive -> {
        was3DSceneActive = false
        mapController.exitFollowMode(keepSelected = state.selectedTrainNumber != null)
        if (cam is CameraMode.LockedFollow) {
          state.selectedTrain?.let { tr ->
            mapController.flyToPoint(GeoPoint(tr.latitude, tr.longitude), zoom = 11.4, pitch = 36.0, bearing = 0f, reducedMotion = reducedMotion)
          }
        }
      }
      cam is CameraMode.LockedFollow -> {
        state.selectedTrain?.let { tr ->
          mapController.flyToPoint(GeoPoint(tr.latitude, tr.longitude), zoom = 11.4, pitch = 36.0, bearing = 0f, reducedMotion = reducedMotion)
        }
      }
      cam is CameraMode.CityOverview -> {
        mapController.flyToPoint(cam.center, zoom = cam.zoom, pitch = 56.0, bearing = cam.bearing, reducedMotion = reducedMotion)
      }
    }
  }

  LaunchedEffect(state.is3DSceneActive, state.liveWeather) {
    if (state.is3DSceneActive) {
      mapController.setWeatherEffect(state.liveWeather.fogDensity, state.liveWeather.rainIntensity)
    }
  }

  LaunchedEffect(state.is3DSceneActive, state.isSoundMuted) {
    if (state.is3DSceneActive) {
      mapController.setSoundMuted(state.isSoundMuted)
    }
  }

  LaunchedEffect(state.is3DSceneActive, state.windowSeatSide) {
    if (state.is3DSceneActive) {
      mapController.setWindowSide(state.windowSeatSide.jsKey)
    }
  }

  LaunchedEffect(state.is3DSceneActive, state.routeScrubberRatio) {
    if (state.is3DSceneActive) {
      mapController.setRouteScrubber(state.routeScrubberRatio)
    }
  }

  LaunchedEffect(state.is3DSceneActive, state.crossingAlert?.otherTrainNumber, state.crossingAlert?.distanceKm) {
    val alert = state.crossingAlert
    if (state.is3DSceneActive && alert != null && alert.distanceKm <= 5.0) {
      val other = state.allTrains.firstOrNull { it.trainNumber == alert.otherTrainNumber }
      mapController.setOncomingTrain(
        trainNumber = alert.otherTrainNumber,
        rakeType = other?.rakeType?.name ?: RakeType.EXPRESS_LHB.name,
        speedKmh = other?.speedKmh?.coerceAtLeast(65) ?: 85,
        distanceM = (alert.distanceKm * 1000).toInt().coerceIn(80, 600),
      )
    } else {
      mapController.setOncomingTrain(null)
    }
  }

  fun requestLocationAndCenter() {
    if (state.hasLocationPermission) {
      viewModel.centerOnMyLocation()
    } else {
      pendingRecenter = true
      locationPermissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        ),
      )
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    if (!state.is3DSceneActive) {
      // Single-Row Cab Instrument Header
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
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          LiquidGlassSurface(
            shape = RoundedCornerShape(16.dp),
            onClick = { viewModel.openNetworkUpdatesSheet(true) },
            modifier = Modifier
              .weight(1f, fill = false)
              .padding(end = 8.dp)
              .testTag("railradar_brand_pill"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              RadarBrandEmblem()
              Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                  text = "RailRadar",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                val verifiedLiveCount = remember(state.trains) {
                  state.trains.count { it.isStrictlyLive }
                }
                val isTrulyLive = state.dataSourceMode == com.railradar.android.domain.model.DataSourceMode.LIVE_API_CONNECTED &&
                  verifiedLiveCount > 0
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(6.dp)
                      .clip(CircleShape)
                      .background(if (isTrulyLive) ext.statusOnTime else MaterialTheme.colorScheme.primary),
                  )
                  Text(
                    text = if (state.selectedFilter == RadarFilter.ALL) {
                      if (isTrulyLive) {
                        String.format(Locale.US, "%,d live", verifiedLiveCount)
                      } else {
                        String.format(Locale.US, "%,d · Est", state.trains.size)
                      }
                    } else {
                      String.format(Locale.US, "%,d · %s", state.trains.size, state.selectedFilter.label)
                    },
                    style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                    color = ext.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = "Network updates and coverage",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            LiquidGlassSurface(
              shape = RoundedCornerShape(16.dp),
              onClick = viewModel::toggleTimeScrubber,
              modifier = Modifier
                .height(48.dp)
                .testTag("top_clock_lighting_pill"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Schedule,
                  contentDescription = "24 hour network time scrubber",
                  tint = if (state.scrubbedHour != null) MaterialTheme.colorScheme.primary else ext.statusOnTime,
                  modifier = Modifier.size(15.dp),
                )
                Text(
                  text = state.scrubbedHour?.let { hr ->
                    val h = hr.toInt().coerceIn(0, 23)
                    val m = ((hr - h) * 60).toInt().coerceIn(0, 59)
                    String.format(Locale.US, "%02d:%02d", h, m)
                  } ?: IstAtmosphere.formattedIstShort(),
                  style = TelemetryNumericStyle.copy(fontSize = 12.sp),
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }

            LiquidGlassSurface(
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.testTag("top_filter_button"),
            ) {
              IconButton(onClick = { viewModel.openFilterSheet(true) }) {
                Icon(
                  imageVector = Icons.Outlined.Tune,
                  contentDescription = "Filter train categories",
                  modifier = Modifier.size(19.dp),
                )
              }
            }

            LiquidGlassSurface(
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.testTag("radar_settings_button"),
            ) {
              IconButton(onClick = { viewModel.toggleLayerPopover(!state.showLayerPopover) }) {
                Icon(
                  imageVector = Icons.Outlined.Layers,
                  contentDescription = "Switch real 3D map layers",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(19.dp),
                )
              }
            }
          }
        }

        if (state.showTimeScrubber) {
          NetworkTimeScrubberBar(
            scrubbedHour = state.scrubbedHour,
            onScrubHour = viewModel::setScrubbedHour,
            onResetLive = viewModel::resetToLiveIst,
            isPlaying = state.isMapTimePlaying,
            speedMult = state.mapTimeSpeedMult,
            onTogglePlay = viewModel::toggleMapTimePlay,
            onSelectSpeed = viewModel::setMapTimeSpeed,
          )
        }

        if (state.hasRequestedInitialLocation == false && !state.hasLocationPermission) {
          LiquidGlassSurface(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("initial_location_rationale"),
            shape = MaterialTheme.shapes.medium,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Locate nearby stations and passing trains",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = viewModel::dismissInitialLocationPrompt) {
                  Text("Not now")
                }
                Button(
                  onClick = { requestLocationAndCenter() },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Allow")
                }
              }
            }
          }
        }

        state.lastTelemetryError?.takeIf { it.isNotBlank() }?.let { errText ->
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = ext.statusMinorDelay.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, ext.statusMinorDelay.copy(alpha = 0.4f)),
          ) {
            Text(
              text = errText,
              style = MaterialTheme.typography.labelSmall,
              color = ext.statusMinorDelay,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }

      // Pinned Middle-Right 3-Button Vertical Instrument Control Rail
      LiquidGlassSurface(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .padding(end = 12.dp, bottom = 90.dp)
          .testTag("right_map_controls_rail"),
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
          modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
        ) {
          IconButton(
            onClick = {
              if (state.hasLocationPermission) {
                viewModel.toggleNearMeSheet(true)
              } else {
                requestLocationAndCenter()
              }
            },
            modifier = Modifier.testTag("near_me_rail_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.LocationOn,
              contentDescription = "Nearby stations and passing trains",
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(20.dp),
            )
          }

          HorizontalDivider(color = ext.glassStroke, modifier = Modifier.width(28.dp))

          IconButton(
            onClick = { requestLocationAndCenter() },
            modifier = Modifier.testTag("center_my_location_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.MyLocation,
              contentDescription = "Center on my location",
              tint = if (state.hasLocationPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(20.dp),
            )
          }

          HorizontalDivider(color = ext.glassStroke, modifier = Modifier.width(28.dp))

          IconButton(
            onClick = {
              viewModel.dismissTrainInspector()
              mapController.flyToIndiaOverview(reducedMotion)
            },
            modifier = Modifier.testTag("reset_india_overview_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Public,
              contentDescription = "Reset India overview",
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(20.dp),
            )
          }

          HorizontalDivider(color = ext.glassStroke, modifier = Modifier.width(28.dp))

          IconButton(
            onClick = {
              mapController.toggle3DPerspective(reducedMotion)
            },
            modifier = Modifier.testTag("toggle_3d_buildings_perspective_button"),
          ) {
            Text(
              text = "3D",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      if (state.showLayerPopover) {
        LayerSwitcherPopover(
          currentStyle = state.mapStyle,
          showPassportOverlay = state.showPassportOverlay,
          showDelayOverlay = state.showDelayOverlay,
          passportCount = state.passportJourneys.size,
          passportKm = state.totalPassportDistanceKm,
          satelliteProvider = state.satelliteProvider,
          onSelectStyle = { style ->
            viewModel.setMapStyle(style)
            mapController.setMapStyle(style, ext.isDark)
          },
          onTogglePassport = viewModel::togglePassportOverlay,
          onToggleDelay = viewModel::toggleDelayOverlay,
          onOpenSettings = { viewModel.openSettings(true) },
          onDismiss = { viewModel.toggleLayerPopover(false) },
          modifier = Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .padding(top = 66.dp, end = 12.dp),
        )
      }

      // Original RailRadar Bottom Hub (Obsidian Carbon + Signal Amber)
      if (state.selectedTrain == null) {
        Column(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding(),
          horizontalAlignment = Alignment.End,
        ) {
          Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, ext.glassStroke),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("radar_bottom_hub"),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                      dragAccumulator += delta
                      if (dragAccumulator < -40f) {
                        sheetExpanded = true
                        dragAccumulator = 0f
                      } else if (dragAccumulator > 40f) {
                        sheetExpanded = false
                        dragAccumulator = 0f
                      }
                    },
                    onDragStopped = { dragAccumulator = 0f },
                  )
                  .clickable { sheetExpanded = !sheetExpanded }
                  .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
              ) {
                Box(
                  modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ext.onSurfaceMuted.copy(alpha = 0.45f)),
                )
              }

              // Search bar + Signal Amber Filter Square
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = ext.surfaceElevated,
                  border = BorderStroke(1.dp, ext.glassStroke),
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("radar_search_pill"),
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Search,
                      contentDescription = "Search trains or stations",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(20.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                      if (state.searchQuery.isEmpty()) {
                        Text(
                          text = "Search train no., station code, or PNR",
                          style = MaterialTheme.typography.bodyMedium,
                          color = ext.onSurfaceMuted,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      BasicTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                          color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                          .fillMaxWidth()
                          .testTag("radar_search_input"),
                      )
                    }
                    if (state.searchQuery.isNotEmpty()) {
                      IconButton(
                        onClick = viewModel::clearSearch,
                        modifier = Modifier.testTag("clear_search_button"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Close,
                          contentDescription = "Clear search",
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    }
                  }
                }

                Surface(
                  onClick = { viewModel.openFilterSheet(true) },
                  shape = RoundedCornerShape(12.dp),
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("search_filter_cta"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Outlined.Tune,
                      contentDescription = "Filter map trains",
                      tint = MaterialTheme.colorScheme.onPrimary,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
              }

              state.nlpSearchSummary?.let { summaryText ->
                Surface(
                  modifier = Modifier.fillMaxWidth().testTag("nlp_search_summary"),
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                ) {
                  Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      text = summaryText,
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                    )
                    if (state.nlpMatchedTrains.isNotEmpty()) {
                      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.nlpMatchedTrains.take(5), key = { it.trainNumber }) { tr ->
                          TactileFilterPill(
                            label = "${tr.trainNumber} · ${tr.speedKmh} km/h",
                            selected = false,
                            onClick = {
                              viewModel.selectTrain(tr.trainNumber, lockFollow = true, enter3D = true)
                            },
                          )
                        }
                      }
                    }
                  }
                }
              }

              if (state.searchResults.isNotEmpty()) {
                Surface(
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_results_dropdown"),
                  shape = RoundedCornerShape(12.dp),
                  color = ext.surfaceElevated,
                  border = BorderStroke(1.dp, ext.glassStroke),
                ) {
                  Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    state.searchResults.take(5).forEachIndexed { idx, result ->
                      Row(
                        modifier = Modifier
                          .fillMaxWidth()
                          .heightIn(min = 48.dp)
                          .clickable {
                            if (result.isStation) {
                              viewModel.jumpToStationByCode(result.codeOrNumber)
                              viewModel.clearSearch()
                            } else {
                              viewModel.selectTrain(result.codeOrNumber, lockFollow = true, enter3D = true)
                              viewModel.clearSearch()
                            }
                          }
                          .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        StationCodeChip(code = result.codeOrNumber, highlighted = !result.isStation)
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = result.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                          Text(
                            text = result.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.onSurfaceMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                      if (idx < state.searchResults.take(5).lastIndex) {
                        HorizontalDivider(color = ext.glassStroke)
                      }
                    }
                  }
                }
              }

              // 3 Original Hub Tabs: Live Corridors | My Station | Logbook
              Row(modifier = Modifier.fillMaxWidth()) {
                HubTab.entries.forEachIndexed { idx, tab ->
                  val active = selectedHubTab == idx
                  val icon = when (tab) {
                    HubTab.CORRIDORS -> Icons.Outlined.Route
                    HubTab.MY_STATION -> Icons.Outlined.MyLocation
                    HubTab.LOGBOOK -> Icons.Outlined.BookmarkBorder
                  }
                  Column(
                    modifier = Modifier
                      .weight(1f)
                      .minimumInteractiveComponentSize()
                      .clickable { selectedHubTab = idx },
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Row(
                      modifier = Modifier.padding(vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                      Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
                        modifier = Modifier.size(15.dp),
                      )
                      Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                          fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (active) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Box(
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(if (active) MaterialTheme.colorScheme.primary else ext.glassStroke),
                    )
                  }
                }
              }

              when (HubTab.entries[selectedHubTab]) {
                HubTab.CORRIDORS -> {
                  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // On the Move highlights + 1-tap Surprise Me
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      TactileFilterPill(
                        label = "Surprise Me",
                        selected = true,
                        onClick = viewModel::surpriseMeTrain,
                        leadingContent = {
                          Icon(
                            imageVector = Icons.Outlined.Casino,
                            contentDescription = "Jump to a scenic moving train",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onPrimary,
                          )
                        },
                        modifier = Modifier.testTag("surprise_me_button"),
                      )
                      LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        items(state.onTheMoveHighlights, key = { "otm_${it.train.trainNumber}" }) { hl ->
                          Surface(
                            onClick = { viewModel.selectTrain(hl.train.trainNumber, lockFollow = true, enter3D = true) },
                            shape = RoundedCornerShape(12.dp),
                            color = ext.surfaceElevated,
                            border = BorderStroke(1.dp, ext.glassStroke),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("otm_card_${hl.train.trainNumber}"),
                          ) {
                            Column(
                              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                              verticalArrangement = Arrangement.Center,
                            ) {
                              Text(
                                text = "${hl.train.trainNumber} · ${hl.train.speedKmh} km/h",
                                style = TelemetryNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                              )
                              Text(
                                text = hl.regionContext,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = ext.onSurfaceMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                              )
                            }
                          }
                        }
                      }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      items(
                        RadarFilter.entries,
                        key = { it.name },
                      ) { filter ->
                        TactileFilterPill(
                          label = filter.label,
                          selected = state.selectedFilter == filter,
                          onClick = { viewModel.onFilterSelected(filter) },
                          modifier = Modifier.testTag("filter_pill_${filter.name.lowercase()}"),
                        )
                      }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      item(key = "all_live_trains_trigger") {
                        TactileFilterPill(
                          label = String.format(Locale.US, "Live Chart (%,d)", state.allTrains.size),
                          selected = true,
                          onClick = { showAllLiveTrainsSheet = true },
                          leadingContent = {
                            Icon(
                              imageVector = Icons.Outlined.Train,
                              contentDescription = null,
                              modifier = Modifier.size(16.dp),
                              tint = MaterialTheme.colorScheme.onPrimary,
                            )
                          },
                          modifier = Modifier.testTag("all_live_trains_pill"),
                        )
                      }
                      items(state.trains, key = { it.trainNumber }) { train ->
                        TactileFilterPill(
                          label = if (train.isNotRunning) {
                            "${train.trainNumber} · Stopped"
                          } else {
                            "${train.trainNumber} · ${train.speedKmh} km/h"
                          },
                          selected = false,
                          onClick = { viewModel.selectTrain(train.trainNumber, lockFollow = true, enter3D = true) },
                          leadingContent = {
                            Icon(
                              imageVector = Icons.Outlined.Train,
                              contentDescription = null,
                              modifier = Modifier.size(16.dp),
                              tint = if (train.isNotRunning) ext.onSurfaceMuted else MaterialTheme.colorScheme.primary,
                            )
                          },
                          modifier = Modifier.testTag("live_train_pill_${train.trainNumber}"),
                        )
                      }
                    }

                    if (sheetExpanded) {
                      LazyColumn(
                        modifier = Modifier
                          .fillMaxWidth()
                          .heightIn(max = 280.dp)
                          .testTag("expanded_complete_live_trains_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        item(key = "quick_jumps_row") {
                          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(QuickJumps, key = { it.code }) { jump ->
                              TactileFilterPill(
                                label = jump.label,
                                selected = (state.cameraMode as? CameraMode.CityOverview)?.code == jump.code,
                                onClick = { viewModel.jumpToCityOrGhat(jump.code, jump.point, jump.zoom) },
                              )
                            }
                          }
                        }
                        item(key = "complete_live_header") {
                          Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                          ) {
                            Text(
                              text = String.format(Locale.US, "Live Chart (%,d)", state.trains.size),
                              style = MaterialTheme.typography.titleSmall,
                              color = MaterialTheme.colorScheme.onSurface,
                            )
                            TextButton(onClick = { showAllLiveTrainsSheet = true }) {
                              Text("Full directory")
                            }
                          }
                        }
                        items(state.trains, key = { it.trainNumber }) { train ->
                          Surface(
                            onClick = { viewModel.selectTrain(train.trainNumber, lockFollow = true, enter3D = true) },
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
                                  text = "${train.trainNumber} · ${train.trainName}",
                                  style = MaterialTheme.typography.titleSmall,
                                  maxLines = 1,
                                  overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                  text = when {
                                    train.isNotRunning -> "${train.originCode} → ${train.destinationCode} · Not running · Stabled at ${train.nextStationCode}"
                                    train.exceptionType == TrainExceptionType.TERMINATED -> "${train.originCode} → ${train.destinationCode} · Arrived · 0 km/h"
                                    else -> "${train.originCode} → ${train.destinationCode} · ${train.speedKmh} km/h · Next ${train.nextStationCode}"
                                  },
                                  style = TelemetryNumericStyle,
                                  color = ext.onSurfaceMuted,
                                  maxLines = 1,
                                  overflow = TextOverflow.Ellipsis,
                                )
                              }
                              if (train.isNotRunning) {
                                ExceptionSignalBadge(
                                  label = if (train.exceptionType == TrainExceptionType.CANCELLED) "Cancelled" else "Not Running",
                                  isCritical = true,
                                )
                              } else if (train.exceptionType == TrainExceptionType.TERMINATED) {
                                ExceptionSignalBadge(
                                  label = "Arrived",
                                  isCritical = false,
                                )
                              } else {
                                DelaySignalBadge(delayMinutes = train.delayMinutes)
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }

                HubTab.MY_STATION -> {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val summary = state.nearMeSummary
                    if (summary == null) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Button(
                          onClick = { requestLocationAndCenter() },
                          modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        ) {
                          Text("GPS Nearest Station")
                        }
                        OutlinedButton(
                          onClick = { onNavigateToExplore(ExploreSection.PNR) },
                          modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        ) {
                          Icon(Icons.Outlined.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(16.dp))
                          Text(" Check PNR", maxLines = 1)
                        }
                      }
                    } else {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(
                          text = String.format(
                            Locale.US,
                            "%.1f km to track · %d passing",
                            summary.distanceToNearestTrackKm,
                            summary.passingTrains.size,
                          ),
                          style = TelemetryNumericStyle,
                          color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(onClick = { viewModel.toggleNearMeSheet(true) }) {
                          Text("View board")
                        }
                      }
                      summary.passingTrains.take(2).forEach { tr ->
                        Surface(
                          onClick = { viewModel.selectTrain(tr.trainNumber, lockFollow = true, enter3D = true) },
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
                                text = "${tr.trainNumber} · ${tr.trainName}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                              )
                              Text(
                                text = "${tr.speedKmh} km/h · Next ${tr.nextStationCode}",
                                style = TelemetryNumericStyle,
                                color = ext.onSurfaceMuted,
                              )
                            }
                            DelaySignalBadge(delayMinutes = tr.delayMinutes)
                          }
                        }
                      }
                    }
                  }
                }

                HubTab.LOGBOOK -> {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      OutlinedButton(
                        onClick = onOpenPassport,
                        modifier = Modifier
                          .weight(1f)
                          .heightIn(min = 48.dp),
                      ) {
                        Text("Passport & Alarms", maxLines = 1)
                      }
                      OutlinedButton(
                        onClick = viewModel::syncCacheNow,
                        modifier = Modifier
                          .weight(1f)
                          .heightIn(min = 48.dp),
                      ) {
                        Text("Sync offline", maxLines = 1)
                      }
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      OutlinedButton(
                        onClick = { onNavigateToExplore(ExploreSection.TRIP_PLANNER) },
                        modifier = Modifier
                          .weight(1f)
                          .heightIn(min = 48.dp),
                      ) {
                        Text("Multi-Leg Trip", maxLines = 1)
                      }
                      OutlinedButton(
                        onClick = { onNavigateToExplore(ExploreSection.MYSTERY) },
                        modifier = Modifier
                          .weight(1f)
                          .heightIn(min = 48.dp),
                      ) {
                        Text("Daily Mystery", maxLines = 1)
                      }
                    }
                    if (state.savedBookmarks.isNotEmpty()) {
                      Text(
                        text = "Saved Bookmarks (${state.savedBookmarks.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                      )
                      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.savedBookmarks, key = { it.bookmarkKey }) { bm ->
                          TactileFilterPill(
                            label = "${if (bm.itemType == "STATION") "STN" else "TRN"} · ${bm.codeOrNumber}",
                            selected = false,
                            onClick = {
                              if (bm.itemType == "STATION") {
                                onOpenStationBoard(bm.codeOrNumber)
                              } else {
                                viewModel.selectTrain(bm.codeOrNumber, lockFollow = true, enter3D = true)
                              }
                            },
                            modifier = Modifier.testTag("bookmark_chip_${bm.bookmarkKey}"),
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
      }
    }

    // Single Unified Real-Map Follow / Scenic Replay HUD (NO second WebView!)
    if (state.is3DSceneActive) {
      UnifiedFollowHud(
        train = state.selectedTrain,
        detail = state.selectedTrainDetail,
        replayLandmark = state.activeScenicReplay,
        passingPlace = state.passingPlace,
        mapStyle = state.mapStyle,
        activeAngle = state.followCameraAngle,
        windowSeatSide = state.windowSeatSide,
        isSoundMuted = state.isSoundMuted,
        weather = state.liveWeather,
        photoItem = state.followedTrainPhoto,
        showPhotoModal = state.showPhotoModal,
        routeScrubberRatio = state.routeScrubberRatio,
        crossingAlert = state.crossingAlert,
        isLiveJourneyActive = state.selectedTrainNumber != null &&
          state.activeJourneyTrainNumber == state.selectedTrainNumber,
        isNight = ext.isDark,
        onBack = {
          if (state.activeScenicReplay != null) {
            viewModel.stopScenicReplay()
          } else {
            viewModel.exit3DScene(keepSelectedOnMap = false)
          }
        },
        onSwitchToAtlas = {
          if (state.activeScenicReplay != null) {
            viewModel.stopScenicReplay()
          } else {
            viewModel.exit3DScene(keepSelectedOnMap = true)
          }
        },
        onOpenRouteSheet = { viewModel.openAlongTheWay(true) },
        onSelectAngle = { angle ->
          viewModel.setFollowCameraAngle(angle)
          mapController.setFollowCameraMode(angle)
        },
        onSelectWindowSide = { side ->
          viewModel.setWindowSeatSide(side)
          mapController.setWindowSide(side.jsKey)
        },
        onToggleSoundMuted = {
          viewModel.toggleSoundMuted()
        },
        onTriggerHorn = {
          val isDiesel = state.selectedTrainDetail?.electrification?.name == "DIESEL_BG"
          mapController.triggerHorn(isDiesel)
        },
        onScrubRoute = { ratio ->
          viewModel.setRouteScrubber(ratio)
          mapController.setRouteScrubber(ratio)
        },
        onResetRouteScrubber = {
          viewModel.resetScrubberLiveNow()
          mapController.setRouteScrubber(null)
        },
        onTogglePhotoModal = viewModel::setShowPhotoModal,
        onSelectMapStyle = { style ->
          viewModel.setMapStyle(style)
          mapController.setMapStyle(style, ext.isDark)
        },
        onToggleLighting = viewModel::setLightingMode,
        onSelectLightingPreset = { preset ->
          mapController.setLightingPreset(preset)
        },
        onToggleCabDriverView = { enabled ->
          mapController.setCabDriverView(enabled)
        },
        onReplayPlayback = { playing, mult ->
          mapController.setReplayPlayback(playing, mult)
        },
        modifier = Modifier.fillMaxSize(),
      )
    }

    val showDetailSheet = (!state.is3DSceneActive && state.selectedTrain != null) ||
      (state.is3DSceneActive && state.showAlongTheWaySheet && state.selectedTrain != null)

    if (showDetailSheet) {
      TrainDetailSheet(
        train = state.selectedTrain,
        detail = state.selectedTrainDetail,
        cameraMode = state.cameraMode,
        selectedCoachCode = state.selectedCoachCode,
        selectedCoachLayout = state.selectedCoachLayout,
        highlightedPnrCoach = state.highlightedPnrCoach,
        highlightedPnrBerth = state.highlightedPnrBerth,
        crossingAlert = state.crossingAlert,
        showRegionalNames = state.showRegionalNames,
        isLiveJourneyActive = state.selectedTrainNumber != null &&
          state.activeJourneyTrainNumber == state.selectedTrainNumber,
        onDismiss = {
          if (state.is3DSceneActive) {
            viewModel.openAlongTheWay(false)
          } else {
            viewModel.dismissTrainInspector()
          }
        },
        onToggleCabRide = {
          if (state.is3DSceneActive) {
            viewModel.openAlongTheWay(false)
          } else {
            viewModel.toggleCabRide()
          }
        },
        onFollowTrain = {
          viewModel.setLockedFollow()
          viewModel.openAlongTheWay(false)
        },
        onToggleLiveJourney = viewModel::toggleLiveJourneyNotification,
        onCoachClick = viewModel::selectCoach,
        onScheduleAlarm = viewModel::scheduleArrivalAlarm,
        onLogJourney = viewModel::logSelectedTrainToPassport,
        onLogCustomJourney = viewModel::logCustomJourney,
        isBookmarked = state.selectedTrain?.let { tr ->
          state.savedBookmarks.any { it.bookmarkKey == "TRAIN:${tr.trainNumber.uppercase(java.util.Locale.US)}" }
        } ?: false,
        onToggleBookmark = {
          state.selectedTrain?.let { tr ->
            viewModel.toggleBookmark("TRAIN", tr.trainNumber, tr.trainName)
          }
        },
        allTrains = state.allTrains,
        onSelectTrain = { trainNo ->
          viewModel.selectTrain(trainNo, lockFollow = true, enter3D = true)
        },
        modifier = Modifier.align(Alignment.BottomCenter),
      )
    }

    state.statusBannerMessage?.let { msg ->
      Snackbar(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 72.dp, start = 16.dp, end = 16.dp),
      ) {
        Text(msg)
      }
    }
  }

  if (state.showNetworkUpdatesSheet) {
    NetworkUpdatesBottomSheet(
      allTrains = state.allTrains,
      stationCount = state.stations.size,
      dataSourceMode = state.dataSourceMode,
      isOnline = state.isOnline,
      hasCustomApiEndpoint = state.customApiEndpoint.isNotBlank(),
      lastSyncMillis = state.lastSyncMillis,
      lastTelemetryError = state.lastTelemetryError,
      weatherConditionLabel = state.liveWeather.conditionLabel,
      onRefreshNow = viewModel::syncCacheNow,
      onOpenSettings = { viewModel.openSettings(true) },
      onOpenFilter = { viewModel.openFilterSheet(true) },
      onOpenAllTrains = { showAllLiveTrainsSheet = true },
      onSelectTrain = { trainNo ->
        viewModel.selectTrain(trainNo, lockFollow = true, enter3D = true)
      },
      onDismiss = { viewModel.openNetworkUpdatesSheet(false) },
    )
  }

  if (state.showFilterSheet) {
    RadarFilterBottomSheet(
      selectedFilter = state.selectedFilter,
      allTrains = state.allTrains,
      minSpeedKmh = state.minSpeedFilterKmh,
      movingOnly = state.movingOnlyFilter,
      onSelectFilter = viewModel::onFilterSelected,
      onMinSpeedChange = viewModel::setMinSpeedFilter,
      onMovingOnlyChange = viewModel::setMovingOnlyFilter,
      onOpenAllLiveTrains = { showAllLiveTrainsSheet = true },
      onDismiss = { viewModel.openFilterSheet(false) },
    )
  }

  if (showAllLiveTrainsSheet) {
    AllLiveTrainsBottomSheet(
      allTrains = state.allTrains,
      selectedFilter = state.selectedFilter,
      onSelectFilter = viewModel::onFilterSelected,
      onSelectTrain = { trainNo ->
        viewModel.selectTrain(trainNo, lockFollow = true, enter3D = true)
      },
      onDismiss = { showAllLiveTrainsSheet = false },
    )
  }

  if (state.showNearMeSheet) {
    state.nearMeSummary?.let { summary ->
      NearMeBottomSheet(
        summary = summary,
        showRegionalNames = state.showRegionalNames,
        onRadiusChange = viewModel::setNearMeRadius,
        onSelectTrain = { trainNo ->
          viewModel.selectTrain(trainNo, lockFollow = true, enter3D = true)
        },
        onOpenStation = { code ->
          viewModel.toggleNearMeSheet(false)
          onOpenStationBoard(code)
        },
        onDismiss = { viewModel.toggleNearMeSheet(false) },
      )
    }
  }

  if (state.showSettingsSheet) {
    TelemetrySettingsBottomSheet(
      lightingMode = state.lightingMode,
      batterySaver30Fps = state.batterySaver30Fps,
      showRegionalNames = state.showRegionalNames,
      satelliteProvider = state.satelliteProvider,
      customApiEndpoint = state.customApiEndpoint,
      customApiKeyHint = state.customApiKeyHint,
      hasCustomApiKey = state.hasCustomApiKey,
      apiConfigError = state.apiConfigError,
      statusMessage = state.statusBannerMessage,
      onSelectLighting = viewModel::setLightingMode,
      onSelectSatelliteProvider = viewModel::setSatelliteProvider,
      onToggleBatterySaver = viewModel::setBatterySaver30Fps,
      onToggleRegionalNames = viewModel::setShowRegionalNames,
      onExportOpenData = { viewModel.exportOpenDataJson(context) },
      onOpenCredits = {
        viewModel.openSettings(false)
        showCreditsDialog = true
      },
      onSaveApi = viewModel::saveCustomApi,
      onSyncNow = viewModel::syncCacheNow,
      onDismiss = { viewModel.openSettings(false) },
    )
  }

  state.tracksideSpotter?.let { spotter ->
    TracksideSpotterSheet(
      summary = spotter,
      onSelectTrain = { trainNo ->
        viewModel.selectTrain(trainNo, lockFollow = true, enter3D = true)
      },
      onDismiss = viewModel::dismissTracksideSpotter,
    )
  }

  if (showCreditsDialog) {
    OsmCreditsDialog(onDismiss = { showCreditsDialog = false })
  }
}
