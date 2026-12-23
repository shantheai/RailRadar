package com.railradar.android.feature.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.NtesBetweenRow
import com.railradar.android.domain.model.StationInfo

/**
 * "Trains Between Stations" — direct point-to-point search served live from
 * the official NTES (CRIS) enquiry API. Deliberately distinct from the
 * Multi-Leg Trip section, which plans transfers from the bundled catalog:
 * this screen answers "what runs from A to B *today*" with first-hand
 * Indian Railways data and says so on every result.
 */
@Composable
internal fun TrainsBetweenSection(
  viewModel: ExploreViewModel,
  onInspectTrain: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val ext = LocalRailRadarColors.current

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = MaterialTheme.shapes.medium,
      color = ext.surfaceElevated,
      border = BorderStroke(1.dp, ext.glassStroke),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Point-to-point finder · official NTES",
          style = MaterialTheme.typography.titleSmall,
        )
        Text(
          text = "Query the National Train Enquiry System (CRIS) directly for trains running between two stations today — the same first-hand source Indian Railways' own enquiry app uses.",
          style = MaterialTheme.typography.bodySmall,
          color = ext.onSurfaceMuted,
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = state.tbFromCode,
            onValueChange = viewModel::onTrainsBetweenFromChanged,
            label = { Text("From") },
            singleLine = true,
            textStyle = TelemetryNumericStyle,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier
              .weight(1f)
              .testTag("tb_from_input"),
          )
          IconButton(onClick = viewModel::swapTrainsBetweenEndpoints) {
            Icon(Icons.Outlined.SwapHoriz, contentDescription = "Swap origin and destination")
          }
          OutlinedTextField(
            value = state.tbToCode,
            onValueChange = viewModel::onTrainsBetweenToChanged,
            label = { Text("To") },
            singleLine = true,
            textStyle = TelemetryNumericStyle,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier
              .weight(1f)
              .testTag("tb_to_input"),
          )
        }

        resolvedStationLabel(state.stations, state.tbFromCode)?.let { label ->
          Text(text = label, style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
        }
        resolvedStationLabel(state.stations, state.tbToCode)?.let { label ->
          Text(text = label, style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
        }

        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
          items(PopularBetweenPairs, key = { "${it.first}_${it.second}" }) { pair ->
            TactileFilterPill(
              label = "${pair.first} → ${pair.second}",
              selected = state.tbFromCode == pair.first && state.tbToCode == pair.second,
              onClick = {
                viewModel.onTrainsBetweenFromChanged(pair.first)
                viewModel.onTrainsBetweenToChanged(pair.second)
                viewModel.searchTrainsBetween()
              },
            )
          }
        }

        Button(
          onClick = viewModel::searchTrainsBetween,
          enabled = !state.tbIsLoading,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("tb_search_button"),
        ) {
          Text(if (state.tbIsLoading) "Asking NTES…" else "Search official NTES")
        }

        state.tbError?.let { error ->
          Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    }

    if (state.tbResults.isNotEmpty()) {
      Text(
        text = "${state.tbResults.size} direct trains · ${state.tbFromCode} → ${state.tbToCode}",
        style = MaterialTheme.typography.titleSmall,
      )
      state.tbResults.take(24).forEach { row ->
        TrainsBetweenRow(row = row, onInspectTrain = onInspectTrain)
      }
      Text(
        text = "Tap a train to follow it live on the radar · Source: National Train Enquiry System (CRIS), Indian Railways",
        style = MaterialTheme.typography.labelSmall,
        color = ext.onSurfaceMuted,
      )
    }
  }
}

@Composable
private fun TrainsBetweenRow(
  row: NtesBetweenRow,
  onInspectTrain: (String) -> Unit,
) {
  val ext = LocalRailRadarColors.current
  Surface(
    onClick = { onInspectTrain(row.trainNumber) },
    modifier = Modifier
      .fillMaxWidth()
      .testTag("tb_row_${row.trainNumber}"),
    shape = MaterialTheme.shapes.medium,
    color = ext.surfaceElevated,
    border = BorderStroke(1.dp, ext.glassStroke),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = row.trainNumber,
          style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(end = 8.dp),
        )
        Text(
          text = row.trainName.ifBlank { "Indian Railways train" },
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.weight(1f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = "${row.sourceCode.ifBlank { "—" }} ${row.sourceName} → ${row.destinationCode.ifBlank { "—" }} ${row.destinationName}"
          .replace("  ", " "),
        style = MaterialTheme.typography.bodySmall,
        color = ext.onSurfaceMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val departure = row.departureLabel.ifBlank { "—" }
        val arrival = row.arrivalLabel.ifBlank { "—" }
        Text(
          text = "Dep $departure · Arr $arrival",
          style = TelemetryNumericStyle,
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (row.travelTimeLabel.isNotBlank()) {
          Text(text = row.travelTimeLabel, style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
        }
        if (row.trainType.isNotBlank()) {
          Text(text = row.trainType, style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
        }
        if (row.daysOfRun.isNotBlank()) {
          Text(text = row.daysOfRun, style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
        }
      }
    }
  }
}

private val PopularBetweenPairs = listOf(
  "NDLS" to "BCT",
  "SBC" to "MAS",
  "HWH" to "NDLS",
  "PNBE" to "NDLS",
)

private fun resolvedStationLabel(stations: List<StationInfo>, code: String): String? {
  val trimmed = code.trim()
  if (trimmed.length < 2) return null
  val match = stations.firstOrNull { it.code.equals(trimmed, ignoreCase = true) } ?: return null
  val regional = if (match.regionalName.isNotBlank()) " · ${match.regionalName}" else ""
  return "${match.code} · ${match.name}$regional"
}
