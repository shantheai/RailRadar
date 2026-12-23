package com.railradar.android.domain.repository

import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.domain.model.CoachClass
import com.railradar.android.domain.model.CoachLayout
import com.railradar.android.domain.model.DataSourceMode
import com.railradar.android.domain.model.DestinationAlarm
import com.railradar.android.domain.model.JourneyLogEntry
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.MultiLegItinerary
import com.railradar.android.domain.model.MysteryStationChallenge
import com.railradar.android.domain.model.NtesBetweenRow
import com.railradar.android.domain.model.NtesExceptionInfo
import com.railradar.android.domain.model.NtesRunStatus
import com.railradar.android.domain.model.NtesSearchHit
import com.railradar.android.domain.model.NtesStationBoard
import com.railradar.android.domain.model.NtesTrainInstances
import com.railradar.android.domain.model.OvernightDestination
import com.railradar.android.domain.model.PnrRecord
import com.railradar.android.domain.model.PunctualityDayStat
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.SearchResultItem
import com.railradar.android.domain.model.SpottedStationEntry
import com.railradar.android.domain.model.StationBoardEntry
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.TrainDetail
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class UserPreferencesState(
  val lightingMode: LightingMode = LightingMode.AUTO_IST,
  val batterySaver30Fps: Boolean = false,
  val customApiEndpoint: String = "",
  val customApiKeyHint: String = "",
  val hasCustomApiKey: Boolean = false,
  val mysteryStreak: Int = 0,
  val lastSyncMillis: Long = 0L,
  val hasRequestedInitialLocation: Boolean? = null,
  val showRegionalNames: Boolean = true,
  val activeJourneyTrainNumber: String = "",
  val activeJourneyDestinationCode: String = "",
  val satelliteProvider: String = "EOX", // "EOX" (CC BY 4.0 default) | "ESRI" (dev/licensed)
  val customApiKeyVersion: Long = 0L,
)

data class SavedBookmark(
  val bookmarkKey: String,
  val itemType: String, // "TRAIN" | "STATION"
  val codeOrNumber: String,
  val label: String,
  val savedAtMillis: Long,
)

sealed interface SyncOutcome {
  data object Success : SyncOutcome
  data object NotModified : SyncOutcome
  data class Offline(val reason: String) : SyncOutcome
  data class Error(val message: String) : SyncOutcome
}

interface TrainRepository {
  fun observeLiveTrains(): StateFlow<List<LiveTrainTelemetry>>
  fun observeDataSourceMode(): StateFlow<DataSourceMode>
  fun observeLastTelemetryError(): StateFlow<String?>
  suspend fun getTrainDetail(trainNumber: String): TrainDetail?
  suspend fun getCoachLayout(coachCode: String, coachClass: CoachClass, rakeIsLhb: Boolean): CoachLayout
  suspend fun searchIndex(query: String): List<SearchResultItem>
  suspend fun refreshTelemetryCache(): SyncOutcome
}

interface StationRepository {
  fun observeStations(): Flow<List<StationInfo>>
  suspend fun getStationBoard(stationCode: String, windowHours: Int): List<StationBoardEntry>
  suspend fun getSevenDayPunctuality(stationCode: String): List<PunctualityDayStat>
  suspend fun getLandmarks(): List<RailwayLandmark>
  suspend fun getMultiLegItineraries(fromCode: String, toCode: String): List<MultiLegItinerary>
  suspend fun getOvernightDestinations(
    originCode: String,
    depStartMin: Int,
    depEndMin: Int,
    arrStartMin: Int,
    arrEndMin: Int,
  ): List<OvernightDestination>
  suspend fun lookupPnr(pnrNumber: String): Result<PnrRecord>
  suspend fun deletePnr(pnrNumber: String)
  suspend fun getSavedPnrs(): Flow<List<PnrRecord>>
  suspend fun getDailyMysteryChallenge(): MysteryStationChallenge
  suspend fun submitMysteryGuess(dateKey: String, guessedCode: String): MysteryStationChallenge
}

interface PassportRepository {
  fun observeJourneys(): Flow<List<JourneyLogEntry>>
  fun observeSpottedStations(): Flow<List<SpottedStationEntry>>
  fun observeAlarms(): Flow<List<DestinationAlarm>>
  suspend fun logJourney(entry: JourneyLogEntry)
  suspend fun spotStation(station: SpottedStationEntry)
  suspend fun saveAlarm(alarm: DestinationAlarm): Long
  suspend fun toggleAlarm(alarmId: Long, active: Boolean)
  suspend fun deleteAlarm(alarmId: Long)
  suspend fun getActiveAlarms(): List<DestinationAlarm>
  fun observeBookmarks(): Flow<List<SavedBookmark>>
  suspend fun toggleBookmark(itemType: String, codeOrNumber: String, label: String, currentlySaved: Boolean)
}

interface PreferencesRepository {
  fun observePreferences(): Flow<UserPreferencesState>
  suspend fun setLightingMode(mode: LightingMode)
  suspend fun setBatterySaver30Fps(enabled: Boolean)
  suspend fun setCustomApiConfig(endpoint: String, apiKey: String): Result<Unit>
  suspend fun updateLastSyncMillis(millis: Long)
  suspend fun markInitialLocationRequested()
  suspend fun setShowRegionalNames(enabled: Boolean)
  suspend fun setActiveJourney(trainNumber: String, destinationCode: String)
  suspend fun setSatelliteProvider(provider: String)
}

/**
 * Official realtime source: the National Train Enquiry System (NTES) mobile
 * enquiry API operated by CRIS for Indian Railways. Every method talks to
 * enquiry.indianrail.gov.in directly — no third-party reseller in between —
 * and returns Result so callers can degrade to the bundled catalog honestly.
 */
interface NtesRepository {
  /** Search trains by number, name or keyword (FindTrainJson). */
  suspend fun searchTrains(query: String): Result<List<NtesSearchHit>>

  /** Dated run instances for a train — resolves the today-or-yesterday ambiguity for overnight runs. */
  suspend fun getTrainInstances(trainNumber: String): Result<NtesTrainInstances>

  /** Full official run status for one dated instance (ShowFullRunJson). */
  suspend fun getLiveRunStatus(trainNumber: String, startDateLabel: String): Result<NtesRunStatus>

  /** Live status of the run that is actually moving now (instances → status). */
  suspend fun getActiveRunStatus(trainNumber: String): Result<NtesRunStatus>

  /** Official arrivals/departures board with expected times, delays and platforms. */
  suspend fun getStationBoard(stationCode: String, windowHours: Int): Result<NtesStationBoard>

  /** Official direct trains between two stations (TrainBtwStnJson). */
  suspend fun getTrainsBetween(fromCode: String, toCode: String): Result<List<NtesBetweenRow>>

  /** Official cancellation/diversion/reschedule alerts for a train. */
  suspend fun getTrainExceptions(trainNumber: String): Result<NtesExceptionInfo>
}
