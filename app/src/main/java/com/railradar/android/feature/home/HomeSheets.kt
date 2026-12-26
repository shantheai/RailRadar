package com.railradar.android.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.RailRadarColors
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.CoachPosition
import com.railradar.android.domain.model.NtesExceptionCategory
import com.railradar.android.domain.model.NtesExceptionInfo
import com.railradar.android.domain.model.NtesExceptionSummary
import com.railradar.android.domain.model.NtesRunStatus
import com.railradar.android.domain.model.NtesStationBoard
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrainsBetweenResultsSheet(
  routeLabel: String,
  isLoading: Boolean,
  results: List<HomeBetweenResult>,
  error: String?,
  onRetry: () -> Unit,
  onSelectTrain: (String) -> Unit,
  onTrackInRadar: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var sortMode by remember { mutableStateOf(BetweenSortMode.DEFAULT) }
  val displayedResults = remember(results, sortMode) { sortBetweenResults(results, sortMode) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 600.dp)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = "Trains: $routeLabel",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          )
          Text(
            text = "Live from official NTES (CRIS)",
            style = MaterialTheme.typography.labelSmall,
            color = TransitCobalt,
          )
        }
        IconButton(onClick = onRetry) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Refresh trains")
        }
      }

      when {
        isLoading -> {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 40.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
              CircularProgressIndicator(color = TransitCobalt)
              Text("Querying official NTES…", style = MaterialTheme.typography.bodySmall, color = ext.onSurfaceMuted)
            }
          }
        }
        results.isEmpty() -> {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = error ?: "No direct trains returned for this route.",
                style = MaterialTheme.typography.bodyMedium,
              )
              OutlinedButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Retry NTES")
              }
            }
          }
        }
        else -> {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(BetweenSortMode.entries, key = { it.name }) { mode ->
              TactileFilterPill(
                label = mode.label,
                selected = sortMode == mode,
                onClick = { sortMode = mode },
                modifier = Modifier.testTag("between_sort_${mode.name.lowercase(Locale.US)}"),
              )
            }
          }
          LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            itemsIndexed(displayedResults, key = { idx, it -> "${idx}_${it.row.trainNumber}_${it.row.departureLabel}_${it.matchedViaLabel.orEmpty()}" }) { _, item ->
              val row = item.row
              Surface(
                onClick = { onSelectTrain(row.trainNumber) },
                shape = RoundedCornerShape(14.dp),
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.glassStroke),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = TransitCobaltContainer) {
                      Text(
                        text = row.trainNumber,
                        style = TelemetryNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = Color(0xFF93C5FD),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                      )
                    }
                    Text(
                      text = row.trainName.ifBlank { "Indian Railways train" },
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    if (row.trainType.isNotBlank()) {
                      Text(row.trainType, style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
                    }
                  }
                  Text(
                    text = "${row.sourceCode.ifBlank { "—" }} → ${row.destinationCode.ifBlank { "—" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.onSurfaceMuted,
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = "Dep ${row.departureLabel.ifBlank { "—" }} · Arr ${row.arrivalLabel.ifBlank { "—" }}" +
                        if (row.travelTimeLabel.isNotBlank()) " · ${row.travelTimeLabel}" else "",
                      style = TelemetryNumericStyle.copy(fontSize = 13.sp),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    IconButton(onClick = { onTrackInRadar(row.trainNumber) }) {
                      Icon(
                        imageVector = Icons.Outlined.ViewInAr,
                        contentDescription = "Track in 3D Radar",
                        tint = TransitCobalt,
                      )
                    }
                  }
                  item.matchedViaLabel?.let { via ->
                    Text(via, style = MaterialTheme.typography.labelSmall, color = TransitCobalt)
                  }
                }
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
internal fun LiveNtesStatusSheet(
  trainNumber: String,
  isLoading: Boolean,
  status: NtesRunStatus?,
  exceptionInfo: NtesExceptionInfo?,
  error: String?,
  onRefresh: () -> Unit,
  onTrackInRadar: () -> Unit,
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
        .heightIn(max = 620.dp)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (status != null && status.trainName.isNotBlank()) {
              "$trainNumber · ${status.trainName}"
            } else {
              "Live Status · $trainNumber"
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "Official NTES (CRIS) live running status",
            style = MaterialTheme.typography.labelSmall,
            color = TransitCobalt,
          )
        }
        IconButton(onClick = onRefresh) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Refresh live status")
        }
      }

      when {
        isLoading -> {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 36.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
              CircularProgressIndicator(color = TransitCobalt)
              Text("Fetching live status from NTES…", style = MaterialTheme.typography.bodySmall, color = ext.onSurfaceMuted)
            }
          }
        }
        status != null -> {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = status.positionSentence.ifBlank {
                  status.positionDetail.ifBlank {
                    if (status.hasReachedDestination) "Reached ${status.destinationName.ifBlank { status.destinationCode }}" else "Run status received"
                  }
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                val delay = status.delayMinutes
                val delayLabel = when {
                  delay == null -> "Delay unknown"
                  delay <= 0 -> "On time"
                  else -> "+$delay min late"
                }
                Text(
                  text = delayLabel,
                  style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                  color = when {
                    delay == null -> ext.onSurfaceMuted
                    delay <= 5 -> ext.statusOnTime
                    delay <= 30 -> ext.statusMinorDelay
                    else -> ext.statusDelayed
                  },
                )
                if (status.lastUpdateLabel.isNotBlank()) {
                  Text(
                    text = "Updated ${status.lastUpdateLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.onSurfaceMuted,
                  )
                }
              }
              status.progressRatio?.let { ratio ->
                LinearProgressIndicator(
                  progress = { ratio },
                  color = TransitCobalt,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                )
                Text(
                  text = "${status.distanceCoveredKm ?: 0} of ${status.totalDistanceKm ?: 0} km covered · Next: ${status.nextStopName.ifBlank { status.nextStopCode }}",
                  style = MaterialTheme.typography.labelSmall,
                  color = ext.onSurfaceMuted,
                )
              }
              if (exceptionInfo?.hasExceptions == true) {
                Text(
                  text = "Alert: ${exceptionInfo.message}",
                  style = MaterialTheme.typography.bodySmall,
                  color = ext.statusDelayed,
                )
              }
              Button(
                onClick = onTrackInRadar,
                colors = ButtonDefaults.buttonColors(containerColor = TransitCobalt, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("home_live_status_open_radar"),
              ) {
                Icon(Icons.Outlined.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Follow on 3D Radar")
              }
            }
          }

          if (status.stops.isNotEmpty()) {
            Text("Stops (${status.stops.size})", style = MaterialTheme.typography.titleSmall)
            LazyColumn(
              modifier = Modifier.fillMaxWidth(),
              contentPadding = PaddingValues(bottom = 24.dp),
            ) {
              itemsIndexed(status.stops, key = { idx, it -> "${idx}_${it.stopNumber}_${it.stationCode}" }) { _, stop ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (stop.hasDeparted || stop.hasArrived) ext.statusOnTime.copy(alpha = 0.16f) else ext.surfaceSubtle,
                  ) {
                    Text(
                      text = stop.stationCode,
                      style = TelemetryNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                      color = if (stop.hasDeparted || stop.hasArrived) ext.statusOnTime else ext.onSurfaceMuted,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = stop.stationName.ifBlank { stop.stationCode },
                      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "PF ${stop.platformNumber.ifBlank { "—" }} · ${stop.distanceKm ?: 0} km",
                      style = MaterialTheme.typography.labelSmall,
                      color = ext.onSurfaceMuted,
                    )
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    val eta = stop.expectedDepartureLabel.ifBlank { stop.expectedArrivalLabel }
                    val sch = stop.scheduledDepartureTime ?: stop.scheduledArrivalTime ?: "—"
                    Text(
                      text = eta.ifBlank { sch },
                      style = TelemetryNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    val d = stop.departureDelayMinutes ?: stop.arrivalDelayMinutes
                    if (d != null && d > 0) {
                      Text(
                        text = "+$d min",
                        style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                        color = if (d > 30) ext.statusDelayed else ext.statusMinorDelay,
                      )
                    }
                  }
                }
                HorizontalDivider(color = ext.glassStroke)
              }
            }
          }
        }
        else -> {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(error ?: "Unable to retrieve live NTES status.", style = MaterialTheme.typography.bodyMedium)
              OutlinedButton(onClick = onRefresh, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Try Again")
              }
            }
          }
          Spacer(Modifier.height(16.dp))
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrainExceptionsSheet(
  summary: NtesExceptionSummary?,
  selectedCategory: NtesExceptionCategory,
  isLoading: Boolean,
  error: String?,
  checkTrainNo: String,
  checkLoading: Boolean,
  checkResult: NtesExceptionInfo?,
  checkError: String?,
  onSelectCategory: (NtesExceptionCategory) -> Unit,
  onRefreshHubs: () -> Unit,
  onCheckTrainChanged: (String) -> Unit,
  onCheckTrainSubmit: () -> Unit,
  onInspectTrain: (String) -> Unit,
  onOpenOfficialNtes: () -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val filtered = summary?.entries.orEmpty().filter { it.category == selectedCategory }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 640.dp)
        .padding(horizontal = 16.dp)
        .imePadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Train Exception Info", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
          Text(
            text = if (summary != null) {
              "Live NTES scan: ${summary.scannedStations.joinToString(", ")}"
            } else {
              "Live NTES cancellation, diversion & reschedule alerts"
            },
            style = MaterialTheme.typography.labelSmall,
            color = ext.onSurfaceMuted,
          )
        }
        IconButton(onClick = onRefreshHubs) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Refresh exception scan")
        }
      }

      // Single-train live NTES exception check
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = checkTrainNo,
          onValueChange = onCheckTrainChanged,
          label = { Text("Check 5-digit train no.") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = onCheckTrainSubmit,
          enabled = !checkLoading,
          colors = ButtonDefaults.buttonColors(containerColor = TransitCobalt, contentColor = Color.White),
          modifier = Modifier.heightIn(min = 52.dp),
        ) {
          Text(if (checkLoading) "…" else "Check")
        }
      }

      checkError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ext.statusDelayed) }
      checkResult?.let { info ->
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          color = if (info.hasExceptions) ext.statusDelayed.copy(alpha = 0.12f) else ext.statusOnTime.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, if (info.hasExceptions) ext.statusDelayed.copy(alpha = 0.4f) else ext.statusOnTime.copy(alpha = 0.35f)),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "${info.trainNumber.ifBlank { checkTrainNo }} · ${info.trainName.ifBlank { "NTES Check" }}",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
              text = info.message.ifBlank { "No exceptional details reported by NTES." },
              style = MaterialTheme.typography.bodySmall,
              color = if (info.hasExceptions) ext.statusDelayed else ext.statusOnTime,
            )
          }
        }
      }

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(NtesExceptionCategory.entries, key = { it.name }) { cat ->
          val count = when (cat) {
            NtesExceptionCategory.CANCELLED -> summary?.cancelledCount ?: 0
            NtesExceptionCategory.DIVERTED -> summary?.divertedCount ?: 0
            NtesExceptionCategory.RESCHEDULED -> summary?.rescheduledCount ?: 0
            NtesExceptionCategory.PART_CANCEL -> summary?.partCancelCount ?: 0
          }
          TactileFilterPill(
            label = "${cat.label} ($count)",
            selected = selectedCategory == cat,
            onClick = { onSelectCategory(cat) },
          )
        }
      }

      when {
        isLoading && summary == null -> {
          Box(modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = TransitCobalt)
          }
        }
        filtered.isEmpty() -> {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = error ?: "No ${selectedCategory.label.lowercase(Locale.US)} trains flagged in the scanned NTES hub boards.",
                style = MaterialTheme.typography.bodySmall,
              )
              Text(
                text = "NTES does not expose an unauthenticated pan-India bulk exception list API. Use the check box above for any specific train, or open the official NTES portal for the full nationwide list.",
                style = MaterialTheme.typography.labelSmall,
                color = ext.onSurfaceMuted,
              )
            }
          }
        }
        else -> {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            itemsIndexed(filtered, key = { idx, it -> "${idx}_${it.trainNumber}_${it.category.name}" }) { _, entry ->
              Surface(
                onClick = { onInspectTrain(entry.trainNumber) },
                shape = RoundedCornerShape(12.dp),
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.glassStroke),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                      text = entry.trainNumber,
                      style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                      color = ext.statusDelayed,
                    )
                    Text(
                      text = entry.trainName,
                      style = MaterialTheme.typography.bodyMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                  }
                  if (entry.routeLabel.isNotBlank()) {
                    Text(entry.routeLabel, style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
                  }
                  Text(entry.detail, style = MaterialTheme.typography.bodySmall, color = ext.onSurfaceMuted)
                }
              }
            }
          }
        }
      }

      OutlinedButton(
        onClick = onOpenOfficialNtes,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp),
      ) {
        Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Open Official NTES Exceptions Portal")
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AvgDelaySheet(
  stationCode: String,
  isLoading: Boolean,
  board: NtesStationBoard?,
  error: String?,
  onRefresh: () -> Unit,
  onSelectStation: (String) -> Unit,
  onInspectTrain: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val hubs = listOf("NDLS", "HWH", "CSMT", "MAS", "SBC", "PNBE", "BCT")
  val delays = board?.rows.orEmpty().map { maxOf(it.arrivalDelayMinutes ?: 0, it.departureDelayMinutes ?: 0) }
  val avgDelay = if (delays.isNotEmpty()) delays.average().roundToInt() else 0
  val onTimePct = if (delays.isNotEmpty()) (delays.count { it <= 5 } * 100 / delays.size) else 0
  val maxDelay = delays.maxOrNull() ?: 0

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 600.dp)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text("Live Avg Delay · $stationCode", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
          Text("Calculated from live NTES 4-hour station board", style = MaterialTheme.typography.labelSmall, color = TransitCobalt)
        }
        IconButton(onClick = onRefresh) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Refresh delays")
        }
      }

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(hubs, key = { it }) { code ->
          TactileFilterPill(
            label = code,
            selected = stationCode == code,
            onClick = { onSelectStation(code) },
          )
        }
      }

      when {
        isLoading -> {
          Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = TransitCobalt)
          }
        }
        board == null -> {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Text(
              text = error ?: "Unable to fetch live NTES delay data right now.",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
        else -> {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DelayKpiCard("Avg Delay", "+$avgDelay min", if (avgDelay > 20) ext.statusDelayed else ext.statusMinorDelay, Modifier.weight(1f))
            DelayKpiCard("On Time", "$onTimePct%", ext.statusOnTime, Modifier.weight(1f))
            DelayKpiCard("Max Delay", "+$maxDelay min", if (maxDelay > 45) ext.statusDelayed else TransitCobalt, Modifier.weight(1f))
          }

          val topDelayed = board.rows.sortedByDescending { maxOf(it.arrivalDelayMinutes ?: 0, it.departureDelayMinutes ?: 0) }.take(12)
          LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            itemsIndexed(topDelayed, key = { idx, it -> "${idx}_${it.trainNumber}_${it.scheduledArrivalLabel}_${it.scheduledDepartureLabel}" }) { _, row ->
              val d = maxOf(row.arrivalDelayMinutes ?: 0, row.departureDelayMinutes ?: 0)
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onInspectTrain(row.trainNumber) }
                  .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "${row.trainNumber} · ${row.trainName}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${row.sourceCode} → ${row.destinationCode} · PF ${row.platformNumber.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.onSurfaceMuted,
                  )
                }
                Text(
                  text = if (d <= 0) "On time" else "+$d min",
                  style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                  color = when {
                    d <= 5 -> ext.statusOnTime
                    d <= 30 -> ext.statusMinorDelay
                    else -> ext.statusDelayed
                  },
                )
              }
              HorizontalDivider(color = ext.glassStroke)
            }
          }
        }
      }
      Spacer(Modifier.height(8.dp))
    }
  }
}

@Composable
private fun DelayKpiCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
  val ext = LocalRailRadarColors.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = ext.surfaceElevated,
    border = BorderStroke(1.dp, ext.glassStroke),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(value, style = TelemetryNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = color)
      Text(label, style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SeatsQuickSheet(
  trainNo: String,
  trainName: String,
  fromCode: String,
  toCode: String,
  selectedClass: String,
  selectedDayOffset: Int,
  coaches: List<CoachPosition>,
  loadingCoaches: Boolean,
  onTrainChanged: (String) -> Unit,
  onClassSelected: (String) -> Unit,
  onDaySelected: (Int) -> Unit,
  onOpenIrctc: () -> Unit,
  onOpenIndianRailSeats: () -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val classes = listOf("SL", "3E", "3A", "2A", "1A", "CC", "EC", "2S")
  val today = LocalDate.now(ZoneId.of("Asia/Kolkata"))
  val formatter = DateTimeFormatter.ofPattern("dd MMM", Locale.US)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .imePadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Seat Availability & Coaches", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
      Text(
        text = "Route: $fromCode → $toCode · Live berth counts require IRCTC login & CAPTCHA.",
        style = MaterialTheme.typography.bodySmall,
        color = ext.onSurfaceMuted,
      )
      OutlinedTextField(
        value = trainNo,
        onValueChange = onTrainChanged,
        label = { Text("5-digit train number (optional for coach list)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
      )
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(classes, key = { it }) { code ->
          TactileFilterPill(label = code, selected = selectedClass == code, onClick = { onClassSelected(code) })
        }
      }
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items((0..59).toList(), key = { it }) { offset ->
          val label = when (offset) {
            0 -> "Today"
            1 -> "Tomorrow"
            else -> today.plusDays(offset.toLong()).format(formatter)
          }
          TactileFilterPill(label = label, selected = selectedDayOffset == offset, onClick = { onDaySelected(offset) })
        }
      }
      Text(
        text = "60-day ARP · Tatkal opens 10:00 AM AC / 11:00 AM Non-AC IST (1 day prior)",
        style = MaterialTheme.typography.labelSmall,
        color = ext.onSurfaceMuted,
      )
      if (loadingCoaches) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = TransitCobalt)
      } else if (coaches.isNotEmpty()) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          color = ext.surfaceElevated,
          border = BorderStroke(1.dp, ext.glassStroke),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Rake composition · ${trainName.ifBlank { trainNo }} (${coaches.size} coaches)",
              style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              coaches.forEach { coach ->
                Surface(shape = RoundedCornerShape(6.dp), color = TransitCobaltContainer) {
                  Text(
                    text = coach.coachCode,
                    style = TelemetryNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = Color(0xFF93C5FD),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }
        }
      }
      Button(
        onClick = onOpenIrctc,
        colors = ButtonDefaults.buttonColors(containerColor = TransitCobalt, contentColor = Color.White),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp),
      ) {
        Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Check Live Seats on IRCTC")
      }
      OutlinedButton(
        onClick = onOpenIndianRailSeats,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp),
      ) {
        Text("Open Indian Railways Seat Enquiry")
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FareEstimatorSheet(
  distanceKm: String,
  routeHint: String?,
  category: FareTrainCategory,
  fareClass: FareClass,
  quota: FareQuota,
  onDistanceChanged: (String) -> Unit,
  onCategorySelected: (FareTrainCategory) -> Unit,
  onClassSelected: (FareClass) -> Unit,
  onQuotaSelected: (FareQuota) -> Unit,
  onOpenOfficialFare: () -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val dist = distanceKm.toIntOrNull()?.coerceIn(10, 5000) ?: 500
  val breakdown = computeEstimatedIrFare(dist, category, fareClass, quota)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .imePadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Fare Estimator", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Surface(shape = RoundedCornerShape(6.dp), color = ext.statusMinorDelay.copy(alpha = 0.16f)) {
          Text(
            text = "FORMULA EST (±₹20)",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = ext.statusMinorDelay,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      OutlinedTextField(
        value = distanceKm,
        onValueChange = onDistanceChanged,
        label = { Text("Distance (km)") },
        supportingText = routeHint?.let { hint -> { Text(hint) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
      )

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(FareTrainCategory.entries, key = { it.name }) { cat ->
          TactileFilterPill(label = cat.label, selected = category == cat, onClick = { onCategorySelected(cat) })
        }
      }

      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(FareClass.entries, key = { it.name }) { cls ->
          TactileFilterPill(label = cls.code, selected = fareClass == cls, onClick = { onClassSelected(cls) })
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FareQuota.entries.forEach { q ->
          TactileFilterPill(label = q.label, selected = quota == q, onClick = { onQuotaSelected(q) })
        }
      }

      if (fareClass == FareClass.AC_1A && quota == FareQuota.TATKAL) {
        Text(
          text = "Tatkal N/A in 1A — Indian Railways does not offer Tatkal quota in First AC.",
          style = MaterialTheme.typography.labelSmall,
          color = ext.statusMinorDelay,
        )
      }

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.glassStroke),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          FareRow("Base fare (${fareClass.label})", "₹${breakdown.baseFare}")
          FareRow("Reservation fee", "₹${breakdown.reservationFee}")
          if (breakdown.superfastCharge > 0) FareRow("Superfast surcharge", "₹${breakdown.superfastCharge}")
          if (breakdown.tatkalExtra > 0) FareRow("Tatkal charge (capped)", "₹${breakdown.tatkalExtra}")
          if (breakdown.gst > 0) FareRow("GST (5%)", "₹${breakdown.gst}")
          HorizontalDivider(color = ext.glassStroke, modifier = Modifier.padding(vertical = 4.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Estimated Total", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            Text(
              text = "₹${breakdown.totalFare}",
              style = TelemetryNumericStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
              color = TransitCobalt,
            )
          }
        }
      }

      Button(
        onClick = onOpenOfficialFare,
        colors = ButtonDefaults.buttonColors(containerColor = TransitCobalt, contentColor = Color.White),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp),
      ) {
        Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Verify Exact Fare on IndianRail.gov.in")
      }
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun FareRow(label: String, value: String) {
  val ext = LocalRailRadarColors.current
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = ext.onSurfaceMuted)
    Text(value, style = TelemetryNumericStyle.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurface)
  }
}
