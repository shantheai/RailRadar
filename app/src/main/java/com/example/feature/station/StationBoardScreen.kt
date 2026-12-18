package com.example.feature.station

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.RailRadarContainer
import com.example.core.designsystem.DelaySignalBadge
import com.example.core.designsystem.LocalRailRadarColors
import com.example.core.designsystem.StationCodeChip
import com.example.core.designsystem.TactileFilterPill
import com.example.core.designsystem.TelemetryNumericStyle
import com.example.domain.model.PunctualityDayStat
import com.example.domain.model.StationBoardEntry
import com.example.domain.model.StationInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class StationBoardUiState(
  val stations: List<StationInfo> = emptyList(),
  val selectedStationCode: String = "NDLS",
  val windowHours: Int = 4,
  val entries: List<StationBoardEntry> = emptyList(),
  val heatmap: List<PunctualityDayStat> = emptyList(),
  val isLoading: Boolean = true,
)

class StationBoardViewModel(
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(StationBoardUiState())
  val uiState: StateFlow<StationBoardUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      container.trainRepository.ensureSeeded()
      container.stationRepository.observeStations().collect { stations ->
        _uiState.update { it.copy(stations = stations) }
      }
    }
    loadBoard("NDLS", 4)
  }

  fun selectStation(code: String) {
    loadBoard(code, _uiState.value.windowHours)
  }

  fun selectWindowHours(hours: Int) {
    loadBoard(_uiState.value.selectedStationCode, hours)
  }

  private fun loadBoard(stationCode: String, windowHours: Int) {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          selectedStationCode = stationCode,
          windowHours = windowHours,
          isLoading = true,
        )
      }
      val board = container.stationRepository.getStationBoard(stationCode, windowHours)
      val heatmap = container.stationRepository.getSevenDayPunctuality(stationCode)
      _uiState.update {
        it.copy(
          entries = board,
          heatmap = heatmap,
          isLoading = false,
        )
      }
    }
  }

  companion object {
    fun factory(container: RailRadarContainer): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return StationBoardViewModel(container) as T
        }
      }
  }
}

@Composable
fun StationBoardScreen(
  viewModel: StationBoardViewModel,
  onInspectTrain: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val ext = LocalRailRadarColors.current
  val selectedStation = state.stations.firstOrNull { it.code == state.selectedStationCode }

  Column(
    modifier = modifier
      .fillMaxSize()
      .statusBarsPadding()
      .padding(top = 12.dp),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = "Live station board",
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      if (selectedStation != null) {
        Text(
          text = "${selectedStation.code} · ${selectedStation.name} (${selectedStation.platformsCount} PF · ${selectedStation.zone})",
          style = MaterialTheme.typography.bodySmall,
          color = ext.onSurfaceMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(state.stations.take(12), key = { it.code }) { station ->
        TactileFilterPill(
          label = station.code,
          selected = station.code == state.selectedStationCode,
          onClick = { viewModel.selectStation(station.code) },
          modifier = Modifier.testTag("station_chip_${station.code}"),
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    Row(
      modifier = Modifier.padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      listOf(2, 4, 8).forEach { hours ->
        TactileFilterPill(
          label = "${hours}h window",
          selected = state.windowHours == hours,
          onClick = { viewModel.selectWindowHours(hours) },
          modifier = Modifier.testTag("window_${hours}h_pill"),
        )
      }
    }

    Spacer(Modifier.height(12.dp))

    LazyColumn(
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      if (state.heatmap.isNotEmpty()) {
        item(key = "heatmap") {
          DelayHeatmap(stats = state.heatmap)
        }
      }

      if (!state.isLoading && state.entries.isEmpty()) {
        item(key = "empty") {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Text(
              text = "No scheduled trains in this window for ${state.selectedStationCode}. Switch to the 8h window or select a major junction.",
              style = MaterialTheme.typography.bodyMedium,
              color = ext.onSurfaceMuted,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      } else {
        items(state.entries, key = { "${it.trainNumber}_${it.scheduledTimeLabel}" }) { entry ->
          Surface(
            onClick = { onInspectTrain(entry.trainNumber) },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("station_board_row_${entry.trainNumber}"),
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = entry.trainNumber,
                    style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = entry.rakeType.displayLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.onSurfaceMuted,
                  )
                }
                DelaySignalBadge(delayMinutes = entry.delayMinutes)
              }

              Text(
                text = entry.trainName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  StationCodeChip(code = entry.originCode)
                  Text("->", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
                  StationCodeChip(code = entry.destinationCode)
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Text(
                    text = "PF ${entry.platformNumber}",
                    style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "${entry.etaLabel} IST",
                    style = TelemetryNumericStyle,
                    color = MaterialTheme.colorScheme.primary,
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
