package com.railradar.android.feature.radar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Check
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.NearMeSummary
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.TrainExceptionType
import java.util.Locale

@Composable
fun RadarBrandEmblem(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.size(26.dp)) {
    drawCircle(color = Color(0xFF1D4ED8))
    val w = size.width
    val h = size.height
    val nose = Path().apply {
      moveTo(w * 0.22f, h * 0.72f)
      lineTo(w * 0.44f, h * 0.26f)
      lineTo(w * 0.84f, h * 0.26f)
      lineTo(w * 0.72f, h * 0.72f)
      close()
    }
    drawPath(nose, color = Color(0xFFF1F5F9))
    drawRoundRect(
      color = Color(0xFF0F172A),
      topLeft = Offset(w * 0.42f, h * 0.34f),
      size = Size(w * 0.30f, h * 0.14f),
      cornerRadius = CornerRadius(3f, 3f),
    )
    drawLine(
      color = Color(0xFFF59E0B),
      start = Offset(w * 0.26f, h * 0.62f),
      end = Offset(w * 0.70f, h * 0.62f),
      strokeWidth = 2.5f,
    )
  }
}

@Composable
fun IndiaByRailHeroCard(
  onExploreClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onExploreClick,
    shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, Color(0x30FFFFFF)),
    modifier = modifier
      .fillMaxWidth()
      .height(142.dp)
      .testTag("india_by_rail_hero_card"),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
          brush = Brush.linearGradient(
            colors = listOf(Color(0xFF0B224B), Color(0xFF1D3E78), Color(0xFF78350F)),
            start = Offset(0f, 0f),
            end = Offset(w, h * 0.85f),
          ),
        )

        // Twilight horizon glow + crescent moon
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(Color(0x55F59E0B), Color.Transparent),
            center = Offset(w * 0.48f, h * 0.52f),
            radius = w * 0.45f,
          ),
        )
        drawCircle(color = Color(0xFFFEF3C7), radius = 12f, center = Offset(w * 0.82f, h * 0.22f))
        drawCircle(color = Color(0xFF283E69), radius = 10f, center = Offset(w * 0.835f, h * 0.205f))

        // Iconic landmark silhouettes (Qutub, Red Fort/Taj Dome, India Gate, Howrah truss)
        val silhouette = Color(0xFF172546)
        val litWindow = Color(0xFFF59E0B)
        // Left tower (Qutub Minar)
        drawRect(silhouette, Offset(w * 0.08f, h * 0.24f), Size(w * 0.032f, h * 0.44f))
        drawRect(silhouette, Offset(w * 0.14f, h * 0.34f), Size(w * 0.04f, h * 0.34f))
        // Taj dome + minarets
        drawCircle(Color(0xFFCBD5E1).copy(alpha = 0.72f), radius = h * 0.16f, center = Offset(w * 0.31f, h * 0.40f))
        drawRect(Color(0xFF94A3B8).copy(alpha = 0.65f), Offset(w * 0.24f, h * 0.42f), Size(w * 0.14f, h * 0.24f))
        drawRect(Color(0xFFCBD5E1).copy(alpha = 0.65f), Offset(w * 0.21f, h * 0.28f), Size(w * 0.015f, h * 0.36f))
        drawRect(Color(0xFFCBD5E1).copy(alpha = 0.65f), Offset(w * 0.39f, h * 0.28f), Size(w * 0.015f, h * 0.36f))
        // Gateway / India Gate
        drawRect(Color(0xFFD97706).copy(alpha = 0.82f), Offset(w * 0.45f, h * 0.35f), Size(w * 0.11f, h * 0.28f))
        drawRect(Color(0xFF0F172A), Offset(w * 0.49f, h * 0.46f), Size(w * 0.03f, h * 0.17f))
        // Howrah cantilever truss on right
        drawLine(Color(0xFF64748B), Offset(w * 0.65f, h * 0.54f), Offset(w * 0.78f, h * 0.26f), strokeWidth = 4f)
        drawLine(Color(0xFF64748B), Offset(w * 0.78f, h * 0.26f), Offset(w * 0.94f, h * 0.54f), strokeWidth = 4f)

        // Elevated viaduct + lit Vande Bharat train speeding across foreground
        drawRect(Color(0xFF0F172A), Offset(0f, h * 0.62f), Size(w, h * 0.38f))
        val trainBody = Path().apply {
          moveTo(w * 0.10f, h * 0.68f)
          lineTo(w * 0.18f, h * 0.50f)
          lineTo(w * 0.98f, h * 0.44f)
          lineTo(w * 0.98f, h * 0.68f)
          close()
        }
        drawPath(trainBody, color = Color(0xFFE2E8F0))
        drawRect(Color(0xFF2563EB), Offset(w * 0.16f, h * 0.61f), Size(w * 0.82f, h * 0.055f))
        for (i in 0..8) {
          drawRoundRect(
            color = litWindow,
            topLeft = Offset(w * (0.24f + i * 0.075f), h * 0.535f),
            size = Size(w * 0.045f, h * 0.042f),
            cornerRadius = CornerRadius(3f, 3f),
          )
        }
        // Bottom readability scrim
        drawRect(
          brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0xCC09101E)),
            startY = h * 0.42f,
            endY = h,
          ),
        )
      }

      Row(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "India by rail",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
          )
          Text(
            text = "Seven iconic landmarks",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCBD5E1),
          )
        }
        Surface(
          onClick = onExploreClick,
          shape = CircleShape,
          color = Color.White,
          modifier = Modifier
            .heightIn(min = 36.dp)
            .testTag("explore_hero_cta"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Explore",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = Color(0xFF0F172A),
            )
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
              contentDescription = null,
              tint = Color(0xFF0F172A),
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarFilterBottomSheet(
  selectedFilter: RadarFilter,
  allTrains: List<LiveTrainTelemetry>,
  onSelectFilter: (RadarFilter) -> Unit,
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
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("Filter live trains", style = MaterialTheme.typography.titleLarge)
      RadarFilter.entries.forEach { filter ->
        val count = when (filter) {
          RadarFilter.ALL -> allTrains.size
          RadarFilter.VANDE_BHARAT -> allTrains.count { it.rakeType == RakeType.VANDE_BHARAT }
          RadarFilter.RAJDHANI_SHATABDI -> allTrains.count {
            it.rakeType == RakeType.RAJDHANI_LHB || it.rakeType == RakeType.SHATABDI_LHB
          }
          RadarFilter.EXPRESS -> allTrains.count {
            it.rakeType == RakeType.EXPRESS_LHB || it.rakeType == RakeType.EXPRESS_ICF
          }
          RadarFilter.DELAYED -> allTrains.count { it.delayMinutes > 4 }
          RadarFilter.EXCEPTIONS -> allTrains.count { it.exceptionType != TrainExceptionType.NONE }
          RadarFilter.FASTEST_NOW -> allTrains.size.coerceAtMost(15)
        }
        val active = selectedFilter == filter
        Surface(
          onClick = {
            onSelectFilter(filter)
            onDismiss()
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("filter_option_${filter.name.lowercase()}"),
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
      Text("Map layers & telemetry settings", style = MaterialTheme.typography.titleLarge)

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

@Composable
fun OsmCreditsDialog(onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Map Data & Attribution") },
    text = {
      Text(
        "Vector tiles and railway geometry powered by OpenStreetMap contributors and OpenFreeMap. Elevation relief DEM tiles provided by AWS Terrain Tiles (Mapzen/Terrarium). 3D rolling stock and telemetry models rendered offline on device.",
      )
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}
