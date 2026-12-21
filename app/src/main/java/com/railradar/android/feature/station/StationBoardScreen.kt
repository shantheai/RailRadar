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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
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
import com.railradar.android.core.geo.Haversine
import com.railradar.android.domain.model.DataSourceMode
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.PunctualityDayStat
import com.railradar.android.domain.model.StationBoardEntry
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.TelemetryFreshness
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.domain.repository.SavedBookmark
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PassingTrainRow(
  val train: LiveTrainTelemetry,
  val distanceKm: Double,
)

@Immutable
data class StationBoardUiState(
  val stations: List<StationInfo> = emptyList(),
  val stationQuery: String = "",
  val selectedStationCode: String = "NDLS",
  val windowHours: Int = 4,
  val boardMode: String = "STOPPING", // "STOPPING" | "PASSING"
  val entries: List<StationBoardEntry> = emptyList(),
  val passingTrains: List<PassingTrainRow> = emptyList(),
  val heatmap: List<PunctualityDayStat> = emptyList(),
  val savedBookmarks: List<SavedBookmark> = emptyList(),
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

@OptIn(FlowPreview::class)
class StationBoardViewModel(
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(StationBoardUiState())
  val uiState: StateFlow<StationBoardUiState> = _uiState.asStateFlow()

  private var latestLiveTrains: List<LiveTrainTelemetry> = emptyList()
  private var loadBoardJob: kotlinx.coroutines.Job? = null

  init {
    viewModelScope.launch {
      container.trainRepository.ensureSeeded()
      combine(
        container.stationRepository.observeStations(),
        container.preferencesRepository.observePreferences(),
        container.trainRepository.observeDataSourceMode(),
        container.passportRepository.observeBookmarks(),
      ) { stations, prefs, mode, bookmarks ->
        StationMeta(stations, prefs.showRegionalNames, mode == DataSourceMode.LIVE_API_CONNECTED, bookmarks)
      }.collect { meta ->
        _uiState.update { state ->
          val passing = computePassingTrains(
            stationCode = state.selectedStationCode,
            stations = meta.stations,
            stoppingNumbers = state.entries.map { it.trainNumber }.toSet(),
            liveTrains = latestLiveTrains,
          )
          state.copy(
            stations = meta.stations,
            showRegionalNames = meta.showRegional,
            isLiveData = meta.isLive,
            savedBookmarks = meta.bookmarks,
            passingTrains = passing,
          )
        }
      }
    }
    viewModelScope.launch {
      container.trainRepository.observeLiveTrains()
        .sample(2000L)
        .collect { live ->
          latestLiveTrains = live
          _uiState.update { state ->
            state.copy(
              passingTrains = computePassingTrains(
                stationCode = state.selectedStationCode,
                stations = state.stations,
                stoppingNumbers = state.entries.map { it.trainNumber }.toSet(),
                liveTrains = live,
              ),
            )
          }
        }
    }
    loadBoard("NDLS", 4)
  }

  private data class StationMeta(
    val stations: List<StationInfo>,
    val showRegional: Boolean,
    val isLive: Boolean,
    val bookmarks: List<SavedBookmark>,
  )

  fun onStationQueryChanged(query: String) {
    _uiState.update { it.copy(stationQuery = query) }
  }

  fun selectStation(code: String) {
    loadBoard(code, _uiState.value.windowHours)
  }

  fun selectWindowHours(hours: Int) {
    loadBoard(_uiState.value.selectedStationCode, hours)
  }

  fun selectBoardMode(mode: String) {
    _uiState.update { it.copy(boardMode = mode) }
  }

  fun toggleStationBookmark(station: StationInfo) {
    val key = "STATION:${station.code.uppercase(Locale.US)}"
    val saved = _uiState.value.savedBookmarks.any { it.bookmarkKey == key }
    viewModelScope.launch {
      container.passportRepository.toggleBookmark(
        itemType = "STATION",
        codeOrNumber = station.code,
        label = station.name,
        currentlySaved = saved,
      )
    }
  }

  private fun computePassingTrains(
    stationCode: String,
    stations: List<StationInfo>,
    stoppingNumbers: Set<String>,
    liveTrains: List<LiveTrainTelemetry>,
  ): List<PassingTrainRow> {
    val upper = stationCode.trim().uppercase(Locale.US)
    val st = stations.firstOrNull { it.code.equals(upper, ignoreCase = true) } ?: return emptyList()
    return liveTrains
      .asSequence()
      .filter { !it.isNotRunning && it.trainNumber !in stoppingNumbers }
      .map { tr ->
        val distKm = Haversine.distanceMeters(st.latitude, st.longitude, tr.latitude, tr.longitude) / 1000.0
        PassingTrainRow(tr, distKm)
      }
      .filter { it.distanceKm <= 30.0 }
      .sortedBy { it.distanceKm }
      .take(25)
      .toList()
  }

  private fun loadBoard(stationCode: String, windowHours: Int) {
    val upper = stationCode.trim().uppercase(Locale.US)
    loadBoardJob?.cancel()
    loadBoardJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          selectedStationCode = upper,
          windowHours = windowHours,
          isLoading = true,
        )
      }
      val board = container.stationRepository.getStationBoard(upper, windowHours)
      val heatmap = container.stationRepository.getSevenDayPunctuality(upper)
      _uiState.update { state ->
        state.copy(
          entries = board,
          heatmap = heatmap,
          passingTrains = computePassingTrains(
            stationCode = upper,
            stations = state.stations,
            stoppingNumbers = board.map { it.trainNumber }.toSet(),
            liveTrains = latestLiveTrains,
          ),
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
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = "Live station board",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          val liveCount = state.entries.count { it.isLiveReported }
          val staleCount = state.entries.count { it.freshness == TelemetryFreshness.STALE }
          val headerBadgeText = when {
            liveCount > 0 && liveCount == state.entries.size -> "✓ LIVE"
            liveCount > 0 -> "MIXED ($liveCount LIVE)"
            staleCount > 0 -> "⏱ STALE ($staleCount)"
            else -> "≈ EST / DEMO"
          }
          val headerBadgeColor = when {
            liveCount > 0 -> ext.statusOnTime
            staleCount > 0 -> ext.statusMinorDelay
            else -> MaterialTheme.colorScheme.primary
          }
          Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = headerBadgeColor.copy(alpha = 0.14f),
          ) {
            Text(
              text = headerBadgeText,
              style = MaterialTheme.typography.labelSmall,
              color = headerBadgeColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        if (selectedStation != null) {
          val isBookmarked = state.savedBookmarks.any {
            it.bookmarkKey == "STATION:${selectedStation.code.uppercase(Locale.US)}"
          }
          IconButton(
            onClick = { viewModel.toggleStationBookmark(selectedStation) },
            modifier = Modifier.testTag("station_bookmark_button"),
          ) {
            Icon(
              imageVector = if (isBookmarked) Icons.Filled.Star else Icons.Outlined.StarBorder,
              contentDescription = if (isBookmarked) "Remove station bookmark" else "Bookmark station",
              tint = if (isBookmarked) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
            )
          }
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

    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      item(key = "mode_stopping") {
        TactileFilterPill(
          label = "Stopping (${state.entries.size})",
          selected = state.boardMode == "STOPPING",
          onClick = { viewModel.selectBoardMode("STOPPING") },
          modifier = Modifier.testTag("station_tab_stopping"),
        )
      }
      item(key = "mode_passing") {
        TactileFilterPill(
          label = "Passing (${state.passingTrains.size})",
          selected = state.boardMode == "PASSING",
          onClick = { viewModel.selectBoardMode("PASSING") },
          modifier = Modifier.testTag("station_tab_passing"),
        )
      }
      if (state.boardMode == "STOPPING") {
        items(listOf(2, 4, 8), key = { "win_$it" }) { hours ->
          TactileFilterPill(
            label = "${hours}h",
            selected = state.windowHours == hours,
            onClick = { viewModel.selectWindowHours(hours) },
            modifier = Modifier.testTag("window_${hours}h_pill"),
          )
        }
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

    val currentAvgDelay = if (state.entries.isNotEmpty()) {
      state.entries.map { it.delayMinutes.coerceAtLeast(0) }.average().roundToInt()
    } else {
      0
    }
    val usualAvgDelay = if (state.heatmap.isNotEmpty()) {
      state.heatmap.map { it.averageDelayMinutes.coerceAtLeast(0) }.average().roundToInt()
    } else {
      0
    }
    val delayDeltaVsUsual = currentAvgDelay - usualAvgDelay

    LazyColumn(
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      if (state.entries.isNotEmpty() && state.heatmap.isNotEmpty()) {
        item(key = "delay_vs_usual") {
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("delay_vs_usual_chip"),
            shape = MaterialTheme.shapes.small,
            color = (if (delayDeltaVsUsual <= 2) ext.statusOnTime else ext.statusMinorDelay).copy(alpha = 0.12f),
            border = BorderStroke(
              1.dp,
              (if (delayDeltaVsUsual <= 2) ext.statusOnTime else ext.statusMinorDelay).copy(alpha = 0.35f),
            ),
          ) {
            val deltaLabel = when {
              delayDeltaVsUsual > 0 -> "+${delayDeltaVsUsual}m slower than usual"
              delayDeltaVsUsual < 0 -> "${delayDeltaVsUsual}m faster than usual"
              else -> "on par with usual"
            }
            Text(
              text = "Avg delay +${currentAvgDelay}m vs usual +${usualAvgDelay}m · $deltaLabel",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = if (delayDeltaVsUsual <= 2) ext.statusOnTime else ext.statusMinorDelay,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
      }

      item(key = "heatmap") {
        DelayHeatmap(stats = state.heatmap, isLiveData = state.heatmap.isNotEmpty())
      }

      if (state.boardMode == "PASSING") {
        if (state.passingTrains.isEmpty()) {
          item(key = "passing_empty") {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Text(
                text = "No non-stopping corridor trains currently detected within 30 km of ${state.selectedStationCode}.",
                style = MaterialTheme.typography.bodyMedium,
                color = ext.onSurfaceMuted,
                modifier = Modifier.padding(16.dp),
              )
            }
          }
        } else {
          items(state.passingTrains, key = { "pass_${it.train.trainNumber}" }) { row ->
            val tr = row.train
            val normBearing = ((tr.bearingDegrees.roundToInt() % 360) + 360) % 360
            Surface(
              onClick = { onInspectTrain(tr.trainNumber) },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("passing_train_row_${tr.trainNumber}"),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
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
                      text = tr.trainNumber,
                      style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = "PASSING",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = ext.statusOnTime,
                    )
                  }
                  DelaySignalBadge(delayMinutes = tr.delayMinutes)
                }
                Text(
                  text = tr.trainName,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = String.format(Locale.US, "%.1f km from %s · hdg %d°", row.distanceKm, state.selectedStationCode, normBearing),
                    style = TelemetryNumericStyle,
                    color = ext.onSurfaceMuted,
                  )
                  Text(
                    text = "${tr.speedKmh} km/h",
                    style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      } else if (!state.isLoading && state.entries.isEmpty()) {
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
                if (!entry.exceptionType.stopsTrain) {
                  DelaySignalBadge(delayMinutes = entry.delayMinutes)
                }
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
                  val pfPrefix = if (entry.isLiveReported) "PF" else "PF ≈"
                  Text(
                    text = "$pfPrefix ${entry.platformNumber}",
                    style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = if (entry.exceptionType.stopsTrain) entry.exceptionType.label else "${entry.etaLabel} IST",
                    style = TelemetryNumericStyle,
                    color = if (entry.exceptionType.stopsTrain) ext.statusDelayed else MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                val entryBadgeColor = when (entry.freshness) {
                  TelemetryFreshness.LIVE -> ext.statusOnTime
                  TelemetryFreshness.STALE -> ext.statusMinorDelay
                  else -> ext.onSurfaceMuted
                }
                Text(
                  text = "${entry.freshness.label} · ${entry.timeBasisLabel}",
                  style = MaterialTheme.typography.labelSmall,
                  color = entryBadgeColor,
                )
                Text(
                  text = "Sched ${entry.scheduledTimeLabel}",
                  style = TelemetryNumericStyle,
                  color = ext.onSurfaceMuted,
                )
              }
            }
          }
        }
      }
    }
  }
}
