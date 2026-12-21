package com.railradar.android.feature.passport

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TelemetryHeroStyle
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.core.share.ShareCardExporter
import com.railradar.android.domain.model.TrainExceptionType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val DistanceBadges = listOf(
  100 to "100 km Commuter",
  500 to "500 km Corridor Explorer",
  1500 to "1,500 km Trunk Voyager",
  5000 to "5,000 km Bharat Railfan",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassportScreen(
  viewModel: JourneyLogViewModel,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val ext = LocalRailRadarColors.current
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val coroutineScope = rememberCoroutineScope()
  val dateFormatter = remember {
    SimpleDateFormat("dd MMM · HH:mm", Locale.US).apply {
      timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }
  }

  DisposableEffect(lifecycleOwner, viewModel) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> viewModel.setGpsTrackingActive(true)
        Lifecycle.Event.ON_STOP -> viewModel.setGpsTrackingActive(false)
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
      viewModel.setGpsTrackingActive(true)
    }
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      viewModel.setGpsTrackingActive(false)
    }
  }

  var showTripPicker by remember { mutableStateOf(false) }
  var showManualLogDialog by remember { mutableStateOf(false) }
  var showAlarmPicker by remember { mutableStateOf(false) }

  val locationLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { grants ->
    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    viewModel.onLocationPermissionResult(granted)
  }

  val notificationLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      showAlarmPicker = true
    } else {
      viewModel.onNotificationPermissionDenied()
    }
  }

  LaunchedEffect(state.feedbackMessage) {
    if (state.feedbackMessage != null) {
      kotlinx.coroutines.delay(3200L)
      viewModel.dismissFeedback()
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface),
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "header") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Rail Passport & Telemetry",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "GPS-verified logbook, Zone & Rake badges, Shareable Year by Rail & alarms",
            style = MaterialTheme.typography.bodySmall,
            color = ext.onSurfaceMuted,
          )
        }
      }

      item(key = "gps_speedometer") {
        val gps = state.gpsTelemetry
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("gps_speedometer_card"),
          shape = MaterialTheme.shapes.medium,
          color = ext.surfaceElevated,
          border = BorderStroke(1.dp, ext.glassStroke),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text("ON-BOARD SPEEDOMETER", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
                Text(
                  text = "${gps.speedKmh} km/h",
                  style = TelemetryHeroStyle,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (gps.isTracking) ext.statusOnTime.copy(alpha = 0.14f) else ext.surfaceSubtle,
              ) {
                Text(
                  text = gps.sourceLabel,
                  style = TelemetryNumericStyle,
                  color = if (gps.isTracking) ext.statusOnTime else ext.onSurfaceMuted,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Text("NEAREST STATION", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
                Text(
                  text = gps.nearestStationCode?.let { code ->
                    val km = gps.nearestStationDistanceKm?.let { String.format(Locale.US, "%.1f km", it) } ?: ""
                    "$code $km"
                  } ?: "Searching...",
                  style = TelemetryNumericStyle,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              Column(horizontalAlignment = Alignment.End) {
                Text("CELL RADIO", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
                Text(
                  text = gps.cellTowerSummary,
                  style = MaterialTheme.typography.bodySmall,
                  color = ext.onSurfaceMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            if (gps.mccMncLacCid.isNotBlank()) {
              Text(
                text = gps.mccMncLacCid,
                style = TelemetryNumericStyle,
                color = MaterialTheme.colorScheme.primary,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (!gps.hasPermission) {
                Button(
                  onClick = {
                    locationLauncher.launch(
                      arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                      ),
                    )
                  },
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("enable_gps_button"),
                ) {
                  Icon(Icons.Outlined.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Enable GPS lock")
                }
              } else {
                Button(
                  onClick = { showTripPicker = true },
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("verify_gps_button"),
                ) {
                  Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Verify via GPS")
                }
              }

              OutlinedButton(
                onClick = {
                  val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                      PackageManager.PERMISSION_GRANTED
                  } else {
                    true
                  }
                  if (notifGranted) {
                    showAlarmPicker = true
                  } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  }
                },
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("quick_alarm_button"),
              ) {
                Icon(Icons.Outlined.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Quick alarm")
              }
            }
          }
        }
      }

      item(key = "passport_summary") {
        val unlockedZones = state.zoneBadges.count { it.unlocked }
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.medium,
          color = ext.surfaceElevated,
          border = BorderStroke(1.dp, ext.glassStroke),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Text("DISTANCE LOGGED", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
                Text("${state.totalDistanceKm} km", style = TelemetryHeroStyle, color = MaterialTheme.colorScheme.onSurface)
              }
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("ZONES", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
                Text("$unlockedZones/${state.zoneBadges.size}", style = TelemetryHeroStyle, color = MaterialTheme.colorScheme.primary)
              }
              Column(horizontalAlignment = Alignment.End) {
                Text("SPOTTED", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
                Text("${state.spottedStations.size}", style = TelemetryHeroStyle, color = ext.statusOnTime)
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  val journeysSnap = state.journeys
                  val stationsSnap = state.stations
                  val totalZones = state.zoneBadges.size
                  coroutineScope.launch(Dispatchers.IO) {
                    ShareCardExporter.shareYearByRailPoster(
                      context = context,
                      journeys = journeysSnap,
                      stations = stationsSnap,
                      zonesUnlocked = unlockedZones,
                      zonesTotal = totalZones,
                    )
                  }
                },
                modifier = Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .testTag("share_year_by_rail_button"),
              ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Share Year by Rail", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = { showManualLogDialog = true },
                modifier = Modifier
                  .heightIn(min = 48.dp)
                  .testTag("log_past_ride_button"),
              ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(4.dp))
                Text("Log ride")
              }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              DistanceBadges.forEach { (threshold, title) ->
                val progress = (state.totalDistanceKm.toFloat() / threshold.toFloat()).coerceIn(0f, 1f)
                val unlocked = state.totalDistanceKm >= threshold
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = title,
                      style = MaterialTheme.typography.labelLarge,
                      color = if (unlocked) ext.statusOnTime else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = if (unlocked) "Unlocked" else "${state.totalDistanceKm} / $threshold km",
                      style = TelemetryNumericStyle,
                      color = if (unlocked) ext.statusOnTime else ext.onSurfaceMuted,
                    )
                  }
                  LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(6.dp)
                      .clip(RoundedCornerShape(3.dp)),
                    color = if (unlocked) ext.statusOnTime else MaterialTheme.colorScheme.primary,
                    trackColor = ext.surfaceSubtle,
                  )
                }
              }
            }
          }
        }
      }

      item(key = "zone_badges") {
        val unlockedCount = state.zoneBadges.count { it.unlocked }
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("zone_badges_card"),
          shape = MaterialTheme.shapes.medium,
          color = ext.surfaceElevated,
          border = BorderStroke(1.dp, ext.glassStroke),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Indian Railways Zone Badges", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "$unlockedCount / ${state.zoneBadges.size}",
                style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
              )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(state.zoneBadges, key = { it.zoneCode }) { badge ->
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (badge.unlocked) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else ext.surfaceSubtle,
                  border = BorderStroke(
                    1.dp,
                    if (badge.unlocked) MaterialTheme.colorScheme.primary else ext.glassStroke,
                  ),
                ) {
                  Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(
                      text = badge.zoneCode,
                      style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                      color = if (badge.unlocked) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
                    )
                    Text(
                      text = if (badge.unlocked) "${badge.ridesCount} ride${if (badge.ridesCount == 1) "" else "s"}" else badge.zoneName.split(" ").first(),
                      style = MaterialTheme.typography.labelSmall,
                      color = if (badge.unlocked) MaterialTheme.colorScheme.onSurface else ext.onSurfaceMuted,
                    )
                  }
                }
              }
            }
          }
        }
      }

      item(key = "rake_badges") {
        val unlockedCount = state.rakeBadges.count { it.second }
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("rake_badges_card"),
          shape = MaterialTheme.shapes.medium,
          color = ext.surfaceElevated,
          border = BorderStroke(1.dp, ext.glassStroke),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Iconic Rake Collector", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "$unlockedCount / ${state.rakeBadges.size}",
                style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                color = ext.statusOnTime,
              )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(state.rakeBadges, key = { it.first }) { (label, unlocked) ->
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (unlocked) ext.statusOnTime.copy(alpha = 0.16f) else ext.surfaceSubtle,
                  border = BorderStroke(1.dp, if (unlocked) ext.statusOnTime else ext.glassStroke),
                ) {
                  Text(
                    text = if (unlocked) "✓ $label" else label,
                    style = MaterialTheme.typography.labelMedium.copy(
                      fontWeight = if (unlocked) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = if (unlocked) ext.statusOnTime else ext.onSurfaceMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  )
                }
              }
            }
          }
        }
      }

      item(key = "alarms_header") {
        Text(
          text = "Offline wake-up alarms (${state.alarms.size})",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      if (state.alarms.isEmpty()) {
        item(key = "alarms_empty") {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Text(
              text = "No destination wake-up alarms scheduled. Open any train on Radar or tap Quick alarm above.",
              style = MaterialTheme.typography.bodySmall,
              color = ext.onSurfaceMuted,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      } else {
        items(state.alarms, key = { "alarm_${it.id}" }) { alarm ->
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                StationCodeChip(code = alarm.targetStationCode, highlighted = alarm.isActive)
                Column {
                  Text(
                    text = "${alarm.trainNumber} · ${alarm.targetStationName}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${alarm.leadMinutes} min prior · ${(alarm.geofenceRadiusMeters / 1000f).toInt()} km geofence",
                    style = TelemetryNumericStyle,
                    color = ext.onSurfaceMuted,
                  )
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                  checked = alarm.isActive,
                  onCheckedChange = { viewModel.toggleAlarm(alarm) },
                )
                IconButton(onClick = { viewModel.deleteAlarm(alarm.id, alarm.targetStationCode) }) {
                  Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete alarm",
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }
          }
        }
      }

      item(key = "journeys_header") {
        Text(
          text = "Journey logbook (${state.journeys.size})",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      if (state.journeys.isEmpty()) {
        item(key = "journeys_empty") {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Text(
              text = "Your journey logbook is empty. Tap Log ride, Verify via GPS, or log a train from Radar Inspector.",
              style = MaterialTheme.typography.bodySmall,
              color = ext.onSurfaceMuted,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
      } else {
        items(state.journeys, key = { "journey_${it.id}" }) { entry ->
          val dateStr = remember(entry.loggedAtMillis, entry.journeyDateLabel) {
            val formatted = dateFormatter.format(Date(entry.loggedAtMillis))
            if (entry.journeyDateLabel.isNotBlank()) "${entry.journeyDateLabel} · Logged $formatted" else formatted
          }
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = entry.trainNumber,
                    style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text("${entry.fromCode} -> ${entry.toCode}", style = TelemetryNumericStyle)
                  if (entry.zoneCode.isNotBlank()) {
                    Text(
                      text = entry.zoneCode,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                  if (entry.isGpsVerified) {
                    Text(
                      text = "GPS VERIFIED",
                      style = MaterialTheme.typography.labelSmall,
                      color = ext.statusOnTime,
                      modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(ext.statusOnTime.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                }
                Text(
                  text = entry.trainName,
                  style = MaterialTheme.typography.bodyMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = if (entry.cellTowerSummary.isNotBlank()) {
                    "$dateStr · ${entry.cellTowerSummary}"
                  } else {
                    dateStr
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = ext.onSurfaceMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Text(
                text = "${entry.distanceKm} km",
                style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }

    state.feedbackMessage?.let { msg ->
      Snackbar(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(16.dp),
      ) {
        Text(msg)
      }
    }
  }

  if (showManualLogDialog) {
    var trainNo by remember { mutableStateOf("") }
    var fromCode by remember { mutableStateOf("NDLS") }
    var toCode by remember { mutableStateOf("MMCT") }
    var dateLabel by remember {
      mutableStateOf(
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }.format(Date()),
      )
    }
    AlertDialog(
      onDismissRequest = { showManualLogDialog = false },
      title = { Text("Log Past Ride") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = trainNo,
            onValueChange = { trainNo = it },
            label = { Text("Train number (e.g. 12951)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("manual_log_train"),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = fromCode,
              onValueChange = { fromCode = it.uppercase(Locale.US) },
              label = { Text("From") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("manual_log_from"),
            )
            OutlinedTextField(
              value = toCode,
              onValueChange = { toCode = it.uppercase(Locale.US) },
              label = { Text("To") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("manual_log_to"),
            )
          }
          OutlinedTextField(
            value = dateLabel,
            onValueChange = { dateLabel = it },
            label = { Text("Journey date") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("manual_log_date"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.logManualJourney(trainNo, fromCode, toCode, dateLabel)
            showManualLogDialog = false
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("manual_log_confirm"),
        ) {
          Text("Save ride")
        }
      },
      dismissButton = {
        TextButton(onClick = { showManualLogDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }

  if (showTripPicker) {
    val runnableTrains = remember(state.activeTrains) {
      state.activeTrains.filter { !it.isNotRunning && it.exceptionType != TrainExceptionType.TERMINATED }
    }
    ModalBottomSheet(
      onDismissRequest = { showTripPicker = false },
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text("Select boarded train to GPS-verify", style = MaterialTheme.typography.titleLarge)
        Text(
          text = "Requires active GPS lock (<= 50 m accuracy) within 3 km of nearest station.",
          style = MaterialTheme.typography.bodySmall,
          color = ext.onSurfaceMuted,
        )
        LazyColumn(
          modifier = Modifier.heightIn(max = 360.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(runnableTrains, key = { it.trainNumber }) { train ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ext.surfaceElevated)
                .clickable {
                  showTripPicker = false
                  viewModel.verifyNearestStationAndLogTrip(
                    trainNumber = train.trainNumber,
                    destStationCode = train.destinationCode.ifBlank { train.nextStationCode },
                  )
                }
                .padding(12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${train.trainNumber} · ${train.trainName}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${train.originCode} -> ${train.destinationCode}", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
              }
              Text("Log", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }
    }
  }

  if (showAlarmPicker) {
    val runnableTrains = remember(state.activeTrains) {
      state.activeTrains.filter { !it.isNotRunning && it.exceptionType != TrainExceptionType.TERMINATED }
    }
    ModalBottomSheet(
      onDismissRequest = { showAlarmPicker = false },
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text("Schedule ETA + 10 km geofence alarm", style = MaterialTheme.typography.titleLarge)
        LazyColumn(
          modifier = Modifier.heightIn(max = 360.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(runnableTrains, key = { "qa_${it.trainNumber}" }) { train ->
            val targetCode = train.nextStationCode
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ext.surfaceElevated)
                .clickable {
                  showAlarmPicker = false
                  viewModel.createQuickAlarm(train.trainNumber, targetCode, 15)
                }
                .padding(12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${train.trainNumber} · ${train.trainName}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Next halt: $targetCode · 15 min lead", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
              }
              StationCodeChip(code = targetCode, highlighted = true)
            }
          }
        }
      }
    }
  }
}
