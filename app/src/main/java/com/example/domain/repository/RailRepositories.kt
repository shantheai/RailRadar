package com.example.domain.repository

import com.example.core.designsystem.LightingMode
import com.example.domain.model.CoachClass
import com.example.domain.model.CoachLayout
import com.example.domain.model.DataSourceMode
import com.example.domain.model.DestinationAlarm
import com.example.domain.model.JourneyLogEntry
import com.example.domain.model.LiveTrainTelemetry
import com.example.domain.model.MultiLegItinerary
import com.example.domain.model.MysteryStationChallenge
import com.example.domain.model.PnrRecord
import com.example.domain.model.PunctualityDayStat
import com.example.domain.model.RailwayLandmark
import com.example.domain.model.SearchResultItem
import com.example.domain.model.SpottedStationEntry
import com.example.domain.model.StationBoardEntry
import com.example.domain.model.StationInfo
import com.example.domain.model.TrainDetail
import kotlinx.coroutines.flow.Flow

data class UserPreferencesState(
  val lightingMode: LightingMode = LightingMode.AUTO_IST,
  val batterySaver30Fps: Boolean = false,
  val customApiEndpoint: String = "",
  val customApiKey: String = "",
  val mysteryStreak: Int = 0,
  val lastSyncMillis: Long = 0L,
)

interface TrainRepository {
  fun observeLiveTrains(): Flow<List<LiveTrainTelemetry>>
  fun observeDataSourceMode(): Flow<DataSourceMode>
  suspend fun getTrainDetail(trainNumber: String): TrainDetail?
  suspend fun getCoachLayout(coachCode: String, coachClass: CoachClass, rakeIsLhb: Boolean): CoachLayout
  suspend fun searchIndex(query: String): List<SearchResultItem>
  suspend fun refreshTelemetryCache(): Boolean
}

interface StationRepository {
  fun observeStations(): Flow<List<StationInfo>>
  suspend fun getStationBoard(stationCode: String, windowHours: Int): List<StationBoardEntry>
  suspend fun getSevenDayPunctuality(stationCode: String): List<PunctualityDayStat>
  suspend fun getLandmarks(): List<RailwayLandmark>
  suspend fun getMultiLegItineraries(fromCode: String, toCode: String): List<MultiLegItinerary>
  suspend fun lookupPnr(pnrNumber: String): PnrRecord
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
}

interface PreferencesRepository {
  fun observePreferences(): Flow<UserPreferencesState>
  suspend fun setLightingMode(mode: LightingMode)
  suspend fun setBatterySaver30Fps(enabled: Boolean)
  suspend fun setCustomApiConfig(endpoint: String, apiKey: String)
  suspend fun updateLastSyncMillis(millis: Long)
}
