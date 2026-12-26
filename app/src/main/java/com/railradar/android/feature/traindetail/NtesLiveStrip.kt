package com.railradar.android.feature.traindetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.railradar.android.RailRadarApp
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.core.links.OfficialRailApps
import com.railradar.android.data.remote.NtesException
import com.railradar.android.domain.model.NtesRunStatus
import kotlinx.coroutines.delay

/**
 * Official NTES (CRIS) live strip inside the train inspector sheet. Whenever
 * a train is opened, this asks the Government enquiry system directly where
 * that run is right now — position sentence, delay, next stop and distance
 * progress — and refreshes on demand (or every 45s while Auto is toggled on).
 * It never guesses: if the official source is unreachable the strip says so
 * instead of showing an estimate.
 */
@Composable
fun NtesLiveStrip(
  trainNumber: String,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  val context = LocalContext.current
  val container = (context.applicationContext as? RailRadarApp)?.container

  var status by remember(trainNumber) { mutableStateOf<NtesRunStatus?>(null) }
  var exceptionMessage by remember(trainNumber) { mutableStateOf<String?>(null) }
  var exceptionAlert by remember(trainNumber) { mutableStateOf<String?>(null) }
  var isLoading by remember(trainNumber) { mutableStateOf(false) }
  var autoRefresh by remember(trainNumber) { mutableStateOf(false) }
  var refreshTick by remember(trainNumber) { mutableStateOf(0) }

  LaunchedEffect(trainNumber, autoRefresh) {
    if (!autoRefresh) return@LaunchedEffect
    while (true) {
      delay(45_000L)
      refreshTick++
    }
  }

  LaunchedEffect(trainNumber, refreshTick) {
    val repository = container?.ntesRepository ?: return@LaunchedEffect
    isLoading = true
    val active = repository.getActiveRunStatus(trainNumber)
    active.fold(
      onSuccess = { run ->
        status = run
        exceptionMessage = null
      },
      onFailure = { error ->
        status = null
        exceptionMessage = (error as? NtesException)?.userMessage ?: error.message
          ?: "Official NTES status unavailable right now"
      },
    )
    if (active.isSuccess) {
      repository.getTrainExceptions(trainNumber).fold(
        onSuccess = { info -> exceptionAlert = if (info.hasExceptions) info.message else null },
        onFailure = { _ -> exceptionAlert = null },
      )
    }
    isLoading = false
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("ntes_live_strip"),
    shape = MaterialTheme.shapes.medium,
    color = ext.surfaceElevated,
    border = BorderStroke(1.dp, ext.glassStroke),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "OFFICIAL NTES · CRIS LIVE",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          TactileFilterPill(
            label = if (autoRefresh) "Live 45s" else "Auto",
            selected = autoRefresh,
            onClick = { autoRefresh = !autoRefresh },
            modifier = Modifier.testTag("ntes_live_auto_toggle"),
          )
          IconButton(
            onClick = { OfficialRailApps.openNtes(context, trainNumber = trainNumber) },
            modifier = Modifier
              .height(28.dp)
              .testTag("ntes_open_official_app"),
          ) {
            Icon(
              imageVector = Icons.Outlined.OpenInBrowser,
              contentDescription = "Open in official NTES app",
              tint = ext.onSurfaceMuted,
            )
          }
          IconButton(
            onClick = { refreshTick++ },
            modifier = Modifier
              .height(28.dp)
              .testTag("ntes_live_refresh"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Refresh,
              contentDescription = "Refresh official NTES status",
              tint = ext.onSurfaceMuted,
            )
          }
        }
      }

      when {
        isLoading && status == null -> {
          Text(
            text = "Asking the National Train Enquiry System…",
            style = MaterialTheme.typography.bodySmall,
            color = ext.onSurfaceMuted,
          )
        }
        status != null -> {
          val run = status ?: return@Column
          Text(
            text = run.positionSentence.ifBlank {
              run.positionDetail.ifBlank {
                if (run.hasReachedDestination) "Reached ${run.destinationName.ifBlank { run.destinationCode }}" else "Not yet started"
              }
            },
            style = MaterialTheme.typography.bodyMedium,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val delay = run.delayMinutes
            val delayLabel = when {
              delay == null -> "Delay unknown"
              delay <= 0 -> "On time"
              else -> "+$delay min"
            }
            Text(
              text = delayLabel,
              style = TelemetryNumericStyle,
              color = when {
                delay == null -> ext.onSurfaceMuted
                delay <= 4 -> ext.statusOnTime
                delay <= 30 -> ext.statusMinorDelay
                else -> ext.statusDelayed
              },
            )
            val nextStop = run.nextStopName.ifBlank { run.nextStopCode }
            if (nextStop.isNotBlank() && !run.hasReachedDestination) {
              Text(
                text = "Next stop · $nextStop",
                style = MaterialTheme.typography.bodySmall,
                color = ext.onSurfaceMuted,
              )
            }
            if (run.lastUpdateLabel.isNotBlank()) {
              Text(
                text = "Updated ${run.lastUpdateLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = ext.onSurfaceMuted,
              )
            }
          }
          run.progressRatio?.let { ratio ->
            LinearProgressIndicator(
              progress = { ratio },
              modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .testTag("ntes_live_progress"),
            )
            val covered = run.distanceCoveredKm ?: 0
            val total = run.totalDistanceKm ?: 0
            Text(
              text = "$covered of $total km covered",
              style = MaterialTheme.typography.labelSmall,
              color = ext.onSurfaceMuted,
            )
          }
          exceptionAlert?.let { alert ->
            Text(
              text = alert,
              style = MaterialTheme.typography.bodySmall,
              color = ext.statusDelayed,
            )
          }
        }
        else -> {
          Text(
            text = exceptionMessage ?: "Official NTES status unavailable right now",
            style = MaterialTheme.typography.bodySmall,
            color = ext.onSurfaceMuted,
          )
        }
      }
    }
  }
}
