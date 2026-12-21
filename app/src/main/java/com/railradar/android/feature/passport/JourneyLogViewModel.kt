package com.railradar.android.feature.passport

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.railradar.android.RailRadarContainer
import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.location.OnBoardTelemetrySample
import com.railradar.android.data.local.RailwayStoriesAndArchive
import com.railradar.android.domain.model.DestinationAlarm
import com.railradar.android.domain.model.JourneyLogEntry
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.SpottedStationEntry
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.ZoneBadgeStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

@Immutable
data class PassportUiState(
  val gpsTelemetry: OnBoardTelemetrySample = OnBoardTelemetrySample(),
  val activeTrains: List<LiveTrainTelemetry> = emptyList(),
  val journeys: List<JourneyLogEntry> = emptyList(),
  val spottedStations: List<SpottedStationEntry> = emptyList(),
  val alarms: List<DestinationAlarm> = emptyList(),
  val stations: List<StationInfo> = emptyList(),
  val totalDistanceKm: Int = 0,
  val gpsVerifiedCount: Int = 0,
  val zoneBadges: List<ZoneBadgeStatus> = RailwayStoriesAndArchive.computeZoneBadges(emptyList()),
  val rakeBadges: List<Pair<String, Boolean>> = RakeType.entries.map { it.displayLabel to false },
  val feedbackMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class JourneyLogViewModel(
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(PassportUiState())
  val uiState: StateFlow<PassportUiState> = _uiState.asStateFlow()

  private val gpsActiveTrigger = MutableStateFlow(false)

  init {
    viewModelScope.launch {
      container.trainRepository.ensureSeeded()
      combine(
        container.passportRepository.observeJourneys(),
        container.passportRepository.observeSpottedStations(),
        container.passportRepository.observeAlarms(),
        container.stationRepository.observeStations(),
        container.trainRepository.observeLiveTrains().sample(500L),
      ) { journeys, spotted, alarms, stations, liveTrains ->
        val loggedZones = journeys.map { j ->
          j.zoneCode.ifBlank { RailwayStoriesAndArchive.inferZoneCode(j.fromCode, stations) }
        }
        val zoneBadges = RailwayStoriesAndArchive.computeZoneBadges(loggedZones)
        val rakeBadges = RakeType.entries.map { rake ->
          rake.displayLabel to journeys.any { it.rakeType == rake }
        }
        _uiState.update { current ->
          current.copy(
            journeys = journeys,
            spottedStations = spotted,
            alarms = alarms,
            stations = stations,
            activeTrains = liveTrains,
            totalDistanceKm = journeys.sumOf { it.distanceKm },
            gpsVerifiedCount = journeys.count { it.isGpsVerified },
            zoneBadges = zoneBadges,
            rakeBadges = rakeBadges,
          )
        }
      }.collect {}
    }

    viewModelScope.launch {
      combine(gpsActiveTrigger, container.stationRepository.observeStations()) { enabled, stations ->
        enabled to stations
      }.flatMapLatest { (enabled, stations) ->
        if (enabled && stations.isNotEmpty()) {
          container.gpsTracker.observeLocationTelemetry(stations)
        } else {
          flowOf(
            OnBoardTelemetrySample(
              hasPermission = container.gpsTracker.hasLocationPermission(),
              isTracking = false,
              sourceLabel = if (container.gpsTracker.hasLocationPermission()) "Ready to track" else "Permission needed",
            ),
          )
        }
      }.collect { sample ->
        _uiState.update { it.copy(gpsTelemetry = sample) }
      }
    }
  }

  fun onLocationPermissionResult(granted: Boolean) {
    gpsActiveTrigger.value = granted
    if (!granted) {
      _uiState.update {
        it.copy(feedbackMessage = "Location permission declined. Live GPS logging unavailable.")
      }
    }
  }

  fun onNotificationPermissionDenied() {
    _uiState.update {
      it.copy(feedbackMessage = "Notification permission denied. Enable notifications to schedule arrival alarms.")
    }
  }

  fun setGpsTrackingActive(active: Boolean) {
    gpsActiveTrigger.value = active && container.gpsTracker.hasLocationPermission()
  }

  fun startGpsTracking() {
    gpsActiveTrigger.value = container.gpsTracker.hasLocationPermission()
  }

  fun logManualJourney(
    trainNumber: String,
    fromCode: String,
    toCode: String,
    dateLabel: String,
  ) {
    val cleanTrain = trainNumber.trim()
    val cleanFrom = fromCode.trim().uppercase(Locale.US)
    val cleanTo = toCode.trim().uppercase(Locale.US)
    if (cleanFrom.isBlank() || cleanTo.isBlank()) {
      _uiState.update { it.copy(feedbackMessage = "Enter both boarding and alighting station codes") }
      return
    }
    if (cleanFrom == cleanTo) {
      _uiState.update { it.copy(feedbackMessage = "Boarding and alighting stations must differ") }
      return
    }
    val stations = _uiState.value.stations
    val matchedTrain = _uiState.value.activeTrains.firstOrNull { it.trainNumber == cleanTrain }
    val fromStation = stations.firstOrNull { it.code.equals(cleanFrom, ignoreCase = true) }
    val toStation = stations.firstOrNull { it.code.equals(cleanTo, ignoreCase = true) }
    if (fromStation == null || toStation == null) {
      _uiState.update { it.copy(feedbackMessage = "Select valid station codes from the catalog") }
      return
    }
    val distKm = (Haversine.distanceMeters(
      fromStation.latitude,
      fromStation.longitude,
      toStation.latitude,
      toStation.longitude,
    ) / 1000.0).toInt().coerceAtLeast(1)
    val zoneCode = RailwayStoriesAndArchive.inferZoneCode(cleanFrom, stations)

    viewModelScope.launch {
      container.passportRepository.logJourney(
        JourneyLogEntry(
          trainNumber = cleanTrain.ifBlank { "CUSTOM" },
          trainName = matchedTrain?.trainName ?: "Custom Rail Journey",
          fromCode = cleanFrom,
          toCode = cleanTo,
          distanceKm = distKm,
          loggedAtMillis = System.currentTimeMillis(),
          isGpsVerified = false,
          rakeType = matchedTrain?.rakeType ?: RakeType.EXPRESS_LHB,
          journeyDateLabel = dateLabel.trim(),
          zoneCode = zoneCode,
        ),
      )
      _uiState.update {
        it.copy(feedbackMessage = "Logged $cleanFrom → $cleanTo ($distKm km · $zoneCode)")
      }
    }
  }

  fun verifyNearestStationAndLogTrip(trainNumber: String, destStationCode: String) {
    val sample = _uiState.value.gpsTelemetry
    val stations = _uiState.value.stations
    if (!sample.hasPermission || sample.latitude == null || sample.longitude == null) {
      _uiState.update { it.copy(feedbackMessage = "Waiting for an active GPS fix before logging") }
      return
    }
    val accuracy = sample.accuracyMeters ?: 999f
    if (accuracy > 50f) {
      _uiState.update {
        it.copy(
          feedbackMessage = String.format(
            Locale.US,
            "GPS accuracy too low (%.0f m). Need <= 50 m near station.",
            accuracy,
          ),
        )
      }
      return
    }
    val nearestCode = sample.nearestStationCode
    val nearestDistKm = sample.nearestStationDistanceKm ?: 999.0
    if (nearestCode == null || nearestDistKm > 3.0) {
      _uiState.update {
        it.copy(
          feedbackMessage = String.format(
            Locale.US,
            "Move within 3 km of a station to GPS-verify (nearest %s is %.1f km away).",
            nearestCode ?: "station",
            nearestDistKm,
          ),
        )
      }
      return
    }

    val selectedTrain = _uiState.value.activeTrains.firstOrNull { it.trainNumber == trainNumber }
    if (selectedTrain == null) {
      _uiState.update { it.copy(feedbackMessage = "Select an active train to log this trip") }
      return
    }
    if (selectedTrain.isNotRunning || selectedTrain.exceptionType == com.railradar.android.domain.model.TrainExceptionType.TERMINATED) {
      _uiState.update { it.copy(feedbackMessage = "Cannot GPS-verify a train that is not running or terminated") }
      return
    }
    val nearestStation = stations.firstOrNull { it.code == nearestCode }
    val destStation = stations.firstOrNull { it.code.equals(destStationCode, ignoreCase = true) } ?: nearestStation
    if (nearestStation != null && destStation != null && destStation.code == nearestStation.code && sample.distanceCoveredKm < 1.0) {
      _uiState.update { it.copy(feedbackMessage = "You are already at ${destStation.code}. Select a train heading to another station.") }
      return
    }
    val now = System.currentTimeMillis()
    val loggedDistKm = if (sample.distanceCoveredKm >= 1.0) {
      sample.distanceCoveredKm.toInt()
    } else if (nearestStation != null && destStation != null && destStation.code != nearestStation.code) {
      (Haversine.distanceMeters(
        nearestStation.latitude,
        nearestStation.longitude,
        destStation.latitude,
        destStation.longitude,
      ) / 1000.0).toInt().coerceAtLeast(1)
    } else {
      0
    }
    val zoneCode = RailwayStoriesAndArchive.inferZoneCode(nearestCode, stations)

    viewModelScope.launch {
      if (nearestStation != null) {
        container.passportRepository.spotStation(
          SpottedStationEntry(
            stationCode = nearestStation.code,
            stationName = nearestStation.name,
            spottedAtMillis = now,
            verifiedByGps = true,
          ),
        )
      }
      container.passportRepository.logJourney(
        JourneyLogEntry(
          trainNumber = selectedTrain.trainNumber,
          trainName = selectedTrain.trainName,
          fromCode = nearestCode,
          toCode = destStation?.code ?: nearestCode,
          distanceKm = loggedDistKm,
          loggedAtMillis = now,
          isGpsVerified = true,
          rakeType = selectedTrain.rakeType,
          cellTowerSummary = sample.mccMncLacCid,
          zoneCode = zoneCode,
        ),
      )
      _uiState.update {
        it.copy(
          feedbackMessage = "GPS-verified $nearestCode on ${selectedTrain.trainNumber} ($loggedDistKm km)",
        )
      }
    }
  }

  fun createQuickAlarm(trainNumber: String, stationCode: String, leadMinutes: Int) {
    val st = _uiState.value.stations.firstOrNull { it.code.equals(stationCode, ignoreCase = true) }
    val train = _uiState.value.activeTrains.firstOrNull { it.trainNumber == trainNumber }
    val clampedLead = leadMinutes.coerceIn(1, 180)
    viewModelScope.launch {
      if (!container.alarmScheduler.hasNotificationPermission()) {
        _uiState.update {
          it.copy(feedbackMessage = "Notification permission is required before scheduling alarms")
        }
        return@launch
      }
      if (st == null || train == null) {
        _uiState.update {
          it.copy(feedbackMessage = "Select a valid train and station for arrival alarm")
        }
        return@launch
      }
      if (train.isNotRunning || train.exceptionType == com.railradar.android.domain.model.TrainExceptionType.TERMINATED) {
        _uiState.update {
          it.copy(feedbackMessage = "Cannot schedule alarm for a cancelled or terminated train")
        }
        return@launch
      }

      val now = System.currentTimeMillis()
      val etaMillis = if (train.nextStationCode.equals(st.code, ignoreCase = true) && train.nextStationEtaMillis > now) {
        train.nextStationEtaMillis
      } else {
        val distKm = Haversine.distanceMeters(train.latitude, train.longitude, st.latitude, st.longitude) / 1000.0
        val speed = train.speedKmh.coerceAtLeast(50)
        val travelMs = ((distKm / speed) * 3_600_000.0).toLong()
        now + travelMs.coerceAtLeast(60_000L)
      }
      val triggerAt = (etaMillis - clampedLead * 60_000L).coerceAtLeast(now + 5_000L)

      val alarm = DestinationAlarm(
        trainNumber = train.trainNumber,
        trainName = train.trainName,
        targetStationCode = st.code,
        targetStationName = st.name,
        leadMinutes = clampedLead,
        triggerAtMillis = triggerAt,
        isActive = false,
        geofenceLatitude = st.latitude,
        geofenceLongitude = st.longitude,
        geofenceRadiusMeters = 10_000f,
      )
      val id = container.passportRepository.saveAlarm(alarm)
      val result = container.alarmScheduler.scheduleWithStatus(alarm.copy(id = id, isActive = true))
      if (result.scheduled) {
        container.passportRepository.toggleAlarm(id, true)
      }
      val message = when {
        !result.scheduled -> "Alarm could not be scheduled: ${result.errorMessage ?: "unknown error"}"
        result.isExact -> "Exact arrival alarm set for ${st.code} ($clampedLead min prior · GPS proximity needs active journey tracking)"
        else -> "Approximate alarm set for ${st.code} ($clampedLead min prior · allow Exact Alarms in Settings)"
      }
      _uiState.update { it.copy(feedbackMessage = message) }
    }
  }

  fun toggleAlarm(alarm: DestinationAlarm) {
    viewModelScope.launch {
      val next = !alarm.isActive
      if (next) {
        if (!container.alarmScheduler.hasNotificationPermission()) {
          _uiState.update { it.copy(feedbackMessage = "Notification permission is required to re-enable alarms") }
          return@launch
        }
        if (alarm.triggerAtMillis <= System.currentTimeMillis()) {
          _uiState.update { it.copy(feedbackMessage = "Alarm time for ${alarm.targetStationCode} has already passed") }
          return@launch
        }
        val result = container.alarmScheduler.scheduleWithStatus(alarm.copy(isActive = true))
        if (result.scheduled) {
          container.passportRepository.toggleAlarm(alarm.id, true)
          _uiState.update {
            it.copy(
              feedbackMessage = if (result.isExact) {
                "Exact alarm re-enabled for ${alarm.targetStationCode}"
              } else {
                "Approximate alarm re-enabled for ${alarm.targetStationCode}"
              },
            )
          }
        } else {
          _uiState.update {
            it.copy(feedbackMessage = "Could not re-enable alarm: ${result.errorMessage ?: "unknown error"}")
          }
        }
      } else {
        container.passportRepository.toggleAlarm(alarm.id, false)
        container.alarmScheduler.cancel(alarm.id, alarm.targetStationCode)
      }
    }
  }

  fun deleteAlarm(alarmId: Long, stationCode: String) {
    viewModelScope.launch {
      container.alarmScheduler.cancel(alarmId, stationCode)
      container.passportRepository.deleteAlarm(alarmId)
    }
  }

  fun dismissFeedback() {
    _uiState.update { it.copy(feedbackMessage = null) }
  }

  companion object {
    fun factory(container: RailRadarContainer): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return JourneyLogViewModel(container) as T
        }
      }
  }
}
