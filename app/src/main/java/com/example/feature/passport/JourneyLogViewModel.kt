package com.example.feature.passport

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.RailRadarContainer
import com.example.core.location.OnBoardTelemetrySample
import com.example.domain.model.DestinationAlarm
import com.example.domain.model.JourneyLogEntry
import com.example.domain.model.RakeType
import com.example.domain.model.SpottedStationEntry
import com.example.domain.model.StationInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PassportUiState(
  val gpsTelemetry: OnBoardTelemetrySample = OnBoardTelemetrySample(),
  val journeys: List<JourneyLogEntry> = emptyList(),
  val spottedStations: List<SpottedStationEntry> = emptyList(),
  val alarms: List<DestinationAlarm> = emptyList(),
  val stations: List<StationInfo> = emptyList(),
  val totalDistanceKm: Int = 0,
  val gpsVerifiedCount: Int = 0,
  val feedbackMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class JourneyLogViewModel(
  private val container: RailRadarContainer,
) : ViewModel() {

  private val _uiState = MutableStateFlow(PassportUiState())
  val uiState: StateFlow<PassportUiState> = _uiState.asStateFlow()

  private val gpsActiveTrigger = MutableStateFlow(container.gpsTracker.hasLocationPermission())

  init {
    viewModelScope.launch {
      container.trainRepository.ensureSeeded()
      combine(
        container.passportRepository.observeJourneys(),
        container.passportRepository.observeSpottedStations(),
        container.passportRepository.observeAlarms(),
        container.stationRepository.observeStations(),
      ) { journeys, spotted, alarms, stations ->
        _uiState.update { current ->
          current.copy(
            journeys = journeys,
            spottedStations = spotted,
            alarms = alarms,
            stations = stations,
            totalDistanceKm = journeys.sumOf { it.distanceKm },
            gpsVerifiedCount = journeys.count { it.isGpsVerified },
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
        it.copy(feedbackMessage = "Location permission declined. Showing offline cell-tower standby.")
      }
    }
  }

  fun startGpsTracking() {
    gpsActiveTrigger.value = container.gpsTracker.hasLocationPermission()
  }

  fun verifyNearestStationAndLogTrip() {
    val sample = _uiState.value.gpsTelemetry
    val stations = _uiState.value.stations
    val nearestCode = sample.nearestStationCode ?: stations.firstOrNull()?.code ?: "NDLS"
    val nearestStation = stations.firstOrNull { it.code == nearestCode }
    val destStation = stations.firstOrNull { it.code != nearestCode }
    val now = System.currentTimeMillis()
    val distanceKm = sample.distanceCoveredKm.toInt().coerceAtLeast(18)

    viewModelScope.launch {
      if (nearestStation != null) {
        container.passportRepository.spotStation(
          SpottedStationEntry(
            stationCode = nearestStation.code,
            stationName = nearestStation.name,
            spottedAtMillis = now,
            verifiedByGps = sample.hasPermission && sample.latitude != null,
          ),
        )
      }
      container.passportRepository.logJourney(
        JourneyLogEntry(
          trainNumber = "GPS-${(now % 9000 + 1000)}",
          trainName = "On-Board Verified Run",
          fromCode = nearestCode,
          toCode = destStation?.code ?: nearestCode,
          distanceKm = distanceKm,
          loggedAtMillis = now,
          isGpsVerified = sample.hasPermission && sample.latitude != null,
          rakeType = RakeType.VANDE_BHARAT,
        ),
      )
      _uiState.update {
        it.copy(
          feedbackMessage = if (sample.latitude != null) {
            "GPS-verified $nearestCode & logged $distanceKm km"
          } else {
            "Spotted $nearestCode to offline Rail Passport"
          },
        )
      }
    }
  }

  fun createQuickAlarm(trainNumber: String, stationCode: String, leadMinutes: Int) {
    val st = _uiState.value.stations.firstOrNull { it.code == stationCode }
    viewModelScope.launch {
      val alarm = DestinationAlarm(
        trainNumber = trainNumber,
        trainName = "Train $trainNumber",
        targetStationCode = stationCode,
        targetStationName = st?.name ?: stationCode,
        leadMinutes = leadMinutes,
        triggerAtMillis = System.currentTimeMillis() + leadMinutes * 60_000L,
        isActive = true,
      )
      val id = container.passportRepository.saveAlarm(alarm)
      container.alarmScheduler.schedule(alarm.copy(id = id))
      _uiState.update {
        it.copy(feedbackMessage = "Wake-up alarm scheduled for $stationCode ($leadMinutes min)")
      }
    }
  }

  fun toggleAlarm(alarm: DestinationAlarm) {
    viewModelScope.launch {
      val next = !alarm.isActive
      container.passportRepository.toggleAlarm(alarm.id, next)
      if (next) {
        container.alarmScheduler.schedule(alarm.copy(isActive = true))
      } else {
        container.alarmScheduler.cancel(alarm.id)
      }
    }
  }

  fun deleteAlarm(alarmId: Long) {
    viewModelScope.launch {
      container.alarmScheduler.cancel(alarmId)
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
