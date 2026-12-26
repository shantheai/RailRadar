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
import com.railradar.android.core.geo.NaturalLanguageRailQuery
import com.railradar.android.core.geo.TrackInterpolator
import com.railradar.android.core.location.JourneyForegroundService
import com.railradar.android.core.location.LocationFixResult
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.data.local.RailwayStoriesAndArchive
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.CoachPosition
import com.railradar.android.domain.model.CrossingAlert
import com.railradar.android.domain.model.DestinationAlarm
import com.railradar.android.domain.model.FollowCameraAngle
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.JourneyLogEntry
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.NearMeSummary
import com.railradar.android.domain.model.NearbyStationDistance
import com.railradar.android.domain.model.PassingPlaceInfo
import com.railradar.android.domain.model.PhotoCategory
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.domain.model.RailPhotoItem
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.RealMapStyle
import com.railradar.android.domain.model.StationHalt
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.TracksideSpotterSummary
import com.railradar.android.domain.model.WeatherSnapshot
import com.railradar.android.domain.model.WindowSeatSide
import com.railradar.android.domain.model.filteredBy
import com.railradar.android.domain.repository.SyncOutcome
import com.railradar.android.map3d.CorridorTrackLine
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface RadarUiEvent {
  data class FlyToUserLocation(val point: GeoPoint, val nearestStationCode: String?) : RadarUiEvent
  data class FlyToPoint(val point: GeoPoint, val zoom: Double = 11.2, val pitch: Double = 46.0, val bearing: Float = 0f) : RadarUiEvent
  data class RequestLocationSettings(val exception: ResolvableApiException) : RadarUiEvent
  data class OpenExactAlarmSettings(val intent: Intent) : RadarUiEvent
}

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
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
  private val minSpeedFilterFlow = MutableStateFlow(0)
  private val movingOnlyFilterFlow = MutableStateFlow(false)
  private val scrubbedHourFlow = MutableStateFlow<Float?>(null)
  private val isMapTimePlayingFlow = MutableStateFlow(false)
  private val mapTimeSpeedMultFlow = MutableStateFlow(60)
  private val searchQueryFlow = MutableStateFlow("")
  private val routeDistancesCache = ConcurrentHashMap<String, Pair<List<GeoPoint>, DoubleArray>>()
  private data class RouteBounds(val minLat: Double, val maxLat: Double, val minLon: Double, val maxLon: Double)
  private val routeBoundsCache = ConcurrentHashMap<String, RouteBounds>()
  @Volatile
  private var lastUserPoint: GeoPoint? = null
  private var preFollowMapStyle: RealMapStyle = RealMapStyle.STREET_ATLAS
  private var trainDetailJob: kotlinx.coroutines.Job? = null
  private var weatherJob: kotlinx.coroutines.Job? = null
  private var photoJob: kotlinx.coroutines.Job? = null
  private val istZone = ZoneId.of("Asia/Kolkata")

  private data class MapFilterParams(
    val filter: RadarFilter,
    val scrubHour: Float?,
    val minSpd: Int,
    val movingOnly: Boolean,
    val selectedTrainNo: String?,
  )

  val mapTrainsFlow: StateFlow<List<LiveTrainTelemetry>> = combine(
    container.trainRepository.observeLiveTrains().sample(300L),
    combine(
      selectedFilter,
      scrubbedHourFlow,
      minSpeedFilterFlow,
      movingOnlyFilterFlow,
      kotlinx.coroutines.flow.flow { _uiState.collect { emit(it.selectedTrainNumber) } }.distinctUntilChanged(),
    ) { filter, scrubHour, minSpd, movingOnly, selNo ->
      MapFilterParams(filter, scrubHour, minSpd, movingOnly, selNo)
    },
  ) { allTrains, params ->
    val timeShifted = applyTimeScrub(allTrains, params.scrubHour)
    val filtered = applyRadarFilter(timeShifted, params.filter, params.minSpd, params.movingOnly)
    val selNo = params.selectedTrainNo
    if (selNo != null && filtered.none { it.trainNumber == selNo }) {
      val selected = timeShifted.firstOrNull { it.trainNumber == selNo }
      if (selected != null) filtered + selected else filtered
    } else {
      filtered
    }
  }.flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

  init {
    loadCorridorsAndRoutes()
    observeThrottledStreams()
    observePassportJourneys()
    observeBookmarks()
    observeDebouncedSearch()
    observeMapTimePlayback()
  }

  private fun observeBookmarks() {
    viewModelScope.launch {
      container.passportRepository.observeBookmarks().collect { list ->
        _uiState.update { it.copy(savedBookmarks = list) }
      }
    }
  }

  private fun observeMapTimePlayback() {
    viewModelScope.launch {
      isMapTimePlayingFlow.collectLatest { playing ->
        if (!playing) return@collectLatest
        while (true) {
          kotlinx.coroutines.delay(250L)
          val mult = mapTimeSpeedMultFlow.value.coerceIn(1, 300)
          val base = scrubbedHourFlow.value ?: currentIstHourFloat()
          // Advance simulated IST clock proportional to speed multiplier
          val deltaHours = (0.25f * mult) / 3600f
          val next = (base + deltaHours) % 24f
          scrubbedHourFlow.value = next
          _uiState.update { it.copy(scrubbedHour = next) }
        }
      }
    }
  }

  private fun observeDebouncedSearch() {
    viewModelScope.launch {
      searchQueryFlow
        .debounce(250L)
        .distinctUntilChanged()
        .collectLatest { query ->
          if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList()) }
            return@collectLatest
          }
          val results = container.trainRepository.searchIndex(query)
          _uiState.update { it.copy(searchResults = results) }
        }
    }
  }

  private fun observePassportJourneys() {
    viewModelScope.launch {
      container.passportRepository.observeJourneys().collect { journeys ->
        _uiState.update { it.copy(passportJourneys = journeys) }
      }
    }
  }

  private fun currentIstHourFloat(): Float {
    val now = ZonedDateTime.now(istZone)
    return now.hour + now.minute / 60f
  }

  private fun applyTimeScrub(
    allTrains: List<LiveTrainTelemetry>,
    scrubHour: Float?,
  ): List<LiveTrainTelemetry> {
    if (scrubHour == null) return allTrains
    val rawDelta = scrubHour - currentIstHourFloat()
    val deltaHours = ((rawDelta + 36f) % 24f) - 12f
    if (abs(deltaHours) < 0.05f) return allTrains
    return allTrains.map { tr ->
      if (tr.isNotRunning || tr.isHalted) return@map tr
      val cached = routeDistancesCache[tr.trainNumber] ?: return@map tr
      val (poly, cum) = cached
      if (poly.size < 2 || cum.isEmpty()) return@map tr
      val totalM = cum.last().coerceAtLeast(1000.0)
      val deltaM = deltaHours.toDouble() * tr.speedKmh.coerceAtLeast(45) * 1000.0
      val rawRatio = (tr.routeProgressRatio + (deltaM / totalM)).toFloat()
      val wrapped = ((rawRatio % 1.0f) + 1.0f) % 1.0f
      val pt = TrackInterpolator.sampleAlongPolyline(poly, cum, wrapped)
      tr.copy(
        latitude = pt.latitude,
        longitude = pt.longitude,
        bearingDegrees = pt.bearingDegrees,
        routeProgressRatio = wrapped,
      )
    }
  }

  private fun loadCorridorsAndRoutes() {
    viewModelScope.launch(Dispatchers.IO) {
      container.trainRepository.ensureSeeded()
      val entities = container.database.trainDao().getAllTrainRouteRows()
      val routes = HashMap<String, List<GeoPoint>>(entities.size)
      val polyCache = HashMap<String, Pair<List<GeoPoint>, DoubleArray>>()
      val uniqueCorridors = LinkedHashMap<String, CorridorTrackLine>()
      entities.forEach { entity ->
        val (poly, cum) = polyCache.getOrPut(entity.polylineJson) {
          val decoded = IndiaRailCatalog.decodePolyline(entity.polylineJson)
          decoded to Haversine.cumulativeDistances(decoded)
        }
        val verified = IndiaRailCatalog.isTrainVerifiedTrack(entity.trainNumber)
        routes[entity.trainNumber] = poly
        routeDistancesCache[entity.trainNumber] = poly to cum
        if (poly.size >= 2) {
          var minLat = Double.MAX_VALUE
          var maxLat = -Double.MAX_VALUE
          var minLon = Double.MAX_VALUE
          var maxLon = -Double.MAX_VALUE
          for (i in poly.indices) {
            val pt = poly[i]
            if (pt.latitude < minLat) minLat = pt.latitude
            if (pt.latitude > maxLat) maxLat = pt.latitude
            if (pt.longitude < minLon) minLon = pt.longitude
            if (pt.longitude > maxLon) maxLon = pt.longitude
          }
          routeBoundsCache[entity.trainNumber] = RouteBounds(minLat, maxLat, minLon, maxLon)
        }
        val key = "${entity.corridorId}_${entity.electrification}"
        val existing = uniqueCorridors[key]
        if ((existing == null || (verified && !existing.isVerifiedTrack)) && poly.size >= 2) {
          uniqueCorridors[key] = CorridorTrackLine(
            corridorId = entity.corridorId,
            electrification = entity.electrification,
            points = poly,
            isVerifiedTrack = verified,
          )
        }
      }
      val allLines = uniqueCorridors.values.toList()
      val verifiedLines = allLines.filter { it.isVerifiedTrack }
      val fallbackLines = allLines.filter { !it.isVerifiedTrack }.take(220)
      val lines = verifiedLines + fallbackLines
      withContext(Dispatchers.Main) {
        _uiState.update { it.copy(corridors = lines, trainRoutes = routes) }
      }
    }
  }

  private data class StreamFilterBundle(
    val filter: RadarFilter,
    val scrubHour: Float?,
    val minSpd: Int,
    val movingOnly: Boolean,
  )

  private fun observeThrottledStreams() {
    viewModelScope.launch {
      val filterFlow = combine(
        selectedFilter,
        scrubbedHourFlow,
        minSpeedFilterFlow,
        movingOnlyFilterFlow,
      ) { filter, scrubHour, minSpd, movingOnly ->
        StreamFilterBundle(filter, scrubHour, minSpd, movingOnly)
      }
      var lastHeavySummaryMs = 0L
      var cachedHighlights: List<com.railradar.android.domain.model.OnTheMoveHighlight> = emptyList()
      var cachedNearMe: NearMeSummary? = null
      var lastNearMePoint: GeoPoint? = null
      var lastNearMeRadius: Int = -1
      combine(
        container.trainRepository.observeLiveTrains().sample(500L),
        container.trainRepository.observeDataSourceMode(),
        container.trainRepository.observeLastTelemetryError(),
        container.stationRepository.observeStations(),
        container.preferencesRepository.observePreferences(),
      ) { allTrains, mode, telemetryErr, stations, prefs ->
        SnapshotBundle(allTrains, mode, telemetryErr, stations, prefs)
      }.combine(filterFlow) { bundle, filterBundle ->
        bundle to filterBundle
      }.combine(container.networkMonitor.isOnline) { (bundle, fb), online ->
        val nowMs = android.os.SystemClock.elapsedRealtime()
        val curUserPt = lastUserPoint
        val curRadius = _uiState.value.nearMeRadiusKm
        val curSelectedNo = _uiState.value.selectedTrainNumber
        val needHeavyRefresh = (nowMs - lastHeavySummaryMs >= 12_000L) ||
          cachedHighlights.isEmpty() ||
          curUserPt != lastNearMePoint ||
          curRadius != lastNearMeRadius
        val computed = withContext(Dispatchers.Default) {
          val shiftedAll = applyTimeScrub(bundle.allTrains, fb.scrubHour)
          val f = applyRadarFilter(shiftedAll, fb.filter, fb.minSpd, fb.movingOnly)
          val dMap = HashMap<String, Int>(bundle.stations.size)
          val delayBuckets = HashMap<String, MutableList<Int>>()
          shiftedAll.forEach { tr ->
            if (!tr.isNotRunning && tr.nextStationCode.isNotBlank()) {
              delayBuckets.getOrPut(tr.nextStationCode) { mutableListOf() }.add(tr.delayMinutes)
            }
          }
          delayBuckets.forEach { (code, vals) ->
            dMap[code] = vals.average().toInt()
          }
          val nm = if (needHeavyRefresh) {
            curUserPt?.let { pt ->
              buildNearMeSummary(pt, curRadius, bundle.stations, shiftedAll)
            }
          } else {
            cachedNearMe
          }
          val hl = if (needHeavyRefresh) {
            RailwayStoriesAndArchive.buildOnTheMoveHighlights(shiftedAll, bundle.stations)
          } else {
            cachedHighlights
          }
          val crossing = curSelectedNo?.let { selectedNo ->
            computeCrossingAlert(selectedNo, shiftedAll)
          }
          Triple(Triple(f, shiftedAll, dMap), Triple(nm, hl, crossing), needHeavyRefresh)
        }
        val (f, shiftedAll, dMap) = computed.first
        val (nm, hl, crossing) = computed.second
        if (computed.third) {
          lastHeavySummaryMs = nowMs
          cachedHighlights = hl
          cachedNearMe = nm
          lastNearMePoint = curUserPt
          lastNearMeRadius = curRadius
        }

        _uiState.update { current ->
          val updatedDetail = current.selectedTrainDetail?.let { detail ->
            val liveTrain = shiftedAll.firstOrNull { it.trainNumber == detail.trainNumber }
            if (liveTrain != null) recomputeDynamicHalts(detail, liveTrain) else detail
          }

          current.copy(
            trains = f,
            allTrains = shiftedAll,
            onTheMoveHighlights = hl,
            stations = bundle.stations,
            stationDelays = dMap,
            selectedFilter = selectedFilter.value,
            minSpeedFilterKmh = minSpeedFilterFlow.value,
            movingOnlyFilter = movingOnlyFilterFlow.value,
            selectedTrainDetail = updatedDetail,
            crossingAlert = crossing,
            nearMeSummary = nm,
            dataSourceMode = bundle.mode,
            lastTelemetryError = bundle.telemetryError,
            isOnline = online,
            lightingMode = bundle.prefs.lightingMode,
            batterySaver30Fps = bundle.prefs.batterySaver30Fps,
            satelliteProvider = bundle.prefs.satelliteProvider,
            customApiEndpoint = bundle.prefs.customApiEndpoint,
            customApiKeyHint = bundle.prefs.customApiKeyHint,
            hasCustomApiKey = bundle.prefs.hasCustomApiKey,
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

  private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

  private fun applyRadarFilter(
    allTrains: List<LiveTrainTelemetry>,
    filter: RadarFilter,
    minSpeedKmh: Int = 0,
    movingOnly: Boolean = false,
  ): List<LiveTrainTelemetry> {
    var list = allTrains.filteredBy(filter)
    if (movingOnly) {
      list = list.filter { !it.isNotRunning && !it.isHalted && it.speedKmh > 0 }
    }
    if (minSpeedKmh > 0) {
      list = list.filter { it.speedKmh >= minSpeedKmh }
    }
    return list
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
    if (self.isNotRunning || self.speedKmh <= 5) return null

    return allTrains
      .asSequence()
      .filter { it.trainNumber != selectedTrainNo && !it.isNotRunning && !it.isHalted && it.speedKmh > 5 }
      .mapNotNull { other ->
        val bearingDiff = abs(((self.bearingDegrees - other.bearingDegrees + 540f) % 360f) - 180f)
        if (bearingDiff < 120f) return@mapNotNull null
        val distKm = Haversine.distanceMeters(self.latitude, self.longitude, other.latitude, other.longitude) / 1000.0
        if (distKm > 15.0) return@mapNotNull null
        val bearingToOther = com.railradar.android.core.geo.BearingCalc.initialBearingDegrees(
          self.latitude,
          self.longitude,
          other.latitude,
          other.longitude,
        )
        val aheadAngle = abs(((bearingToOther - self.bearingDegrees + 540f) % 360f) - 180f)
        if (aheadAngle > 45f) return@mapNotNull null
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
    val bboxDeg = (radiusKm.coerceAtLeast(50) / 111.0) + 1.0
    // N-3: Prefilter routes with cached bounding box instead of scanning every polyline vertex
    routeDistancesCache.forEach { (trainNo, pair) ->
      val (poly, cum) = pair
      if (poly.size >= 2) {
        val b = routeBoundsCache[trainNo]
        val intersectsBbox = if (b != null) {
          userPoint.latitude in (b.minLat - bboxDeg)..(b.maxLat + bboxDeg) &&
            userPoint.longitude in (b.minLon - bboxDeg)..(b.maxLon + bboxDeg)
        } else {
          true
        }
        if (intersectsBbox) {
          val proj = TrackInterpolator.projectPointOntoPolyline(poly, cum, userPoint.latitude, userPoint.longitude)
          if (proj.distanceToTrackMeters < minTrackMeters) {
            minTrackMeters = proj.distanceToTrackMeters
          }
        }
      }
    }
    val distTrackKm = if (minTrackMeters == Double.MAX_VALUE) 0.0 else minTrackMeters / 1000.0

    val passing = allTrains.mapNotNull { tr ->
      val km = Haversine.distanceMeters(userPoint.latitude, userPoint.longitude, tr.latitude, tr.longitude) / 1000.0
      if (km <= radiusKm) km to tr else null
    }.sortedBy { it.first }.map { it.second }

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
    val snap = _uiState.value
    val parsed = NaturalLanguageRailQuery.parse(query, snap.stations, snap.allTrains)
    if (parsed != null) {
      _uiState.update {
        it.copy(
          searchQuery = query,
          nlpSearchSummary = parsed.summary,
          nlpMatchedTrains = parsed.matchedTrains,
        )
      }
      if (parsed.focusPoint != null) {
        _uiEvents.tryEmit(RadarUiEvent.FlyToPoint(parsed.focusPoint, zoom = 10.6, pitch = 42.0, bearing = 0f))
      }
    } else {
      _uiState.update { it.copy(searchQuery = query, nlpSearchSummary = null, nlpMatchedTrains = emptyList()) }
    }
    searchQueryFlow.value = query
  }

  fun clearSearch() {
    searchQueryFlow.value = ""
    _uiState.update {
      it.copy(searchQuery = "", searchResults = emptyList(), nlpSearchSummary = null, nlpMatchedTrains = emptyList())
    }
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
    trainDetailJob?.cancel()
    weatherJob?.cancel()
    photoJob?.cancel()
    _uiState.update {
      if (openIn3D && !it.is3DSceneActive) {
        preFollowMapStyle = it.mapStyle
      }
      it.copy(
        selectedTrainNumber = trainNumber,
        selectedTrainDetail = null,
        liveWeather = WeatherSnapshot(),
        followedTrainPhoto = null,
        crossingAlert = null,
        selectedCoachCode = pnrCoachCode,
        selectedCoachLayout = null,
        highlightedPnrCoach = pnrCoachCode,
        highlightedPnrBerth = pnrBerthNumber,
        showNearMeSheet = false,
        showAlongTheWaySheet = false,
        tracksideSpotter = null,
        activeScenicReplay = null,
        passingPlace = PassingPlaceInfo(),
        routeScrubberRatio = null,
        showPhotoModal = false,
        followCameraAngle = FollowCameraAngle.TAIL,
        mapStyle = if (openIn3D) RealMapStyle.SATELLITE_3D else it.mapStyle,
        cameraMode = when {
          openIn3D -> CameraMode.ScenicCabRide(trainNumber, pitch = 68.0)
          lockFollow -> CameraMode.LockedFollow(trainNumber)
          else -> it.cameraMode
        },
        searchResults = emptyList(),
        nlpSearchSummary = null,
        nlpMatchedTrains = emptyList(),
      )
    }
    trainDetailJob = viewModelScope.launch {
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
      if (live != null) {
        fetchWeatherAndPhotoForFollowedTrain(live)
      }
      if (pnrCoachCode != null && detail != null) {
        val coachPos = detail.coaches.firstOrNull { it.coachCode.equals(pnrCoachCode, ignoreCase = true) }
        if (coachPos != null) {
          selectCoach(coachPos)
        }
      }
    }
  }

  private fun fetchWeatherAndPhotoForFollowedTrain(train: LiveTrainTelemetry) {
    val targetNo = train.trainNumber
    val placeholderPhoto = RailPhotoItem(
      id = "train_$targetNo",
      title = train.rakeType.displayLabel,
      subtitle = train.rakeType.locoClass,
      category = PhotoCategory.LOCOMOTIVES,
      wikiTitle = RailwayStoriesAndArchive.photoQueryForTrain(train.rakeType, train.trainName),
      specs = "${train.trainNumber} · ${train.originCode} → ${train.destinationCode} · ${train.rakeType.locoClass}",
    )
    _uiState.update {
      if (it.selectedTrainNumber == targetNo) it.copy(followedTrainPhoto = placeholderPhoto) else it
    }
    weatherJob?.cancel()
    weatherJob = viewModelScope.launch {
      val weather = container.weatherClient.fetchWeather(train.latitude, train.longitude)
      _uiState.update {
        if (it.selectedTrainNumber == targetNo) it.copy(liveWeather = weather) else it
      }
    }
    photoJob?.cancel()
    photoJob = viewModelScope.launch {
      val hydrated = container.photoClient.hydrateArchiveItem(placeholderPhoto)
      _uiState.update {
        if (it.selectedTrainNumber == targetNo) it.copy(followedTrainPhoto = hydrated) else it
      }
    }
  }

  fun surpriseMeTrain() {
    val pool = _uiState.value.allTrains.filter { !it.isNotRunning && it.speedKmh >= 45 }
    val preferred = pool.filter {
      it.rakeType == RakeType.VANDE_BHARAT ||
        it.rakeType == RakeType.RAJDHANI_LHB ||
        it.corridorId.contains("konkan", true) ||
        it.corridorId.contains("ghy", true) ||
        it.corridorId.contains("dbrg", true)
    }.ifEmpty { pool }
    val chosen = preferred.takeIf { it.isNotEmpty() }?.let { it[Random.nextInt(it.size)] } ?: return
    selectTrain(chosen.trainNumber, lockFollow = true, enter3D = true)
    _uiState.update {
      it.copy(statusBannerMessage = "Surprise 3D Ride: ${chosen.trainNumber} · ${chosen.trainName}")
    }
  }

  fun setWindowSeatSide(side: WindowSeatSide) {
    _uiState.update { it.copy(windowSeatSide = side) }
  }

  fun toggleSoundMuted() {
    _uiState.update { it.copy(isSoundMuted = !it.isSoundMuted) }
  }

  fun setRouteScrubber(ratio: Float) {
    val clamped = ratio.coerceIn(0f, 1f)
    _uiState.update { it.copy(routeScrubberRatio = clamped) }
  }

  fun resetScrubberLiveNow() {
    _uiState.update { it.copy(routeScrubberRatio = null) }
  }

  fun setShowPhotoModal(show: Boolean) {
    _uiState.update { it.copy(showPhotoModal = show) }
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
        activeScenicReplay = null,
        routeScrubberRatio = null,
        liveWeather = WeatherSnapshot(),
        followedTrainPhoto = null,
        showPhotoModal = false,
        passingPlace = PassingPlaceInfo(),
        mapStyle = preFollowMapStyle,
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
          activeScenicReplay = null,
          routeScrubberRatio = null,
          showPhotoModal = false,
          passingPlace = PassingPlaceInfo(),
          mapStyle = preFollowMapStyle,
          cameraMode = CameraMode.LockedFollow(trainNo),
        )
      }
    } else {
      dismissTrainInspector()
    }
  }

  fun setMapStyle(style: RealMapStyle) {
    _uiState.update {
      if (!it.is3DSceneActive) preFollowMapStyle = style
      it.copy(mapStyle = style, showLayerPopover = false)
    }
  }

  fun setFollowCameraAngle(angle: FollowCameraAngle) {
    _uiState.update { it.copy(followCameraAngle = angle) }
  }

  fun updatePassingPlace(info: PassingPlaceInfo) {
    _uiState.update { it.copy(passingPlace = info) }
  }

  fun toggleLayerPopover(show: Boolean) {
    _uiState.update { it.copy(showLayerPopover = show) }
  }

  fun togglePassportOverlay() {
    _uiState.update {
      val next = !it.showPassportOverlay
      it.copy(
        showPassportOverlay = next,
        statusBannerMessage = if (next) {
          if (it.passportJourneys.isEmpty()) "Log journeys in Passport to illuminate your rail routes"
          else "Showing ${it.passportJourneys.size} logged journeys (${it.totalPassportDistanceKm} km)"
        } else null,
      )
    }
  }

  fun toggleDelayOverlay() {
    _uiState.update {
      val next = !it.showDelayOverlay
      it.copy(
        showDelayOverlay = next,
        statusBannerMessage = if (next) "Showing station delay congestion overlay" else null,
      )
    }
  }

  fun toggleTimeScrubber() {
    _uiState.update { it.copy(showTimeScrubber = !it.showTimeScrubber) }
  }

  fun setScrubbedHour(hour: Float) {
    val clamped = hour.coerceIn(0f, 23.98f)
    scrubbedHourFlow.value = clamped
    _uiState.update { it.copy(scrubbedHour = clamped) }
  }

  fun resetToLiveIst() {
    isMapTimePlayingFlow.value = false
    scrubbedHourFlow.value = null
    _uiState.update { it.copy(scrubbedHour = null, isMapTimePlaying = false) }
  }

  fun toggleMapTimePlay() {
    val next = !isMapTimePlayingFlow.value
    isMapTimePlayingFlow.value = next
    if (next && scrubbedHourFlow.value == null) {
      val nowHr = currentIstHourFloat()
      scrubbedHourFlow.value = nowHr
      _uiState.update { it.copy(scrubbedHour = nowHr, isMapTimePlaying = true, mapTimeSpeedMult = mapTimeSpeedMultFlow.value) }
    } else {
      _uiState.update { it.copy(isMapTimePlaying = next, mapTimeSpeedMult = mapTimeSpeedMultFlow.value) }
    }
  }

  fun setMapTimeSpeed(speedMult: Int) {
    val clamped = speedMult.coerceIn(1, 300)
    mapTimeSpeedMultFlow.value = clamped
    _uiState.update { it.copy(mapTimeSpeedMult = clamped) }
  }

  fun setMinSpeedFilter(minSpeedKmh: Int) {
    val clamped = minSpeedKmh.coerceIn(0, 140)
    minSpeedFilterFlow.value = clamped
    _uiState.update { it.copy(minSpeedFilterKmh = clamped) }
  }

  fun setMovingOnlyFilter(enabled: Boolean) {
    movingOnlyFilterFlow.value = enabled
    _uiState.update { it.copy(movingOnlyFilter = enabled) }
  }

  fun toggleBookmark(itemType: String, codeOrNumber: String, label: String) {
    val key = "${itemType.uppercase(java.util.Locale.US)}:${codeOrNumber.uppercase(java.util.Locale.US)}"
    val saved = _uiState.value.savedBookmarks.any { it.bookmarkKey == key }
    viewModelScope.launch {
      container.passportRepository.toggleBookmark(itemType, codeOrNumber, label, saved)
      _uiState.update {
        it.copy(
          statusBannerMessage = if (saved) "Removed $codeOrNumber from bookmarks" else "Saved $codeOrNumber to bookmarks",
        )
      }
    }
  }

  fun startScenicReplay(landmark: RailwayLandmark) {
    trainDetailJob?.cancel()
    weatherJob?.cancel()
    photoJob?.cancel()
    _uiState.update {
      if (!it.is3DSceneActive) preFollowMapStyle = it.mapStyle
      it.copy(
        selectedTrainNumber = null,
        selectedTrainDetail = null,
        selectedCoachCode = null,
        selectedCoachLayout = null,
        highlightedPnrCoach = null,
        highlightedPnrBerth = null,
        crossingAlert = null,
        showPhotoModal = false,
        routeScrubberRatio = null,
        cameraMode = CameraMode.FreeExplore,
        activeScenicReplay = landmark,
        mapStyle = RealMapStyle.SATELLITE_3D,
        followCameraAngle = FollowCameraAngle.TAIL,
        passingPlace = PassingPlaceInfo(landmark.name, landmark.region),
        tracksideSpotter = null,
        showAlongTheWaySheet = false,
      )
    }
  }

  fun stopScenicReplay() {
    _uiState.update {
      it.copy(
        activeScenicReplay = null,
        passingPlace = PassingPlaceInfo(),
        mapStyle = preFollowMapStyle,
        cameraMode = CameraMode.FreeExplore,
      )
    }
  }

  /**
   * Long-press "Trackside Spotter" answering: Which train is passing now, just passed, or approaching?
   */
  fun onMapLongPressed(point: GeoPoint) {
    val trainsSnapshot = _uiState.value.allTrains
    viewModelScope.launch(Dispatchers.Default) {
      val trains = trainsSnapshot.filter { !it.isNotRunning }
      val candidates = trains.mapNotNull { tr ->
        val distKm = Haversine.distanceMeters(point.latitude, point.longitude, tr.latitude, tr.longitude) / 1000.0
        if (distKm > 45.0) return@mapNotNull null
        // Vector from train to pressed point
        val dLat = point.latitude - tr.latitude
        val dLon = (point.longitude - tr.longitude) * cos(Math.toRadians(point.latitude))
        val hRad = Math.toRadians(tr.bearingDegrees.toDouble())
        val forwardDot = (dLat * cos(hRad)) + (dLon * kotlin.math.sin(hRad))
        Triple(tr, distKm, forwardDot)
      }.sortedBy { it.second }

      val passingNow = candidates.filter { it.second <= 4.5 }.map { it.first }.take(4)
      val approaching = candidates.filter { it.second > 4.5 && it.third >= 0.0 }.map { it.first }.take(5)
      val justPassed = candidates.filter { it.second > 4.5 && it.third < 0.0 }.map { it.first }.take(5)

      _uiState.update {
        it.copy(
          tracksideSpotter = TracksideSpotterSummary(
            point = point,
            passingNow = passingNow,
            justPassed = justPassed,
            approachingNext = approaching,
          ),
        )
      }
    }
  }

  fun dismissTracksideSpotter() {
    _uiState.update { it.copy(tracksideSpotter = null) }
  }

  fun openAlongTheWay(show: Boolean) {
    _uiState.update { it.copy(showAlongTheWaySheet = show) }
  }

  fun openFilterSheet(show: Boolean) {
    _uiState.update { it.copy(showFilterSheet = show) }
  }

  fun openNetworkUpdatesSheet(show: Boolean) {
    _uiState.update { it.copy(showNetworkUpdatesSheet = show) }
  }

  fun selectCoach(coach: CoachPosition) {
    val detail = _uiState.value.selectedTrainDetail ?: return
    val targetTrainNumber = detail.trainNumber
    val isLhb = detail.rakeType != RakeType.EXPRESS_ICF
    viewModelScope.launch {
      val layout = container.trainRepository.getCoachLayout(coach.coachCode, coach.coachClass, isLhb)
      _uiState.update { state ->
        if (state.selectedTrainNumber == targetTrainNumber) {
          state.copy(selectedCoachCode = coach.coachCode, selectedCoachLayout = layout)
        } else {
          state
        }
      }
    }
  }

  fun toggleCabRide() {
    val trainNo = _uiState.value.selectedTrainNumber ?: return
    val nextMode = when (_uiState.value.cameraMode) {
      is CameraMode.ScenicCabRide -> CameraMode.LockedFollow(trainNo)
      else -> CameraMode.ScenicCabRide(trainNo, pitch = 68.0)
    }
    _uiState.update {
      if (nextMode is CameraMode.ScenicCabRide && !it.is3DSceneActive) {
        preFollowMapStyle = it.mapStyle
      }
      it.copy(
        mapStyle = if (nextMode is CameraMode.ScenicCabRide) RealMapStyle.SATELLITE_3D else preFollowMapStyle,
        cameraMode = nextMode,
      )
    }
  }

  fun setLockedFollow() {
    val trainNo = _uiState.value.selectedTrainNumber ?: return
    _uiState.update {
      val restoreStyle = it.cameraMode is CameraMode.ScenicCabRide
      it.copy(
        cameraMode = CameraMode.LockedFollow(trainNo),
        mapStyle = if (restoreStyle) preFollowMapStyle else it.mapStyle,
      )
    }
  }

  fun setFreeExplore() {
    val current = _uiState.value
    if (current.is3DSceneActive) return
    if (current.cameraMode != CameraMode.FreeExplore) {
      _uiState.update {
        it.copy(cameraMode = CameraMode.FreeExplore)
      }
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
    if (train.isNotRunning || train.exceptionType == com.railradar.android.domain.model.TrainExceptionType.TERMINATED) {
      _uiState.update { it.copy(statusBannerMessage = "Cannot set an arrival alarm for a non-running or terminated train") }
      return
    }
    if (halt.isPassed) {
      _uiState.update { it.copy(statusBannerMessage = "${halt.stationCode} has already been passed") }
      return
    }
    val safeLead = leadMinutes.coerceIn(1, 180)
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
        now + travelMs
      }

      val triggerAt = (haltEtaMillis - safeLead * 60_000L)
        .coerceAtLeast(now + 5_000L)

      val alarm = DestinationAlarm(
        trainNumber = train.trainNumber,
        trainName = train.trainName,
        targetStationCode = halt.stationCode,
        targetStationName = halt.stationName,
        leadMinutes = safeLead,
        triggerAtMillis = triggerAt,
        isActive = false,
        geofenceLatitude = halt.latitude,
        geofenceLongitude = halt.longitude,
        geofenceRadiusMeters = 10_000f,
      )
      val savedId = container.passportRepository.saveAlarm(alarm)
      val result = container.alarmScheduler.scheduleWithStatus(alarm.copy(id = savedId, isActive = true))
      if (result.scheduled) {
        container.passportRepository.toggleAlarm(savedId, active = true)
      }

      val message = when {
        !result.scheduled -> "Alarm could not be scheduled for ${halt.stationCode}: ${result.errorMessage ?: "system error"}"
        result.isExact -> "Exact alarm set (GPS proximity needs active journey tracking) for ${halt.stationCode} ($safeLead min prior)"
        else -> "Inexact alarm set — allow Exact Alarms in Settings for ${halt.stationCode} ($safeLead min prior)"
      }
      _uiState.update { it.copy(statusBannerMessage = message) }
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
    val from = train.originCode.ifBlank { detail?.halts?.firstOrNull()?.stationCode ?: "IND" }
    val to = train.destinationCode.ifBlank { detail?.halts?.lastOrNull()?.stationCode ?: "IND" }
    logCustomJourney(train.trainNumber, from, to, java.time.LocalDate.now(istZone).toString())
  }

  fun logCustomJourney(
    trainNumber: String,
    fromCode: String,
    toCode: String,
    dateLabel: String,
  ) {
    val cleanFrom = fromCode.trim().uppercase(java.util.Locale.US)
    val cleanTo = toCode.trim().uppercase(java.util.Locale.US)
    if (cleanFrom.isBlank() || cleanTo.isBlank() || cleanFrom == cleanTo) {
      _uiState.update { it.copy(statusBannerMessage = "Select two different stations to log a journey") }
      return
    }
    val snap = _uiState.value
    val train = snap.allTrains.firstOrNull { it.trainNumber == trainNumber }
    val detail = snap.selectedTrainDetail?.takeIf { it.trainNumber == trainNumber }
    val fromHalt = detail?.halts?.firstOrNull { it.stationCode.equals(cleanFrom, ignoreCase = true) }
    val toHalt = detail?.halts?.firstOrNull { it.stationCode.equals(cleanTo, ignoreCase = true) }
    val stA = snap.stations.firstOrNull { it.code.equals(cleanFrom, ignoreCase = true) }
    val stB = snap.stations.firstOrNull { it.code.equals(cleanTo, ignoreCase = true) }
    val computedKm = when {
      fromHalt != null && toHalt != null && toHalt.distanceKm != fromHalt.distanceKm ->
        abs(toHalt.distanceKm - fromHalt.distanceKm)
      stA != null && stB != null ->
        (Haversine.distanceMeters(stA.latitude, stA.longitude, stB.latitude, stB.longitude) / 1000.0).toInt().coerceAtLeast(5)
      else -> {
        _uiState.update { it.copy(statusBannerMessage = "Could not compute distance for $cleanFrom → $cleanTo") }
        return
      }
    }
    val zoneCode = RailwayStoriesAndArchive.inferZoneCode(cleanFrom, snap.stations)
    viewModelScope.launch {
      container.passportRepository.logJourney(
        JourneyLogEntry(
          trainNumber = trainNumber,
          trainName = train?.trainName ?: detail?.trainName ?: "Train $trainNumber",
          fromCode = cleanFrom,
          toCode = cleanTo,
          distanceKm = computedKm.coerceAtLeast(1),
          loggedAtMillis = System.currentTimeMillis(),
          isGpsVerified = false,
          rakeType = train?.rakeType ?: detail?.rakeType ?: RakeType.EXPRESS_LHB,
          journeyDateLabel = dateLabel.ifBlank { java.time.LocalDate.now(istZone).toString() },
          zoneCode = zoneCode,
        ),
      )
      _uiState.update {
        it.copy(statusBannerMessage = "Logged $trainNumber ($cleanFrom → $cleanTo · $computedKm km) to Passport")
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

  fun setSatelliteProvider(provider: String) {
    viewModelScope.launch {
      container.preferencesRepository.setSatelliteProvider(provider)
      _uiState.update {
        it.copy(
          statusBannerMessage = if (provider.equals("ESRI", ignoreCase = true)) {
            "Switched to Esri World Imagery (Dev-only)"
          } else {
            "Switched to EOxCloudless Sentinel-2 (CC BY 4.0)"
          },
        )
      }
    }
  }

  fun exportOpenDataJson(@Suppress("UNUSED_PARAMETER") context: android.content.Context) {
    viewModelScope.launch(Dispatchers.IO) {
      val result = runCatching {
        val snap = _uiState.value
        val dir = java.io.File(appContext.cacheDir, "shared").apply { mkdirs() }
        val file = java.io.File(dir, "railradar_open_data.json")
        android.util.JsonWriter(java.io.BufferedWriter(java.io.FileWriter(file))).use { writer ->
          writer.setIndent("  ")
          writer.beginObject()
          writer.name("app").value("RailRadar")
          writer.name("stationCount").value(snap.stations.size.toLong())
          writer.name("trainCount").value(snap.allTrains.size.toLong())
          writer.name("stations").beginArray()
          snap.stations.forEach { st ->
            writer.beginObject()
            writer.name("code").value(st.code)
            writer.name("name").value(st.name)
            writer.name("regionalName").value(st.regionalName)
            writer.name("zone").value(st.zone)
            writer.name("lat").value(st.latitude)
            writer.name("lon").value(st.longitude)
            writer.endObject()
          }
          writer.endArray()
          writer.endObject()
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(
          appContext,
          "${appContext.packageName}.fileprovider",
          file,
        )
        Intent(Intent.ACTION_SEND).apply {
          type = "application/json"
          putExtra(Intent.EXTRA_STREAM, uri)
          putExtra(Intent.EXTRA_SUBJECT, "RailRadar Open-Data Catalog (${snap.stations.size} stations)")
          clipData = android.content.ClipData.newRawUri("RailRadar Open-Data JSON", uri)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      }
      withContext(Dispatchers.Main) {
        result.onSuccess { share ->
          runCatching {
            appContext.startActivity(
              Intent.createChooser(share, "Export open-data JSON").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
          }.onFailure {
            _uiState.update { st -> st.copy(statusBannerMessage = "Unable to open share sheet") }
          }
        }.onFailure { err ->
          _uiState.update { st ->
            st.copy(statusBannerMessage = "Export failed: ${err.message ?: "storage error"}")
          }
        }
      }
    }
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
      val hasEndpoint = _uiState.value.customApiEndpoint.isNotBlank()
      val msg = when (val outcome = container.trainRepository.refreshTelemetryCache()) {
        SyncOutcome.Success -> if (hasEndpoint) "Telemetry endpoint reachable (HTTP 200)" else "Using bundled offline catalog (no live endpoint set)"
        SyncOutcome.NotModified -> "Telemetry endpoint up to date (ETag 304)"
        is SyncOutcome.Offline -> outcome.reason
        is SyncOutcome.Error -> "Endpoint check failed: ${outcome.message}"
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
