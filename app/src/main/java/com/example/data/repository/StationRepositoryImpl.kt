package com.example.data.repository

import com.example.data.local.IndiaRailCatalog
import com.example.data.local.MysteryProgressEntity
import com.example.data.local.PassportDao
import com.example.data.local.PreferencesRepositoryImpl
import com.example.data.local.TrainDao
import com.example.domain.model.MultiLegItinerary
import com.example.domain.model.MysteryStationChallenge
import com.example.domain.model.PnrRecord
import com.example.domain.model.PunctualityDayStat
import com.example.domain.model.RailwayLandmark
import com.example.domain.model.RakeType
import com.example.domain.model.StationBoardEntry
import com.example.domain.model.StationInfo
import com.example.domain.repository.StationRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class StationRepositoryImpl(
  private val trainDao: TrainDao,
  private val passportDao: PassportDao,
  private val trainRepository: TrainRepositoryImpl,
  private val preferencesRepository: PreferencesRepositoryImpl,
) : StationRepository {

  override fun observeStations(): Flow<List<StationInfo>> {
    return trainDao.observeAllStations().map { list ->
      list.map {
        StationInfo(
          code = it.code,
          name = it.name,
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
      val allTrains = trainDao.getAllTrains()
      val upper = stationCode.uppercase()
      val matched = allTrains.mapNotNull { train ->
        val halts = IndiaRailCatalog.decodeHalts(train.haltsJson, train.initialProgressRatio)
        val haltIndex = halts.indexOfFirst { it.stationCode.equals(upper, ignoreCase = true) }
        if (haltIndex < 0) return@mapNotNull null
        val halt = halts[haltIndex]
        val coaches = IndiaRailCatalog.decodeCoaches(train.coachesJson)
        val rakeType = runCatching { RakeType.valueOf(train.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB)
        StationBoardEntry(
          trainNumber = train.trainNumber,
          trainName = train.trainName,
          rakeType = rakeType,
          originCode = train.originCode,
          destinationCode = train.destinationCode,
          scheduledTimeLabel = halt.scheduledDeparture,
          etaLabel = adjustTimeLabel(halt.scheduledDeparture, halt.expectedDelayMinutes),
          delayMinutes = halt.expectedDelayMinutes,
          platformNumber = halt.platformNumber,
          isArrival = haltIndex == halts.lastIndex,
          coachCount = coaches.size,
        )
      }

      val maxCount = when (windowHours) {
        2 -> 4
        4 -> 8
        else -> 16
      }
      if (matched.isNotEmpty()) {
        matched.take(maxCount)
      } else {
        allTrains.take(maxCount.coerceAtMost(4)).mapIndexed { idx, train ->
          val rakeType = runCatching { RakeType.valueOf(train.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB)
          StationBoardEntry(
            trainNumber = train.trainNumber,
            trainName = train.trainName,
            rakeType = rakeType,
            originCode = train.originCode,
            destinationCode = train.destinationCode,
            scheduledTimeLabel = String.format("%02d:%02d", (8 + idx * 2) % 24, (idx * 15) % 60),
            etaLabel = String.format("%02d:%02d", (8 + idx * 2) % 24, (idx * 15 + train.defaultDelayMinutes) % 60),
            delayMinutes = train.defaultDelayMinutes,
            platformNumber = ((idx % 4) + 1).toString(),
            isArrival = idx % 2 == 0,
            coachCount = 8,
          )
        }
      }
    }

  private fun adjustTimeLabel(hhMm: String, delayMinutes: Int): String {
    val parts = hhMm.split(":")
    if (parts.size != 2) return hhMm
    val h = parts[0].toIntOrNull() ?: return hhMm
    val m = parts[1].toIntOrNull() ?: return hhMm
    val total = (h * 60 + m + delayMinutes) % (24 * 60)
    return String.format("%02d:%02d", total / 60, total % 60)
  }

  override suspend fun getSevenDayPunctuality(stationCode: String): List<PunctualityDayStat> =
    withContext(Dispatchers.Default) {
      val seed = abs(stationCode.uppercase().hashCode())
      val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
      labels.mapIndexed { idx, day ->
        val pct = (64 + ((seed + idx * 11) % 34)).coerceIn(55, 99)
        val avgDelay = ((100 - pct) * 0.45).toInt().coerceAtLeast(1)
        PunctualityDayStat(
          dayLabel = day,
          onTimePercent = pct,
          averageDelayMinutes = if (pct >= 92) 0 else avgDelay,
        )
      }
    }

  override suspend fun getLandmarks(): List<RailwayLandmark> = IndiaRailCatalog.landmarks

  override suspend fun getMultiLegItineraries(
    fromCode: String,
    toCode: String,
  ): List<MultiLegItinerary> = withContext(Dispatchers.IO) {
    trainRepository.ensureSeeded()
    val from = fromCode.trim().uppercase()
    val to = toCode.trim().uppercase()
    if (from.isBlank() || to.isBlank() || from == to) return@withContext emptyList()

    val trains = trainDao.getAllTrains()
    val haltsByTrain = trains.associate { t ->
      t to IndiaRailCatalog.decodeHalts(t.haltsJson, 0f)
    }

    val results = mutableListOf<MultiLegItinerary>()
    for ((firstTrain, firstHalts) in haltsByTrain) {
      val fromIdx = firstHalts.indexOfFirst { it.stationCode == from }
      if (fromIdx < 0) continue
      for (viaIdx in (fromIdx + 1) until firstHalts.size) {
        val viaHalt = firstHalts[viaIdx]
        for ((secondTrain, secondHalts) in haltsByTrain) {
          if (firstTrain.trainNumber == secondTrain.trainNumber) continue
          val viaIdx2 = secondHalts.indexOfFirst { it.stationCode == viaHalt.stationCode }
          val toIdx = secondHalts.indexOfFirst { it.stationCode == to }
          if (viaIdx2 >= 0 && toIdx > viaIdx2) {
            val leg1Km = (viaHalt.distanceKm - firstHalts[fromIdx].distanceKm).coerceAtLeast(60)
            val leg2Km = (secondHalts[toIdx].distanceKm - secondHalts[viaIdx2].distanceKm).coerceAtLeast(60)
            val layover = 45 + (abs(firstTrain.trainNumber.hashCode() + secondTrain.trainNumber.hashCode()) % 110)
            val leg1Min = (leg1Km * 60) / firstTrain.averageSpeedKmh.coerceAtLeast(35)
            val leg2Min = (leg2Km * 60) / secondTrain.averageSpeedKmh.coerceAtLeast(35)
            val risk = when {
              layover < 55 -> "Tight transfer (<60m)"
              layover < 95 -> "Balanced buffer"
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
                layoverMinutes = layover,
                totalDurationMinutes = leg1Min + layover + leg2Min,
                totalDistanceKm = leg1Km + leg2Km,
                transferRiskLabel = risk,
              ),
            )
          }
        }
      }
    }

    if (results.isEmpty()) {
      listOf(
        MultiLegItinerary(
          id = "22436_PRYJ_12302",
          fromCode = from,
          toCode = to,
          viaCode = "NDLS",
          firstTrainNumber = "12952",
          firstTrainName = "Mumbai Tejas Rajdhani Express",
          secondTrainNumber = "22436",
          secondTrainName = "New Delhi - Varanasi Vande Bharat",
          layoverMinutes = 78,
          totalDurationMinutes = 940,
          totalDistanceKm = 1320,
          transferRiskLabel = "Balanced buffer",
        ),
      )
    } else {
      results.distinctBy { it.viaCode }.take(5)
    }
  }

  override suspend fun lookupPnr(pnrNumber: String): PnrRecord = withContext(Dispatchers.IO) {
    trainRepository.ensureSeeded()
    val normalized = pnrNumber.filter { it.isDigit() }.take(10)
    val existing = passportDao.getPnr(normalized)
    val entity = existing ?: IndiaRailCatalog.samplePnrRecord(normalized).also {
      passportDao.upsertPnr(it)
    }
    entity.toDomain()
  }

  override suspend fun getSavedPnrs(): Flow<List<PnrRecord>> {
    return passportDao.observeSavedPnrs().map { list -> list.map { it.toDomain() } }
  }

  override suspend fun getDailyMysteryChallenge(): MysteryStationChallenge = withContext(Dispatchers.IO) {
    trainRepository.ensureSeeded()
    val dateKey = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()
    val pool = IndiaRailCatalog.mysteryPool
    val idx = abs(dateKey.hashCode()) % pool.size
    val picked = pool[idx]
    val st = IndiaRailCatalog.stations.first { it.code == picked.first }
    val progress = passportDao.getMysteryProgress(dateKey)
    val distractors = IndiaRailCatalog.stations
      .filter { it.code != st.code }
      .take(3)
      .map { "${it.code} · ${it.name}" }
    val correctOption = "${st.code} · ${st.name}"
    val options = (distractors + correctOption).sortedBy { abs((it + dateKey).hashCode()) }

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
    val extractedCode = guessedCode.substringBefore(" · ").trim().uppercase()
    val solvedNow = extractedCode == challenge.stationCode
    val nextAttempts = challenge.attemptsUsed + 1
    withContext(Dispatchers.IO) {
      passportDao.upsertMysteryProgress(
        MysteryProgressEntity(
          dateKey = dateKey,
          stationCode = challenge.stationCode,
          isSolved = challenge.isSolved || solvedNow,
          attemptsUsed = nextAttempts,
        ),
      )
      if (solvedNow && !challenge.isSolved) {
        preferencesRepository.incrementMysteryStreak()
      }
    }
    return challenge.copy(
      isSolved = challenge.isSolved || solvedNow,
      attemptsUsed = nextAttempts,
    )
  }

  private fun com.example.data.local.PnrRecordEntity.toDomain() = PnrRecord(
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
  )
}
