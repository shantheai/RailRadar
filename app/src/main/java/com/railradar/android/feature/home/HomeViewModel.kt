package com.railradar.android.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.railradar.android.RailRadarContainer
import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.geo.StationAliases
import com.railradar.android.data.remote.NtesException
import com.railradar.android.domain.model.CoachPosition
import com.railradar.android.domain.model.NtesBetweenRow
import com.railradar.android.domain.model.NtesExceptionCategory
import com.railradar.android.domain.model.NtesExceptionInfo
import com.railradar.android.domain.model.NtesExceptionSummary
import com.railradar.android.domain.model.NtesRunStatus
import com.railradar.android.domain.model.NtesStationBoard
import com.railradar.android.domain.model.SearchResultItem
import com.railradar.android.domain.model.StationInfo
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class HomeBetweenResult(
  val row: NtesBetweenRow,
  val matchedViaLabel: String? = null,
)

enum class FareTrainCategory(val label: String) {
  MAIL_EXPRESS("Mail / Express"),
  SUPERFAST("Superfast"),
  RAJDHANI_SHATABDI("Rajdhani / Shatabdi"),
  VANDE_BHARAT("Vande Bharat"),
}

enum class FareClass(val code: String, val label: String, val hasGst: Boolean, val resFee: Int, val sfCharge: Int) {
  SL("SL", "Sleeper (SL)", false, 20, 30),
  AC_3E("3E", "AC 3 Economy", true, 40, 45),
  AC_3A("3A", "AC 3 Tier", true, 40, 45),
  AC_2A("2A", "AC 2 Tier", true, 50, 45),
  AC_1A("1A", "AC First Class", true, 60, 75),
  CC("CC", "AC Chair Car", true, 40, 45),
  EC("EC", "Exec Chair Car", true, 60, 75),
  SECOND_S("2S", "Second Sitting", false, 15, 15),
}

enum class FareQuota(val label: String, val multiplier: Float) {
  GENERAL("General", 1.0f),
  TATKAL("Tatkal", 1.3f),
}

@Immutable
data class FareBreakdown(
  val baseFare: Int,
  val reservationFee: Int,
  val superfastCharge: Int,
  val tatkalExtra: Int,
  val gst: Int,
  val totalFare: Int,
)

@Immutable
data class HomeUiState(
  val isOnline: Boolean = true,
  val fromCode: String = "NDLS",
  val fromName: String = "New Delhi",
  val toCode: String = "HWH",
  val toName: String = "Howrah Junction",
  val searchNearbyStations: Boolean = false,
  val stations: List<StationInfo> = emptyList(),
  val showStationPickerFor: String? = null, // "FROM" | "TO" | null
  val stationPickerQuery: String = "",
  val stationPickerResults: List<StationInfo> = emptyList(),
  // Trains Between Stations
  val trainsBetweenLoading: Boolean = false,
  val trainsBetweenResults: List<HomeBetweenResult> = emptyList(),
  val trainsBetweenError: String? = null,
  val showTrainsBetweenSheet: Boolean = false,
  val trainsBetweenRouteLabel: String = "",
  // Live Train Status
  val liveTrainQuery: String = "",
  val liveTrainSuggestions: List<SearchResultItem> = emptyList(),
  val showLiveStatusSheet: Boolean = false,
  val selectedLiveTrainNo: String = "",
  val liveStatusLoading: Boolean = false,
  val liveStatusResult: NtesRunStatus? = null,
  val liveStatusException: NtesExceptionInfo? = null,
  val liveStatusError: String? = null,
  // Train Exception Info
  val exceptionSummary: NtesExceptionSummary? = null,
  val exceptionsLoading: Boolean = false,
  val exceptionsError: String? = null,
  val showExceptionsSheet: Boolean = false,
  val selectedExceptionCategory: NtesExceptionCategory = NtesExceptionCategory.CANCELLED,
  val exceptionCheckTrainNo: String = "",
  val exceptionCheckLoading: Boolean = false,
  val exceptionCheckResult: NtesExceptionInfo? = null,
  val exceptionCheckError: String? = null,
  // Quick Service: Avg Delay
  val showAvgDelaySheet: Boolean = false,
  val avgDelayStationCode: String = "NDLS",
  val avgDelayLoading: Boolean = false,
  val avgDelayBoard: NtesStationBoard? = null,
  val avgDelayError: String? = null,
  // Quick Service: Seats
  val showSeatsSheet: Boolean = false,
  val seatsTrainNo: String = "",
  val seatsClassCode: String = "3A",
  val seatsDayOffset: Int = 1,
  val seatsCoaches: List<CoachPosition> = emptyList(),
  val seatsTrainName: String = "",
  val seatsLoadingCoaches: Boolean = false,
  // Quick Service: Fare
  val showFareSheet: Boolean = false,
  val fareDistanceKm: String = "500",
  val fareCategory: FareTrainCategory = FareTrainCategory.SUPERFAST,
  val fareClass: FareClass = FareClass.AC_3A,
  val fareQuota: FareQuota = FareQuota.GENERAL,
  val fareRouteHint: String? = null,
  // Navigation Drawer / Info Menu
  val showMenuSheet: Boolean = false,
  val showAboutDialog: Boolean = false,
  val statusBanner: String? = null,
)

@OptIn(FlowPreview::class)
class HomeViewModel(
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(HomeUiState(isOnline = container.networkMonitor.checkCurrentlyOnline()))
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  private val liveQueryFlow = MutableStateFlow("")
  private val pickerQueryFlow = MutableStateFlow("")
  private var trainsBetweenJob: Job? = null
  private var liveStatusJob: Job? = null
  private var exceptionsJob: Job? = null
  private var exceptionCheckJob: Job? = null
  private var avgDelayJob: Job? = null
  private var seatsCoachJob: Job? = null

  init {
    viewModelScope.launch {
      container.networkMonitor.isOnline.collect { online ->
        _uiState.update { it.copy(isOnline = online) }
      }
    }

    viewModelScope.launch {
      container.trainRepository.ensureSeeded()
      container.stationRepository.observeStations().collect { stations ->
        _uiState.update { state ->
          val fromResolved = stations.firstOrNull { it.code.equals(state.fromCode, ignoreCase = true) }?.name ?: state.fromName
          val toResolved = stations.firstOrNull { it.code.equals(state.toCode, ignoreCase = true) }?.name ?: state.toName
          state.copy(
            stations = stations,
            fromName = fromResolved,
            toName = toResolved,
            stationPickerResults = filterStations(stations, state.stationPickerQuery),
          )
        }
      }
    }

    viewModelScope.launch {
      liveQueryFlow
        .debounce(220L)
        .distinctUntilChanged()
        .collectLatest { raw ->
          val query = raw.trim()
          if (query.length < 2) {
            _uiState.update { it.copy(liveTrainSuggestions = emptyList()) }
            return@collectLatest
          }
          val hits = withContext(Dispatchers.IO) {
            container.trainRepository.searchIndex(query).filter { !it.isStation }.take(6)
          }
          _uiState.update { it.copy(liveTrainSuggestions = hits) }
        }
    }

    viewModelScope.launch {
      pickerQueryFlow
        .debounce(120L)
        .distinctUntilChanged()
        .collectLatest { query ->
          val currentStations = _uiState.value.stations
          val filtered = withContext(Dispatchers.Default) {
            filterStations(currentStations, query)
          }
          _uiState.update { it.copy(stationPickerResults = filtered) }
        }
    }

    // Hub exceptions scan is user-driven (tap Refresh or open Exceptions sheet)
    // to avoid firing 4 POST requests to NTES automatically on every cold start.
  }

  private fun filterStations(stations: List<StationInfo>, rawQuery: String): List<StationInfo> {
    val q = rawQuery.trim()
    if (q.isEmpty()) {
      return stations.filter { it.isMajorJunction }.take(40).ifEmpty { stations.take(40) }
    }
    val upper = q.uppercase(Locale.US)
    val aliasCodes = StationAliases.expandAliasCodes(q)
    val primary = stations
      .asSequence()
      .filter {
        val codeUpper = it.code.uppercase(Locale.US)
        codeUpper.startsWith(upper) ||
          codeUpper in aliasCodes ||
          it.name.contains(q, ignoreCase = true) ||
          it.regionalName.contains(q, ignoreCase = true) ||
          it.state.contains(q, ignoreCase = true)
      }
      .sortedByDescending {
        val codeUpper = it.code.uppercase(Locale.US)
        when {
          codeUpper == upper -> 4
          codeUpper.startsWith(upper) -> 3
          codeUpper in aliasCodes -> 2
          it.isMajorJunction -> 1
          else -> 0
        }
      }
      .take(60)
      .toList()

    if (primary.size >= 10 || q.length < 4) return primary
    val seenCodes = primary.mapTo(HashSet()) { it.code.uppercase(Locale.US) }
    val fuzzyAliasCodes = if (aliasCodes.isEmpty()) StationAliases.expandFuzzyAliasCodes(q) else emptySet()
    val fuzzy = stations
      .asSequence()
      .filter {
        val codeUpper = it.code.uppercase(Locale.US)
        codeUpper !in seenCodes &&
          (codeUpper in fuzzyAliasCodes || StationAliases.isFuzzyMatch(q, it.name))
      }
      .sortedByDescending {
        val codeUpper = it.code.uppercase(Locale.US)
        when {
          codeUpper in fuzzyAliasCodes && it.isMajorJunction -> 3
          codeUpper in fuzzyAliasCodes -> 2
          it.isMajorJunction -> 1
          else -> 0
        }
      }
      .take(60 - primary.size)
      .toList()
    return primary + fuzzy
  }

  fun openStationPicker(target: String) {
    _uiState.update {
      it.copy(
        showStationPickerFor = target,
        stationPickerQuery = "",
        stationPickerResults = filterStations(it.stations, ""),
      )
    }
    pickerQueryFlow.value = ""
  }

  fun dismissStationPicker() {
    _uiState.update { it.copy(showStationPickerFor = null, stationPickerQuery = "") }
  }

  fun onStationPickerQueryChanged(query: String) {
    _uiState.update { it.copy(stationPickerQuery = query) }
    pickerQueryFlow.value = query
  }

  fun selectStationForPicker(code: String, name: String) {
    val cleanCode = code.trim().uppercase(Locale.US).filter(Char::isLetterOrDigit).take(6)
    if (cleanCode.length < 2) return
    val resolvedName = name.ifBlank { cleanCode }
    _uiState.update { state ->
      when (state.showStationPickerFor) {
        "FROM" -> state.copy(
          fromCode = cleanCode,
          fromName = resolvedName,
          showStationPickerFor = null,
          stationPickerQuery = "",
          trainsBetweenError = null,
        )
        "TO" -> state.copy(
          toCode = cleanCode,
          toName = resolvedName,
          showStationPickerFor = null,
          stationPickerQuery = "",
          trainsBetweenError = null,
        )
        else -> state.copy(showStationPickerFor = null)
      }
    }
  }

  fun clearFromStation() {
    _uiState.update { it.copy(fromCode = "", fromName = "", trainsBetweenError = null) }
  }

  fun clearToStation() {
    _uiState.update { it.copy(toCode = "", toName = "", trainsBetweenError = null) }
  }

  fun swapStations() {
    _uiState.update {
      it.copy(
        fromCode = it.toCode,
        fromName = it.toName,
        toCode = it.fromCode,
        toName = it.fromName,
        trainsBetweenError = null,
      )
    }
  }

  fun toggleNearbyStations(checked: Boolean) {
    _uiState.update { it.copy(searchNearbyStations = checked) }
  }

  fun dismissTrainsBetweenSheet() {
    _uiState.update { it.copy(showTrainsBetweenSheet = false) }
  }

  fun searchTrainsBetween() {
    val state = _uiState.value
    val from = state.fromCode.trim().uppercase(Locale.US)
    val to = state.toCode.trim().uppercase(Locale.US)
    if (from.length < 2 || to.length < 2) {
      _uiState.update {
        it.copy(
          showTrainsBetweenSheet = true,
          trainsBetweenError = "Select both origin and destination stations first.",
          trainsBetweenResults = emptyList(),
        )
      }
      return
    }
    if (from == to) {
      _uiState.update {
        it.copy(
          showTrainsBetweenSheet = true,
          trainsBetweenError = "Origin and destination stations must be different.",
          trainsBetweenResults = emptyList(),
        )
      }
      return
    }

    trainsBetweenJob?.cancel()
    _uiState.update {
      it.copy(
        showTrainsBetweenSheet = true,
        trainsBetweenLoading = true,
        trainsBetweenError = null,
        trainsBetweenResults = emptyList(),
        trainsBetweenRouteLabel = "$from → $to",
      )
    }

    trainsBetweenJob = viewModelScope.launch {
      val collected = LinkedHashMap<String, HomeBetweenResult>()
      val primaryResult = container.ntesRepository.getTrainsBetween(from, to)
      var primaryFailure: Throwable? = null
      primaryResult.fold(
        onSuccess = { rows ->
          rows.forEach { row ->
            collected.putIfAbsent("${row.trainNumber}|${row.departureLabel}", HomeBetweenResult(row = row))
          }
        },
        onFailure = { primaryFailure = it },
      )

      if (state.searchNearbyStations && state.stations.isNotEmpty()) {
        val nearbyFrom = findNearbyStationCodes(state.stations, from, 40_000.0).take(1)
        val nearbyTo = findNearbyStationCodes(state.stations, to, 40_000.0).take(1)
        val extraPairs = buildList {
          nearbyFrom.forEach { nf -> if (nf != to) add(nf to to) }
          nearbyTo.forEach { nt -> if (nt != from) add(from to nt) }
        }.distinct().take(2)
        extraPairs.forEach { (nf, nt) ->
          container.ntesRepository.getTrainsBetween(nf, nt).onSuccess { rows ->
            rows.forEach { row ->
              collected.putIfAbsent(
                "${row.trainNumber}|${row.departureLabel}",
                HomeBetweenResult(row = row, matchedViaLabel = "Via nearby $nf → $nt"),
              )
            }
          }
        }
      }

      val finalList = collected.values.toList()
      val pf = primaryFailure
      val errMsg = when {
        finalList.isNotEmpty() -> null
        pf != null -> (pf as? NtesException)?.userMessage
          ?: pf.message
          ?: "NTES could not be reached. Check internet and try again."
        else -> "No direct trains found on NTES for $from → $to right now."
      }
      _uiState.update {
        it.copy(
          trainsBetweenLoading = false,
          trainsBetweenResults = finalList,
          trainsBetweenError = errMsg,
        )
      }
      // Refresh route-aware exceptions in background using real returned train numbers.
      val probeTrains = finalList.take(3).map { it.row.trainNumber }
      if (probeTrains.isNotEmpty()) {
        refreshExceptions(extraProbes = probeTrains)
      }
    }
  }

  private suspend fun findNearbyStationCodes(
    stations: List<StationInfo>,
    targetCode: String,
    radiusMeters: Double,
  ): List<String> = withContext(Dispatchers.Default) {
    val anchor = stations.firstOrNull { it.code.equals(targetCode, ignoreCase = true) } ?: return@withContext emptyList()
    stations
      .asSequence()
      .filter { !it.code.equals(targetCode, ignoreCase = true) }
      .map { it.code to Haversine.distanceMeters(anchor.latitude, anchor.longitude, it.latitude, it.longitude) }
      .filter { (_, meters) -> meters <= radiusMeters }
      .sortedBy { it.second }
      .map { it.first }
      .toList()
  }

  // ---- Live Train Status ----

  fun onLiveTrainQueryChanged(value: String) {
    _uiState.update { it.copy(liveTrainQuery = value) }
    liveQueryFlow.value = value
  }

  fun submitLiveTrainQuery(trainNumberOverride: String? = null) {
    val raw = (trainNumberOverride ?: _uiState.value.liveTrainQuery).trim()
    val digits = raw.filter(Char::isDigit)
    val trainNo = when {
      digits.length == 5 -> digits
      _uiState.value.liveTrainSuggestions.isNotEmpty() -> _uiState.value.liveTrainSuggestions.first().codeOrNumber
      else -> {
        _uiState.update {
          it.copy(
            showLiveStatusSheet = true,
            selectedLiveTrainNo = raw,
            liveStatusResult = null,
            liveStatusException = null,
            liveStatusLoading = false,
            liveStatusError = "Enter a 5-digit train number (e.g. 12951) or choose a train from suggestions.",
          )
        }
        return
      }
    }
    fetchLiveTrainStatus(trainNo)
  }

  fun fetchLiveTrainStatus(trainNumber: String) {
    val clean = trainNumber.trim().filter(Char::isDigit).take(5)
    if (clean.length != 5) return
    liveStatusJob?.cancel()
    _uiState.update {
      it.copy(
        showLiveStatusSheet = true,
        selectedLiveTrainNo = clean,
        liveStatusLoading = true,
        liveStatusError = null,
        liveStatusResult = null,
        liveStatusException = null,
        liveTrainSuggestions = emptyList(),
      )
    }
    liveStatusJob = viewModelScope.launch {
      val runRes = container.ntesRepository.getActiveRunStatus(clean)
      runRes.fold(
        onSuccess = { status ->
          _uiState.update {
            it.copy(
              liveStatusLoading = false,
              liveStatusResult = status,
              liveStatusError = null,
            )
          }
          container.ntesRepository.getTrainExceptions(clean).onSuccess { excp ->
            _uiState.update { it.copy(liveStatusException = excp) }
          }
        },
        onFailure = { error ->
          _uiState.update {
            it.copy(
              liveStatusLoading = false,
              liveStatusError = (error as? NtesException)?.userMessage
                ?: error.message
                ?: "NTES live status unavailable right now.",
            )
          }
        },
      )
    }
  }

  fun dismissLiveStatusSheet() {
    _uiState.update { it.copy(showLiveStatusSheet = false) }
  }

  // ---- Train Exception Info ----

  fun refreshExceptions(extraProbes: List<String> = emptyList()) {
    if (exceptionsJob?.isActive == true && extraProbes.isEmpty()) return
    exceptionsJob?.cancel()
    val state = _uiState.value
    val hubs = buildList {
      if (state.fromCode.length >= 2) add(state.fromCode)
      add("NDLS")
      add("HWH")
      add("CSMT")
      add("MAS")
    }.distinct().take(4)

    _uiState.update { it.copy(exceptionsLoading = true, exceptionsError = null) }
    exceptionsJob = viewModelScope.launch {
      val result = container.ntesRepository.getHubExceptionSummary(
        stationCodes = hubs,
        probeTrainNumbers = extraProbes,
      )
      result.fold(
        onSuccess = { summary ->
          _uiState.update {
            it.copy(
              exceptionSummary = summary,
              exceptionsLoading = false,
              exceptionsError = null,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              exceptionsLoading = false,
              exceptionsError = (err as? NtesException)?.userMessage
                ?: err.message
                ?: "Unable to reach NTES right now",
            )
          }
        },
      )
    }
  }

  fun openExceptionsSheet(category: NtesExceptionCategory = NtesExceptionCategory.CANCELLED) {
    _uiState.update {
      it.copy(
        showExceptionsSheet = true,
        selectedExceptionCategory = category,
      )
    }
    if (_uiState.value.exceptionSummary == null && !_uiState.value.exceptionsLoading) {
      refreshExceptions()
    }
  }

  fun dismissExceptionsSheet() {
    _uiState.update { it.copy(showExceptionsSheet = false) }
  }

  fun selectExceptionCategory(category: NtesExceptionCategory) {
    _uiState.update { it.copy(selectedExceptionCategory = category) }
  }

  fun onExceptionCheckTrainChanged(value: String) {
    _uiState.update {
      it.copy(
        exceptionCheckTrainNo = value.filter(Char::isDigit).take(5),
        exceptionCheckError = null,
      )
    }
  }

  fun checkSingleTrainException() {
    val clean = _uiState.value.exceptionCheckTrainNo.trim()
    if (clean.length != 5) {
      _uiState.update { it.copy(exceptionCheckError = "Enter a 5-digit train number") }
      return
    }
    exceptionCheckJob?.cancel()
    _uiState.update { it.copy(exceptionCheckLoading = true, exceptionCheckError = null, exceptionCheckResult = null) }
    exceptionCheckJob = viewModelScope.launch {
      container.ntesRepository.getTrainExceptions(clean).fold(
        onSuccess = { info ->
          _uiState.update { it.copy(exceptionCheckLoading = false, exceptionCheckResult = info) }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              exceptionCheckLoading = false,
              exceptionCheckError = (err as? NtesException)?.userMessage ?: err.message ?: "Lookup failed",
            )
          }
        },
      )
    }
  }

  // ---- Avg Delay Sheet (Real NTES Live Board Delay Stats) ----

  fun openAvgDelaySheet(stationCodeOverride: String? = null) {
    val code = (stationCodeOverride ?: _uiState.value.fromCode.ifBlank { "NDLS" }).uppercase(Locale.US)
    _uiState.update {
      it.copy(
        showAvgDelaySheet = true,
        avgDelayStationCode = code,
        avgDelayLoading = true,
        avgDelayError = null,
      )
    }
    avgDelayJob?.cancel()
    avgDelayJob = viewModelScope.launch {
      container.ntesRepository.getStationBoard(code, 4).fold(
        onSuccess = { board ->
          _uiState.update {
            it.copy(
              avgDelayBoard = board,
              avgDelayLoading = false,
              avgDelayError = null,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              avgDelayBoard = null,
              avgDelayLoading = false,
              avgDelayError = (err as? NtesException)?.userMessage
                ?: err.message
                ?: "Unable to load live NTES delay data",
            )
          }
        },
      )
    }
  }

  fun dismissAvgDelaySheet() {
    _uiState.update { it.copy(showAvgDelaySheet = false) }
  }

  // ---- Seats Availability & Coach Composition Sheet ----

  fun openSeatsSheet() {
    val prefillTrain = _uiState.value.liveTrainQuery.filter(Char::isDigit).take(5)
      .ifBlank { _uiState.value.selectedLiveTrainNo }
    _uiState.update {
      it.copy(
        showSeatsSheet = true,
        seatsTrainNo = prefillTrain,
      )
    }
    if (prefillTrain.length == 5) {
      loadSeatsCoachComposition(prefillTrain)
    }
  }

  fun dismissSeatsSheet() {
    _uiState.update { it.copy(showSeatsSheet = false) }
  }

  fun onSeatsTrainChanged(value: String) {
    val clean = value.filter(Char::isDigit).take(5)
    _uiState.update { it.copy(seatsTrainNo = clean) }
    if (clean.length == 5) {
      loadSeatsCoachComposition(clean)
    } else {
      _uiState.update { it.copy(seatsCoaches = emptyList(), seatsTrainName = "") }
    }
  }

  fun onSeatsClassSelected(code: String) {
    _uiState.update { it.copy(seatsClassCode = code) }
  }

  fun onSeatsDaySelected(offset: Int) {
    _uiState.update { it.copy(seatsDayOffset = offset.coerceIn(0, 6)) }
  }

  private fun loadSeatsCoachComposition(trainNo: String) {
    seatsCoachJob?.cancel()
    _uiState.update { it.copy(seatsLoadingCoaches = true) }
    seatsCoachJob = viewModelScope.launch {
      val detail = withContext(Dispatchers.IO) {
        container.trainRepository.getTrainDetail(trainNo)
      }
      _uiState.update {
        it.copy(
          seatsLoadingCoaches = false,
          seatsCoaches = detail?.coaches.orEmpty(),
          seatsTrainName = detail?.trainName.orEmpty(),
        )
      }
    }
  }

  // ---- Fare Estimator Sheet ----

  fun openFareSheet() {
    val state = _uiState.value
    val anchorFrom = state.stations.firstOrNull { it.code.equals(state.fromCode, ignoreCase = true) }
    val anchorTo = state.stations.firstOrNull { it.code.equals(state.toCode, ignoreCase = true) }
    val estDistanceKm = if (anchorFrom != null && anchorTo != null) {
      val straightKm = Haversine.distanceMeters(
        anchorFrom.latitude, anchorFrom.longitude,
        anchorTo.latitude, anchorTo.longitude,
      ) / 1000.0
      (straightKm * 1.18).roundToInt().coerceIn(20, 4500)
    } else {
      state.fareDistanceKm.toIntOrNull() ?: 500
    }
    _uiState.update {
      it.copy(
        showFareSheet = true,
        fareDistanceKm = estDistanceKm.toString(),
        fareRouteHint = if (anchorFrom != null && anchorTo != null) {
          "Approx rail distance for ${anchorFrom.code} → ${anchorTo.code}"
        } else {
          "Adjust distance in km for an approximate Indian Railways tariff breakdown"
        },
      )
    }
  }

  fun dismissFareSheet() {
    _uiState.update { it.copy(showFareSheet = false) }
  }

  fun onFareDistanceChanged(value: String) {
    _uiState.update { it.copy(fareDistanceKm = value.filter(Char::isDigit).take(4)) }
  }

  fun onFareCategorySelected(category: FareTrainCategory) {
    _uiState.update { it.copy(fareCategory = category) }
  }

  fun onFareClassSelected(cls: FareClass) {
    _uiState.update { it.copy(fareClass = cls) }
  }

  fun onFareQuotaSelected(quota: FareQuota) {
    _uiState.update { it.copy(fareQuota = quota) }
  }

  // ---- Menu & About ----

  fun setMenuSheetVisible(visible: Boolean) {
    _uiState.update { it.copy(showMenuSheet = visible) }
  }

  fun setAboutDialogVisible(visible: Boolean) {
    _uiState.update { it.copy(showAboutDialog = visible) }
  }

  fun clearStatusBanner() {
    _uiState.update { it.copy(statusBanner = null) }
  }

  fun pingLiveConnection() {
    val online = container.networkMonitor.checkCurrentlyOnline()
    _uiState.update {
      it.copy(
        isOnline = online,
        statusBanner = if (online) {
          "Online · Connected to official NTES (CRIS)"
        } else {
          "Offline · Live NTES queries paused"
        },
      )
    }
    if (online) refreshExceptions()
  }

  companion object {
    fun factory(container: RailRadarContainer): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return HomeViewModel(container) as T
        }
      }
  }
}

/**
 * Transparent approximate Indian Railways fare estimator based on public
 * base-per-km passenger tariff slabs + standard reservation/superfast/GST.
 * Always presented as an estimate with a link to official IndianRail Fare Enquiry.
 */
fun computeEstimatedIrFare(
  distanceKm: Int,
  category: FareTrainCategory,
  cls: FareClass,
  quota: FareQuota,
): FareBreakdown {
  val d = distanceKm.coerceIn(10, 5000)
  val perKm = when (cls) {
    FareClass.SECOND_S -> 0.42
    FareClass.SL -> 0.64
    FareClass.AC_3E -> 1.48
    FareClass.AC_3A -> 1.62
    FareClass.CC -> 1.55
    FareClass.AC_2A -> 2.34
    FareClass.EC -> 3.05
    FareClass.AC_1A -> 3.92
  }
  val categoryFactor = when (category) {
    FareTrainCategory.MAIL_EXPRESS -> 1.0
    FareTrainCategory.SUPERFAST -> 1.04
    FareTrainCategory.RAJDHANI_SHATABDI -> 1.28
    FareTrainCategory.VANDE_BHARAT -> 1.38
  }
  val rawBase = (d * perKm * categoryFactor).coerceAtLeast(35.0)
  val baseRounded = (ceil(rawBase / 5.0) * 5.0).toInt()
  val sf = if (category == FareTrainCategory.SUPERFAST || category == FareTrainCategory.VANDE_BHARAT) {
    cls.sfCharge
  } else {
    0
  }
  val subtotal = baseRounded + cls.resFee + sf
  val tatkalExtra = if (quota == FareQuota.TATKAL) {
    when (cls) {
      FareClass.SECOND_S -> (baseRounded * 0.10).roundToInt().coerceIn(10, 15)
      FareClass.SL -> (baseRounded * 0.30).roundToInt().coerceIn(100, 200)
      FareClass.AC_3E, FareClass.AC_3A, FareClass.CC -> (baseRounded * 0.30).roundToInt().coerceIn(300, 400)
      FareClass.AC_2A, FareClass.EC -> (baseRounded * 0.30).roundToInt().coerceIn(400, 500)
      FareClass.AC_1A -> 0 // Tatkal is not offered in First AC (1A) on Indian Railways.
    }
  } else {
    0
  }
  val taxable = subtotal + tatkalExtra
  val gst = if (cls.hasGst) ceil(taxable * 0.05).toInt() else 0
  return FareBreakdown(
    baseFare = baseRounded,
    reservationFee = cls.resFee,
    superfastCharge = sf,
    tatkalExtra = tatkalExtra,
    gst = gst,
    totalFare = taxable + gst,
  )
}

enum class BetweenSortMode(val label: String) {
  DEFAULT("Default"),
  FASTEST("Fastest"),
  EARLIEST("Earliest"),
}

private val durationDayRegex = Regex("""(\d+)\s*d""", RegexOption.IGNORE_CASE)
private val durationHourRegex = Regex("""(\d+)\s*h""", RegexOption.IGNORE_CASE)
private val durationMinRegex = Regex("""(\d+)\s*m""", RegexOption.IGNORE_CASE)
private val colonTimeRegex = Regex("""\b(\d{1,2}):(\d{2})\b""")

/** Parses duration labels like `17h 20m`, `1d 4h 5m`, or `17:20` into minutes (`Int.MAX_VALUE` if unknown). */
internal fun parseDurationMinutes(label: String): Int {
  val trimmed = label.trim()
  if (trimmed.isEmpty()) return Int.MAX_VALUE
  val d = durationDayRegex.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
  val h = durationHourRegex.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
  val m = durationMinRegex.find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()
  if (d != null || h != null || m != null) {
    return (d ?: 0) * 1440 + (h ?: 0) * 60 + (m ?: 0)
  }
  val colon = colonTimeRegex.find(trimmed)
  if (colon != null) {
    val ch = colon.groupValues[1].toIntOrNull() ?: return Int.MAX_VALUE
    val cm = colon.groupValues[2].toIntOrNull() ?: return Int.MAX_VALUE
    return ch * 60 + cm
  }
  return Int.MAX_VALUE
}

/** Parses 24h clock labels like `06:30` or `19:55` into minutes past midnight (`Int.MAX_VALUE` if unknown). */
internal fun parseClockMinutes(label: String): Int {
  val match = colonTimeRegex.find(label.trim()) ?: return Int.MAX_VALUE
  val h = match.groupValues[1].toIntOrNull() ?: return Int.MAX_VALUE
  val m = match.groupValues[2].toIntOrNull() ?: return Int.MAX_VALUE
  if (h !in 0..23 || m !in 0..59) return Int.MAX_VALUE
  return h * 60 + m
}

internal fun sortBetweenResults(
  results: List<HomeBetweenResult>,
  mode: BetweenSortMode,
): List<HomeBetweenResult> = when (mode) {
  BetweenSortMode.DEFAULT -> results
  BetweenSortMode.FASTEST -> results.sortedBy { parseDurationMinutes(it.row.travelTimeLabel) }
  BetweenSortMode.EARLIEST -> results.sortedBy { parseClockMinutes(it.row.departureLabel) }
}

/** Normalizes speech recognizer output so spoken digit sequences become compact train numbers. */
internal fun extractVoiceSearchQuery(spoken: String): String {
  val trimmed = spoken.trim()
  if (trimmed.isEmpty()) return ""
  val compactDigits = trimmed.replace(Regex("""[\s-]+"""), "")
  return if (compactDigits.all(Char::isDigit) && compactDigits.length in 3..5) {
    compactDigits
  } else {
    trimmed
  }
}
