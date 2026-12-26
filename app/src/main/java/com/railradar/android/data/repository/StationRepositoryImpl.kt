package com.railradar.android.data.repository

import com.railradar.android.core.network.NetworkMonitor
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.data.local.MysteryProgressEntity
import com.railradar.android.data.local.PassportDao
import com.railradar.android.data.local.PnrRecordEntity
import com.railradar.android.data.local.PreferencesRepositoryImpl
import com.railradar.android.data.local.TrainDao
import com.railradar.android.data.remote.TelemetryDataSource
import com.railradar.android.domain.model.MultiLegItinerary
import com.railradar.android.domain.model.MysteryStationChallenge
import com.railradar.android.domain.model.OvernightDestination
import com.railradar.android.domain.model.PnrLookupSource
import com.railradar.android.domain.model.PnrPassenger
import com.railradar.android.domain.model.PnrRecord
import com.railradar.android.domain.model.PunctualityDayStat
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.StationBoardEntry
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.TelemetryFreshness
import com.railradar.android.domain.model.TelemetrySource
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.domain.repository.StationRepository
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class StationRepositoryImpl(
  private val trainDao: TrainDao,
  private val passportDao: PassportDao,
  private val trainRepository: TrainRepositoryImpl,
  private val preferencesRepository: PreferencesRepositoryImpl,
  private val telemetryDataSource: TelemetryDataSource,
  private val networkMonitor: NetworkMonitor,
) : StationRepository {

  private val istZone = ZoneId.of("Asia/Kolkata")
  private val pnrRegex = Regex("^\\d{10}$")

  override fun observeStations(): Flow<List<StationInfo>> {
    return trainDao.observeAllStations().map { list ->
      list.map {
        StationInfo(
          code = it.code,
          name = it.name,
          regionalName = it.regionalName,
          zone = it.zone,
          state = it.state,
          latitude = it.latitude,
          longitude = it.longitude,
          platformsCount = it.platformsCount,
          elevationMeters = it.elevationMeters,
          isMajorJunction = it.isMajorJunction,
        )
      }
    }
  }

  override suspend fun getStationBoard(stationCode: String, windowHours: Int): List<StationBoardEntry> =
    withContext(Dispatchers.IO) {
      trainRepository.ensureSeeded()
      val upper = stationCode.trim().uppercase(Locale.US)
      val boardRows = trainDao.getBoardRowsForStation(upper)
      val nowIst = ZonedDateTime.now(istZone)
      val nowMinutesOfDay = nowIst.hour * 60 + nowIst.minute
      val maxWindowMinutes = windowHours.coerceIn(2, 24) * 60

      val liveByTrain = trainRepository.observeLiveTrains().value.associateBy { it.trainNumber }
      val matched = boardRows.mapNotNull { row ->
        val isTerminalArrival = row.haltSeq >= row.maxHaltSeq || row.scheduledDeparture == "--"
        val scheduledStr = if (isTerminalArrival) row.scheduledArrival else row.scheduledDeparture
        val scheduledMin = parseMinutesOfDay(scheduledStr) ?: return@mapNotNull null
        val live = liveByTrain[row.trainNumber]
        val effectiveDelay = if (live != null && (live.isStrictlyLive || live.freshness == TelemetryFreshness.STALE)) {
          live.delayMinutes
        } else {
          row.expectedDelayMinutes
        }
        val totalEtaMin = scheduledMin + effectiveDelay
        val dayRollover = totalEtaMin / 1440
        val etaMinOfDay = ((totalEtaMin % 1440) + 1440) % 1440

        // Circular delta around nowMinutesOfDay so late trains crossing midnight stay visible.
        val circularDelta = ((etaMinOfDay - nowMinutesOfDay + 1440 + 20) % 1440) - 20
        val signedDelta = if (dayRollover > 1) {
          ((dayRollover - 1) * 1440) + circularDelta
        } else {
          circularDelta
        }
        if (signedDelta < -20 || signedDelta > maxWindowMinutes) return@mapNotNull null

        val coaches = IndiaRailCatalog.decodeCoaches(row.coachesJson)
        val rakeType = runCatching { RakeType.valueOf(row.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB)
        val exceptionType = runCatching { TrainExceptionType.valueOf(row.exceptionType) }
          .getOrDefault(TrainExceptionType.NONE)

        val etaSuffix = when {
          dayRollover > 0 && etaMinOfDay < scheduledMin -> " +${dayRollover}d"
          row.dayOffset > 0 && signedDelta > 60 && etaMinOfDay < nowMinutesOfDay -> " +1d"
          else -> ""
        }

        val entrySource = when {
          live?.isStrictlyLive == true -> TelemetrySource.LIVE_API
          live?.freshness == TelemetryFreshness.STALE -> TelemetrySource.CACHE
          else -> TelemetrySource.ESTIMATED
        }
        val entryFreshness = when {
          live?.isStrictlyLive == true -> TelemetryFreshness.LIVE
          live?.freshness == TelemetryFreshness.STALE -> TelemetryFreshness.STALE
          else -> TelemetryFreshness.ESTIMATED
        }
        val timeBasis = when (entryFreshness) {
          TelemetryFreshness.LIVE -> "Provider-confirmed"
          TelemetryFreshness.STALE -> "Last known (stale)"
          else -> "Scheduled / Est"
        }
        val isLiveNextHere = live != null && live.nextStationCode.equals(upper, ignoreCase = true)
        val platformDisplay = if (isLiveNextHere && (entryFreshness == TelemetryFreshness.LIVE || entryFreshness == TelemetryFreshness.STALE)) {
          live.platformNumber ?: "--"
        } else {
          row.platformNumber
        }

        signedDelta to StationBoardEntry(
          trainNumber = row.trainNumber,
          trainName = row.trainName,
          rakeType = rakeType,
          originCode = row.originCode,
          destinationCode = row.destinationCode,
          scheduledTimeLabel = scheduledStr,
          etaLabel = adjustTimeLabel(scheduledStr, effectiveDelay) + etaSuffix,
          delayMinutes = effectiveDelay,
          platformNumber = platformDisplay,
          isArrival = isTerminalArrival,
          coachCount = coaches.size,
          exceptionType = exceptionType,
          source = entrySource,
          freshness = entryFreshness,
          isLiveReported = live?.isStrictlyLive == true,
          timeBasisLabel = timeBasis,
        )
      }

      matched.sortedBy { it.first }.map { it.second }.take(60)
    }

  private fun parseMinutesOfDay(hhMm: String): Int? {
    val parts = hhMm.split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    return (h.coerceIn(0, 23) * 60) + m.coerceIn(0, 59)
  }

  private fun adjustTimeLabel(hhMm: String, delayMinutes: Int): String {
    val base = parseMinutesOfDay(hhMm) ?: return hhMm
    val total = (((base + delayMinutes) % 1440) + 1440) % 1440
    return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
  }

  override suspend fun getSevenDayPunctuality(stationCode: String): List<PunctualityDayStat> =
    withContext(Dispatchers.IO) {
      val observations = trainDao.getObservationsForStation(stationCode.trim().uppercase(Locale.US))
      if (observations.isEmpty()) return@withContext emptyList()

      val cutoffDate = LocalDate.now(istZone).minusDays(6)
      val isoByDate = observations.mapNotNull { obs ->
        val parsed = runCatching { LocalDate.parse(obs.dayKey) }.getOrNull() ?: return@mapNotNull null
        if (parsed.isBefore(cutoffDate)) return@mapNotNull null
        parsed to obs
      }.groupBy({ it.first }, { it.second })

      if (isoByDate.isNotEmpty()) {
        return@withContext isoByDate.keys.sorted().map { date ->
          val dayItems = isoByDate.getValue(date)
          val onTimeCount = dayItems.count { it.delayMinutes <= 4 }
          val pct = ((onTimeCount * 100f) / dayItems.size.toFloat()).toInt().coerceIn(0, 100)
          val avgDelay = (dayItems.sumOf { it.delayMinutes }.toFloat() / dayItems.size.toFloat()).toInt()
          val shortLabel = date.dayOfWeek.name.take(3).lowercase(Locale.US)
            .replaceFirstChar { it.uppercaseChar() } + " ${date.dayOfMonth}"
          PunctualityDayStat(
            dayLabel = shortLabel,
            onTimePercent = pct,
            averageDelayMinutes = avgDelay,
            sampleCount = dayItems.size,
          )
        }
      }

      // Legacy weekday-only fallback for pre-fix rows already in SQLite
      val byDay = observations.groupBy { it.dayKey.take(3).uppercase(Locale.US) }
      val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
      labels.mapNotNull { label ->
        val dayItems = byDay[label.uppercase(Locale.US)] ?: return@mapNotNull null
        val onTimeCount = dayItems.count { it.delayMinutes <= 4 }
        val pct = ((onTimeCount * 100f) / dayItems.size.toFloat()).toInt().coerceIn(0, 100)
        val avgDelay = (dayItems.sumOf { it.delayMinutes }.toFloat() / dayItems.size.toFloat()).toInt()
        PunctualityDayStat(
          dayLabel = label,
          onTimePercent = pct,
          averageDelayMinutes = avgDelay,
          sampleCount = dayItems.size,
        )
      }
    }

  override suspend fun getLandmarks(): List<RailwayLandmark> {
    trainRepository.ensureSeeded()
    return IndiaRailCatalog.landmarks
  }

  override suspend fun getMultiLegItineraries(
    fromCode: String,
    toCode: String,
  ): List<MultiLegItinerary> = withContext(Dispatchers.IO) {
    trainRepository.ensureSeeded()
    val from = fromCode.trim().uppercase(Locale.US)
    val to = toCode.trim().uppercase(Locale.US)
    if (from.isBlank() || to.isBlank() || from == to) return@withContext emptyList()

    val todayDow = LocalDate.now(istZone).dayOfWeek.value - 1 // 0=Mon..6=Sun
    val firstTrains = trainDao.getTrainsServingStation(from).filter { row ->
      val exc = runCatching { TrainExceptionType.valueOf(row.exceptionType) }.getOrDefault(TrainExceptionType.NONE)
      !exc.stopsTrain
    }.mapNotNull { t ->
      val halts = IndiaRailCatalog.decodeHalts(t.haltsJson, 0f)
      val fromIdx = halts.indexOfFirst { it.stationCode.equals(from, ignoreCase = true) }
      if (fromIdx < 0) return@mapNotNull null
      val originStartDow = ((todayDow - halts[fromIdx].dayOffset) % 7 + 7) % 7
      val mask = IndiaRailCatalog.runningDaysMaskForTrain(t.trainNumber)
      if ((mask and (1 shl originStartDow)) == 0) return@mapNotNull null
      t to halts
    }
    val secondTrains = trainDao.getTrainsServingStation(to).filter { row ->
      val exc = runCatching { TrainExceptionType.valueOf(row.exceptionType) }.getOrDefault(TrainExceptionType.NONE)
      !exc.stopsTrain
    }.mapNotNull { t ->
      t to IndiaRailCatalog.decodeHalts(t.haltsJson, 0f)
    }

    val secondByStop = HashMap<String, MutableList<Pair<com.railradar.android.data.local.TrainBoardRow, List<com.railradar.android.domain.model.StationHalt>>>>()
    for (pair in secondTrains) {
      val halts = pair.second
      val toIdx = halts.indexOfFirst { it.stationCode == to }
      if (toIdx <= 0) continue
      for (i in 0 until toIdx) {
        secondByStop.getOrPut(halts[i].stationCode) { mutableListOf() }.add(pair)
      }
    }

    val results = mutableListOf<MultiLegItinerary>()
    for ((firstTrain, firstHalts) in firstTrains) {
      val fromIdx = firstHalts.indexOfFirst { it.stationCode == from }
      if (fromIdx < 0) continue
      val fromDepMin = parseMinutesOfDay(firstHalts[fromIdx].scheduledDeparture) ?: continue
      val fromAbsMin = fromDepMin + (firstHalts[fromIdx].dayOffset * 1440)

      for (viaIdx in (fromIdx + 1) until firstHalts.size) {
        val viaHalt = firstHalts[viaIdx]
        val candidates = secondByStop[viaHalt.stationCode] ?: continue
        val viaArrMin = parseMinutesOfDay(viaHalt.scheduledArrival)
          ?: parseMinutesOfDay(viaHalt.scheduledDeparture)
          ?: continue
        val leg1ArrAbsMin = viaArrMin + (viaHalt.dayOffset * 1440)
        val leg1Min = (leg1ArrAbsMin - fromAbsMin).let { if (it < 0) it + 1440 else it }
        val leg1DayShift = leg1ArrAbsMin / 1440 - firstHalts[fromIdx].dayOffset

        for ((secondTrain, secondHalts) in candidates) {
          if (firstTrain.trainNumber == secondTrain.trainNumber) continue
          val viaIdx2 = secondHalts.indexOfFirst { it.stationCode == viaHalt.stationCode }
          val toIdx = secondHalts.indexOfFirst { it.stationCode == to }
          if (viaIdx2 >= 0 && toIdx > viaIdx2) {
            val leg2StartDow = ((todayDow + leg1DayShift - secondHalts[viaIdx2].dayOffset) % 7 + 7) % 7
            val leg2Mask = IndiaRailCatalog.runningDaysMaskForTrain(secondTrain.trainNumber)
            if ((leg2Mask and (1 shl leg2StartDow)) == 0) continue
            val leg2DepMin = parseMinutesOfDay(secondHalts[viaIdx2].scheduledDeparture)
              ?: parseMinutesOfDay(secondHalts[viaIdx2].scheduledArrival)
              ?: continue
            val toArrMin = parseMinutesOfDay(secondHalts[toIdx].scheduledArrival)
              ?: parseMinutesOfDay(secondHalts[toIdx].scheduledDeparture)
              ?: continue

            val layoverMin = (leg2DepMin - viaArrMin + 1440) % 1440
            if (layoverMin !in 30..360) continue

            val leg2DepAbsMin = leg2DepMin + (secondHalts[viaIdx2].dayOffset * 1440)
            val leg2ArrAbsMin = toArrMin + (secondHalts[toIdx].dayOffset * 1440)
            val leg2Min = (leg2ArrAbsMin - leg2DepAbsMin).let { if (it < 0) it + 1440 else it }

            val leg1Km = (viaHalt.distanceKm - firstHalts[fromIdx].distanceKm).coerceAtLeast(10)
            val leg2Km = (secondHalts[toIdx].distanceKm - secondHalts[viaIdx2].distanceKm).coerceAtLeast(10)
            val risk = when {
              layoverMin < 55 -> "Tight transfer (<55m)"
              layoverMin < 110 -> "Balanced buffer"
              else -> "Safe connection"
            }

            results.add(
              MultiLegItinerary(
                id = "${firstTrain.trainNumber}_${viaHalt.stationCode}_${secondTrain.trainNumber}",
                fromCode = from,
                toCode = to,
                viaCode = viaHalt.stationCode,
                firstTrainNumber = firstTrain.trainNumber,
                firstTrainName = firstTrain.trainName,
                secondTrainNumber = secondTrain.trainNumber,
                secondTrainName = secondTrain.trainName,
                layoverMinutes = layoverMin,
                totalDurationMinutes = leg1Min + layoverMin + leg2Min,
                totalDistanceKm = leg1Km + leg2Km,
                transferRiskLabel = risk,
              ),
            )
          }
        }
      }
    }

    results
      .sortedBy { it.totalDurationMinutes }
      .distinctBy { it.viaCode }
      .take(6)
  }

  override suspend fun getOvernightDestinations(
    originCode: String,
    depStartMin: Int,
    depEndMin: Int,
    arrStartMin: Int,
    arrEndMin: Int,
  ): List<OvernightDestination> = withContext(Dispatchers.IO) {
    trainRepository.ensureSeeded()
    val origin = originCode.trim().uppercase(Locale.US)
    if (origin.isBlank()) return@withContext emptyList()

    val todayIst = LocalDate.now(istZone)
    val todayDow = todayIst.dayOfWeek.value - 1 // 0=Mon..6=Sun
    val stationByCode = trainDao.getAllStations().associateBy { it.code.uppercase(Locale.US) }

    fun inWindow(minOfDay: Int, start: Int, end: Int): Boolean =
      if (start <= end) {
        minOfDay in start..end
      } else {
        minOfDay >= start || minOfDay <= end
      }

    val bestByDest = HashMap<String, OvernightDestination>()
    val rows = trainDao.getTrainsServingStation(origin)

    for (row in rows) {
      val exc = runCatching { TrainExceptionType.valueOf(row.exceptionType) }.getOrDefault(TrainExceptionType.NONE)
      if (exc.stopsTrain) continue

      val halts = IndiaRailCatalog.decodeHalts(row.haltsJson, 0f)
      val originIdx = halts.indexOfFirst { it.stationCode.equals(origin, ignoreCase = true) }
      if (originIdx < 0 || originIdx >= halts.lastIndex) continue

      val originHalt = halts[originIdx]
      val depStr = originHalt.scheduledDeparture
      val depMin = parseMinutesOfDay(depStr) ?: continue
      if (!inWindow(depMin, depStartMin, depEndMin)) continue

      // Account for wrap-around departure window (e.g., 22:00..02:00) and multi-day origin offsets.
      val isAfterMidnightLeg = depStartMin > depEndMin && depMin <= depEndMin
      val serviceDateShift = if (isAfterMidnightLeg) 1 else 0
      val originStartDow = ((todayDow + serviceDateShift - originHalt.dayOffset) % 7 + 7) % 7
      val mask = IndiaRailCatalog.runningDaysMaskForTrain(row.trainNumber)
      if ((mask and (1 shl originStartDow)) == 0) continue

      val depAbsMin = originHalt.dayOffset * 1440 + depMin
      val rakeType = runCatching { RakeType.valueOf(row.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB)

      for (i in (originIdx + 1) until halts.size) {
        val destHalt = halts[i]
        val destCode = destHalt.stationCode.uppercase(Locale.US)
        if (destCode == origin) continue
        val arrStr = destHalt.scheduledArrival.takeIf { it != "--" } ?: destHalt.scheduledDeparture
        val arrMin = parseMinutesOfDay(arrStr) ?: continue
        if (!inWindow(arrMin, arrStartMin, arrEndMin)) continue

        val rawDuration = (destHalt.dayOffset * 1440 + arrMin) - depAbsMin
        val durationMin = if (rawDuration < 0) rawDuration + 1440 else rawDuration
        // Keep genuine overnight journeys: 4 hours to 19 hours.
        if (durationMin !in 240..1140) continue

        val existing = bestByDest[destCode]
        if (existing == null || durationMin < existing.durationMinutes) {
          val st = stationByCode[destCode]
          val distKm = (destHalt.distanceKm - originHalt.distanceKm).coerceAtLeast(50)
          val dayDelta = (destHalt.dayOffset - originHalt.dayOffset).coerceAtLeast(if (arrMin < depMin) 1 else 0)
          bestByDest[destCode] = OvernightDestination(
            destinationCode = destCode,
            destinationName = st?.name ?: destHalt.stationName,
            state = st?.state.orEmpty(),
            trainNumber = row.trainNumber,
            trainName = row.trainName,
            rakeType = rakeType,
            departureTime = depStr,
            arrivalTime = arrStr,
            durationMinutes = durationMin,
            distanceKm = distKm,
            dayOffsetDelta = dayDelta,
          )
        }
      }
    }

    bestByDest.values
      .sortedWith(compareBy<OvernightDestination> { parseMinutesOfDay(it.arrivalTime) ?: 9999 }.thenBy { it.durationMinutes })
      .take(40)
  }

  override suspend fun lookupPnr(pnrNumber: String): Result<PnrRecord> = withContext(Dispatchers.IO) {
    val clean = pnrNumber.trim()
    if (!pnrRegex.matches(clean)) {
      return@withContext Result.failure(
        IllegalArgumentException("PNR must be exactly 10 numeric digits"),
      )
    }

    trainRepository.ensureSeeded()
    val prefs = preferencesRepository.observePreferences().first()
    val existing = passportDao.getPnr(clean)

    if (prefs.customApiEndpoint.isNotBlank()) {
      if (!networkMonitor.checkCurrentlyOnline()) {
        if (existing != null && !existing.isDemoSimulated) {
          return@withContext Result.success(existing.toDomain(sourceOverride = PnrLookupSource.CACHED))
        }
        return@withContext Result.failure(
          IllegalStateException("Offline: PNR provider unreachable and no cached record found"),
        )
      }

      val apiKey = if (prefs.hasCustomApiKey) preferencesRepository.getDecryptedApiKey() else ""
      val remoteResult = telemetryDataSource.fetchRemotePnr(
        apiEndpoint = prefs.customApiEndpoint,
        apiKey = apiKey,
        pnrNumber = clean,
      )
      return@withContext remoteResult.fold(
        onSuccess = { dto ->
          val passengers: List<PnrPassenger> = if (dto.passengers.isEmpty()) {
            listOf(
              PnrPassenger(
                passengerNumber = 1,
                bookingStatus = dto.bookingStatus,
                currentStatus = dto.currentStatus,
                coachCode = dto.coachCode,
                berthNumber = dto.berthNumber,
              ),
            )
          } else {
            dto.passengers.map { p ->
              PnrPassenger(
                passengerNumber = p.passengerNumber,
                bookingStatus = p.bookingStatus,
                currentStatus = p.currentStatus,
                coachCode = p.coachCode,
                berthNumber = p.berthNumber,
                berthType = p.berthType,
              )
            }
          }
          val passengersJson = IndiaRailCatalog.json.encodeToString(passengers)
          val entity = PnrRecordEntity(
            pnrNumber = clean,
            trainNumber = dto.trainNumber,
            trainName = dto.trainName,
            journeyDateLabel = dto.journeyDateLabel,
            fromCode = dto.fromCode,
            toCode = dto.toCode,
            boardingClass = dto.boardingClass,
            bookingStatus = dto.bookingStatus,
            currentStatus = dto.currentStatus,
            coachCode = dto.coachCode,
            berthNumber = dto.berthNumber,
            chartPrepared = dto.chartPrepared,
            lastCheckedMillis = System.currentTimeMillis(),
            isDemoSimulated = false,
            passengersJson = passengersJson,
            quota = dto.quota,
            boardingPoint = dto.boardingPoint,
            reservationUpto = dto.reservationUpto,
            chartStatus = dto.chartStatus,
          )
          passportDao.upsertPnr(entity)
          Result.success(entity.toDomain(sourceOverride = PnrLookupSource.LIVE_API))
        },
        onFailure = { err ->
          Result.failure(
            IllegalStateException(
              "PNR provider error: ${err.message?.ifBlank { "request failed" } ?: "request failed"}",
            ),
          )
        },
      )
    }

    // Never fabricate a fake PNR record: return a real cached non-demo record or an explicit failure.
    if (existing != null && !existing.isDemoSimulated) {
      return@withContext Result.success(existing.toDomain(sourceOverride = PnrLookupSource.CACHED))
    }
    Result.failure(
      IllegalStateException(
        "No live PNR API configured. Tap Configure API (e.g. api.railradar.in/v1 + key) or open IRCTC / indianrail.gov.in below.",
      ),
    )
  }

  override suspend fun importPnrFromText(rawText: String): Result<PnrRecord> = withContext(Dispatchers.IO) {
    val parsed = com.railradar.android.core.pnr.PnrTextParser.parseTicketText(rawText)
      ?: return@withContext Result.failure(
        IllegalArgumentException("No valid 10-digit PNR found in the pasted SMS or ticket text"),
      )

    trainRepository.ensureSeeded()
    val matchedTrain = if (parsed.trainNumber.length == 5) {
      trainDao.getTrainByNumber(parsed.trainNumber)
    } else {
      null
    }
    val passengers = listOf(
      PnrPassenger(
        passengerNumber = 1,
        bookingStatus = parsed.currentStatus,
        currentStatus = parsed.currentStatus,
        coachCode = parsed.coachCode,
        berthNumber = parsed.berthNumber,
      ),
    )
    val entity = PnrRecordEntity(
      pnrNumber = parsed.pnrNumber,
      trainNumber = parsed.trainNumber,
      trainName = matchedTrain?.trainName ?: if (parsed.trainNumber.isNotBlank()) "Train ${parsed.trainNumber}" else "Imported IRCTC Ticket",
      journeyDateLabel = parsed.journeyDateLabel,
      fromCode = parsed.fromCode.ifBlank { matchedTrain?.originCode.orEmpty() },
      toCode = parsed.toCode.ifBlank { matchedTrain?.destinationCode.orEmpty() },
      boardingClass = parsed.boardingClass,
      bookingStatus = parsed.currentStatus,
      currentStatus = parsed.currentStatus,
      coachCode = parsed.coachCode,
      berthNumber = parsed.berthNumber,
      chartPrepared = false,
      lastCheckedMillis = System.currentTimeMillis(),
      isDemoSimulated = false,
      passengersJson = IndiaRailCatalog.json.encodeToString(passengers),
      chartStatus = "Imported from SMS / portal · verify chart on IRCTC",
    )
    passportDao.upsertPnr(entity)
    Result.success(entity.toDomain(sourceOverride = PnrLookupSource.IMPORTED_SMS))
  }

  override suspend fun deletePnr(pnrNumber: String) = withContext(Dispatchers.IO) {
    passportDao.deletePnr(pnrNumber.trim())
  }

  override suspend fun getSavedPnrs(): Flow<List<PnrRecord>> {
    return passportDao.observeSavedPnrs().map { list ->
      list.filterNot { it.isDemoSimulated }.map { it.toDomain() }
    }
  }

  override suspend fun getDailyMysteryChallenge(): MysteryStationChallenge = withContext(Dispatchers.IO) {
    trainRepository.ensureSeeded()
    val todayIst = LocalDate.now(istZone)
    preferencesRepository.syncMysteryStreakForDate(todayIst)

    val dateKey = todayIst.toString()
    val pool = IndiaRailCatalog.mysteryPool
    val idx = Math.floorMod(dateKey.hashCode(), pool.size)
    val picked = pool[idx]
    val allStations = IndiaRailCatalog.stations
    val st = allStations.firstOrNull { it.code == picked.first } ?: allStations.first()
    val progress = passportDao.getMysteryProgress(dateKey)

    // Pick 3 diverse stations across the pan-India catalog (never fixed to the same 3 cities)
    val distractors = allStations
      .filter { it.code != st.code }
      .sortedBy { Math.floorMod((it.code + dateKey + st.code).hashCode(), Int.MAX_VALUE) }
      .take(3)
      .map { "${it.code} · ${it.name}" }

    val correctOption = "${st.code} · ${st.name}"
    val options = (distractors + correctOption).sortedBy { Math.floorMod((it + dateKey).hashCode(), Int.MAX_VALUE) }

    MysteryStationChallenge(
      dateKey = dateKey,
      stationCode = st.code,
      stationName = st.name,
      zone = st.zone,
      cluePrimary = picked.second,
      clueSecondary = picked.third,
      clueElevationAndTrack = "${st.zone} Zone · ${st.elevationMeters}m ASL · ${st.platformsCount} Platforms",
      options = options,
      isSolved = progress?.isSolved == true,
      attemptsUsed = progress?.attemptsUsed ?: 0,
    )
  }

  override suspend fun submitMysteryGuess(dateKey: String, guessedCode: String): MysteryStationChallenge {
    val challenge = getDailyMysteryChallenge()
    // Guard against midnight IST rollover or repeated guesses after completion/exhaustion.
    if (challenge.dateKey != dateKey || challenge.isSolved || challenge.attemptsUsed >= 4) {
      return challenge
    }
    val extractedCode = guessedCode.substringBefore(" · ").trim().uppercase(Locale.US)
    val solvedNow = extractedCode == challenge.stationCode
    val nextAttempts = challenge.attemptsUsed + 1
    withContext(Dispatchers.IO) {
      passportDao.upsertMysteryProgress(
        MysteryProgressEntity(
          dateKey = challenge.dateKey,
          stationCode = challenge.stationCode,
          isSolved = solvedNow,
          attemptsUsed = nextAttempts,
        ),
      )
      if (solvedNow) {
        preferencesRepository.recordMysterySolved(LocalDate.parse(challenge.dateKey))
      }
    }
    return challenge.copy(
      isSolved = solvedNow,
      attemptsUsed = nextAttempts,
    )
  }

  private fun PnrRecordEntity.toDomain(
    sourceOverride: PnrLookupSource? = null,
  ): PnrRecord {
    val parsedPassengers = runCatching {
      IndiaRailCatalog.json.decodeFromString<List<PnrPassenger>>(passengersJson)
    }.getOrDefault(emptyList()).ifEmpty {
      if (bookingStatus.isNotBlank() || currentStatus.isNotBlank()) {
        listOf(
          PnrPassenger(
            passengerNumber = 1,
            bookingStatus = bookingStatus,
            currentStatus = currentStatus,
            coachCode = coachCode,
            berthNumber = berthNumber,
          ),
        )
      } else {
        emptyList()
      }
    }
    return PnrRecord(
      pnrNumber = pnrNumber,
      trainNumber = trainNumber,
      trainName = trainName,
      journeyDateLabel = journeyDateLabel,
      fromCode = fromCode,
      toCode = toCode,
      boardingClass = boardingClass,
      bookingStatus = bookingStatus,
      currentStatus = currentStatus,
      coachCode = coachCode,
      berthNumber = berthNumber,
      chartPrepared = chartPrepared,
      lastCheckedMillis = lastCheckedMillis,
      isDemoSimulated = isDemoSimulated,
      source = sourceOverride ?: when {
        isDemoSimulated -> PnrLookupSource.DEMO
        chartStatus.startsWith("Imported from ") -> PnrLookupSource.IMPORTED_SMS
        else -> PnrLookupSource.CACHED
      },
      passengers = parsedPassengers,
      quota = quota,
      boardingPoint = boardingPoint,
      reservationUpto = reservationUpto,
      chartStatus = chartStatus,
    )
  }
}
