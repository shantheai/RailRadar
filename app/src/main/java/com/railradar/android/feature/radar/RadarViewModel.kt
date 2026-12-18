package com.railradar.android.feature.radar

import android.app.Application
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.android.gms.common.api.ResolvableApiException
import com.railradar.android.RailRadarContainer
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.geo.TrackInterpolator
import com.railradar.android.core.location.JourneyForegroundService
import com.railradar.android.core.location.LocationFixResult
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.CoachPosition
import com.railradar.android.domain.model.CrossingAlert
import com.railradar.android.domain.model.DestinationAlarm
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.JourneyLogEntry
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.NearMeSummary
import com.railradar.android.domain.model.NearbyStationDistance
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.StationHalt
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.domain.repository.SyncOutcome
import com.railradar.android.map3d.CorridorTrackLine
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface RadarUiEvent {
  data class FlyToUserLocation(val point: GeoPoint, val nearestStationCode: String?) : RadarUiEvent
  data class RequestLocationSettings(val exception: ResolvableApiException) : RadarUiEvent
  data class OpenExactAlarmSettings(val intent: Intent) : RadarUiEvent
}

@OptIn(FlowPreview::class)
class RadarViewModel(
  private val appContext: Application,
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    RadarUiState(hasLocationPermission = container.gpsTracker.hasLocationPermission()),
  )
  val uiState: StateFlow<RadarUiState> = _uiState.asStateFlow()

  private val _uiEvents = MutableSharedFlow<RadarUiEvent>(extraBufferCapacity = 4)
  val uiEvents: SharedFlow<RadarUiEvent> = _uiEvents.asSharedFlow()

  private val selectedFilter = MutableStateFlow(RadarFilter.ALL)
  private val routeDistancesCache = HashMap<String, Pair<List<GeoPoint>, DoubleArray>>()
  private var lastUserPoint: GeoPoint? = null

  val mapTrainsFlow: StateFlow<List<LiveTrainTelemetry>> = combine(
    container.trainRepository.observeLiveTrains(),
    selectedFilter,
  ) { allTrains, filter ->
    applyRadarFilter(allTrains, filter)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

  init {
    loadCorridorsAndRoutes()
    observeThrottledStreams()
  }

  private fun loadCorridorsAndRoutes() {
    viewModelScope.launch(Dispatchers.IO) {
      container.trainRepository.ensureSeeded()
      val entities = container.database.trainDao().getAllTrains()
      val routes = HashMap<String, List<GeoPoint>>(entities.size)
      val polyCache = HashMap<String, Pair<List<GeoPoint>, DoubleArray>>()
      val uniqueCorridors = LinkedHashMap<String, CorridorTrackLine>()
      entities.forEach { entity ->
        val (poly, cum) = polyCache.getOrPut(entity.polylineJson) {
          val decoded = IndiaRailCatalog.decodePolyline(entity.polylineJson)
          decoded to Haversine.cumulativeDistances(decoded)
        }
        routes[entity.trainNumber] = poly
        routeDistancesCache[entity.trainNumber] = poly to cum
        val key = "${entity.corridorId}_${entity.electrification}"
        if (!uniqueCorridors.containsKey(key) && poly.size >= 2) {
          uniqueCorridors[key] = CorridorTrackLine(
            corridorId = entity.corridorId,
            electrification = entity.electrification,
            points = poly,
          )
        }
      }
      val lines = uniqueCorridors.values.toList()
      withContext(Dispatchers.Main) {
        _uiState.update { it.copy(corridors = lines, trainRoutes = routes) }
      }
    }
  }

  private fun observeThrottledStreams() {
    viewModelScope.launch {
      combine(
        container.trainRepository.observeLiveTrains().sample(500L),
        container.trainRepository.observeDataSourceMode(),
        container.trainRepository.observeLastTelemetryError(),
        container.stationRepository.observeStations(),
        container.preferencesRepository.observePreferences(),
      ) { allTrains, mode, telemetryErr, stations, prefs ->
        SnapshotBundle(allTrains, mode, telemetryErr, stations, prefs)
      }.combine(selectedFilter) { bundle, filter ->
        bundle to filter
      }.combine(container.networkMonitor.isOnline) { (bundle, filter), online ->
        val filtered = applyRadarFilter(bundle.allTrains, filter)
        _uiState.update { current ->
          val updatedDetail = current.selectedTrainDetail?.let { detail ->
            val liveTrain = bundle.allTrains.firstOrNull { it.trainNumber == detail.trainNumber }
            if (liveTrain != null) recomputeDynamicHalts(detail, liveTrain) else detail
          }
          val crossing = current.selectedTrainNumber?.let { selectedNo ->
            computeCrossingAlert(selectedNo, bundle.allTrains)
          }
          val nearMe = lastUserPoint?.let { pt ->
            buildNearMeSummary(pt, current.nearMeRadiusKm, bundle.stations, bundle.allTrains)
          }

          current.copy(
            trains = filtered,
            allTrains = bundle.allTrains,
            stations = bundle.stations,
            selectedFilter = filter,
            selectedTrainDetail = updatedDetail,
            crossingAlert = crossing,
            nearMeSummary = nearMe,
            dataSourceMode = bundle.mode,
            lastTelemetryError = bundle.telemetryError,
            isOnline = online,
            lightingMode = bundle.prefs.lightingMode,
            batterySaver30Fps = bundle.prefs.batterySaver30Fps,
            customApiEndpoint = bundle.prefs.customApiEndpoint,
            customApiKey = bundle.prefs.customApiKey,
            lastSyncMillis = bundle.prefs.lastSyncMillis,
            hasRequestedInitialLocation = bundle.prefs.hasRequestedInitialLocation,
            showRegionalNames = bundle.prefs.showRegionalNames,
            activeJourneyTrainNumber = bundle.prefs.activeJourneyTrainNumber,
            hasLocationPermission = container.gpsTracker.hasLocationPermission(),
          )
        }
      }.collect {}
    }
  }

  private fun applyRadarFilter(
    allTrains: List<LiveTrainTelemetry>,
    filter: RadarFilter,
  ): List<LiveTrainTelemetry> {
    return when (filter) {
      RadarFilter.ALL -> allTrains
      RadarFilter.VANDE_BHARAT -> allTrains.filter { it.rakeType == RakeType.VANDE_BHARAT }
      RadarFilter.RAJDHANI_SHATABDI -> allTrains.filter {
        it.rakeType == RakeType.RAJDHANI_LHB || it.rakeType == RakeType.SHATABDI_LHB
      }
      RadarFilter.EXPRESS -> allTrains.filter {
        it.rakeType == RakeType.EXPRESS_LHB || it.rakeType == RakeType.EXPRESS_ICF
      }
      RadarFilter.DELAYED -> allTrains.filter { it.delayMinutes > 4 }.sortedByDescending { it.delayMinutes }
      RadarFilter.EXCEPTIONS -> allTrains.filter { it.exceptionType != TrainExceptionType.NONE }
      RadarFilter.FASTEST_NOW -> allTrains.sortedByDescending { it.speedKmh }
    }
  }

  private fun recomputeDynamicHalts(
    detail: com.railradar.android.domain.model.TrainDetail,
    liveTrain: LiveTrainTelemetry,
  ): com.railradar.android.domain.model.TrainDetail {
    val coveredKm = liveTrain.routeProgressRatio * detail.distanceKm.coerceAtLeast(1)
    val lastIdx = detail.halts.lastIndex
    val updatedHalts = detail.halts.mapIndexed { idx, halt ->
      val passed = if (idx == lastIdx) {
        liveTrain.routeProgressRatio >= 0.995f
      } else {
        halt.distanceKm.toFloat() < coveredKm
      }
      halt.copy(isPassed = passed)
    }
    return detail.copy(halts = updatedHalts)
  }

  private fun computeCrossingAlert(
    selectedTrainNo: String,
    allTrains: List<LiveTrainTelemetry>,
  ): CrossingAlert? {
    val self = allTrains.firstOrNull { it.trainNumber == selectedTrainNo } ?: return null
    if (self.speedKmh <= 5 || self.exceptionType == TrainExceptionType.CANCELLED) return null

    return allTrains
      .asSequence()
      .filter { it.trainNumber != selectedTrainNo && it.exceptionType != TrainExceptionType.CANCELLED }
      .mapNotNull { other ->
        val bearingDiff = abs(((self.bearingDegrees - other.bearingDegrees + 540f) % 360f) - 180f)
        if (bearingDiff < 115f) return@mapNotNull null
        val distKm = Haversine.distanceMeters(self.latitude, self.longitude, other.latitude, other.longitude) / 1000.0
        if (distKm > 15.0) return@mapNotNull null
        CrossingAlert(
          otherTrainNumber = other.trainNumber,
          otherTrainName = other.trainName,
          distanceKm = distKm,
          closingSpeedKmh = self.speedKmh + other.speedKmh,
        )
      }
      .minByOrNull { it.distanceKm }
  }

  private fun buildNearMeSummary(
    userPoint: GeoPoint,
    radiusKm: Int,
    stations: List<StationInfo>,
    allTrains: List<LiveTrainTelemetry>,
  ): NearMeSummary {
    val nearestStations = stations.map { st ->
      NearbyStationDistance(
        station = st,
        distanceKm = Haversine.distanceMeters(userPoint.latitude, userPoint.longitude, st.latitude, st.longitude) / 1000.0,
      )
    }.sortedBy { it.distanceKm }.take(3)

    var minTrackMeters = Double.MAX_VALUE
    routeDistancesCache.values.forEach { (poly, cum) ->
      if (poly.size >= 2) {
        val proj = TrackInterpolator.projectPointOntoPolyline(poly, cum, userPoint.latitude, userPoint.longitude)
        if (proj.distanceToTrackMeters < minTrackMeters) {
          minTrackMeters = proj.distanceToTrackMeters
        }
      }
    }
    val distTrackKm = if (minTrackMeters == Double.MAX_VALUE) 0.0 else minTrackMeters / 1000.0

    val passing = allTrains.filter { tr ->
      val km = Haversine.distanceMeters(userPoint.latitude, userPoint.longitude, tr.latitude, tr.longitude) / 1000.0
      km <= radiusKm
    }.sortedBy { tr ->
      Haversine.distanceMeters(userPoint.latitude, userPoint.longitude, tr.latitude, tr.longitude)
    }

    return NearMeSummary(
      userPoint = userPoint,
      radiusKm = radiusKm,
      nearestStations = nearestStations,
      distanceToNearestTrackKm = distTrackKm,
      passingTrains = passing,
    )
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

  fun onLocationPermissionUpdated(granted: Boolean, autoCenter: Boolean = false) {
    _uiState.update { it.copy(hasLocationPermission = granted) }
    viewModelScope.launch {
      container.preferencesRepository.markInitialLocationRequested()
      if (granted && autoCenter) {
        centerOnMyLocation()
      } else if (!granted && autoCenter) {
        _uiState.update {
          it.copy(statusBannerMessage = "Location permission needed to center map on you")
        }
      }
    }
  }

  fun dismissInitialLocationPrompt() {
    viewModelScope.launch {
      container.preferencesRepository.markInitialLocationRequested()
    }
  }

  fun centerOnMyLocation() {
    viewModelScope.launch {
      val stations = _uiState.value.stations
      when (val result = container.gpsTracker.fetchCurrentLocationFix(stations)) {
        is LocationFixResult.Success -> {
          lastUserPoint = result.point
          val nearMe = buildNearMeSummary(
            userPoint = result.point,
            radiusKm = _uiState.value.nearMeRadiusKm,
            stations = stations,
            allTrains = _uiState.value.allTrains,
          )
          _uiState.update {
            it.copy(
              selectedTrainNumber = null,
              selectedTrainDetail = null,
              cameraMode = CameraMode.FreeExplore,
              nearMeSummary = nearMe,
              showNearMeSheet = true,
              statusBannerMessage = result.nearestStation?.let { st ->
                val km = result.nearestStationDistanceKm ?: 0.0
                "Centered · Nearest: ${st.code} (${"%.1f".format(km)} km)"
              } ?: "Centered on your GPS position",
            )
          }
          _uiEvents.emit(RadarUiEvent.FlyToUserLocation(result.point, result.nearestStation?.code))
        }
        is LocationFixResult.ResolutionRequired -> {
          _uiEvents.emit(RadarUiEvent.RequestLocationSettings(result.exception))
        }
        is LocationFixResult.PermissionDenied -> {
          _uiState.update { it.copy(statusBannerMessage = "Grant location permission to center map") }
        }
        is LocationFixResult.Unavailable -> {
          _uiState.update { it.copy(statusBannerMessage = result.reason) }
        }
      }
    }
  }

  fun setNearMeRadius(radiusKm: Int) {
    val pt = lastUserPoint
    _uiState.update { current ->
      current.copy(
        nearMeRadiusKm = radiusKm,
        nearMeSummary = pt?.let { buildNearMeSummary(it, radiusKm, current.stations, current.allTrains) },
      )
    }
  }

  fun toggleNearMeSheet(show: Boolean) {
    if (show && _uiState.value.nearMeSummary == null) {
      centerOnMyLocation()
    } else {
      _uiState.update { it.copy(showNearMeSheet = show) }
    }
  }

  fun selectTrain(
    trainNumber: String,
    lockFollow: Boolean = true,
    enter3D: Boolean = true,
    pnrCoachCode: String? = null,
    pnrBerthNumber: Int? = null,
  ) {
    val openIn3D = enter3D && pnrCoachCode == null
    _uiState.update {
      it.copy(
        selectedTrainNumber = trainNumber,
        selectedCoachCode = pnrCoachCode,
        selectedCoachLayout = null,
        highlightedPnrCoach = pnrCoachCode,
        highlightedPnrBerth = pnrBerthNumber,
        showNearMeSheet = false,
        showAlongTheWaySheet = false,
        cameraMode = when {
          openIn3D -> CameraMode.ScenicCabRide(trainNumber, pitch = 68.0)
          lockFollow -> CameraMode.LockedFollow(trainNumber)
          else -> it.cameraMode
        },
        searchResults = emptyList(),
      )
    }
    viewModelScope.launch {
      val rawDetail = container.trainRepository.getTrainDetail(trainNumber)
      val live = _uiState.value.allTrains.firstOrNull { it.trainNumber == trainNumber }
      val detail = if (rawDetail != null && live != null) recomputeDynamicHalts(rawDetail, live) else rawDetail
      _uiState.update { state ->
        if (state.selectedTrainNumber == trainNumber) {
          state.copy(selectedTrainDetail = detail)
        } else {
          state
        }
      }
      if (pnrCoachCode != null && detail != null) {
        val coachPos = detail.coaches.firstOrNull { it.coachCode.equals(pnrCoachCode, ignoreCase = true) }
        if (coachPos != null) {
          selectCoach(coachPos)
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
        highlightedPnrCoach = null,
        highlightedPnrBerth = null,
        crossingAlert = null,
        showAlongTheWaySheet = false,
        cameraMode = CameraMode.FreeExplore,
      )
    }
  }

  fun exit3DScene(keepSelectedOnMap: Boolean) {
    val trainNo = _uiState.value.selectedTrainNumber
    if (keepSelectedOnMap && trainNo != null) {
      _uiState.update {
        it.copy(
          showAlongTheWaySheet = false,
          cameraMode = CameraMode.LockedFollow(trainNo),
        )
      }
    } else {
      dismissTrainInspector()
    }
  }

  fun openAlongTheWay(show: Boolean) {
    _uiState.update { it.copy(showAlongTheWaySheet = show) }
  }

  fun openFilterSheet(show: Boolean) {
    _uiState.update { it.copy(showFilterSheet = show) }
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
    val detail = _uiState.value.selectedTrainDetail
    viewModelScope.launch {
      if (!container.alarmScheduler.hasNotificationPermission()) {
        _uiState.update {
          it.copy(statusBannerMessage = "Notification permission is required for arrival wake-up alarms")
        }
        return@launch
      }

      val now = System.currentTimeMillis()
      val haltEtaMillis = if (train.nextStationCode.equals(halt.stationCode, ignoreCase = true) &&
        train.nextStationEtaMillis > now
      ) {
        train.nextStationEtaMillis
      } else {
        val totalKm = (detail?.distanceKm ?: 800).coerceAtLeast(1)
        val passedKm = train.routeProgressRatio * totalKm
        val geoDistKm = Haversine.distanceMeters(train.latitude, train.longitude, halt.latitude, halt.longitude) / 1000.0
        val remainingKm = (halt.distanceKm - passedKm).coerceAtLeast(geoDistKm.toFloat()).toDouble()
        val effectiveSpeed = train.speedKmh.coerceAtLeast(detail?.averageSpeedKmh ?: 55).coerceAtLeast(35)
        val travelMs = ((remainingKm / effectiveSpeed) * 3_600_000.0).toLong()
        val delayMs = halt.expectedDelayMinutes.coerceAtLeast(0) * 60_000L
        now + travelMs + delayMs
      }

      val triggerAt = (haltEtaMillis - leadMinutes.coerceAtLeast(1) * 60_000L)
        .coerceAtLeast(now + 5_000L)

      val alarm = DestinationAlarm(
        trainNumber = train.trainNumber,
        trainName = train.trainName,
        targetStationCode = halt.stationCode,
        targetStationName = halt.stationName,
        leadMinutes = leadMinutes,
        triggerAtMillis = triggerAt,
        isActive = true,
        geofenceLatitude = halt.latitude,
        geofenceLongitude = halt.longitude,
        geofenceRadiusMeters = 10_000f,
      )
      val savedId = container.passportRepository.saveAlarm(alarm)
      container.alarmScheduler.schedule(alarm.copy(id = savedId))

      val exactNote = if (container.alarmScheduler.canScheduleExactAlarms()) {
        "Exact + 10 km geofence set"
      } else {
        "Inexact + 10 km geofence set (grant Exact Alarms in Settings for precision)"
      }
      _uiState.update {
        it.copy(
          statusBannerMessage = "$exactNote for ${halt.stationCode} ($leadMinutes min prior)",
        )
      }
    }
  }

  fun toggleLiveJourneyNotification(train: LiveTrainTelemetry) {
    viewModelScope.launch {
      val currentlyTracking = _uiState.value.activeJourneyTrainNumber == train.trainNumber
      if (currentlyTracking) {
        JourneyForegroundService.stop(appContext)
        container.preferencesRepository.setActiveJourney("", "")
        _uiState.update { it.copy(statusBannerMessage = "Stopped live journey notification") }
      } else {
        if (!container.gpsTracker.hasLocationPermission()) {
          _uiState.update { it.copy(statusBannerMessage = "Enable location permission first to track live journey") }
          return@launch
        }
        if (!container.alarmScheduler.hasNotificationPermission()) {
          _uiState.update { it.copy(statusBannerMessage = "Allow notification permission to pin live journey card") }
          return@launch
        }
        val dest = train.destinationCode.ifBlank { train.nextStationCode }
        JourneyForegroundService.start(appContext, train.trainNumber, dest)
        container.preferencesRepository.setActiveJourney(train.trainNumber, dest)
        _uiState.update {
          it.copy(statusBannerMessage = "Live journey & Glance widget tracking ${train.trainNumber}")
        }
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

  fun showStatusBanner(message: String) {
    _uiState.update { it.copy(statusBannerMessage = message) }
  }

  fun dismissStatusBanner() {
    _uiState.update { it.copy(statusBannerMessage = null) }
  }

  fun openSettings(show: Boolean) {
    _uiState.update { it.copy(showSettingsSheet = show, apiConfigError = null) }
  }

  fun setLightingMode(mode: LightingMode) {
    viewModelScope.launch { container.preferencesRepository.setLightingMode(mode) }
  }

  fun setBatterySaver30Fps(enabled: Boolean) {
    viewModelScope.launch { container.preferencesRepository.setBatterySaver30Fps(enabled) }
  }

  fun setShowRegionalNames(enabled: Boolean) {
    viewModelScope.launch { container.preferencesRepository.setShowRegionalNames(enabled) }
  }

  fun saveCustomApi(endpoint: String, apiKey: String) {
    viewModelScope.launch {
      val result = container.preferencesRepository.setCustomApiConfig(endpoint, apiKey)
      result.onSuccess {
        _uiState.update {
          it.copy(
            showSettingsSheet = false,
            apiConfigError = null,
            statusBannerMessage = if (endpoint.isBlank()) {
              "Switched to India Corridor Simulator"
            } else {
              "Saved encrypted HTTPS railway API endpoint"
            },
          )
        }
      }.onFailure { err ->
        _uiState.update { it.copy(apiConfigError = err.message ?: "Endpoint must use https://") }
      }
    }
  }

  fun syncCacheNow() {
    viewModelScope.launch {
      val msg = when (val outcome = container.trainRepository.refreshTelemetryCache()) {
        SyncOutcome.Success -> "Offline timetable & corridors synced"
        SyncOutcome.NotModified -> "Timetable cache already up to date (ETag 304)"
        is SyncOutcome.Offline -> outcome.reason
        is SyncOutcome.Error -> "Sync failed: ${outcome.message}"
      }
      _uiState.update { it.copy(statusBannerMessage = msg) }
    }
  }

  private data class SnapshotBundle(
    val allTrains: List<LiveTrainTelemetry>,
    val mode: com.railradar.android.domain.model.DataSourceMode,
    val telemetryError: String?,
    val stations: List<StationInfo>,
    val prefs: com.railradar.android.domain.repository.UserPreferencesState,
  )

  companion object {
    fun factory(appContext: Application, container: RailRadarContainer): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return RadarViewModel(appContext, container) as T
        }
      }
  }
}
