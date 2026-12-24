package com.railradar.android.data.remote

import com.railradar.android.domain.model.NtesBetweenRow
import com.railradar.android.domain.model.NtesBoardRow
import com.railradar.android.domain.model.NtesExceptionInfo
import com.railradar.android.domain.model.NtesRunStatus
import com.railradar.android.domain.model.NtesSearchHit
import com.railradar.android.domain.model.NtesStationBoard
import com.railradar.android.domain.model.NtesStop
import com.railradar.android.domain.model.NtesTrainInstance
import com.railradar.android.domain.model.NtesTrainInstances
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.StationBoardEntry
import com.railradar.android.domain.model.TelemetryFreshness
import com.railradar.android.domain.model.TelemetrySource
import com.railradar.android.domain.model.TrainExceptionType
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/*
 * Pure parsers for the official NTES (CRIS) enquiry responses. Field names
 * are the terse uppercase identifiers NTES actually sends (verified against
 * captured payloads by the open-source client work this integration is based
 * on). Parsers are pure functions: no network, no crypto — easy to unit test
 * against fixtures. Public models live in `domain/model/NtesModels.kt`.
 */

private fun JsonObject.strOf(vararg keys: String): String {
  for (key in keys) {
    val value = this[key] as? JsonPrimitive ?: continue
    val text = value.contentOrNull?.trim() ?: continue
    if (text.isNotEmpty() && text != "null") return text
  }
  return ""
}

private fun JsonObject.intOf(vararg keys: String): Int? = strOf(*keys).toIntOrNull()

private fun JsonObject.arrayOf(key: String): JsonArray = (this[key] as? JsonArray) ?: JsonArray(emptyList())

/** NTES writes delays as `HH:MM` strings or the literal `On Time`. */
private fun parseHhMmDelay(raw: String): Int? {
  val value = raw.trim()
  if (value.isEmpty()) return null
  val normalized = value.lowercase(Locale.US).replace(" ", "")
  if (normalized == "ontime" || normalized == "righttime") return 0
  val match = Regex("^(\\d{1,3}):(\\d{2})$").find(value) ?: return null
  return (match.groupValues[1].toInt() * 60) + match.groupValues[2].toInt()
}

/** Endpoint times carry the words `Source` / `Destination`, not clock values. */
private fun stopTimeLabel(raw: String): String? {
  val value = raw.trim()
  if (value.isEmpty()) return null
  return when (value.lowercase(Locale.US)) {
    "source", "destination" -> null
    else -> value
  }
}

/** NTES business-level failure surfaced as a normal exception with its message. */
data class NtesException(val userMessage: String) : Exception(userMessage)

/**
 * Maps an official board row onto the app's existing [StationBoardEntry] so
 * the official NTES feed renders through the same UI as the bundled catalog,
 * while carrying explicit LIVE provenance badges instead of estimates.
 */
fun NtesBoardRow.toStationBoardEntry(isArrivalBoard: Boolean): StationBoardEntry {
  val scheduled = if (isArrivalBoard) {
    scheduledArrivalLabel.ifBlank { scheduledDepartureLabel }
  } else {
    scheduledDepartureLabel.ifBlank { scheduledArrivalLabel }
  }
  val expected = if (isArrivalBoard) {
    expectedArrivalLabel.ifBlank { expectedDepartureLabel }
  } else {
    expectedDepartureLabel.ifBlank { expectedArrivalLabel }
  }
  val delay = (if (isArrivalBoard) arrivalDelayMinutes else departureDelayMinutes)
    ?: arrivalDelayMinutes
    ?: departureDelayMinutes
    ?: 0
  val exceptionType = when {
    isCancelled -> TrainExceptionType.CANCELLED
    isDiverted -> TrainExceptionType.DIVERTED
    else -> TrainExceptionType.NONE
  }
  return StationBoardEntry(
    trainNumber = trainNumber,
    trainName = trainName,
    rakeType = inferNtesRakeType(trainName, trainType),
    originCode = sourceCode,
    destinationCode = destinationCode,
    scheduledTimeLabel = scheduled,
    etaLabel = expected,
    delayMinutes = delay,
    platformNumber = platformNumber.ifBlank { "—" },
    isArrival = isArrivalBoard,
    coachCount = coachCount,
    exceptionType = exceptionType,
    source = TelemetrySource.LIVE_API,
    freshness = TelemetryFreshness.LIVE,
    isLiveReported = hasArrived || hasDeparted,
    timeBasisLabel = "Official NTES",
  )
}

internal fun inferNtesRakeType(trainName: String, trainType: String): RakeType = when {
  trainName.contains("Vande", ignoreCase = true) -> RakeType.VANDE_BHARAT
  trainName.contains("Rajdhani", ignoreCase = true) -> RakeType.RAJDHANI_LHB
  trainName.contains("Shatabdi", ignoreCase = true) -> RakeType.SHATABDI_LHB
  trainType.contains("Haul", ignoreCase = true) || trainName.contains("Freight", ignoreCase = true) -> RakeType.FREIGHT
  trainName.contains("Passenger", ignoreCase = true) ||
    trainName.contains("MEMU", ignoreCase = true) ||
    trainName.contains("DEMU", ignoreCase = true) -> RakeType.EXPRESS_ICF
  else -> RakeType.EXPRESS_LHB
}

fun parseNtesLiveStatus(payload: JsonObject): NtesRunStatus {
  val stops = payload.arrayOf("STNS").mapIndexedNotNull { index, element ->
    val station = element as? JsonObject ?: return@mapIndexedNotNull null
    NtesStop(
      stopNumber = station.intOf("Sr") ?: (index + 1),
      stationCode = station.strOf("SC"),
      stationName = station.strOf("SN", "SHN"),
      distanceKm = station.intOf("DIST"),
      platformNumber = station.strOf("PF"),
      scheduledArrivalTime = stopTimeLabel(station.strOf("STA")),
      scheduledDepartureTime = stopTimeLabel(station.strOf("STD")),
      expectedArrivalLabel = station.strOf("ETA"),
      expectedDepartureLabel = station.strOf("ETD"),
      arrivalDelayMinutes = parseHhMmDelay(station.strOf("DARR")),
      departureDelayMinutes = parseHhMmDelay(station.strOf("DDEP")),
      hasArrived = station.strOf("ISA").lowercase(Locale.US) == "true",
      hasDeparted = station.strOf("ISD").lowercase(Locale.US) == "true",
    )
  }
  return NtesRunStatus(
    trainNumber = payload.strOf("TN"),
    trainName = payload.strOf("TNM", "TNH"),
    startDateLabel = payload.strOf("STD"),
    originCode = payload.strOf("SRC"),
    originName = payload.strOf("SRCN"),
    destinationCode = payload.strOf("DSTN"),
    destinationName = payload.strOf("DSTNN"),
    positionSentence = payload.strOf("CPOS"),
    positionDetail = payload.strOf("LUPDFULL"),
    lastUpdateLabel = payload.strOf("LTIME", "LUPDT"),
    delayMinutes = payload.intOf("LDEL") ?: run {
      // Some responses put the top-level delay in HH:MM form instead of a bare int.
      parseHhMmDelay(payload.strOf("LDEL"))
    },
    hasStarted = stops.any { it.hasDeparted },
    hasReachedDestination = payload.strOf("isArrDSTN").lowercase(Locale.US) == "true",
    lastStationCode = payload.strOf("LSTN"),
    lastStationName = payload.strOf("LSTNN"),
    nextStationCode = payload.strOf("NSTN"),
    nextStationName = payload.strOf("NSTNN"),
    nextStopCode = payload.strOf("NPSTN", "NSTN"),
    nextStopName = payload.strOf("NPSTNN", "NSTNN"),
    lastEventWasDeparture = payload.strOf("LEVNT").uppercase(Locale.US) == "DR",
    distanceCoveredKm = payload.intOf("LDSRC"),
    totalDistanceKm = payload.intOf("TTLDIST"),
    stops = stops,
  )
}

fun parseNtesInstances(payload: JsonObject): NtesTrainInstances {
  val runs = payload.arrayOf("vInstanceList").mapNotNull { element ->
    val run = element as? JsonObject ?: return@mapNotNull null
    NtesTrainInstance(
      startDateLabel = run.strOf("startDate"),
      isRunning = run.strOf("trainStatus") == "1",
      positionSentence = run.strOf("trainPosition"),
      exceptionMessage = run.strOf("excpMsg"),
    )
  }
  return NtesTrainInstances(
    trainNumber = payload.strOf("TrainNo", "TrainNumber"),
    trainName = payload.strOf("TrainName"),
    originCode = payload.strOf("Src", "Source"),
    originName = payload.strOf("SrcName", "SourceName"),
    destinationCode = payload.strOf("Dstn", "Destination"),
    destinationName = payload.strOf("DstnName", "DestinationName"),
    runs = runs,
  )
}

fun parseNtesStationBoard(payload: JsonObject): NtesStationBoard {
  val rows = payload.arrayOf("TrainsAtStation").mapNotNull { element ->
    val train = element as? JsonObject ?: return@mapNotNull null
    val coachSegments = train.strOf("departureCoachPosition")
      .split("-")
      .count { segment ->
        val code = segment.trim().uppercase(Locale.US)
        code.isNotEmpty() && !code.startsWith("ENG") && code != "LPR" && code != "EOG"
      }
    NtesBoardRow(
      trainNumber = train.strOf("TrainNumber", "trainNo"),
      trainName = train.strOf("TrainName"),
      trainType = train.strOf("TrainTypeDesc", "Type"),
      sourceCode = train.strOf("Source"),
      sourceName = train.strOf("SourceName"),
      destinationCode = train.strOf("Destination"),
      destinationName = train.strOf("DestinationName"),
      platformNumber = train.strOf("Platform", "PF"),
      scheduledArrivalLabel = train.strOf("STA"),
      scheduledDepartureLabel = train.strOf("STD"),
      expectedArrivalLabel = train.strOf("ETA"),
      expectedDepartureLabel = train.strOf("ETD"),
      arrivalDelayMinutes = parseHhMmDelay(train.strOf("DelayArr")),
      departureDelayMinutes = parseHhMmDelay(train.strOf("DelayDep")),
      hasArrived = train.strOf("ArrFlag") == "1",
      hasDeparted = train.strOf("DepFlag") == "1",
      isCancelled = train.strOf("Cancel").let { it.isNotEmpty() && it != "0" },
      isDiverted = train.strOf("Diverted").let { it.isNotEmpty() && it != "0" },
      coachCount = coachSegments,
    )
  }
  return NtesStationBoard(
    stationCode = payload.strOf("Station"),
    stationName = payload.strOf("StationName"),
    windowHours = payload.intOf("NextHr") ?: 2,
    rows = rows,
  )
}

fun parseNtesExceptions(payload: JsonObject): NtesExceptionInfo {
  val alert = payload.strOf("AlertMsg", "alertMsg")
  val normalRunning = alert.contains("no exceptional", ignoreCase = true)
  return NtesExceptionInfo(
    trainNumber = payload.strOf("TrainNumber", "TrainNo"),
    trainName = payload.strOf("TrainName"),
    daysOfRun = payload.strOf("DaysOfRun"),
    hasExceptions = alert.isNotEmpty() && !normalRunning,
    message = alert,
  )
}

fun parseNtesSearch(payload: JsonObject): List<NtesSearchHit> =
  payload.arrayOf("Trains").mapNotNull { element ->
    val train = element as? JsonObject ?: return@mapNotNull null
    NtesSearchHit(
      trainNumber = train.strOf("TrainNumber", "trainNo"),
      trainName = train.strOf("TrainName"),
      trainType = train.strOf("Type", "TrainTypeDesc"),
      sourceCode = train.strOf("Source"),
      sourceName = train.strOf("SourceName"),
      destinationCode = train.strOf("Destination"),
      destinationName = train.strOf("DestinationName"),
    )
  }

/**
 * TrainBtwStnJson has shipped slightly different envelope names across
 * NTES releases, so instead of trusting one key this parser scans every
 * top-level array for rows that look like train records and maps the
 * known field-name variants. Unknown shapes simply yield zero rows rather
 * than a crash.
 */
fun parseNtesTrainsBetween(payload: JsonObject): List<NtesBetweenRow> {
  val rows = LinkedHashMap<String, NtesBetweenRow>()
  payload.forEach { (_, value) ->
    val array = value as? JsonArray ?: return@forEach
    array.forEach { element ->
      val row = element as? JsonObject ?: return@forEach
      val number = row.strOf("TrainNumber", "trainNo", "TrainNo")
      if (number.isEmpty()) return@forEach
      val mapped = NtesBetweenRow(
        trainNumber = number,
        trainName = row.strOf("TrainName", "trainName"),
        trainType = row.strOf("TrainTypeDesc", "Type", "trainType"),
        sourceCode = row.strOf("Source", "StnFrom", "From", "SRC"),
        sourceName = row.strOf("SourceName", "StnFromName", "SRCN"),
        destinationCode = row.strOf("Destination", "Dstn", "StnTo", "To", "DSTN"),
        destinationName = row.strOf("DestinationName", "DstnName", "StnToName", "DSTNN"),
        departureLabel = row.strOf("STD", "DepTime", "DepartureTime", "Departure"),
        arrivalLabel = row.strOf("STA", "ArrTime", "ArrivalTime", "Arrival"),
        travelTimeLabel = row.strOf("TravelTime", "Duration", "TotalTime"),
        daysOfRun = row.strOf("DaysOfRun", "RunningDays", "days"),
      )
      rows.putIfAbsent("${mapped.trainNumber}|${mapped.departureLabel}", mapped)
    }
  }
  return rows.values.toList()
}

/** Pulls NTES's business-level alert message, if the payload carries one. */
fun ntesAlertMessage(payload: JsonObject): String? {
  val alert = payload.strOf("AlertMsg", "alertMsg")
  return alert.ifEmpty { null }
}
