package com.railradar.android.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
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
  val exceptionType: String = "NONE",
  val exceptionSummary: String = "",
  val reroutePolylineJson: String = "[]",
  val scenicHighlight: String = "",
  val maxGradientLabel: String = "",
)

@Entity(tableName = "stations")
data class StationEntity(
  @PrimaryKey val code: String,
  val name: String,
  val regionalName: String = "",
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

@Entity(
  tableName = "train_halts",
  primaryKeys = ["trainNumber", "haltSeq"],
  indices = [
    Index(value = ["stationCode", "trainNumber"]),
    Index(value = ["trainNumber", "haltSeq"]),
  ],
)
data class TrainHaltEntity(
  val trainNumber: String,
  val haltSeq: Int,
  val stationCode: String,
  val stationName: String,
  val regionalName: String = "",
  val distanceKm: Int,
  val scheduledArrival: String,
  val scheduledDeparture: String,
  val dayOffset: Int,
  val platformNumber: String,
  val expectedDelayMinutes: Int,
)

@Entity(
  tableName = "telemetry_observations",
  indices = [
    Index(value = ["stationCode", "source", "recordedAtMillis"]),
  ],
)
data class TelemetryObservationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val stationCode: String,
  val trainNumber: String,
  val dayKey: String,
  val delayMinutes: Int,
  val recordedAtMillis: Long,
  val source: String = "DEMO",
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
  val cellTowerSummary: String = "",
  val journeyDateLabel: String = "",
  val zoneCode: String = "",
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
  val geofenceLatitude: Double = 0.0,
  val geofenceLongitude: Double = 0.0,
  val geofenceRadiusMeters: Float = 10_000f,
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
  val isDemoSimulated: Boolean = false,
  val passengersJson: String = "[]",
  val quota: String = "",
  val boardingPoint: String = "",
  val reservationUpto: String = "",
  val chartStatus: String = "",
)

@Entity(tableName = "mystery_progress")
data class MysteryProgressEntity(
  @PrimaryKey val dateKey: String,
  val stationCode: String,
  val isSolved: Boolean,
  val attemptsUsed: Int,
)

@Entity(tableName = "saved_bookmarks")
data class SavedBookmarkEntity(
  @PrimaryKey val bookmarkKey: String,
  val itemType: String, // "TRAIN" | "STATION"
  val codeOrNumber: String,
  val label: String,
  val savedAtMillis: Long,
)
