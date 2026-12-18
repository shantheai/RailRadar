package com.example.feature.radar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.RailRadarContainer
import com.example.core.designsystem.LightingMode
import com.example.data.local.IndiaRailCatalog
import com.example.domain.model.CameraMode
import com.example.domain.model.CoachPosition
import com.example.domain.model.DestinationAlarm
import com.example.domain.model.GeoPoint
import com.example.domain.model.JourneyLogEntry
import com.example.domain.model.RadarFilter
import com.example.domain.model.RakeType
import com.example.domain.model.StationHalt
import com.example.map3d.CorridorTrackLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RadarViewModel(
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(RadarUiState())
  val uiState: StateFlow<RadarUiState> = _uiState.asStateFlow()

  private val selectedFilter = MutableStateFlow(RadarFilter.ALL)

  init {
    loadCorridorsAndRoutes()
    observeStreams()
  }

  private fun loadCorridorsAndRoutes() {
    viewModelScope.launch(Dispatchers.IO) {
      container.trainRepository.ensureSeeded()
      val entities = container.database.trainDao().getAllTrains()
      val routes = HashMap<String, List<GeoPoint>>(entities.size)
      val lines = entities.map { entity ->
        val poly = IndiaRailCatalog.decodePolyline(entity.polylineJson)
        routes[entity.trainNumber] = poly
        CorridorTrackLine(
          corridorId = entity.corridorId,
          electrification = entity.electrification,
          points = poly,
        )
      }
      withContext(Dispatchers.Main) {
        _uiState.update { it.copy(corridors = lines, trainRoutes = routes) }
      }
    }
  }

  private fun observeStreams() {
    viewModelScope.launch {
      combine(
        container.trainRepository.observeLiveTrains(),
        container.trainRepository.observeDataSourceMode(),
        container.stationRepository.observeStations(),
        container.preferencesRepository.observePreferences(),
        container.networkMonitor.isOnline,
      ) { allTrains, mode, stations, prefs, online ->
        Triple(allTrains to mode, stations to prefs, online)
      }.combine(selectedFilter) { bundle, filter ->
        val (trainsAndMode, stationsAndPrefs, online) = bundle
        val (allTrains, mode) = trainsAndMode
        val (stations, prefs) = stationsAndPrefs
        val filtered = when (filter) {
          RadarFilter.ALL -> allTrains
          RadarFilter.VANDE_BHARAT -> allTrains.filter { it.rakeType == RakeType.VANDE_BHARAT }
          RadarFilter.RAJDHANI_SHATABDI -> allTrains.filter {
            it.rakeType == RakeType.RAJDHANI_LHB || it.rakeType == RakeType.SHATABDI_LHB
          }
          RadarFilter.EXPRESS -> allTrains.filter {
            it.rakeType == RakeType.EXPRESS_LHB || it.rakeType == RakeType.EXPRESS_ICF
          }
          RadarFilter.DELAYED -> allTrains.filter { it.delayMinutes > 4 }.sortedByDescending { it.delayMinutes }
          RadarFilter.FASTEST_NOW -> allTrains.sortedByDescending { it.speedKmh }.take(8)
        }
        _uiState.update { current ->
          current.copy(
            trains = filtered,
            allTrains = allTrains,
            stations = stations,
            selectedFilter = filter,
            dataSourceMode = mode,
            isOnline = online,
            lightingMode = prefs.lightingMode,
            batterySaver30Fps = prefs.batterySaver30Fps,
            customApiEndpoint = prefs.customApiEndpoint,
            customApiKey = prefs.customApiKey,
            lastSyncMillis = prefs.lastSyncMillis,
          )
        }
      }.collect {}
    }
  }

  fun onFilterSelected(filter: RadarFilter) {
    selectedFilter.value = filter
  }

  fun onSearchQueryChanged(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
    viewModelScope.launch {
      val results = container.trainRepository.searchIndex(query)
      _uiState.update { it.copy(searchResults = results) }
    }
  }

  fun clearSearch() {
    _uiState.update { it.copy(searchQuery = "", searchResults = emptyList()) }
  }

  fun selectTrain(trainNumber: String, lockFollow: Boolean = true) {
    _uiState.update {
      it.copy(
        selectedTrainNumber = trainNumber,
        selectedCoachCode = null,
        selectedCoachLayout = null,
        cameraMode = if (lockFollow) CameraMode.LockedFollow(trainNumber) else it.cameraMode,
        searchResults = emptyList(),
      )
    }
    viewModelScope.launch {
      val detail = container.trainRepository.getTrainDetail(trainNumber)
      _uiState.update { state ->
        if (state.selectedTrainNumber == trainNumber) {
          state.copy(selectedTrainDetail = detail)
        } else {
          state
        }
      }
    }
  }

  fun dismissTrainInspector() {
    _uiState.update {
      it.copy(
        selectedTrainNumber = null,
        selectedTrainDetail = null,
        selectedCoachCode = null,
        selectedCoachLayout = null,
        cameraMode = CameraMode.FreeExplore,
      )
    }
  }

  fun selectCoach(coach: CoachPosition) {
    val detail = _uiState.value.selectedTrainDetail ?: return
    val isLhb = detail.rakeType != RakeType.EXPRESS_ICF
    viewModelScope.launch {
      val layout = container.trainRepository.getCoachLayout(coach.coachCode, coach.coachClass, isLhb)
      _uiState.update {
        it.copy(selectedCoachCode = coach.coachCode, selectedCoachLayout = layout)
      }
    }
  }

  fun toggleCabRide() {
    val trainNo = _uiState.value.selectedTrainNumber ?: return
    val nextMode = when (_uiState.value.cameraMode) {
      is CameraMode.ScenicCabRide -> CameraMode.LockedFollow(trainNo)
      else -> CameraMode.ScenicCabRide(trainNo, pitch = 68.0)
    }
    _uiState.update { it.copy(cameraMode = nextMode) }
  }

  fun setLockedFollow() {
    val trainNo = _uiState.value.selectedTrainNumber ?: return
    _uiState.update { it.copy(cameraMode = CameraMode.LockedFollow(trainNo)) }
  }

  fun setFreeExplore() {
    if (_uiState.value.cameraMode != CameraMode.FreeExplore) {
      _uiState.update { it.copy(cameraMode = CameraMode.FreeExplore) }
    }
  }

  fun jumpToCityOrGhat(code: String, center: GeoPoint, zoom: Double = 11.4, bearing: Float = 0f) {
    _uiState.update {
      it.copy(
        selectedTrainNumber = null,
        selectedTrainDetail = null,
        searchResults = emptyList(),
        cameraMode = CameraMode.CityOverview(code = code, center = center, zoom = zoom, bearing = bearing),
      )
    }
  }

  fun jumpToStationByCode(stationCode: String) {
    val st = _uiState.value.stations.firstOrNull { it.code.equals(stationCode, ignoreCase = true) } ?: return
    jumpToCityOrGhat(st.code, GeoPoint(st.latitude, st.longitude), zoom = 12.6)
  }

  fun scheduleArrivalAlarm(halt: StationHalt, leadMinutes: Int) {
    val train = _uiState.value.selectedTrain ?: return
    viewModelScope.launch {
      val triggerAt = System.currentTimeMillis() + (leadMinutes.coerceAtLeast(1) * 60_000L)
      val alarm = DestinationAlarm(
        trainNumber = train.trainNumber,
        trainName = train.trainName,
        targetStationCode = halt.stationCode,
        targetStationName = halt.stationName,
        leadMinutes = leadMinutes,
        triggerAtMillis = triggerAt,
        isActive = true,
      )
      val savedId = container.passportRepository.saveAlarm(alarm)
      container.alarmScheduler.schedule(alarm.copy(id = savedId))
      _uiState.update {
        it.copy(
          statusBannerMessage = "Arrival alarm set for ${halt.stationCode} ($leadMinutes min lead)",
        )
      }
    }
  }

  fun logSelectedTrainToPassport() {
    val train = _uiState.value.selectedTrain ?: return
    val detail = _uiState.value.selectedTrainDetail
    viewModelScope.launch {
      container.passportRepository.logJourney(
        JourneyLogEntry(
          trainNumber = train.trainNumber,
          trainName = train.trainName,
          fromCode = train.originCode.ifBlank { detail?.halts?.firstOrNull()?.stationCode ?: "IND" },
          toCode = train.destinationCode.ifBlank { detail?.halts?.lastOrNull()?.stationCode ?: "IND" },
          distanceKm = detail?.distanceKm ?: 450,
          loggedAtMillis = System.currentTimeMillis(),
          isGpsVerified = false,
          rakeType = train.rakeType,
        ),
      )
      _uiState.update {
        it.copy(statusBannerMessage = "Logged ${train.trainNumber} to Rail Passport")
      }
    }
  }

  fun dismissStatusBanner() {
    _uiState.update { it.copy(statusBannerMessage = null) }
  }

  fun openSettings(show: Boolean) {
    _uiState.update { it.copy(showSettingsDialog = show) }
  }

  fun setLightingMode(mode: LightingMode) {
    viewModelScope.launch { container.preferencesRepository.setLightingMode(mode) }
  }

  fun setBatterySaver30Fps(enabled: Boolean) {
    viewModelScope.launch { container.preferencesRepository.setBatterySaver30Fps(enabled) }
  }

  fun saveCustomApi(endpoint: String, apiKey: String) {
    viewModelScope.launch {
      container.preferencesRepository.setCustomApiConfig(endpoint, apiKey)
      _uiState.update {
        it.copy(
          showSettingsDialog = false,
          statusBannerMessage = if (endpoint.isBlank()) {
            "Switched to India Corridor Simulator"
          } else {
            "Saved custom railway API endpoint"
          },
        )
      }
    }
  }

  fun syncCacheNow() {
    viewModelScope.launch {
      container.trainRepository.refreshTelemetryCache()
      _uiState.update { it.copy(statusBannerMessage = "Offline timetable & corridors refreshed") }
    }
  }

  companion object {
    fun factory(container: RailRadarContainer): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return RadarViewModel(container) as T
        }
      }
  }
}
