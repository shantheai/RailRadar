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
import com.railradar.android.domain.model.NtesBetweenRow
import com.railradar.android.domain.model.OvernightDestination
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
  TRAINS_BETWEEN("Trains Between"),
  BY_BREAKFAST("By Breakfast"),
  LANDMARKS_FASTEST("Landmarks & Fastest"),
  PHOTO_ARCHIVE("Photo Archive"),
  MYSTERY("Daily Mystery"),
}

data class OvernightWindowPreset(
  val id: String,
  val label: String,
  val subtitle: String,
  val depStartMin: Int,
  val depEndMin: Int,
  val arrStartMin: Int,
  val arrEndMin: Int,
)

val OvernightWindowPresets = listOf(
  OvernightWindowPreset(
    id = "tonight",
    label = "Tonight · 05–09",
    subtitle = "Depart 20:00–23:59 · Wake 05:00–09:00",
    depStartMin = 20 * 60,
    depEndMin = 23 * 60 + 59,
    arrStartMin = 5 * 60,
    arrEndMin = 9 * 60,
  ),
  OvernightWindowPreset(
    id = "evening",
    label = "Evening · 05–10",
    subtitle = "Depart 17:00–22:00 · Wake 05:00–10:00",
    depStartMin = 17 * 60,
    depEndMin = 22 * 60,
    arrStartMin = 5 * 60,
    arrEndMin = 10 * 60,
  ),
  OvernightWindowPreset(
    id = "late",
    label = "Late Night · 06–12",
    subtitle = "Depart 22:00–02:00 · Arrive 06:00–12:00",
    depStartMin = 22 * 60,
    depEndMin = 2 * 60,
    arrStartMin = 6 * 60,
    arrEndMin = 12 * 60,
  ),
)

@Immutable
data class ExploreUiState(
  val section: ExploreSection = ExploreSection.PNR,
  val pnrInput: String = "",
  val pnrError: String? = null,
  val pnrNotice: String? = null,
  val pnrIsLoading: Boolean = false,
  val pnrAutoRefresh: Boolean = false,
  val customApiEndpoint: String = "",
  val hasCustomApiKey: Boolean = false,
  val savedPnrs: List<PnrRecord> = emptyList(),
  val stations: List<StationInfo> = emptyList(),
  val tripFromCode: String = "MMCT",
  val tripToCode: String = "BSB",
  val itineraries: List<MultiLegItinerary> = emptyList(),
  val hasSearchedTrips: Boolean = false,
  val tbFromCode: String = "NDLS",
  val tbToCode: String = "PNBE",
  val tbResults: List<NtesBetweenRow> = emptyList(),
  val tbIsLoading: Boolean = false,
  val tbHasSearched: Boolean = false,
  val tbError: String? = null,
  val breakfastOriginCode: String = "NDLS",
  val breakfastPresetIndex: Int = 0,
  val overnightDestinations: List<OvernightDestination> = emptyList(),
  val isLoadingOvernight: Boolean = false,
  val hasSearchedOvernight: Boolean = false,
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
  private var overnightJob: kotlinx.coroutines.Job? = null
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
            customApiEndpoint = prefs.customApiEndpoint,
            hasCustomApiKey = prefs.hasCustomApiKey,
          )
        }
      }.collect {}
    }
  }

  private fun computeDelaySeries(baseAvg: Int, isLive: Boolean): List<Pair<String, Int>> {
    val todayIdx = LocalDate.now(ZoneId.of("Asia/Kolkata")).dayOfWeek.value - 1
    val labels = DayOfWeek.entries.map { it.name.take(3).lowercase(java.util.Locale.US).replaceFirstChar(Char::uppercase) }
    // Never fabricate historical offsets; only populate today's bar when strictly live telemetry exists.
    return labels.mapIndexed { idx, label ->
      val value = if (isLive && idx == todayIdx) baseAvg else 0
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
    } else if (section == ExploreSection.BY_BREAKFAST && !_uiState.value.hasSearchedOvernight) {
      loadOvernightDestinations()
    }
  }

  fun setBreakfastOrigin(originCode: String) {
    val clean = originCode.trim().uppercase(java.util.Locale.US)
    if (clean.isBlank()) return
    _uiState.update { it.copy(breakfastOriginCode = clean) }
    loadOvernightDestinations(originOverride = clean)
  }

  fun setBreakfastPreset(presetIndex: Int) {
    val safeIdx = presetIndex.coerceIn(0, OvernightWindowPresets.lastIndex)
    _uiState.update { it.copy(breakfastPresetIndex = safeIdx) }
    loadOvernightDestinations(presetOverride = safeIdx)
  }

  fun loadOvernightDestinations(
    originOverride: String? = null,
    presetOverride: Int? = null,
  ) {
    overnightJob?.cancel()
    val snap = _uiState.value
    val origin = originOverride ?: snap.breakfastOriginCode
    val presetIdx = (presetOverride ?: snap.breakfastPresetIndex).coerceIn(0, OvernightWindowPresets.lastIndex)
    val preset = OvernightWindowPresets[presetIdx]
    _uiState.update { it.copy(isLoadingOvernight = true) }
    overnightJob = viewModelScope.launch {
      val list = container.stationRepository.getOvernightDestinations(
        originCode = origin,
        depStartMin = preset.depStartMin,
        depEndMin = preset.depEndMin,
        arrStartMin = preset.arrStartMin,
        arrEndMin = preset.arrEndMin,
      )
      _uiState.update {
        it.copy(
          overnightDestinations = list,
          isLoadingOvernight = false,
          hasSearchedOvernight = true,
        )
      }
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
    _uiState.update { it.copy(pnrInput = clean, pnrError = null, pnrNotice = null) }
  }

  fun clearPnrNotice() {
    _uiState.update { it.copy(pnrNotice = null) }
  }

  fun importPnrFromText(rawText: String) {
    if (isCheckingPnr) return
    if (rawText.isBlank()) {
      _uiState.update { it.copy(pnrError = "Paste an IRCTC booking SMS or e-ticket confirmation text first") }
      return
    }
    isCheckingPnr = true
    _uiState.update { it.copy(pnrIsLoading = true, pnrError = null, pnrNotice = null) }
    viewModelScope.launch {
      try {
        val result = container.stationRepository.importPnrFromText(rawText)
        result
          .onSuccess { record ->
            val masked = com.railradar.android.core.pnr.PnrTextParser.maskPnr(record.pnrNumber)
            _uiState.update {
              it.copy(
                pnrInput = record.pnrNumber,
                pnrNotice = "Saved PNR $masked locally from SMS — verify chart status on IRCTC before boarding.",
              )
            }
          }
          .onFailure { err ->
            _uiState.update { it.copy(pnrError = err.message ?: "Could not parse a 10-digit PNR from text") }
          }
      } finally {
        isCheckingPnr = false
        _uiState.update { it.copy(pnrIsLoading = false) }
      }
    }
  }

  fun checkPnr() {
    if (isCheckingPnr) return
    val input = _uiState.value.pnrInput
    if (input.length != 10) {
      _uiState.update { it.copy(pnrError = "IRCTC PNRs must be exactly 10 digits") }
      return
    }
    isCheckingPnr = true
    _uiState.update { it.copy(pnrIsLoading = true, pnrError = null, pnrNotice = null) }
    viewModelScope.launch {
      try {
        val result = container.stationRepository.lookupPnr(input)
        result.onFailure { err ->
          _uiState.update { it.copy(pnrError = err.message ?: "Invalid 10-digit PNR") }
        }
      } finally {
        isCheckingPnr = false
        _uiState.update { it.copy(pnrIsLoading = false) }
      }
    }
  }

  fun refreshPnr(pnrNumber: String) {
    val clean = pnrNumber.filter { it.isDigit() }.take(10)
    if (clean.length != 10) return
    viewModelScope.launch {
      _uiState.update { it.copy(pnrIsLoading = true, pnrError = null) }
      try {
        val result = container.stationRepository.lookupPnr(clean)
        result.onFailure { err ->
          _uiState.update { it.copy(pnrError = err.message ?: "Unable to refresh PNR") }
        }
      } finally {
        _uiState.update { it.copy(pnrIsLoading = false) }
      }
    }
  }

  fun refreshAllPnrs() {
    val snap = _uiState.value
    if (snap.customApiEndpoint.isBlank() || snap.savedPnrs.isEmpty() || snap.pnrIsLoading) return
    viewModelScope.launch {
      _uiState.update { it.copy(pnrIsLoading = true, pnrError = null) }
      try {
        var lastError: String? = null
        snap.savedPnrs.forEach { pnr ->
          container.stationRepository.lookupPnr(pnr.pnrNumber).onFailure { err ->
            val masked = com.railradar.android.core.pnr.PnrTextParser.maskPnr(pnr.pnrNumber)
            lastError = err.message ?: "Unable to refresh PNR $masked"
          }
        }
        if (lastError != null) {
          _uiState.update { it.copy(pnrError = lastError) }
        }
      } finally {
        _uiState.update { it.copy(pnrIsLoading = false) }
      }
    }
  }

  fun togglePnrAutoRefresh() {
    _uiState.update { it.copy(pnrAutoRefresh = !it.pnrAutoRefresh) }
  }

  fun deletePnr(pnrNumber: String) {
    viewModelScope.launch {
      container.stationRepository.deletePnr(pnrNumber)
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

  private var trainsBetweenJob: kotlinx.coroutines.Job? = null

  fun onTrainsBetweenFromChanged(value: String) {
    _uiState.update {
      it.copy(
        tbFromCode = value.uppercase(java.util.Locale.US).filter { ch -> ch.isLetterOrDigit() }.take(6),
        tbError = null,
      )
    }
  }

  fun onTrainsBetweenToChanged(value: String) {
    _uiState.update {
      it.copy(
        tbToCode = value.uppercase(java.util.Locale.US).filter { ch -> ch.isLetterOrDigit() }.take(6),
        tbError = null,
      )
    }
  }

  fun swapTrainsBetweenEndpoints() {
    _uiState.update { it.copy(tbFromCode = it.tbToCode, tbToCode = it.tbFromCode, tbError = null) }
  }

  /**
   * Point-to-point train search straight from the official NTES (CRIS)
   * enquiry API — the same source Indian Railways' own app uses. Falls
   * back with a clear, honest message when the network or the upstream
   * is unreachable; the bundled catalog is never faked into live results.
   */
  fun searchTrainsBetween() {
    if (trainsBetweenJob?.isActive == true) return
    val snap = _uiState.value
    val from = snap.tbFromCode.trim()
    val to = snap.tbToCode.trim()
    if (from.length < 2 || to.length < 2) {
      _uiState.update { it.copy(tbError = "Enter both station codes (e.g. NDLS, SBC)") }
      return
    }
    if (from == to) {
      _uiState.update { it.copy(tbError = "Origin and destination must differ") }
      return
    }
    trainsBetweenJob?.cancel()
    _uiState.update { it.copy(tbIsLoading = true, tbError = null) }
    trainsBetweenJob = viewModelScope.launch {
      val result = container.ntesRepository.getTrainsBetween(from, to)
      result.fold(
        onSuccess = { rows ->
          _uiState.update {
            it.copy(
              tbResults = rows,
              tbIsLoading = false,
              tbHasSearched = true,
              tbError = if (rows.isEmpty()) "No direct trains found between $from and $to on NTES right now" else null,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              tbIsLoading = false,
              tbHasSearched = true,
              tbError = err.message ?: "NTES could not be reached; check internet and try again",
            )
          }
        },
      )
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
