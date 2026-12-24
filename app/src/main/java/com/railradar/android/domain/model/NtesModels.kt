package com.railradar.android.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * Public models for the official NTES (CRIS) enquiry integration. These are
 * the types the repository contract hands to the UI; parsing from the terse
 * uppercase NTES wire JSON happens in `data/remote/NtesParsers.kt`.
 */

@Immutable
@Serializable
data class NtesStop(
  val stopNumber: Int,
  val stationCode: String,
  val stationName: String,
  val distanceKm: Int?,
  val platformNumber: String,
  val scheduledArrivalTime: String?,
  val scheduledDepartureTime: String?,
  val expectedArrivalLabel: String,
  val expectedDepartureLabel: String,
  val arrivalDelayMinutes: Int?,
  val departureDelayMinutes: Int?,
  val hasArrived: Boolean,
  val hasDeparted: Boolean,
)

@Immutable
@Serializable
data class NtesRunStatus(
  val trainNumber: String,
  val trainName: String,
  val startDateLabel: String,
  val originCode: String,
  val originName: String,
  val destinationCode: String,
  val destinationName: String,
  /** NTES's own human sentence for the current position (CPOS). */
  val positionSentence: String,
  /** Longer last-update sentence (LUPDFULL). */
  val positionDetail: String,
  val lastUpdateLabel: String,
  val delayMinutes: Int?,
  val hasStarted: Boolean,
  val hasReachedDestination: Boolean,
  val lastStationCode: String,
  val lastStationName: String,
  val nextStationCode: String,
  val nextStationName: String,
  val nextStopCode: String,
  val nextStopName: String,
  val lastEventWasDeparture: Boolean,
  val distanceCoveredKm: Int?,
  val totalDistanceKm: Int?,
  val stops: List<NtesStop>,
) {
  /** Index of the last stop the train has departed from, or null before the origin. */
  val currentStopIndex: Int?
    get() = stops.indexOfLast { it.hasDeparted }.takeIf { it >= 0 }

  /** Covered/total distance ratio when NTES reports both ends. */
  val progressRatio: Float?
    get() {
      val total = totalDistanceKm ?: return null
      val covered = distanceCoveredKm ?: return null
      if (total <= 0) return null
      return (covered.toFloat() / total).coerceIn(0f, 1f)
    }
}

@Immutable
@Serializable
data class NtesTrainInstance(
  val startDateLabel: String,
  val isRunning: Boolean,
  val positionSentence: String,
  val exceptionMessage: String,
)

@Immutable
@Serializable
data class NtesTrainInstances(
  val trainNumber: String,
  val trainName: String,
  val originCode: String,
  val originName: String,
  val destinationCode: String,
  val destinationName: String,
  val runs: List<NtesTrainInstance>,
) {
  /** The run that is moving right now; most overnight trains started yesterday. */
  val activeStartDate: String?
    get() = runs.firstOrNull { it.isRunning }?.startDateLabel ?: runs.firstOrNull()?.startDateLabel
}

@Immutable
@Serializable
data class NtesBoardRow(
  val trainNumber: String,
  val trainName: String,
  val trainType: String,
  val sourceCode: String,
  val sourceName: String,
  val destinationCode: String,
  val destinationName: String,
  val platformNumber: String,
  val scheduledArrivalLabel: String,
  val scheduledDepartureLabel: String,
  val expectedArrivalLabel: String,
  val expectedDepartureLabel: String,
  val arrivalDelayMinutes: Int?,
  val departureDelayMinutes: Int?,
  val hasArrived: Boolean,
  val hasDeparted: Boolean,
  val isCancelled: Boolean,
  val isDiverted: Boolean,
  val coachCount: Int,
)

@Immutable
@Serializable
data class NtesStationBoard(
  val stationCode: String,
  val stationName: String,
  val windowHours: Int,
  val rows: List<NtesBoardRow>,
)

@Immutable
@Serializable
data class NtesExceptionInfo(
  val trainNumber: String,
  val trainName: String,
  val daysOfRun: String,
  /** NTES answers "No Exceptional Details found" for normally-running trains. */
  val hasExceptions: Boolean,
  val message: String,
)

@Immutable
@Serializable
data class NtesBetweenRow(
  val trainNumber: String,
  val trainName: String,
  val trainType: String,
  val sourceCode: String,
  val sourceName: String,
  val destinationCode: String,
  val destinationName: String,
  val departureLabel: String,
  val arrivalLabel: String,
  val travelTimeLabel: String,
  val daysOfRun: String,
)

@Serializable
enum class NtesExceptionCategory(val label: String) {
  CANCELLED("Cancelled"),
  DIVERTED("Diverted"),
  RESCHEDULED("Rescheduled"),
  PART_CANCEL("Part Cancel"),
}

@Immutable
@Serializable
data class NtesExceptionEntry(
  val trainNumber: String,
  val trainName: String,
  val category: NtesExceptionCategory,
  val routeLabel: String,
  val detail: String,
  val stationCode: String,
  val detectedAtMillis: Long,
)

@Immutable
@Serializable
data class NtesExceptionSummary(
  val cancelledCount: Int,
  val divertedCount: Int,
  val rescheduledCount: Int,
  val partCancelCount: Int,
  val entries: List<NtesExceptionEntry>,
  val scannedStations: List<String>,
  val scannedAtMillis: Long,
) {
  val totalCount: Int
    get() = cancelledCount + divertedCount + rescheduledCount + partCancelCount
}

