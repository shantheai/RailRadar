package com.example.feature.radar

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.designsystem.IstAtmosphere
import com.example.core.designsystem.LightingMode
import com.example.core.designsystem.LiquidGlassSurface
import com.example.core.designsystem.LocalRailRadarColors
import com.example.core.designsystem.LocalReducedMotion
import com.example.core.designsystem.StationCodeChip
import com.example.core.designsystem.TactileFilterPill
import com.example.core.designsystem.TelemetryNumericStyle
import com.example.domain.model.CameraMode
import com.example.domain.model.GeoPoint
import com.example.domain.model.RadarFilter
import com.example.feature.traindetail.TrainDetailSheet
import com.example.map3d.MapLibreRadarView
import com.example.map3d.MapRadarController

private data class QuickJumpTarget(
  val code: String,
  val label: String,
  val point: GeoPoint,
  val zoom: Double,
)

private val QuickJumps = listOf(
  QuickJumpTarget("NDLS", "NDLS", GeoPoint(28.6429, 77.2191), 12.2),
  QuickJumpTarget("CSMT", "CSMT", GeoPoint(18.9398, 72.8355), 12.4),
  QuickJumpTarget("HWH", "HWH", GeoPoint(22.5839, 88.3426), 12.2),
  QuickJumpTarget("SBC", "SBC", GeoPoint(12.9781, 77.5696), 12.2),
  QuickJumpTarget("MAS", "MAS", GeoPoint(13.0827, 80.2750), 12.2),
  QuickJumpTarget("KONKAN", "Konkan", GeoPoint(16.9939, 73.3460), 9.4),
  QuickJumpTarget("DUDH", "Dudhsagar", GeoPoint(15.3144, 74.3143), 12.6),
  QuickJumpTarget("NILGIRI", "Nilgiri", GeoPoint(11.3522, 76.7945), 11.6),
  QuickJumpTarget("SHIMLA", "Shimla-Kalka", GeoPoint(30.9738, 77.0935), 11.2),
)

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

  LaunchedEffect(state.statusBannerMessage) {
    if (state.statusBannerMessage != null) {
      kotlinx.coroutines.delay(3000L)
      viewModel.dismissStatusBanner()
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    MapLibreRadarView(
      trains = state.trains,
      corridors = state.corridors,
      trainRoutes = state.trainRoutes,
      stations = state.stations,
      selectedTrainNumber = state.selectedTrainNumber,
      cameraMode = state.cameraMode,
      isOnline = state.isOnline,
      controller = mapController,
      onTrainSelected = { trainNo -> viewModel.selectTrain(trainNo, lockFollow = true) },
      onStationSelected = { stationCode -> onOpenStationBoard(stationCode) },
      onUserPanStarted = { viewModel.setFreeExplore() },
      modifier = Modifier
        .fillMaxSize()
        .testTag("radar_map_canvas"),
    )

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

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LiquidGlassSurface(
          shape = CircleShape,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "${state.trains.size} ACTIVE",
              style = TelemetryNumericStyle,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "· ${state.dataSourceMode.label}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "· ${IstAtmosphere.formattedIstClock()}",
              style = MaterialTheme.typography.labelSmall,
              color = ext.onSurfaceMuted,
            )
          }
        }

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
              imageVector = Icons.Outlined.MyLocation,
              contentDescription = "Reset India overview",
              modifier = Modifier.size(20.dp),
            )
          }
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
          items(state.trains.take(8), key = { it.trainNumber }) { train ->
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
        onDismiss = viewModel::dismissTrainInspector,
        onToggleCabRide = viewModel::toggleCabRide,
        onFollowTrain = viewModel::setLockedFollow,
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
          .padding(top = 72.dp, start = 16.dp, end = 16.dp),
      ) {
        Text(msg)
      }
    }
  }

  if (state.showSettingsDialog) {
    TelemetrySettingsDialog(
      lightingMode = state.lightingMode,
      batterySaver30Fps = state.batterySaver30Fps,
      customApiEndpoint = state.customApiEndpoint,
      customApiKey = state.customApiKey,
      onSelectLighting = viewModel::setLightingMode,
      onToggleBatterySaver = viewModel::setBatterySaver30Fps,
      onSaveApi = viewModel::saveCustomApi,
      onSyncNow = viewModel::syncCacheNow,
      onDismiss = { viewModel.openSettings(false) },
    )
  }
}

@Composable
private fun TelemetrySettingsDialog(
  lightingMode: LightingMode,
  batterySaver30Fps: Boolean,
  customApiEndpoint: String,
  customApiKey: String,
  onSelectLighting: (LightingMode) -> Unit,
  onToggleBatterySaver: (Boolean) -> Unit,
  onSaveApi: (String, String) -> Unit,
  onSyncNow: () -> Unit,
  onDismiss: () -> Unit,
) {
  var endpointInput by remember(customApiEndpoint) { mutableStateOf(customApiEndpoint) }
  var apiKeyInput by remember(customApiKey) { mutableStateOf(customApiKey) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Instrument & telemetry settings") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Map & cab lighting", style = MaterialTheme.typography.titleSmall)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val labels = listOf(
            LightingMode.AUTO_IST to "Auto-sync IST sunrise/sunset",
            LightingMode.NIGHT_CAB to "Night-Cab dark",
            LightingMode.DAYLIGHT_ATLAS to "Daylight Atlas light",
            LightingMode.SYSTEM to "Follow Android theme",
          )
          labels.forEach { (mode, label) ->
            OutlinedButton(
              onClick = { onSelectLighting(mode) },
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
              border = BorderStroke(
                width = if (lightingMode == mode) 1.5.dp else 1.dp,
                color = if (lightingMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
              ),
            ) {
              Text(
                text = label,
                fontWeight = if (lightingMode == mode) FontWeight.Bold else FontWeight.Normal,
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
            Text("Reduces map interpolation from 60fps to 30fps", style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = batterySaver30Fps, onCheckedChange = onToggleBatterySaver)
        }

        OutlinedTextField(
          value = endpointInput,
          onValueChange = { endpointInput = it },
          label = { Text("Optional live telemetry JSON URL") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = apiKeyInput,
          onValueChange = { apiKeyInput = it },
          label = { Text("Optional API key") },
          singleLine = true,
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
      }
    },
    confirmButton = {
      Button(onClick = { onSaveApi(endpointInput, apiKeyInput) }) {
        Text("Save settings")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}
