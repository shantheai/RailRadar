package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey

@Entity(tableName = "trains")
data class TrainEntity(
  @PrimaryKey val trainNumber: String,
  val trainName: String,
  val rakeType: String,
  val corridorId: String,
  val corridorName: String,
  val electrification: String,
  val originCode: String,
  val destinationCode: String,
  val averageSpeedKmh: Int,
  val maxSpeedKmh: Int,
  val distanceKm: Int,
  val initialProgressRatio: Float,
  val defaultDelayMinutes: Int,
  val polylineJson: String,
  val haltsJson: String,
  val coachesJson: String,
)

@Entity(tableName = "stations")
data class StationEntity(
  @PrimaryKey val code: String,
  val name: String,
  val zone: String,
  val state: String,
  val latitude: Double,
  val longitude: Double,
  val platformsCount: Int,
  val elevationMeters: Int,
  val isMajorJunction: Boolean,
)

@Fts4
@Entity(tableName = "rail_search_fts")
data class RailSearchFtsEntity(
  @ColumnInfo(name = "codeOrNumber") val codeOrNumber: String,
  @ColumnInfo(name = "title") val title: String,
  @ColumnInfo(name = "subtitle") val subtitle: String,
  @ColumnInfo(name = "isStation") val isStation: Int,
)

@Entity(tableName = "journey_logs")
data class JourneyLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val trainNumber: String,
  val trainName: String,
  val fromCode: String,
  val toCode: String,
  val distanceKm: Int,
  val loggedAtMillis: Long,
  val isGpsVerified: Boolean,
  val rakeType: String,
)

@Entity(tableName = "spotted_stations")
data class SpottedStationEntity(
  @PrimaryKey val stationCode: String,
  val stationName: String,
  val spottedAtMillis: Long,
  val verifiedByGps: Boolean,
)

@Entity(tableName = "destination_alarms")
data class DestinationAlarmEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val trainNumber: String,
  val trainName: String,
  val targetStationCode: String,
  val targetStationName: String,
  val leadMinutes: Int,
  val triggerAtMillis: Long,
  val isActive: Boolean,
)

@Entity(tableName = "pnr_records")
data class PnrRecordEntity(
  @PrimaryKey val pnrNumber: String,
  val trainNumber: String,
  val trainName: String,
  val journeyDateLabel: String,
  val fromCode: String,
  val toCode: String,
  val boardingClass: String,
  val bookingStatus: String,
  val currentStatus: String,
  val coachCode: String,
  val berthNumber: Int,
  val chartPrepared: Boolean,
  val lastCheckedMillis: Long,
)

@Entity(tableName = "mystery_progress")
data class MysteryProgressEntity(
  @PrimaryKey val dateKey: String,
  val stationCode: String,
  val isSolved: Boolean,
  val attemptsUsed: Int,
)
