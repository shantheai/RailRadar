package com.railradar.android.feature.station

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.railradar.android.RailRadarContainer
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.ExceptionSignalBadge
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.DataSourceMode
import com.railradar.android.domain.model.PunctualityDayStat
import com.railradar.android.domain.model.StationBoardEntry
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.TrainExceptionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class StationBoardUiState(
  val stations: List<StationInfo> = emptyList(),
  val stationQuery: String = "",
  val selectedStationCode: String = "NDLS",
  val windowHours: Int = 4,
  val entries: List<StationBoardEntry> = emptyList(),
  val heatmap: List<PunctualityDayStat> = emptyList(),
  val showRegionalNames: Boolean = true,
  val isLiveData: Boolean = false,
  val isLoading: Boolean = true,
) {
  val filteredStations: List<StationInfo>
    get() = if (stationQuery.isBlank()) {
      stations
    } else {
      val q = stationQuery.trim()
      stations.filter {
        it.code.contains(q, ignoreCase = true) ||
          it.name.contains(q, ignoreCase = true) ||
          it.regionalName.contains(q, ignoreCase = true) ||
          it.state.contains(q, ignoreCase = true)
      }
    }
}

class StationBoardViewModel(
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(StationBoardUiState())
  val uiState: StateFlow<StationBoardUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      container.trainRepository.ensureSeeded()
      combine(
        container.stationRepository.observeStations(),
        container.preferencesRepository.observePreferences(),
        container.trainRepository.observeDataSourceMode(),
      ) { stations, prefs, mode ->
        Triple(stations, prefs.showRegionalNames, mode == DataSourceMode.LIVE_API_CONNECTED)
      }.collect { (stations, showRegional, isLive) ->
        _uiState.update { it.copy(stations = stations, showRegionalNames = showRegional, isLiveData = isLive) }
      }
    }
    loadBoard("NDLS", 4)
  }

  fun onStationQueryChanged(query: String) {
    _uiState.update { it.copy(stationQuery = query) }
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
  val visibleStations = state.filteredStations

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface)
      .statusBarsPadding()
      .padding(top = 12.dp),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Live station board",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Surface(
          shape = MaterialTheme.shapes.extraSmall,
          color = (if (state.isLiveData) ext.statusOnTime else MaterialTheme.colorScheme.primary).copy(alpha = 0.14f),
        ) {
          Text(
            text = if (state.isLiveData) "✓ LIVE" else "DEMO · ≈ EST",
            style = MaterialTheme.typography.labelSmall,
            color = if (state.isLiveData) ext.statusOnTime else MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      if (selectedStation != null) {
        val regional = if (state.showRegionalNames && selectedStation.regionalName.isNotBlank()) {
          " · ${selectedStation.regionalName}"
        } else {
          ""
        }
        Text(
          text = "${selectedStation.code}$regional · ${selectedStation.name} (${selectedStation.platformsCount} PF · ${selectedStation.zone})",
          style = MaterialTheme.typography.bodySmall,
          color = ext.onSurfaceMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    OutlinedTextField(
      value = state.stationQuery,
      onValueChange = viewModel::onStationQueryChanged,
      placeholder = { Text("Filter all ${state.stations.size} stations (code, city, state)") },
      leadingIcon = {
        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
      },
      trailingIcon = {
        if (state.stationQuery.isNotEmpty()) {
          IconButton(onClick = { viewModel.onStationQueryChanged("") }) {
            Icon(Icons.Outlined.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
          }
        }
      },
      singleLine = true,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .testTag("station_board_search"),
    )

    Spacer(Modifier.height(8.dp))

    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(visibleStations, key = { it.code }) { station ->
        val pillLabel = if (state.showRegionalNames && station.regionalName.isNotBlank()) {
          "${station.code} · ${station.regionalName}"
        } else {
          station.code
        }
        TactileFilterPill(
          label = pillLabel,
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

    if (state.isLoading) {
      Spacer(Modifier.height(8.dp))
      LinearProgressIndicator(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
      )
    }

    Spacer(Modifier.height(12.dp))

    LazyColumn(
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      item(key = "heatmap") {
        DelayHeatmap(stats = state.heatmap, isLiveData = state.isLiveData)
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
              text = "No trains scheduled within the next ${state.windowHours}h IST at ${state.selectedStationCode}. Try the 8h window or search another junction.",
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
                  if (entry.exceptionType != TrainExceptionType.NONE) {
                    ExceptionSignalBadge(
                      label = entry.exceptionType.label,
                      isCritical = entry.exceptionType.isSevere,
                    )
                  }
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
                    text = "PF ≈${entry.platformNumber}",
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
