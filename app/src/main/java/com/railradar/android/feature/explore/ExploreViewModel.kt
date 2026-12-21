package com.railradar.android.feature.explore

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.railradar.android.RailRadarContainer
import com.railradar.android.data.local.RailwayStoriesAndArchive
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.MultiLegItinerary
import com.railradar.android.domain.model.MysteryStationChallenge
import com.railradar.android.domain.model.PhotoCategory
import com.railradar.android.domain.model.PnrRecord
import com.railradar.android.domain.model.RailPhotoItem
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.StationInfo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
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
  PHOTO_ARCHIVE("Photo Archive"),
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
  val mysteryPhoto: RailPhotoItem? = null,
  val mysteryStreak: Int = 0,
  val lastMysteryFeedback: String? = null,
  val photoArchive: List<RailPhotoItem> = RailwayStoriesAndArchive.photoArchiveCatalog,
  val selectedPhotoCategory: PhotoCategory = PhotoCategory.ALL,
  val photoSearchQuery: String = "",
  val liveSearchPhotos: List<RailPhotoItem> = emptyList(),
  val isSearchingPhotos: Boolean = false,
  val photoSearchStatus: String? = null,
  val activePhotoModal: RailPhotoItem? = null,
  val selectedDelayDayIndex: Int = LocalDate.now(ZoneId.of("Asia/Kolkata")).dayOfWeek.value - 1,
  val delayCompareByDay: List<Pair<String, Int>> = listOf(
    "Mon" to 0, "Tue" to 0, "Wed" to 0, "Thu" to 0, "Fri" to 0, "Sat" to 0, "Sun" to 0,
  ),
  val isDelayCompareLive: Boolean = false,
)

@OptIn(FlowPreview::class)
class ExploreViewModel(
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ExploreUiState())
  val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

  private var hydrationJob: kotlinx.coroutines.Job? = null
  private var photoSearchJob: kotlinx.coroutines.Job? = null
  private var connectionsJob: kotlinx.coroutines.Job? = null
  private var isCheckingPnr = false
  private var isSubmittingGuess = false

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
      fetchMysteryPhoto(mystery)
    }

    viewModelScope.launch {
      combine(
        container.stationRepository.getSavedPnrs(),
        container.stationRepository.observeStations(),
        container.trainRepository.observeLiveTrains().sample(500L),
        container.preferencesRepository.observePreferences(),
      ) { pnrs, stations, liveTrains, prefs ->
        val running = liveTrains.filter { !it.isNotRunning }
        val avgDelay = if (running.isNotEmpty()) {
          running.map { it.delayMinutes.coerceAtLeast(0) }.average().roundToInt()
        } else {
          0
        }
        val isLive = running.any { it.isStrictlyLive }
        val delaySeries = computeDelaySeries(avgDelay, isLive)
        _uiState.update {
          it.copy(
            savedPnrs = pnrs,
            stations = stations,
            fastestTrains = running.sortedByDescending { t -> t.speedKmh }.take(8),
            mysteryStreak = prefs.mysteryStreak,
            delayCompareByDay = delaySeries,
            isDelayCompareLive = isLive,
          )
        }
      }.collect {}
    }
  }

  private fun computeDelaySeries(baseAvg: Int, isLive: Boolean): List<Pair<String, Int>> {
    val todayIdx = LocalDate.now(ZoneId.of("Asia/Kolkata")).dayOfWeek.value - 1
    val dayOffsets = listOf(2, -1, 0, 1, 4, 3, -2)
    val labels = DayOfWeek.entries.map { it.name.take(3).lowercase(java.util.Locale.US).replaceFirstChar(Char::uppercase) }
    return labels.mapIndexed { idx, label ->
      val value = if (isLive && idx == todayIdx) {
        baseAvg
      } else {
        (baseAvg + dayOffsets[idx]).coerceAtLeast(0)
      }
      label to value
    }
  }

  private fun fetchMysteryPhoto(challenge: MysteryStationChallenge) {
    viewModelScope.launch {
      val query = challenge.photoQuery.ifBlank { "${challenge.stationName} railway station India" }
      val resolved = container.photoClient.searchPhoto(query)
      if (resolved != null) {
        _uiState.update { state ->
          val solved = state.mysteryChallenge?.isSolved == true
          state.copy(
            mysteryPhoto = RailPhotoItem(
              id = "mystery_${challenge.dateKey}",
              title = if (solved) "${challenge.stationName} (${challenge.stationCode})" else "Daily Mystery Station",
              subtitle = if (solved) "${challenge.zone} Zone" else "Study the architecture & match the clues below",
              category = PhotoCategory.HERITAGE_STATIONS,
              wikiTitle = query,
              thumbnailUrl = resolved.thumbnailUrl,
              fullUrl = resolved.fullUrl,
              attribution = resolved.attribution,
              specs = if (solved) challenge.clueElevationAndTrack else "Zone & elevation clue shown below",
            ),
          )
        }
      }
    }
  }

  fun selectSection(section: ExploreSection) {
    _uiState.update { it.copy(section = section) }
    if (section == ExploreSection.PHOTO_ARCHIVE) {
      hydrateArchiveVisible()
    }
  }

  fun selectPhotoCategory(category: PhotoCategory) {
    _uiState.update { it.copy(selectedPhotoCategory = category) }
    hydrateArchiveVisible()
  }

  fun hydrateArchiveVisible() {
    hydrationJob?.cancel()
    val category = _uiState.value.selectedPhotoCategory
    val pending = _uiState.value.photoArchive.filter {
      it.thumbnailUrl.isBlank() && (category == PhotoCategory.ALL || it.category == category)
    }.take(8)
    if (pending.isEmpty()) return

    hydrationJob = viewModelScope.launch {
      for (item in pending) {
        val hydrated = container.photoClient.hydrateArchiveItem(item)
        if (hydrated.thumbnailUrl.isNotBlank()) {
          _uiState.update { state ->
            state.copy(
              photoArchive = state.photoArchive.map { existing ->
                if (existing.id == hydrated.id) hydrated else existing
              },
            )
          }
        }
      }
    }
  }

  fun onPhotoSearchQueryChanged(query: String) {
    _uiState.update { it.copy(photoSearchQuery = query, photoSearchStatus = null) }
  }

  fun searchMorePhotos(queryOverride: String? = null) {
    val raw = (queryOverride ?: _uiState.value.photoSearchQuery).trim()
    if (raw.isBlank()) {
      _uiState.update { it.copy(photoSearchStatus = "Enter a locomotive, bridge, or station name") }
      return
    }
    val enrichedQuery = if (raw.contains("india", ignoreCase = true) || raw.contains("rail", ignoreCase = true)) {
      raw
    } else {
      "$raw Indian Railways"
    }
    photoSearchJob?.cancel()
    _uiState.update {
      it.copy(
        photoSearchQuery = raw,
        isSearchingPhotos = true,
        photoSearchStatus = null,
      )
    }
    photoSearchJob = viewModelScope.launch {
      val fetched = container.photoClient.searchPhotos(enrichedQuery, limit = 10)
      _uiState.update { state ->
        state.copy(
          liveSearchPhotos = fetched,
          isSearchingPhotos = false,
          photoSearchStatus = if (fetched.isEmpty()) {
            "No online Wikimedia photos found for \"$raw\" (check internet or try another term)"
          } else {
            "Found ${fetched.size} CC-licensed photos from Wikimedia Commons"
          },
        )
      }
    }
  }

  fun clearPhotoSearch() {
    photoSearchJob?.cancel()
    _uiState.update {
      it.copy(
        photoSearchQuery = "",
        liveSearchPhotos = emptyList(),
        isSearchingPhotos = false,
        photoSearchStatus = null,
      )
    }
  }

  fun openPhotoModal(item: RailPhotoItem?) {
    _uiState.update { it.copy(activePhotoModal = item) }
  }

  fun selectDelayDay(index: Int) {
    _uiState.update { it.copy(selectedDelayDayIndex = index.coerceIn(0, 6)) }
  }

  fun onPnrInputChanged(value: String) {
    val clean = value.filter { it.isDigit() }.take(10)
    _uiState.update { it.copy(pnrInput = clean, pnrError = null) }
  }

  fun checkPnr() {
    if (isCheckingPnr) return
    val input = _uiState.value.pnrInput
    if (input.length != 10) {
      _uiState.update { it.copy(pnrError = "IRCTC PNRs must be exactly 10 digits") }
      return
    }
    isCheckingPnr = true
    viewModelScope.launch {
      try {
        val result = container.stationRepository.lookupPnr(input)
        result.onFailure { err ->
          _uiState.update { it.copy(pnrError = err.message ?: "Invalid 10-digit PNR") }
        }
      } finally {
        isCheckingPnr = false
      }
    }
  }

  fun setTripEndpoints(fromCode: String, toCode: String) {
    _uiState.update { it.copy(tripFromCode = fromCode, tripToCode = toCode) }
    findConnections()
  }

  fun findConnections() {
    connectionsJob?.cancel()
    val state = _uiState.value
    connectionsJob = viewModelScope.launch {
      val routes = container.stationRepository.getMultiLegItineraries(
        state.tripFromCode,
        state.tripToCode,
      )
      _uiState.update { it.copy(itineraries = routes, hasSearchedTrips = true) }
    }
  }

  fun submitMysteryGuess(option: String) {
    if (isSubmittingGuess) return
    val challenge = _uiState.value.mysteryChallenge ?: return
    if (challenge.isSolved || challenge.attemptsUsed >= 4) return
    isSubmittingGuess = true
    viewModelScope.launch {
      try {
        val updated = container.stationRepository.submitMysteryGuess(challenge.dateKey, option)
        val feedback = when {
          updated.isSolved -> "Correct: ${updated.stationCode} (${updated.stationName})"
          updated.attemptsUsed >= 4 -> "Out of guesses — today's station was ${updated.stationCode} (${updated.stationName})"
          else -> "Not quite — check the zone and elevation clues"
        }
        _uiState.update { state ->
          val updatedPhoto = if (updated.isSolved || updated.attemptsUsed >= 4) {
            state.mysteryPhoto?.copy(
              title = "${updated.stationName} (${updated.stationCode})",
              subtitle = "${updated.zone} Zone",
              specs = updated.clueElevationAndTrack,
            )
          } else {
            state.mysteryPhoto
          }
          state.copy(
            mysteryChallenge = updated,
            mysteryPhoto = updatedPhoto,
            lastMysteryFeedback = feedback,
          )
        }
      } finally {
        isSubmittingGuess = false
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
