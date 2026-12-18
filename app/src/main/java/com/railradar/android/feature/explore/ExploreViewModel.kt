package com.railradar.android.feature.explore

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.railradar.android.RailRadarContainer
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.MultiLegItinerary
import com.railradar.android.domain.model.MysteryStationChallenge
import com.railradar.android.domain.model.PnrRecord
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.StationInfo
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ExploreSection(val label: String) {
  PNR("PNR Status"),
  TRIP_PLANNER("Multi-Leg Trip"),
  LANDMARKS_FASTEST("Landmarks & Fastest"),
  MYSTERY("Daily Mystery"),
}

@Immutable
data class ExploreUiState(
  val section: ExploreSection = ExploreSection.PNR,
  val pnrInput: String = "",
  val pnrError: String? = null,
  val savedPnrs: List<PnrRecord> = emptyList(),
  val stations: List<StationInfo> = emptyList(),
  val tripFromCode: String = "MMCT",
  val tripToCode: String = "BSB",
  val itineraries: List<MultiLegItinerary> = emptyList(),
  val hasSearchedTrips: Boolean = false,
  val landmarks: List<RailwayLandmark> = emptyList(),
  val fastestTrains: List<LiveTrainTelemetry> = emptyList(),
  val mysteryChallenge: MysteryStationChallenge? = null,
  val mysteryStreak: Int = 0,
  val lastMysteryFeedback: String? = null,
)

@OptIn(FlowPreview::class)
class ExploreViewModel(
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ExploreUiState())
  val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      container.trainRepository.ensureSeeded()
      val landmarks = container.stationRepository.getLandmarks()
      val mystery = container.stationRepository.getDailyMysteryChallenge()
      val itineraries = container.stationRepository.getMultiLegItineraries("MMCT", "BSB")
      _uiState.update {
        it.copy(
          landmarks = landmarks,
          mysteryChallenge = mystery,
          itineraries = itineraries,
          hasSearchedTrips = true,
        )
      }
    }

    viewModelScope.launch {
      combine(
        container.stationRepository.getSavedPnrs(),
        container.stationRepository.observeStations(),
        container.trainRepository.observeLiveTrains().sample(500L),
        container.preferencesRepository.observePreferences(),
      ) { pnrs, stations, liveTrains, prefs ->
        _uiState.update {
          it.copy(
            savedPnrs = pnrs,
            stations = stations,
            fastestTrains = liveTrains.sortedByDescending { t -> t.speedKmh }.take(8),
            mysteryStreak = prefs.mysteryStreak,
          )
        }
      }.collect {}
    }
  }

  fun selectSection(section: ExploreSection) {
    _uiState.update { it.copy(section = section) }
  }

  fun onPnrInputChanged(value: String) {
    val clean = value.filter { it.isDigit() }.take(10)
    _uiState.update { it.copy(pnrInput = clean, pnrError = null) }
  }

  fun checkPnr() {
    val input = _uiState.value.pnrInput
    if (input.length != 10) {
      _uiState.update { it.copy(pnrError = "IRCTC PNRs must be exactly 10 digits") }
      return
    }
    viewModelScope.launch {
      val result = container.stationRepository.lookupPnr(input)
      result.onFailure { err ->
        _uiState.update { it.copy(pnrError = err.message ?: "Invalid 10-digit PNR") }
      }
    }
  }

  fun setTripEndpoints(fromCode: String, toCode: String) {
    _uiState.update { it.copy(tripFromCode = fromCode, tripToCode = toCode) }
    findConnections()
  }

  fun findConnections() {
    val state = _uiState.value
    viewModelScope.launch {
      val routes = container.stationRepository.getMultiLegItineraries(
        state.tripFromCode,
        state.tripToCode,
      )
      _uiState.update { it.copy(itineraries = routes, hasSearchedTrips = true) }
    }
  }

  fun submitMysteryGuess(option: String) {
    val challenge = _uiState.value.mysteryChallenge ?: return
    viewModelScope.launch {
      val updated = container.stationRepository.submitMysteryGuess(challenge.dateKey, option)
      val feedback = if (updated.isSolved) {
        "Correct: ${updated.stationCode} (${updated.stationName})"
      } else {
        "Not quite — check the zone and elevation clues"
      }
      _uiState.update {
        it.copy(mysteryChallenge = updated, lastMysteryFeedback = feedback)
      }
    }
  }

  companion object {
    fun factory(container: RailRadarContainer): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return ExploreViewModel(container) as T
        }
      }
  }
}
