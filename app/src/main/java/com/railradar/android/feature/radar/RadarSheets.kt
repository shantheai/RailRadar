package com.railradar.android.feature.radar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.ExceptionSignalBadge
import com.railradar.android.core.designsystem.IstAtmosphere
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.core.links.OfficialRailApps
import com.railradar.android.domain.model.DataSourceMode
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
  onOpenCredits: () -> Unit = {},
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

      val sheetContext = LocalContext.current
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Real-time PNR & live telemetry provider", style = MaterialTheme.typography.titleSmall)
        Text(
          text = "IRCTC PNR/seat/fare endpoints are CAPTCHA-gated. For in-app real-time PNR & live GPS, connect an independent HTTPS API (e.g. api.railradar.in/v1 with your API key) or use our 1-tap official NTES/IRCTC app handoffs.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item(key = "preset_railradar") {
            val isRailRadar = endpointInput.trim().startsWith("https://api.railradar.in", ignoreCase = true)
            TactileFilterPill(
              label = "RailRadar API (v1)",
              selected = isRailRadar,
              onClick = { endpointInput = "https://api.railradar.in/v1" },
              modifier = Modifier.testTag("api_preset_railradar"),
            )
          }
          item(key = "preset_custom") {
            val isCustom = endpointInput.isNotBlank() &&
              !endpointInput.trim().startsWith("https://api.railradar.in", ignoreCase = true)
            TactileFilterPill(
              label = "Custom HTTPS",
              selected = isCustom,
              onClick = {
                if (endpointInput.trim().startsWith("https://api.railradar.in", ignoreCase = true)) {
                  endpointInput = ""
                }
              },
              modifier = Modifier.testTag("api_preset_custom"),
            )
          }
          item(key = "preset_off") {
            TactileFilterPill(
              label = "Bundled only",
              selected = endpointInput.isBlank(),
              onClick = { endpointInput = "" },
              modifier = Modifier.testTag("api_preset_none"),
            )
          }
        }
        TextButton(
          onClick = { OfficialRailApps.openUrl(sheetContext, OfficialRailApps.URL_RAILRADAR_API_QUICKSTART) },
          modifier = Modifier.testTag("get_railradar_api_key_link"),
        ) {
          Text("Get a free API key (railradar.in/docs/quickstart)")
        }
      }

      OutlinedTextField(
        value = endpointInput,
        onValueChange = { endpointInput = it },
        label = { Text("Live telemetry & PNR HTTPS URL") },
        placeholder = { Text("https://api.railradar.in/v1") },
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
          } else {
            Text("rg_YOUR_API_KEY")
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

      OutlinedButton(
        onClick = onOpenCredits,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("open_credits_button"),
      ) {
        Text("Data credits, licenses & disclaimer")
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
          "Independent App Disclaimer: RailRadar is an independent rail enthusiast application and is NOT affiliated with, endorsed by, or officially connected to Indian Railways, CRIS, or IRCTC.\n\n" +
            "Railway network & timetables: 5,100+ real Indian Railways trains and 8,500+ stations from MIT-licensed open dataset (prasenjit-27/Indian-Railway-Data) + curated OSM-verified corridors. Synchronized live to Indian Standard Time (IST).\n\n" +
            "Vector tiles & railway geometry: © OpenStreetMap contributors (ODbL) and OpenFreeMap.\n\n" +
            "High-resolution Satellite imagery: Sentinel-2 cloudless – https://s2maps.eu by EOX IT Services GmbH (CC BY 4.0, Copernicus Sentinel 2025). Alternate Satellite layer: Tiles © Esri, Maxar, Earthstar Geographics (development testing only).\n\n" +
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkUpdatesBottomSheet(
  allTrains: List<LiveTrainTelemetry>,
  stationCount: Int,
  dataSourceMode: DataSourceMode,
  isOnline: Boolean,
  hasCustomApiEndpoint: Boolean,
  lastSyncMillis: Long,
  lastTelemetryError: String?,
  weatherConditionLabel: String,
  onRefreshNow: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenFilter: () -> Unit,
  onOpenAllTrains: () -> Unit,
  onSelectTrain: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  val summary = remember(allTrains) {
    val total = allTrains.size
    val running = allTrains.count { !it.isNotRunning && !it.isHalted }
    val halted = allTrains.count { !it.isNotRunning && it.isHalted }
    val notRunning = allTrains.count { it.isNotRunning }
    val delayed = allTrains.count { !it.isNotRunning && it.delayMinutes > 4 }
    val cancelled = allTrains.count {
      it.exceptionType == TrainExceptionType.CANCELLED || it.exceptionType == TrainExceptionType.PART_CANCELLED
    }
    val diverted = allTrains.count {
      it.exceptionType == TrainExceptionType.DIVERTED || it.exceptionType == TrainExceptionType.RESCHEDULED
    }
    val terminated = allTrains.count { it.exceptionType == TrainExceptionType.TERMINATED }
    val verifiedTrack = allTrains.count { it.isVerifiedTrack }
    val liveReported = allTrains.count { it.isStrictlyLive }
    val topAlerts = allTrains
      .filter { it.exceptionType != TrainExceptionType.NONE || it.delayMinutes >= 15 }
      .sortedWith(
        compareByDescending<LiveTrainTelemetry> { it.exceptionType.isSevere }
          .thenByDescending { it.exceptionType != TrainExceptionType.NONE }
          .thenByDescending { it.delayMinutes },
      )
      .take(6)
    NetworkSummaryStats(
      total = total,
      running = running,
      halted = halted,
      notRunning = notRunning,
      delayed = delayed,
      cancelled = cancelled,
      diverted = diverted,
      terminated = terminated,
      verifiedTrack = verifiedTrack,
      liveReported = liveReported,
      topAlerts = topAlerts,
    )
  }

  val verifiedFraction = if (summary.total > 0) {
    (summary.verifiedTrack.toFloat() / summary.total.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }
  val syncLabel = remember(lastSyncMillis) {
    if (lastSyncMillis <= 0L) {
      "Bundled IST schedule"
    } else {
      val ageSec = ((System.currentTimeMillis() - lastSyncMillis) / 1000L).coerceAtLeast(0L)
      when {
        ageSec < 60L -> "Synced ${ageSec}s ago"
        ageSec < 3600L -> "Synced ${ageSec / 60L}m ago"
        else -> "Synced ${ageSec / 3600L}h ago"
      }
    }
  }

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
        .verticalScroll(rememberScrollState())
        .testTag("network_updates_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Network Updates & Coverage", style = MaterialTheme.typography.titleLarge)
          Text(
            text = String.format(
              Locale.US,
              "IST %s · %,d trains · %,d stations",
              IstAtmosphere.formattedIstShort(),
              summary.total,
              stationCount,
            ),
            style = TelemetryNumericStyle,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Outlined.Close, contentDescription = "Close network updates")
        }
      }

      // Fleet KPI grid (2 rows x 3 cards)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NetworkMetricTile(
          label = "Running",
          value = String.format(Locale.US, "%,d", summary.running),
          accent = ext.statusOnTime,
          modifier = Modifier.weight(1f),
        )
        NetworkMetricTile(
          label = "Halted",
          value = String.format(Locale.US, "%,d", summary.halted),
          accent = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        NetworkMetricTile(
          label = "Not Run",
          value = String.format(Locale.US, "%,d", summary.notRunning),
          accent = ext.onSurfaceMuted,
          modifier = Modifier.weight(1f),
        )
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NetworkMetricTile(
          label = "Delayed",
          value = String.format(Locale.US, "%,d", summary.delayed),
          accent = ext.statusMinorDelay,
          modifier = Modifier.weight(1f),
        )
        NetworkMetricTile(
          label = "Cancelled",
          value = String.format(Locale.US, "%,d", summary.cancelled),
          accent = ext.statusDelayed,
          modifier = Modifier.weight(1f),
        )
        NetworkMetricTile(
          label = "Divert/Arr",
          value = String.format(Locale.US, "%,d", summary.diverted + summary.terminated),
          accent = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.weight(1f),
        )
      }

      // OSM-Verified Track Coverage Card
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.glassStroke),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("OSM-verified track coverage", style = MaterialTheme.typography.titleSmall)
            Text(
              text = String.format(
                Locale.US,
                "%.1f%% (%,d / %,d)",
                verifiedFraction * 100f,
                summary.verifiedTrack,
                summary.total,
              ),
              style = TelemetryNumericStyle,
              color = ext.statusOnTime,
            )
          }
          LinearProgressIndicator(
            progress = { verifiedFraction },
            modifier = Modifier
              .fillMaxWidth()
              .height(6.dp)
              .clip(RoundedCornerShape(3.dp)),
            color = ext.statusOnTime,
            trackColor = ext.surfaceSubtle,
          )
          Text(
            text = "Curated mainlines use OpenStreetMap track geometry; remaining services interpolate along station coordinates.",
            style = MaterialTheme.typography.bodySmall,
            color = ext.onSurfaceMuted,
          )
        }
      }

      // Data Sources & Sync Status
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.glassStroke),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text("Data feeds & sync health", style = MaterialTheme.typography.titleSmall)
          StatusDotRow(
            label = "Network status",
            value = if (isOnline) "Online · $syncLabel" else "Offline · Room DB cache",
            dotColor = if (isOnline) ext.statusOnTime else ext.statusMinorDelay,
          )
          StatusDotRow(
            label = "Live GPS feed",
            value = when {
              summary.liveReported > 0 -> "${summary.liveReported} provider-confirmed live"
              hasCustomApiEndpoint -> "HTTPS endpoint configured"
              else -> "Unconfigured (IST timetable active)"
            },
            dotColor = when {
              summary.liveReported > 0 -> ext.statusOnTime
              hasCustomApiEndpoint -> MaterialTheme.colorScheme.primary
              else -> ext.statusMinorDelay
            },
          )
          StatusDotRow(
            label = "Weather layer",
            value = if (isOnline) "Open-Meteo (5-min) · $weatherConditionLabel" else "Offline fallback",
            dotColor = if (isOnline) ext.statusOnTime else ext.onSurfaceMuted,
          )
          StatusDotRow(
            label = "Operating mode",
            value = dataSourceMode.label,
            dotColor = MaterialTheme.colorScheme.primary,
          )
          if (!lastTelemetryError.isNullOrBlank()) {
            Text(
              text = "Last sync note: $lastTelemetryError",
              style = MaterialTheme.typography.labelSmall,
              color = ext.statusMinorDelay,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (summary.topAlerts.isNotEmpty()) {
        HorizontalDivider(color = ext.glassStroke)
        Text("Active exceptions & major delays", style = MaterialTheme.typography.titleSmall)
        summary.topAlerts.forEach { tr ->
          Surface(
            onClick = {
              onDismiss()
              onSelectTrain(tr.trainNumber)
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "${tr.trainNumber} · ${tr.trainName}",
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = tr.exceptionSummary.ifBlank {
                    "${tr.originCode} → ${tr.destinationCode} · Next ${tr.nextStationCode}"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = ext.onSurfaceMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(Modifier.width(8.dp))
              if (tr.exceptionType != TrainExceptionType.NONE) {
                ExceptionSignalBadge(
                  label = tr.exceptionType.label,
                  isCritical = tr.exceptionType.isSevere,
                )
              } else {
                DelaySignalBadge(delayMinutes = tr.delayMinutes)
              }
            }
          }
        }
      }

      // Action buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = {
            onRefreshNow()
          },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("network_updates_refresh_button"),
        ) {
          Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Refresh")
        }
        OutlinedButton(
          onClick = {
            onDismiss()
            onOpenSettings()
          },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("network_updates_settings_button"),
        ) {
          Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Live API")
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = {
            onDismiss()
            onOpenFilter()
          },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("network_updates_filter_button"),
        ) {
          Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Filter fleet")
        }
        OutlinedButton(
          onClick = {
            onDismiss()
            onOpenAllTrains()
          },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("network_updates_directory_button"),
        ) {
          Icon(Icons.Outlined.Train, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("All trains")
        }
      }
      Spacer(Modifier.height(10.dp))
    }
  }
}

private data class NetworkSummaryStats(
  val total: Int,
  val running: Int,
  val halted: Int,
  val notRunning: Int,
  val delayed: Int,
  val cancelled: Int,
  val diverted: Int,
  val terminated: Int,
  val verifiedTrack: Int,
  val liveReported: Int,
  val topAlerts: List<LiveTrainTelemetry>,
)

@Composable
private fun NetworkMetricTile(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = ext.surfaceElevated,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = value,
        style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
        color = accent,
        maxLines = 1,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = ext.onSurfaceMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun StatusDotRow(
  label: String,
  value: String,
  dotColor: Color,
) {
  val ext = LocalRailRadarColors.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier = Modifier
          .size(7.dp)
          .clip(CircleShape)
          .background(dotColor),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = ext.onSurfaceMuted,
      )
    }
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(start = 8.dp),
    )
  }
}

