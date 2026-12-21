package com.railradar.android.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class TrainBoardRow(
  val trainNumber: String,
  val trainName: String,
  val rakeType: String,
  val originCode: String,
  val destinationCode: String,
  val initialProgressRatio: Float,
  val haltsJson: String,
  val coachesJson: String,
  val exceptionType: String,
)

@Dao
interface TrainDao {
  @Query("SELECT * FROM trains ORDER BY trainNumber ASC")
  suspend fun getAllTrains(): List<TrainEntity>

  @Query(
    """
    SELECT trainNumber, trainName, rakeType, originCode, destinationCode,
           initialProgressRatio, haltsJson, coachesJson, exceptionType
    FROM trains
    ORDER BY trainNumber ASC
    """
  )
  suspend fun getAllTrainBoardRows(): List<TrainBoardRow>

  @Query("SELECT * FROM trains WHERE trainNumber = :trainNumber LIMIT 1")
  suspend fun getTrainByNumber(trainNumber: String): TrainEntity?

  @Query("SELECT COUNT(*) FROM trains")
  suspend fun countTrains(): Int

  @Query("SELECT COUNT(*) FROM stations")
  suspend fun countStations(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTrains(trains: List<TrainEntity>)

  @Query("DELETE FROM trains")
  suspend fun clearTrains()

  @Query("SELECT * FROM stations ORDER BY isMajorJunction DESC, name ASC")
  fun observeAllStations(): Flow<List<StationEntity>>

  @Query("SELECT * FROM stations ORDER BY isMajorJunction DESC, name ASC")
  suspend fun getAllStations(): List<StationEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertStations(stations: List<StationEntity>)

  @Query("DELETE FROM stations")
  suspend fun clearStations()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertFtsEntries(entries: List<RailSearchFtsEntity>)

  @Query("DELETE FROM rail_search_fts")
  suspend fun clearFtsEntries()

  @Query(
    """
    SELECT codeOrNumber, title, subtitle, isStation
    FROM rail_search_fts
    WHERE rail_search_fts MATCH :ftsQuery
    LIMIT 30
    """
  )
  suspend fun searchFts(ftsQuery: String): List<RailSearchFtsEntity>

  @Query(
    """
    SELECT codeOrNumber, title, subtitle, isStation
    FROM rail_search_fts
    WHERE title LIKE :likeQuery OR codeOrNumber LIKE :likeQuery OR subtitle LIKE :likeQuery
    LIMIT 30
    """
  )
  suspend fun searchLikeFallback(likeQuery: String): List<RailSearchFtsEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTelemetryObservations(items: List<TelemetryObservationEntity>)

  @Query("SELECT * FROM telemetry_observations WHERE stationCode = :stationCode AND source = 'LIVE_API' ORDER BY recordedAtMillis DESC LIMIT 500")
  suspend fun getObservationsForStation(stationCode: String): List<TelemetryObservationEntity>

  @Query("SELECT COUNT(*) FROM telemetry_observations WHERE stationCode = :stationCode AND dayKey = :dayKey")
  suspend fun countObservationsForDay(stationCode: String, dayKey: String): Int

  @Query("DELETE FROM telemetry_observations WHERE recordedAtMillis < :cutoffMillis")
  suspend fun pruneObservations(cutoffMillis: Long): Int
}

@Dao
interface PassportDao {
  @Query("SELECT * FROM journey_logs ORDER BY loggedAtMillis DESC")
  fun observeJourneys(): Flow<List<JourneyLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertJourney(entry: JourneyLogEntity): Long

  @Query("DELETE FROM journey_logs WHERE id = :id")
  suspend fun deleteJourney(id: Long)

  @Query("SELECT * FROM spotted_stations ORDER BY spottedAtMillis DESC")
  fun observeSpottedStations(): Flow<List<SpottedStationEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSpottedStation(entry: SpottedStationEntity)

  @Query("SELECT * FROM destination_alarms ORDER BY triggerAtMillis ASC")
  fun observeAlarms(): Flow<List<DestinationAlarmEntity>>

  @Query("SELECT * FROM destination_alarms WHERE isActive = 1")
  suspend fun getActiveAlarms(): List<DestinationAlarmEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAlarm(alarm: DestinationAlarmEntity): Long

  @Query("UPDATE destination_alarms SET isActive = :active WHERE id = :alarmId")
  suspend fun setAlarmActive(alarmId: Long, active: Boolean)

  @Query("DELETE FROM destination_alarms WHERE id = :alarmId")
  suspend fun deleteAlarm(alarmId: Long)

  @Query("SELECT * FROM pnr_records ORDER BY lastCheckedMillis DESC")
  fun observeSavedPnrs(): Flow<List<PnrRecordEntity>>

  @Query("SELECT * FROM pnr_records WHERE pnrNumber = :pnr LIMIT 1")
  suspend fun getPnr(pnr: String): PnrRecordEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPnr(record: PnrRecordEntity)

  @Query("DELETE FROM pnr_records WHERE pnrNumber = :pnr")
  suspend fun deletePnr(pnr: String)

  @Query("SELECT * FROM mystery_progress WHERE dateKey = :dateKey LIMIT 1")
  suspend fun getMysteryProgress(dateKey: String): MysteryProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMysteryProgress(progress: MysteryProgressEntity)

  @Query("SELECT * FROM saved_bookmarks ORDER BY savedAtMillis DESC")
  fun observeBookmarks(): Flow<List<SavedBookmarkEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBookmark(bookmark: SavedBookmarkEntity)

  @Query("DELETE FROM saved_bookmarks WHERE bookmarkKey = :key")
  suspend fun deleteBookmark(key: String)
}
