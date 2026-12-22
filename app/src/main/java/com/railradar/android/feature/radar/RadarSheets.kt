package com.railradar.android.feature.radar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.ExceptionSignalBadge
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.NearMeSummary
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.domain.model.filteredBy
import java.util.Locale

@Composable
fun RadarBrandEmblem(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(26.dp)) {
    val w = size.width
    val h = size.height
    drawRoundRect(
      color = Color(0xFF1B2538),
      topLeft = Offset.Zero,
      size = Size(w, h),
      cornerRadius = CornerRadius(w * 0.28f, w * 0.28f),
    )
    // Two-aspect Indian Railways signal mast icon
    drawCircle(color = Color(0xFF10B981), radius = w * 0.14f, center = Offset(w * 0.34f, h * 0.35f))
    drawCircle(color = Color(0xFFF59E0B), radius = w * 0.14f, center = Offset(w * 0.34f, h * 0.67f))
    drawLine(
      color = Color(0xFFF1F5F9),
      start = Offset(w * 0.64f, h * 0.22f),
      end = Offset(w * 0.64f, h * 0.80f),
      strokeWidth = 2.6f,
    )
    drawLine(
      color = Color(0xFFF59E0B),
      start = Offset(w * 0.56f, h * 0.48f),
      end = Offset(w * 0.82f, h * 0.48f),
      strokeWidth = 2.2f,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarFilterBottomSheet(
  selectedFilter: RadarFilter,
  allTrains: List<LiveTrainTelemetry>,
  minSpeedKmh: Int = 0,
  movingOnly: Boolean = false,
  onSelectFilter: (RadarFilter) -> Unit,
  onMinSpeedChange: (Int) -> Unit = {},
  onMovingOnlyChange: (Boolean) -> Unit = {},
  onOpenAllLiveTrains: () -> Unit = {},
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
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Filter live trains", style = MaterialTheme.typography.titleLarge)
        TextButton(
          onClick = {
            onDismiss()
            onOpenAllLiveTrains()
          },
          modifier = Modifier.testTag("view_all_live_trains_from_filter"),
        ) {
          Text(String.format(Locale.US, "All %,d trains", allTrains.size))
        }
      }
      RadarFilter.entries.forEach { filter ->
        val count = allTrains.filteredBy(filter).count { tr ->
          (!movingOnly || (!tr.isNotRunning && !tr.isHalted && tr.speedKmh > 0)) && tr.speedKmh >= minSpeedKmh
        }
        val active = selectedFilter == filter
        Surface(
          onClick = {
            onSelectFilter(filter)
            onDismiss()
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("filter_option_${filter.name.lowercase(Locale.US)}"),
          shape = RoundedCornerShape(12.dp),
          color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else ext.surfaceElevated,
          border = BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary else ext.glassStroke,
          ),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = filter.label,
              style = MaterialTheme.typography.titleSmall,
              color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "$count",
                style = TelemetryNumericStyle,
                color = ext.onSurfaceMuted,
              )
              if (active) {
                Icon(
                  imageVector = Icons.Outlined.Check,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Moving trains only", style = MaterialTheme.typography.titleSmall)
          Text("Hide halted and not-running rakes", style = MaterialTheme.typography.bodySmall, color = ext.onSurfaceMuted)
        }
        Switch(
          checked = movingOnly,
          onCheckedChange = onMovingOnlyChange,
          modifier = Modifier.testTag("filter_moving_only_switch"),
        )
      }
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Minimum speed", style = MaterialTheme.typography.titleSmall)
          Text(
            text = if (minSpeedKmh == 0) "Any" else "≥ $minSpeedKmh km/h",
            style = TelemetryNumericStyle,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Slider(
          value = minSpeedKmh.toFloat(),
          onValueChange = { onMinSpeedChange((it / 10f).let { v -> kotlin.math.round(v).toInt() } * 10) },
          valueRange = 0f..140f,
          steps = 13,
          modifier = Modifier.testTag("filter_min_speed_slider"),
        )
      }
      Spacer(Modifier.height(8.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearMeBottomSheet(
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
          Text("My Station & Track Radar", style = MaterialTheme.typography.titleLarge)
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
        summary.passingTrains.forEach { train ->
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
                Text(
                  text = "${train.trainNumber} · ${train.trainName}",
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${train.speedKmh} km/h · Next ${train.nextStationCode}",
                  style = TelemetryNumericStyle,
                  color = ext.onSurfaceMuted,
                )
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
fun TelemetrySettingsBottomSheet(
  lightingMode: LightingMode,
  batterySaver30Fps: Boolean,
  showRegionalNames: Boolean,
  satelliteProvider: String = "EOX",
  customApiEndpoint: String,
  customApiKeyHint: String,
  hasCustomApiKey: Boolean,
  apiConfigError: String?,
  statusMessage: String? = null,
  onSelectLighting: (LightingMode) -> Unit,
  onSelectSatelliteProvider: (String) -> Unit = {},
  onToggleBatterySaver: (Boolean) -> Unit,
  onToggleRegionalNames: (Boolean) -> Unit,
  onExportOpenData: () -> Unit = {},
  onSaveApi: (String, String) -> Unit,
  onSyncNow: () -> Unit,
  onDismiss: () -> Unit,
) {
  var endpointInput by remember(customApiEndpoint) { mutableStateOf(customApiEndpoint) }
  var apiKeyInput by remember { mutableStateOf("") }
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
      Text("Map layers & telemetry settings", style = MaterialTheme.typography.titleLarge)
      if (!statusMessage.isNullOrBlank()) {
        Text(
          text = statusMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Map & 3D cab lighting", style = MaterialTheme.typography.titleSmall)
        val modes = listOf(
          LightingMode.NIGHT_CAB to "Night",
          LightingMode.DAYLIGHT_ATLAS to "Day",
          LightingMode.AUTO_IST to "IST Auto",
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
          Text("Reduces map marker updates from 60fps to 30fps", style = MaterialTheme.typography.bodySmall)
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

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Satellite 3D imagery source", style = MaterialTheme.typography.titleSmall)
        val satOptions = listOf(
          "EOX" to "EOxCloudless (CC BY)",
          "ESRI" to "Esri (Dev-only)",
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          satOptions.forEachIndexed { idx, (code, label) ->
            SegmentedButton(
              selected = satelliteProvider.equals(code, ignoreCase = true),
              onClick = { onSelectSatelliteProvider(code) },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = satOptions.size),
              label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              modifier = Modifier.testTag("sat_provider_${code.lowercase()}"),
            )
          }
        }
        Text(
          text = if (satelliteProvider.equals("ESRI", ignoreCase = true)) {
            "Warning: Anonymous Esri tiles are for dev testing only — not for Play Store release."
          } else {
            "Play-safe Sentinel-2 cloudless (CC BY 4.0) by EOX IT Services GmbH."
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        placeholder = {
          if (hasCustomApiKey) {
            Text("Saved ($customApiKeyHint) · leave blank to keep")
          }
        },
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
        Text("Check telemetry endpoint health")
      }

      OutlinedButton(
        onClick = onExportOpenData,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("export_open_data_button"),
      ) {
        Text("Export open-data station catalog (JSON)")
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

@Composable
fun OsmCreditsDialog(onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Map Data, Credits & Licenses") },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(
          "Railway network & timetables: 5,100+ real Indian Railways trains and 8,500+ stations from MIT-licensed open dataset (prasenjit-27/Indian-Railway-Data) + curated OSM-verified corridors. Synchronized live to Indian Standard Time (IST).\n\n" +
            "Vector tiles & railway geometry: © OpenStreetMap contributors (ODbL) and OpenFreeMap.\n\n" +
            "High-resolution Satellite imagery: Tiles © Esri, Maxar, Earthstar Geographics. Alternate Satellite layer: Sentinel-2 cloudless – https://s2maps.eu by EOX IT Services GmbH (CC BY 4.0, Copernicus Sentinel 2025).\n\n" +
            "Elevation relief DEM (Terrain 3D): AWS Terrain Tiles (Mapzen/Terrarium) with flat fallback.\n\n" +
            "Live weather: Open-Meteo (CC BY 4.0, 5-min refresh). Photos: Wikimedia Commons (CC BY-SA / Public Domain). Optional live GPS/delay sync supports RailRadar API (https://api.railradar.in/v1) or any HTTPS JSON feed. 3D rolling stock rendered procedurally on device.",
        )
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllLiveTrainsBottomSheet(
  allTrains: List<LiveTrainTelemetry>,
  selectedFilter: RadarFilter,
  onSelectFilter: (RadarFilter) -> Unit,
  onSelectTrain: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var query by remember { mutableStateOf("") }

  val filteredTrains = remember(allTrains, selectedFilter, query) {
    val byFilter = allTrains.filteredBy(selectedFilter)
    val q = query.trim()
    if (q.isBlank()) {
      byFilter
    } else {
      byFilter.filter { tr ->
        tr.trainNumber.contains(q, ignoreCase = true) ||
          tr.trainName.contains(q, ignoreCase = true) ||
          tr.originCode.contains(q, ignoreCase = true) ||
          tr.destinationCode.contains(q, ignoreCase = true) ||
          tr.nextStationCode.contains(q, ignoreCase = true) ||
          tr.exceptionType.label.contains(q, ignoreCase = true)
      }
    }
  }

  val runningTotal = remember(allTrains) { allTrains.count { !it.isNotRunning } }
  val notRunningTotal = remember(allTrains) { allTrains.count { it.isNotRunning } }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(0.88f)
        .imePadding()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Live Train Chart & Directory", style = MaterialTheme.typography.titleLarge)
          Text(
            text = String.format(
              Locale.US,
              "%,d shown · %,d running · %,d not running (%,d total)",
              filteredTrains.size,
              runningTotal,
              notRunningTotal,
              allTrains.size,
            ),
            style = TelemetryNumericStyle,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = "Close live train directory",
          )
        }
      }

      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Filter by train no, name, or station code") },
        leadingIcon = {
          Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
        },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { query = "" }) {
              Icon(imageVector = Icons.Outlined.Close, contentDescription = "Clear filter")
            }
          }
        },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("all_live_trains_search_input"),
      )

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(RadarFilter.entries, key = { it.name }) { filter ->
          TactileFilterPill(
            label = filter.label,
            selected = selectedFilter == filter,
            onClick = { onSelectFilter(filter) },
          )
        }
      }

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .testTag("all_live_trains_lazy_list"),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(filteredTrains, key = { it.trainNumber }) { train ->
          Surface(
            onClick = {
              onDismiss()
              onSelectTrain(train.trainNumber)
            },
            shape = RoundedCornerShape(12.dp),
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("directory_train_${train.trainNumber}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Train,
                contentDescription = null,
                tint = if (train.isNotRunning) ext.onSurfaceMuted else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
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
