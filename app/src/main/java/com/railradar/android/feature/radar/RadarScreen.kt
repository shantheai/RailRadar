package com.railradar.android.feature.radar

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.IstAtmosphere
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.designsystem.LiquidGlassSurface
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.LocalReducedMotion
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.NearMeSummary
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.feature.traindetail.TrainDetailSheet
import com.railradar.android.map3d.MapRadarController
import java.util.Locale

private data class QuickJumpTarget(
  val code: String,
  val label: String,
  val point: GeoPoint,
  val zoom: Double,
)

private val QuickJumps = listOf(
  QuickJumpTarget("NDLS", "NDLS", GeoPoint(28.6429, 77.2191), 12.6),
  QuickJumpTarget("CSMT", "CSMT", GeoPoint(18.9398, 72.8355), 12.8),
  QuickJumpTarget("HWH", "HWH", GeoPoint(22.5839, 88.3426), 12.6),
  QuickJumpTarget("SBC", "SBC", GeoPoint(12.9781, 77.5696), 12.6),
  QuickJumpTarget("MAS", "MAS", GeoPoint(13.0827, 80.2750), 12.6),
  QuickJumpTarget("KONKAN", "Konkan", GeoPoint(16.9939, 73.3460), 9.6),
  QuickJumpTarget("DUDH", "Dudhsagar", GeoPoint(15.3144, 74.3143), 13.0),
  QuickJumpTarget("NILGIRI", "Nilgiri", GeoPoint(11.3522, 76.7945), 11.8),
  QuickJumpTarget("SHIMLA", "Shimla-Kalka", GeoPoint(30.9738, 77.0935), 11.5),
  QuickJumpTarget("CHENAB", "Chenab", GeoPoint(33.1506, 74.8831), 13.2),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarScreen(
  viewModel: RadarViewModel,
  mapController: MapRadarController,
  onOpenStationBoard: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val ext = LocalRailRadarColors.current
  val reducedMotion = LocalReducedMotion.current
  var pendingRecenter by remember { mutableStateOf(false) }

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

  LaunchedEffect(Unit) {
    viewModel.uiEvents.collect { event ->
      when (event) {
        is RadarUiEvent.FlyToUserLocation -> {
          mapController.flyToUserLocation(event.point, reducedMotion)
        }
        is RadarUiEvent.RequestLocationSettings -> {
          val req = IntentSenderRequest.Builder(event.exception.resolution).build()
          gpsResolutionLauncher.launch(req)
        }
        is RadarUiEvent.OpenExactAlarmSettings -> Unit
      }
    }
  }

  LaunchedEffect(state.statusBannerMessage) {
    if (state.statusBannerMessage != null) {
      kotlinx.coroutines.delay(3200L)
      viewModel.dismissStatusBanner()
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(top = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      LiquidGlassSurface(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .testTag("radar_search_pill"),
        shape = RoundedCornerShape(24.dp),
        applyBackdropBlur = true,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp),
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
                text = "Search train no., name, or station code",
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

          IconButton(
            onClick = { viewModel.openSettings(true) },
            modifier = Modifier.testTag("radar_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Settings,
              contentDescription = "Telemetry and display settings",
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      if (state.searchResults.isNotEmpty()) {
        LiquidGlassSurface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("search_results_dropdown"),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(modifier = Modifier.padding(vertical = 4.dp)) {
            state.searchResults.take(6).forEachIndexed { idx, result ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .clickable {
                    if (result.isStation) {
                      viewModel.jumpToStationByCode(result.codeOrNumber)
                      viewModel.clearSearch()
                    } else {
                      viewModel.selectTrain(result.codeOrNumber, lockFollow = true)
                      viewModel.clearSearch()
                    }
                  }
                  .padding(horizontal = 14.dp, vertical = 10.dp),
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
              if (idx < state.searchResults.take(6).lastIndex) {
                HorizontalDivider(color = ext.glassStroke)
              }
            }
          }
        }
      }

      LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(RadarFilter.entries, key = { it.name }) { filter ->
          TactileFilterPill(
            label = filter.label,
            selected = state.selectedFilter == filter,
            onClick = { viewModel.onFilterSelected(filter) },
            modifier = Modifier.testTag("filter_pill_${filter.name.lowercase()}"),
          )
        }
      }

      if (!state.hasRequestedInitialLocation && !state.hasLocationPermission) {
        LiquidGlassSurface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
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
                onClick = {
                  pendingRecenter = true
                  locationPermissionLauncher.launch(
                    arrayOf(
                      Manifest.permission.ACCESS_FINE_LOCATION,
                      Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                  )
                },
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text("Allow")
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LiquidGlassSurface(
          shape = CircleShape,
          onClick = {
            if (state.hasLocationPermission) {
              viewModel.toggleNearMeSheet(true)
            } else {
              pendingRecenter = true
              locationPermissionLauncher.launch(
                arrayOf(
                  Manifest.permission.ACCESS_FINE_LOCATION,
                  Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
              )
            }
          },
          modifier = Modifier.testTag("near_me_status_chip"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.NearMe,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "${state.trains.size} ACTIVE",
              style = TelemetryNumericStyle,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "· ${state.dataSourceMode.label}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "· ${IstAtmosphere.formattedIstClock()}",
              style = MaterialTheme.typography.labelSmall,
              color = ext.onSurfaceMuted,
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LiquidGlassSurface(
            shape = CircleShape,
            modifier = Modifier.testTag("reset_india_overview_button"),
          ) {
            IconButton(
              onClick = {
                viewModel.dismissTrainInspector()
                mapController.flyToIndiaOverview(reducedMotion)
              },
            ) {
              Icon(
                imageVector = Icons.Outlined.Public,
                contentDescription = "India overview",
                modifier = Modifier.size(20.dp),
              )
            }
          }

          LiquidGlassSurface(
            shape = CircleShape,
            modifier = Modifier.testTag("center_my_location_button"),
          ) {
            IconButton(
              onClick = {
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
              },
            ) {
              Icon(
                imageVector = Icons.Outlined.MyLocation,
                contentDescription = "Center on my location",
                tint = if (state.hasLocationPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      if (!state.lastTelemetryError.isNullOrBlank()) {
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
          shape = RoundedCornerShape(10.dp),
          color = ext.statusMinorDelay.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, ext.statusMinorDelay.copy(alpha = 0.4f)),
        ) {
          Text(
            text = state.lastTelemetryError!!,
            style = MaterialTheme.typography.labelSmall,
            color = ext.statusMinorDelay,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }
    }

    if (state.cameraMode is CameraMode.ScenicCabRide && state.selectedTrain != null) {
      val cabTrain = state.selectedTrain!!
      LiquidGlassSurface(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(horizontal = 16.dp, vertical = 14.dp)
          .testTag("cab_ride_hud"),
        shape = MaterialTheme.shapes.medium,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "CAB VIEW · 68° · ${cabTrain.trainNumber}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "${cabTrain.speedKmh} km/h · HDG ${cabTrain.bearingDegrees.toInt()}° · Next ${cabTrain.nextStationCode}",
              style = TelemetryNumericStyle,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          OutlinedButton(
            onClick = viewModel::toggleCabRide,
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Exit cab")
          }
        }
      }
    }

    if (state.selectedTrain == null) {
      Column(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(state.trains.take(10), key = { it.trainNumber }) { train ->
            TactileFilterPill(
              label = "${train.trainNumber} · ${train.speedKmh} km/h",
              selected = false,
              onClick = { viewModel.selectTrain(train.trainNumber, lockFollow = true) },
              leadingContent = {
                Icon(
                  imageVector = Icons.Outlined.Train,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
              },
              modifier = Modifier.testTag("live_train_pill_${train.trainNumber}"),
            )
          }
        }

        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(QuickJumps, key = { it.code }) { jump ->
            TactileFilterPill(
              label = jump.label,
              selected = (state.cameraMode as? CameraMode.CityOverview)?.code == jump.code,
              onClick = { viewModel.jumpToCityOrGhat(jump.code, jump.point, jump.zoom) },
              modifier = Modifier.testTag("quick_jump_${jump.code.lowercase()}"),
            )
          }
        }
      }
    }

    if (state.cameraMode !is CameraMode.ScenicCabRide) {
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
        onDismiss = viewModel::dismissTrainInspector,
        onToggleCabRide = viewModel::toggleCabRide,
        onFollowTrain = viewModel::setLockedFollow,
        onToggleLiveJourney = viewModel::toggleLiveJourneyNotification,
        onCoachClick = viewModel::selectCoach,
        onScheduleAlarm = viewModel::scheduleArrivalAlarm,
        onLogJourney = viewModel::logSelectedTrainToPassport,
        modifier = Modifier.align(Alignment.BottomCenter),
      )
    }

    state.statusBannerMessage?.let { msg ->
      Snackbar(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 74.dp, start = 16.dp, end = 16.dp),
      ) {
        Text(msg)
      }
    }
  }

  if (state.showNearMeSheet && state.nearMeSummary != null) {
    NearMeBottomSheet(
      summary = state.nearMeSummary!!,
      showRegionalNames = state.showRegionalNames,
      onRadiusChange = viewModel::setNearMeRadius,
      onSelectTrain = { trainNo ->
        viewModel.selectTrain(trainNo, lockFollow = true)
      },
      onOpenStation = { code ->
        viewModel.toggleNearMeSheet(false)
        onOpenStationBoard(code)
      },
      onDismiss = { viewModel.toggleNearMeSheet(false) },
    )
  }

  if (state.showSettingsSheet) {
    TelemetrySettingsBottomSheet(
      lightingMode = state.lightingMode,
      batterySaver30Fps = state.batterySaver30Fps,
      showRegionalNames = state.showRegionalNames,
      customApiEndpoint = state.customApiEndpoint,
      customApiKey = state.customApiKey,
      apiConfigError = state.apiConfigError,
      onSelectLighting = viewModel::setLightingMode,
      onToggleBatterySaver = viewModel::setBatterySaver30Fps,
      onToggleRegionalNames = viewModel::setShowRegionalNames,
      onSaveApi = viewModel::saveCustomApi,
      onSyncNow = viewModel::syncCacheNow,
      onDismiss = { viewModel.openSettings(false) },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NearMeBottomSheet(
  summary: NearMeSummary,
  showRegionalNames: Boolean,
  onRadiusChange: (Int) -> Unit,
  onSelectTrain: (String) -> Unit,
  onOpenStation: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("Near Me Rail Radar", style = MaterialTheme.typography.titleLarge)
          Text(
            text = String.format(Locale.US, "%.2f km to nearest railway line", summary.distanceToNearestTrackKm),
            style = TelemetryNumericStyle,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        SingleChoiceSegmentedButtonRow {
          listOf(25, 50).forEachIndexed { idx, radius ->
            SegmentedButton(
              selected = summary.radiusKm == radius,
              onClick = { onRadiusChange(radius) },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
              label = { Text("${radius}km") },
            )
          }
        }
      }

      Text("Nearest 3 railway stations", style = MaterialTheme.typography.titleSmall)
      summary.nearestStations.forEach { entry ->
        Surface(
          onClick = { onOpenStation(entry.station.code) },
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.small,
          color = ext.surfaceElevated,
          border = BorderStroke(1.dp, ext.glassStroke),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              StationCodeChip(
                code = entry.station.code,
                regionalLabel = if (showRegionalNames) entry.station.regionalName else null,
              )
              Text(
                text = entry.station.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Text(
              text = String.format(Locale.US, "%.1f km", entry.distanceKm),
              style = TelemetryNumericStyle,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      Text(
        text = "Passing trains within ${summary.radiusKm} km (${summary.passingTrains.size})",
        style = MaterialTheme.typography.titleSmall,
      )
      if (summary.passingTrains.isEmpty()) {
        Text(
          text = "No active trains within ${summary.radiusKm} km. Switch to 50 km or pan map.",
          style = MaterialTheme.typography.bodySmall,
          color = ext.onSurfaceMuted,
        )
      } else {
        summary.passingTrains.take(6).forEach { train ->
          Surface(
            onClick = { onSelectTrain(train.trainNumber) },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${train.trainNumber} · ${train.trainName}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${train.speedKmh} km/h · Next ${train.nextStationCode}", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
              }
              DelaySignalBadge(delayMinutes = train.delayMinutes)
            }
          }
        }
      }
      Spacer(Modifier.size(12.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TelemetrySettingsBottomSheet(
  lightingMode: LightingMode,
  batterySaver30Fps: Boolean,
  showRegionalNames: Boolean,
  customApiEndpoint: String,
  customApiKey: String,
  apiConfigError: String?,
  onSelectLighting: (LightingMode) -> Unit,
  onToggleBatterySaver: (Boolean) -> Unit,
  onToggleRegionalNames: (Boolean) -> Unit,
  onSaveApi: (String, String) -> Unit,
  onSyncNow: () -> Unit,
  onDismiss: () -> Unit,
) {
  var endpointInput by remember(customApiEndpoint) { mutableStateOf(customApiEndpoint) }
  var apiKeyInput by remember(customApiKey) { mutableStateOf(customApiKey) }
  var keyVisible by remember { mutableStateOf(false) }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text("Instrument & telemetry settings", style = MaterialTheme.typography.titleLarge)

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Map & cab lighting", style = MaterialTheme.typography.titleSmall)
        val modes = listOf(
          LightingMode.AUTO_IST to "IST Auto",
          LightingMode.NIGHT_CAB to "Night",
          LightingMode.DAYLIGHT_ATLAS to "Day",
          LightingMode.SYSTEM to "System",
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          modes.forEachIndexed { idx, (mode, label) ->
            SegmentedButton(
              selected = lightingMode == mode,
              onClick = { onSelectLighting(mode) },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
              label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Battery-saver pacing (30fps)", style = MaterialTheme.typography.titleSmall)
          Text("Reduces 3D map updates from 60fps to 30fps", style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = batterySaver30Fps, onCheckedChange = onToggleBatterySaver)
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Regional station nameplates", style = MaterialTheme.typography.titleSmall)
          Text("Show Devanagari & regional script beside station codes", style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = showRegionalNames, onCheckedChange = onToggleRegionalNames)
      }

      OutlinedTextField(
        value = endpointInput,
        onValueChange = { endpointInput = it },
        label = { Text("Optional live telemetry HTTPS URL") },
        isError = apiConfigError != null,
        supportingText = apiConfigError?.let { err -> { Text(err) } },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedTextField(
        value = apiKeyInput,
        onValueChange = { apiKeyInput = it },
        label = { Text("Optional Bearer API key (Keystore-encrypted)") },
        singleLine = true,
        visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
          IconButton(onClick = { keyVisible = !keyVisible }) {
            Icon(
              imageVector = if (keyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
              contentDescription = if (keyVisible) "Hide API key" else "Show API key",
            )
          }
        },
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedButton(
        onClick = onSyncNow,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp),
      ) {
        Text("Refresh offline timetable cache")
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TextButton(
          onClick = onDismiss,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp),
        ) {
          Text("Close")
        }
        Button(
          onClick = { onSaveApi(endpointInput, apiKeyInput) },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp),
        ) {
          Text("Save settings")
        }
      }
      Spacer(Modifier.size(8.dp))
    }
  }
}
