package com.railradar.android.data.local

import android.content.Context
import com.railradar.android.core.geo.Haversine
import com.railradar.android.domain.model.BerthSlot
import com.railradar.android.domain.model.CoachClass
import com.railradar.android.domain.model.CoachLayout
import com.railradar.android.domain.model.CoachPosition
import com.railradar.android.domain.model.ElectrificationType
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.StationHalt
import java.util.zip.GZIPInputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SerializedHalt(
  val stationCode: String,
  val stationName: String,
  val regionalName: String = "",
  val scheduledArrival: String,
  val scheduledDeparture: String,
  val expectedDelayMinutes: Int,
  val platformNumber: String,
  val distanceKm: Int,
  val dayOffset: Int,
  val latitude: Double,
  val longitude: Double,
)

@Serializable
data class SerializedCoach(
  val positionIndex: Int,
  val coachCode: String,
  val coachClass: String,
  val berthCount: Int,
  val occupancyLabel: String,
)

@Serializable
data class BundledStationDto(
  val code: String,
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

@Serializable
data class BundledTrainDto(
  val trainNumber: String,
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
  val waypoints: List<GeoPoint>,
  val halts: List<SerializedHalt>,
  val exceptionType: String = "NONE",
  val exceptionSummary: String = "",
  val reroutePolyline: List<GeoPoint> = emptyList(),
  val scenicHighlight: String = "",
  val maxGradientLabel: String = "",
  val isVerifiedTrack: Boolean = false,
  val runningDaysMask: Int = 127,
)

@Serializable
data class BundledLandmarkDto(
  val id: String,
  val name: String,
  val region: String,
  val corridorName: String,
  val latitude: Double,
  val longitude: Double,
  val elevationMeters: Int,
  val engineeringFact: String,
  val scenicBearing: Float,
  val replayTrack: List<GeoPoint> = emptyList(),
)

@Serializable
data class BundledMysteryDto(
  val code: String,
  val title: String,
  val clue: String,
)

@Serializable
data class BundledCatalogPayload(
  val stations: List<BundledStationDto>,
  val trains: List<BundledTrainDto>,
  val landmarks: List<BundledLandmarkDto>,
  val mysteryPool: List<BundledMysteryDto>,
)

object IndiaRailCatalog {

  val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private data class CatalogSnapshot(
    val payload: BundledCatalogPayload,
    val fromAssets: Boolean,
    val verifiedTrackNumbers: Set<String>,
    val runningDaysByTrain: Map<String, Int>,
  )

  @Volatile
  private var cachedSnapshot: CatalogSnapshot? = null

  fun loadCatalog(context: Context? = null): BundledCatalogPayload {
    val existing = cachedSnapshot
    if (existing != null && (existing.fromAssets || context == null)) {
      return existing.payload
    }
    return synchronized(this) {
      val recheck = cachedSnapshot
      if (recheck != null && (recheck.fromAssets || context == null)) {
        return@synchronized recheck.payload
      }
      val rawLoaded = if (context != null) {
        readAssetCatalog(context, "india_rail_catalog.json")
          ?: readAssetCatalog(context, "india_rail_catalog.json.gz")
      } else {
        null
      }
      if (rawLoaded != null) {
        val curated = CuratedSuburbanAndRegionalRoutes.mergeIntoCatalog(rawLoaded)
        val mergedWithOpenData = if (context != null) {
          mergeCompactOpenDataset(context, curated)
        } else {
          curated
        }
        val authentic = if (mergedWithOpenData.trains.size >= 1000) {
          mergedWithOpenData
        } else {
          addAuthenticReturnPairs(mergedWithOpenData)
        }
        val verified = authentic.trains.asSequence()
          .filter { it.isVerifiedTrack }
          .map { it.trainNumber }
          .toSet()
        val runningDays = HashMap<String, Int>(authentic.trains.size)
        authentic.trains.forEach { runningDays[it.trainNumber] = it.runningDaysMask }
        cachedSnapshot = CatalogSnapshot(
          payload = authentic,
          fromAssets = true,
          verifiedTrackNumbers = verified,
          runningDaysByTrain = runningDays,
        )
        return@synchronized authentic
      }
      if (recheck != null) return@synchronized recheck.payload
      val fallback = addAuthenticReturnPairs(CuratedSuburbanAndRegionalRoutes.mergeIntoCatalog(buildFallbackPayload()))
      val verified = fallback.trains.asSequence()
        .filter { it.isVerifiedTrack }
        .map { it.trainNumber }
        .toSet()
      val runningDays = HashMap<String, Int>(fallback.trains.size)
      fallback.trains.forEach { runningDays[it.trainNumber] = it.runningDaysMask }
      cachedSnapshot = CatalogSnapshot(
        payload = fallback,
        fromAssets = false,
        verifiedTrackNumbers = verified,
        runningDaysByTrain = runningDays,
      )
      fallback
    }
  }

  private fun addAuthenticReturnPairs(payload: BundledCatalogPayload): BundledCatalogPayload {
    if (payload.trains.isEmpty()) return payload

    val stationsByCode = payload.stations.associateBy { it.code }
    val usedNumbers = payload.trains.map { it.trainNumber }.toMutableSet()
    val result = ArrayList<BundledTrainDto>(payload.trains.size * 2)
    result.addAll(payload.trains)

    fun parseMin(hhMm: String): Int? {
      if (hhMm == "--" || !hhMm.contains(":")) return null
      val parts = hhMm.split(":")
      val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
      val m = parts.getOrNull(1)?.toIntOrNull() ?: return null
      return h.coerceIn(0, 23) * 60 + m.coerceIn(0, 59)
    }

    fun formatClock(totalMinutes: Int): String {
      val mod = ((totalMinutes % 1440) + 1440) % 1440
      return String.format(java.util.Locale.US, "%02d:%02d", mod / 60, mod % 60)
    }

    fun reverseHaltsAndWaypoints(
      base: BundledTrainDto,
      timeShiftMin: Int,
    ): Pair<List<GeoPoint>, List<SerializedHalt>> {
      val revWaypoints = base.waypoints.asReversed()
      val totalKm = base.distanceKm.coerceAtLeast(
        base.halts.lastOrNull()?.distanceKm ?: 120,
      )
      val orig = base.halts
      // Compute forward segment run durations and dwell durations from the original timetable.
      val segRunMinutes = IntArray((orig.size - 1).coerceAtLeast(0)) { i ->
        val depMin = parseMin(orig[i].scheduledDeparture) ?: parseMin(orig[i].scheduledArrival)
        val arrMin = parseMin(orig[i + 1].scheduledArrival) ?: parseMin(orig[i + 1].scheduledDeparture)
        if (depMin != null && arrMin != null) {
          val absDep = orig[i].dayOffset * 1440 + depMin
          val absArr = orig[i + 1].dayOffset * 1440 + arrMin
          val diff = absArr - absDep
          when {
            diff in 5..1440 -> diff
            diff < 0 && diff + 1440 in 5..1440 -> diff + 1440
            else -> {
              val dKm = (orig[i + 1].distanceKm - orig[i].distanceKm).coerceAtLeast(10)
              ((dKm / base.averageSpeedKmh.coerceAtLeast(35).toDouble()) * 60.0).toInt().coerceAtLeast(10)
            }
          }
        } else {
          val dKm = (orig[i + 1].distanceKm - orig[i].distanceKm).coerceAtLeast(10)
          ((dKm / base.averageSpeedKmh.coerceAtLeast(35).toDouble()) * 60.0).toInt().coerceAtLeast(10)
        }
      }
      val origDwellMinutes = IntArray(orig.size) { i ->
        if (i == 0 || i == orig.lastIndex) 0 else {
          val arrMin = parseMin(orig[i].scheduledArrival)
          val depMin = parseMin(orig[i].scheduledDeparture)
          if (arrMin != null && depMin != null) {
            ((depMin - arrMin + 1440) % 1440).coerceIn(2, 30)
          } else {
            4
          }
        }
      }
      val baseStartMin = parseMin(orig.first().scheduledDeparture) ?: 360
      var cursorAbsMin = ((baseStartMin + timeShiftMin) % 1440 + 1440) % 1440

      val revHaltsRaw = orig.asReversed()
      val revHalts = revHaltsRaw.mapIndexed { idx, h ->
        val origIdx = orig.lastIndex - idx
        val distFromNewOrigin = (totalKm - h.distanceKm).coerceAtLeast(0)
        val arrAbs: Int
        val depAbs: Int
        if (idx == 0) {
          arrAbs = cursorAbsMin
          depAbs = cursorAbsMin
        } else {
          cursorAbsMin += segRunMinutes[origIdx]
          arrAbs = cursorAbsMin
          if (idx < revHaltsRaw.lastIndex) {
            cursorAbsMin += origDwellMinutes[origIdx]
          }
          depAbs = cursorAbsMin
        }
        val dayOff = arrAbs / 1440
        h.copy(
          scheduledArrival = if (idx == 0) "--" else formatClock(arrAbs),
          scheduledDeparture = if (idx == revHaltsRaw.lastIndex) "--" else formatClock(depAbs),
          expectedDelayMinutes = 0,
          platformNumber = h.platformNumber,
          distanceKm = distFromNewOrigin,
          dayOffset = dayOff,
        )
      }
      return revWaypoints to revHalts
    }

    // Add authentic reversed Up/Down return pair only for bundled trains whose counterpart number is not already listed.
    for ((idx, base) in payload.trains.withIndex()) {
      if (base.halts.size < 2 || base.waypoints.size < 2) continue
      val baseNumInt = base.trainNumber.toIntOrNull() ?: continue
      val pairNum = if (baseNumInt % 2 == 0) baseNumInt - 1 else baseNumInt + 1
      if (!usedNumbers.add(pairNum.toString())) continue

      val (revWaypoints, revHalts) = reverseHaltsAndWaypoints(base, (idx * 35) % 720)
      val origName = stationsByCode[base.destinationCode]?.name?.substringBefore(" Junction")?.substringBefore(" Central") ?: base.destinationCode
      val destName = stationsByCode[base.originCode]?.name?.substringBefore(" Junction")?.substringBefore(" Central") ?: base.originCode
      val suffix = when {
        base.trainName.contains("Vande Bharat", ignoreCase = true) -> "Vande Bharat Express"
        base.trainName.contains("Rajdhani", ignoreCase = true) -> "Rajdhani Express"
        base.trainName.contains("Shatabdi", ignoreCase = true) -> "Shatabdi Express"
        base.trainName.contains("Duronto", ignoreCase = true) -> "Duronto Express"
        base.trainName.contains("Freight", ignoreCase = true) -> "Freight"
        base.trainName.contains("Local", ignoreCase = true) -> "Local"
        else -> "Express"
      }
      val returnName = "$origName - $destName $suffix".trim()

      result.add(
        base.copy(
          trainNumber = pairNum.toString(),
          trainName = returnName,
          originCode = base.destinationCode,
          destinationCode = base.originCode,
          initialProgressRatio = ((base.initialProgressRatio + 0.53f) % 0.94f).coerceIn(0.03f, 0.97f),
          defaultDelayMinutes = 0,
          waypoints = revWaypoints,
          halts = revHalts,
          exceptionType = "NONE",
          exceptionSummary = "",
          reroutePolyline = emptyList(),
          isVerifiedTrack = false,
        ),
      )
    }

    return payload.copy(trains = result)
  }

  private fun readAssetCatalog(context: Context, assetName: String): BundledCatalogPayload? {
    return runCatching {
      context.assets.open(assetName).use { raw ->
        val buffered = java.io.BufferedInputStream(raw)
        buffered.mark(2)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        val isGzip = (b0 == 0x1f && b1 == 0x8b)
        val stream = if (isGzip) GZIPInputStream(buffered) else buffered
        stream.bufferedReader(Charsets.UTF_8).use { reader ->
          json.decodeFromString<BundledCatalogPayload>(reader.readText())
        }
      }
    }.getOrNull()
  }

  private fun mergeCompactOpenDataset(
    context: Context,
    base: BundledCatalogPayload,
  ): BundledCatalogPayload {
    return runCatching {
      context.assets.open("ir_network_compact.json.gz").use { raw ->
        GZIPInputStream(java.io.BufferedInputStream(raw)).bufferedReader(Charsets.UTF_8).use { reader ->
          val root = org.json.JSONObject(reader.readText())
          val majorsArr = root.optJSONArray("m")
          val majorSet = HashSet<String>(majorsArr?.length() ?: 0)
          if (majorsArr != null) {
            for (i in 0 until majorsArr.length()) {
              majorSet.add(majorsArr.optString(i))
            }
          }

          val stByCode = HashMap<String, BundledStationDto>(base.stations.size + 9000)
          val mergedStations = ArrayList<BundledStationDto>(base.stations.size + 9000)
          base.stations.forEach { st ->
            val updated = if (st.code in majorSet && !st.isMajorJunction) st.copy(isMajorJunction = true) else st
            stByCode[updated.code.uppercase()] = updated
            mergedStations.add(updated)
          }

          val extraSt = root.optJSONArray("s")
          if (extraSt != null) {
            for (i in 0 until extraSt.length()) {
              val arr = extraSt.optJSONArray(i) ?: continue
              val code = arr.optString(0).trim().uppercase()
              if (code.isEmpty() || code in stByCode) continue
              val name = arr.optString(1).ifBlank { code }
              val zone = arr.optString(2).ifBlank { "IR" }
              val state = arr.optString(3)
              val lat = arr.optDouble(4, Double.NaN)
              val lon = arr.optDouble(5, Double.NaN)
              if (!lat.isFinite() || !lon.isFinite()) continue
              val isMajor = code in majorSet
              val dto = BundledStationDto(
                code = code,
                name = name,
                regionalName = "",
                zone = zone,
                state = state,
                latitude = lat,
                longitude = lon,
                platformsCount = if (isMajor) 6 else 2,
                elevationMeters = 120,
                isMajorJunction = isMajor,
              )
              stByCode[code] = dto
              mergedStations.add(dto)
            }
          }

          val rakeNames = arrayOf(
            RakeType.VANDE_BHARAT.name,
            RakeType.RAJDHANI_LHB.name,
            RakeType.SHATABDI_LHB.name,
            RakeType.EXPRESS_LHB.name,
            RakeType.EXPRESS_ICF.name,
            RakeType.FREIGHT.name,
          )
          val usedTrainNos = base.trains.map { it.trainNumber }.toHashSet()
          val mergedTrains = ArrayList<BundledTrainDto>(base.trains.size + 5200)
          mergedTrains.addAll(base.trains)

          val extraTr = root.optJSONArray("t")
          if (extraTr != null) {
            for (i in 0 until extraTr.length()) {
              val tr = extraTr.optJSONArray(i) ?: continue
              val num = tr.optString(0).trim()
              if (num.isEmpty() || !usedTrainNos.add(num)) continue
              val name = tr.optString(1).ifBlank { "Train $num" }
              val rakeIdx = tr.optInt(2, 4).coerceIn(0, rakeNames.lastIndex)
              val rakeName = rakeNames[rakeIdx]
              val isDiesel = tr.optInt(3, 0) == 1
              val distKm = tr.optInt(4, 100).coerceAtLeast(10)
              val runMask = tr.optInt(5, 127).let { if (it in 1..127) it else 127 }
              val hArr = tr.optJSONArray(6) ?: continue
              if (hArr.length() < 2) continue

              val halts = ArrayList<SerializedHalt>(hArr.length())
              for (j in 0 until hArr.length()) {
                val h = hArr.optJSONArray(j) ?: continue
                val sc = h.optString(0).uppercase()
                val st = stByCode[sc] ?: continue
                val arrS = h.optString(1).ifEmpty { "--" }
                val depS = h.optString(2).ifEmpty { "--" }
                val km = h.optInt(3, 0)
                val dayOff = h.optInt(4, 0).coerceAtLeast(0)
                halts.add(
                  SerializedHalt(
                    stationCode = st.code,
                    stationName = st.name,
                    regionalName = st.regionalName,
                    scheduledArrival = arrS,
                    scheduledDeparture = depS,
                    expectedDelayMinutes = 0,
                    platformNumber = "1",
                    distanceKm = km,
                    dayOffset = dayOff,
                    latitude = st.latitude,
                    longitude = st.longitude,
                  ),
                )
              }
              if (halts.size < 2) continue
              val orig = halts.first()
              val dest = halts.last()
              val avgSpeed = when (rakeName) {
                RakeType.VANDE_BHARAT.name -> 82
                RakeType.RAJDHANI_LHB.name -> 78
                RakeType.SHATABDI_LHB.name -> 74
                RakeType.EXPRESS_LHB.name -> 58
                RakeType.FREIGHT.name -> 38
                else -> 44
              }
              val maxSpeed = when (rakeName) {
                RakeType.VANDE_BHARAT.name -> 160
                RakeType.RAJDHANI_LHB.name -> 130
                RakeType.SHATABDI_LHB.name -> 130
                RakeType.EXPRESS_LHB.name -> 110
                RakeType.FREIGHT.name -> 75
                else -> 95
              }
              mergedTrains.add(
                BundledTrainDto(
                  trainNumber = num,
                  trainName = name,
                  rakeType = rakeName,
                  corridorId = "${orig.stationCode.lowercase()}_${dest.stationCode.lowercase()}",
                  corridorName = "${orig.stationName} – ${dest.stationName}",
                  electrification = if (isDiesel) ElectrificationType.DIESEL_BG.name else ElectrificationType.AC_25KV.name,
                  originCode = orig.stationCode,
                  destinationCode = dest.stationCode,
                  averageSpeedKmh = avgSpeed,
                  maxSpeedKmh = maxSpeed,
                  distanceKm = distKm,
                  initialProgressRatio = 0f,
                  defaultDelayMinutes = 0,
                  waypoints = halts.map { GeoPoint(it.latitude, it.longitude) },
                  halts = halts,
                  isVerifiedTrack = false,
                  runningDaysMask = runMask,
                ),
              )
            }
          }
          base.copy(stations = mergedStations, trains = mergedTrains)
        }
      }
    }.getOrElse { base }
  }

  fun runningDaysMaskForTrain(trainNumber: String): Int {
    val snap = cachedSnapshot ?: run {
      loadCatalog()
      cachedSnapshot
    }
    return snap?.runningDaysByTrain?.get(trainNumber) ?: 127
  }

  val stations: List<StationEntity>
    get() = loadCatalog().stations.map {
      StationEntity(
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

  fun isTrainVerifiedTrack(trainNumber: String): Boolean {
    val snapshot = cachedSnapshot ?: run {
      loadCatalog()
      cachedSnapshot
    }
    return snapshot != null && trainNumber in snapshot.verifiedTrackNumbers
  }

  val landmarks: List<RailwayLandmark>
    get() = loadCatalog().landmarks.map {
      RailwayLandmark(
        id = it.id,
        name = it.name,
        region = it.region,
        corridorName = it.corridorName,
        latitude = it.latitude,
        longitude = it.longitude,
        elevationMeters = it.elevationMeters,
        engineeringFact = it.engineeringFact,
        scenicBearing = it.scenicBearing,
        replayTrack = it.replayTrack,
      )
    }

  val mysteryPool: List<Triple<String, String, String>>
    get() = loadCatalog().mysteryPool.map { Triple(it.code, it.title, it.clue) }

  fun buildSeedTrains(context: Context? = null): List<TrainEntity> {
    val payload = loadCatalog(context)
    val coachesJsonCache = HashMap<RakeType, String>(RakeType.entries.size)
    return payload.trains.map { dto ->
      val rakeType = runCatching { RakeType.valueOf(dto.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB)
      val coachesJson = coachesJsonCache.getOrPut(rakeType) {
        json.encodeToString(buildDefaultCoaches(rakeType))
      }
      TrainEntity(
        trainNumber = dto.trainNumber,
        trainName = dto.trainName,
        rakeType = dto.rakeType,
        corridorId = dto.corridorId,
        corridorName = dto.corridorName,
        electrification = dto.electrification,
        originCode = dto.originCode,
        destinationCode = dto.destinationCode,
        averageSpeedKmh = dto.averageSpeedKmh,
        maxSpeedKmh = dto.maxSpeedKmh,
        distanceKm = dto.distanceKm,
        initialProgressRatio = dto.initialProgressRatio,
        defaultDelayMinutes = dto.defaultDelayMinutes,
        polylineJson = json.encodeToString(dto.waypoints),
        haltsJson = json.encodeToString(dto.halts),
        coachesJson = coachesJson,
        exceptionType = dto.exceptionType,
        exceptionSummary = dto.exceptionSummary,
        reroutePolylineJson = json.encodeToString(dto.reroutePolyline),
        scenicHighlight = dto.scenicHighlight,
        maxGradientLabel = dto.maxGradientLabel,
      )
    }
  }

  private fun buildDefaultCoaches(rakeType: RakeType): List<SerializedCoach> {
    return when (rakeType) {
      RakeType.VANDE_BHARAT -> listOf(
        SerializedCoach(0, "DTC-1", CoachClass.LOCO.name, 44, "Driving Cab + 44"),
        SerializedCoach(1, "C1", CoachClass.CC.name, 78, "78 Seats (3+2)"),
        SerializedCoach(2, "C2", CoachClass.CC.name, 78, "78 Seats (3+2)"),
        SerializedCoach(3, "C3", CoachClass.CC.name, 78, "78 Seats (3+2)"),
        SerializedCoach(4, "E1", CoachClass.EC.name, 52, "52 Rotating (2+2)"),
        SerializedCoach(5, "C4", CoachClass.CC.name, 78, "78 Seats (3+2)"),
        SerializedCoach(6, "C5", CoachClass.CC.name, 78, "78 Seats (3+2)"),
        SerializedCoach(7, "DTC-2", CoachClass.CC.name, 44, "Rear Cab + 44"),
      )
      RakeType.RAJDHANI_LHB -> listOf(
        SerializedCoach(0, "WAP-7", CoachClass.LOCO.name, 0, "6350 HP Electric"),
        SerializedCoach(1, "EOG-1", CoachClass.EOG.name, 0, "Power Car"),
        SerializedCoach(2, "H1", CoachClass.H1.name, 24, "24 Cabins/Coupes"),
        SerializedCoach(3, "A1", CoachClass.A1.name, 54, "54 Berths (2A)"),
        SerializedCoach(4, "A2", CoachClass.A1.name, 54, "54 Berths (2A)"),
        SerializedCoach(5, "B1", CoachClass.B1.name, 72, "72 Berths (3A)"),
        SerializedCoach(6, "B2", CoachClass.B1.name, 72, "72 Berths (3A)"),
        SerializedCoach(7, "B3", CoachClass.B1.name, 72, "72 Berths (3A)"),
        SerializedCoach(8, "EOG-2", CoachClass.EOG.name, 0, "Power Car"),
      )
      RakeType.SHATABDI_LHB -> listOf(
        SerializedCoach(0, "WAP-5", CoachClass.LOCO.name, 0, "High-Speed Aero"),
        SerializedCoach(1, "EOG", CoachClass.EOG.name, 0, "Power Car"),
        SerializedCoach(2, "E1", CoachClass.EC.name, 56, "56 Seats (2+2)"),
        SerializedCoach(3, "C1", CoachClass.CC.name, 78, "78 Seats (3+2)"),
        SerializedCoach(4, "C2", CoachClass.CC.name, 78, "78 Seats (3+2)"),
        SerializedCoach(5, "C3", CoachClass.CC.name, 78, "78 Seats (3+2)"),
        SerializedCoach(6, "C4", CoachClass.CC.name, 78, "78 Seats (3+2)"),
      )
      RakeType.EXPRESS_LHB, RakeType.EXPRESS_ICF -> {
        val isLhb = rakeType == RakeType.EXPRESS_LHB
        val slBerths = if (isLhb) 80 else 72
        val bBerths = if (isLhb) 72 else 64
        val aBerths = if (isLhb) 54 else 46
        listOf(
          SerializedCoach(0, "LOCO", CoachClass.LOCO.name, 0, rakeType.locoClass),
          SerializedCoach(1, "GEN", CoachClass.GEN.name, 90, "Unreserved"),
          SerializedCoach(2, "S1", CoachClass.SL.name, slBerths, "$slBerths Berths (SL)"),
          SerializedCoach(3, "S2", CoachClass.SL.name, slBerths, "$slBerths Berths (SL)"),
          SerializedCoach(4, "B1", CoachClass.B1.name, bBerths, "$bBerths Berths (3A)"),
          SerializedCoach(5, "B2", CoachClass.B1.name, bBerths, "$bBerths Berths (3A)"),
          SerializedCoach(6, "A1", CoachClass.A1.name, aBerths, "$aBerths Berths (2A)"),
          SerializedCoach(7, "SLR", CoachClass.EOG.name, 0, "Guard Brake"),
        )
      }
      RakeType.FREIGHT -> listOf(
        SerializedCoach(0, "WAG-12B", CoachClass.LOCO.name, 0, "12000 HP Twin"),
        SerializedCoach(1, "BOXN-1", CoachClass.GEN.name, 0, "64T Coal Hopper"),
        SerializedCoach(2, "BOXN-2", CoachClass.GEN.name, 0, "64T Coal Hopper"),
        SerializedCoach(3, "BCN-3", CoachClass.GEN.name, 0, "Container Stack"),
        SerializedCoach(4, "BVZI", CoachClass.EOG.name, 0, "Brake Van"),
      )
    }
  }

  fun generateCoachLayout(coachCode: String, coachClass: CoachClass, isLhb: Boolean): CoachLayout {
    val total = when (coachClass) {
      CoachClass.H1 -> 24
      CoachClass.A1 -> if (isLhb) 54 else 46
      CoachClass.B1 -> if (isLhb) 72 else 64
      CoachClass.SL -> if (isLhb) 80 else 72
      CoachClass.CC -> 78
      CoachClass.EC -> 56
      CoachClass.GEN -> 90
      CoachClass.LOCO, CoachClass.EOG -> 0
    }
    val berths = if (total == 0) {
      emptyList()
    } else {
      (1..total).map { num ->
        when (coachClass) {
          CoachClass.EC -> {
            // Executive Chair Car uses 2+2 seating
            val pos = (num - 1) % 4
            val seatType = if (pos == 0 || pos == 3) "Window" else "Aisle"
            BerthSlot(num, "Seated 2+2", seatType, (num - 1) / 4 + 1)
          }
          CoachClass.CC -> {
            // AC Chair Car uses 3+2 seating
            val pos = (num - 1) % 5
            val seatType = when (pos) {
              0, 4 -> "Window"
              2, 3 -> "Aisle"
              else -> "Middle"
            }
            BerthSlot(num, "Seated 3+2", seatType, (num - 1) / 5 + 1)
          }
          CoachClass.A1 -> {
            val mod = (num - 1) % 6
            val type = when (mod) {
              0, 2 -> "Lower"
              1, 3 -> "Upper"
              4 -> "Side Lower"
              else -> "Side Upper"
            }
            BerthSlot(num, if (type.contains("Upper")) "Upper" else "Lower", type, (num - 1) / 6 + 1)
          }
          CoachClass.H1 -> {
            val type = if (num % 2 == 1) "Lower Cabin" else "Upper Cabin"
            BerthSlot(num, if (num % 2 == 0) "Upper" else "Lower", type, (num - 1) / 4 + 1)
          }
          else -> {
            val mod = (num - 1) % 8
            val type = when (mod) {
              0, 3 -> "Lower"
              1, 4 -> "Middle"
              2, 5 -> "Upper"
              6 -> "Side Lower"
              else -> "Side Upper"
            }
            val deck = when {
              type.contains("Upper") -> "Upper"
              type.contains("Middle") -> "Middle"
              else -> "Lower"
            }
            BerthSlot(num, deck, type, (num - 1) / 8 + 1)
          }
        }
      }
    }
    return CoachLayout(
      coachCode = coachCode,
      coachClass = coachClass,
      rakeDesign = if (isLhb) "LHB Anti-Telescopic" else "ICF Integral Shell",
      totalBerths = total,
      berths = berths,
    )
  }

  fun decodePolyline(jsonStr: String): List<GeoPoint> =
    runCatching { json.decodeFromString<List<GeoPoint>>(jsonStr) }.getOrDefault(emptyList())

  fun decodeHalts(jsonStr: String, currentProgress: Float): List<StationHalt> {
    val raw = runCatching { json.decodeFromString<List<SerializedHalt>>(jsonStr) }.getOrDefault(emptyList())
    val maxDist = raw.lastOrNull()?.distanceKm?.coerceAtLeast(1) ?: 1
    return raw.map { item ->
      val ratio = item.distanceKm.toFloat() / maxDist.toFloat()
      StationHalt(
        stationCode = item.stationCode,
        stationName = item.stationName,
        scheduledArrival = item.scheduledArrival,
        scheduledDeparture = item.scheduledDeparture,
        expectedDelayMinutes = item.expectedDelayMinutes,
        platformNumber = item.platformNumber,
        distanceKm = item.distanceKm,
        dayOffset = item.dayOffset,
        latitude = item.latitude,
        longitude = item.longitude,
        isPassed = if (ratio <= 0f) currentProgress > 0f else ratio <= currentProgress,
        regionalName = item.regionalName,
      )
    }
  }

  fun decodeCoaches(jsonStr: String): List<CoachPosition> {
    val raw = runCatching { json.decodeFromString<List<SerializedCoach>>(jsonStr) }.getOrDefault(emptyList())
    return raw.map {
      val cls = runCatching { CoachClass.valueOf(it.coachClass) }.getOrDefault(CoachClass.SL)
      CoachPosition(
        positionIndex = it.positionIndex,
        coachCode = it.coachCode,
        coachClass = cls,
        berthCount = it.berthCount,
        occupancyLabel = it.occupancyLabel,
      )
    }
  }

  fun demoFallbackPnrRecord(pnr: String, trains: List<TrainEntity>): PnrRecordEntity {
    val clean = pnr.filter { it.isDigit() }.take(10)
    val seed = clean.takeLast(3).toIntOrNull() ?: 42
    val basePool = trains.ifEmpty { buildSeedTrains() }
    val pool = basePool.filter { it.rakeType != RakeType.FREIGHT.name }.ifEmpty { basePool }
    val picked = pool[seed % pool.size]
    val halts = decodeHalts(picked.haltsJson, 0f)
    val from = halts.firstOrNull()?.stationCode ?: picked.originCode
    val to = halts.lastOrNull()?.stationCode ?: picked.destinationCode
    val confirmed = seed % 4 != 0
    val isChair = picked.rakeType == RakeType.VANDE_BHARAT.name || picked.rakeType == RakeType.SHATABDI_LHB.name
    val cls = if (isChair) "CC" else "3A"
    val coach = if (isChair) "C${(seed % 4) + 1}" else "B${(seed % 3) + 1}"
    return PnrRecordEntity(
      pnrNumber = clean,
      trainNumber = picked.trainNumber,
      trainName = picked.trainName,
      journeyDateLabel = "Demo Schedule · IST",
      fromCode = from,
      toCode = to,
      boardingClass = cls,
      bookingStatus = if (confirmed) "CNF / $coach / ${(seed % 58) + 1}" else "WL 12",
      currentStatus = if (confirmed) "Demo CNF" else "Demo RAC ${(seed % 18) + 1}",
      coachCode = coach,
      berthNumber = (seed % 64) + 1,
      chartPrepared = confirmed,
      lastCheckedMillis = System.currentTimeMillis(),
      isDemoSimulated = true,
    )
  }

  // Fallback used purely when JVM unit tests instantiate without an Android Context/assets handle.
  private fun buildFallbackPayload(): BundledCatalogPayload {
    val fallbackStations = listOf(
      BundledStationDto("NDLS", "New Delhi", "नई दिल्ली", "NR", "Delhi", 28.6429, 77.2191, 16, 216, true),
      BundledStationDto("CNB", "Kanpur Central", "कानपुर सेंट्रल", "NCR", "Uttar Pradesh", 26.4539, 80.3510, 10, 126, true),
      BundledStationDto("PRYJ", "Prayagraj Junction", "प्रयागराज जं.", "NCR", "Uttar Pradesh", 25.4455, 81.8300, 10, 98, true),
      BundledStationDto("DDU", "Pt. DD Upadhyaya Junction", "पंडित दीनदयाल उपाध्याय जं.", "ECR", "Uttar Pradesh", 25.2784, 83.1200, 8, 84, true),
      BundledStationDto("GAYA", "Gaya Junction", "गया जं.", "ECR", "Bihar", 24.8037, 84.9999, 9, 114, true),
      BundledStationDto("DHN", "Dhanbad Junction", "धनबाद जं.", "ECR", "Jharkhand", 23.7905, 86.4294, 7, 232, true),
      BundledStationDto("HWH", "Howrah Junction", "हावड़ा जं.", "ER", "West Bengal", 22.5839, 88.3426, 23, 12, true),
      BundledStationDto("BSB", "Varanasi Junction", "वाराणसी जं.", "NR", "Uttar Pradesh", 25.3268, 82.9866, 9, 81, true),
      BundledStationDto("CSMT", "Chhatrapati Shivaji Maharaj Terminus", "छत्रपति शिवाजी महाराज टर्मिनस", "CR", "Maharashtra", 18.9398, 72.8355, 18, 14, true),
      BundledStationDto("MMCT", "Mumbai Central", "मुंबई सेंट्रल", "WR", "Maharashtra", 18.9712, 72.8195, 9, 11, true),
      BundledStationDto("AGC", "Agra Cantt", "आगरा कैंट", "NCR", "Uttar Pradesh", 27.1578, 77.9901, 6, 169, true),
      BundledStationDto("GWL", "Gwalior Junction", "ग्वालियर जं.", "NCR", "Madhya Pradesh", 26.2144, 78.1828, 4, 211, true),
      BundledStationDto("VGLJ", "Virangana Lakshmibai Jhansi", "वीरांगना लक्ष्मीबाई झांसी", "NCR", "Uttar Pradesh", 25.4448, 78.5540, 8, 285, true),
      BundledStationDto("BPL", "Bhopal Junction", "भोपाल जं.", "WCR", "Madhya Pradesh", 23.2683, 77.4126, 6, 523, true),
      BundledStationDto("RKMP", "Rani Kamalapati", "रानी कमलापति", "WCR", "Madhya Pradesh", 23.2201, 77.4383, 5, 515, true),
      BundledStationDto("SBC", "KSR Bengaluru City", "केएसआर बेंगलुरु सिटी", "SWR", "Karnataka", 12.9781, 77.5696, 10, 920, true),
      BundledStationDto("MAS", "MGR Chennai Central", "एमजीआर चेन्नई सेंट्रल", "SR", "Tamil Nadu", 13.0827, 80.2750, 12, 6, true),
      BundledStationDto("GHY", "Guwahati", "गुवाहाटी", "NFR", "Assam", 26.1818, 91.7510, 7, 56, true),
      BundledStationDto("TVC", "Thiruvananthapuram Central", "तिरुवनंतपुरम सेंट्रल", "SR", "Kerala", 8.4869, 76.9525, 5, 10, true),
      BundledStationDto("PNBE", "Patna Junction", "पटना जं.", "ECR", "Bihar", 25.6031, 85.1376, 10, 53, true),
    )
    val byCode = fallbackStations.associateBy { it.code }
    fun buildTrain(
      number: String,
      name: String,
      rake: RakeType,
      corridorId: String,
      corridorName: String,
      avg: Int,
      max: Int,
      codes: List<String>,
      times: List<Pair<String, String>>,
    ): BundledTrainDto {
      var cum = 0
      val halts = codes.mapIndexed { idx, c ->
        val st = byCode.getValue(c)
        if (idx > 0) {
          val p = byCode.getValue(codes[idx - 1])
          cum += (Haversine.distanceMeters(p.latitude, p.longitude, st.latitude, st.longitude) / 1000.0 * 1.16).toInt().coerceAtLeast(10)
        }
        SerializedHalt(
          stationCode = c,
          stationName = st.name,
          regionalName = st.regionalName,
          scheduledArrival = times[idx].first,
          scheduledDeparture = times[idx].second,
          expectedDelayMinutes = 0,
          platformNumber = ((idx % st.platformsCount) + 1).toString(),
          distanceKm = cum,
          dayOffset = 0,
          latitude = st.latitude,
          longitude = st.longitude,
        )
      }
      return BundledTrainDto(
        trainNumber = number,
        trainName = name,
        rakeType = rake.name,
        corridorId = corridorId,
        corridorName = corridorName,
        electrification = ElectrificationType.AC_25KV.name,
        originCode = codes.first(),
        destinationCode = codes.last(),
        averageSpeedKmh = avg,
        maxSpeedKmh = max,
        distanceKm = cum,
        initialProgressRatio = 0.42f,
        defaultDelayMinutes = 0,
        waypoints = codes.map { c -> GeoPoint(byCode.getValue(c).latitude, byCode.getValue(c).longitude) },
        halts = halts,
      )
    }

    val fallbackTrains = listOf(
      buildTrain("22436", "New Delhi - Varanasi Vande Bharat", RakeType.VANDE_BHARAT, "ndls_bsb", "Gangetic Trunk", 96, 160,
        listOf("NDLS", "CNB", "PRYJ", "BSB"), listOf("--" to "06:00", "10:08" to "10:12", "12:08" to "12:12", "14:00" to "--")),
      buildTrain("12302", "Howrah Rajdhani Express (Via Gaya)", RakeType.RAJDHANI_LHB, "ndls_hwh", "Grand Chord Spine", 88, 130,
        listOf("NDLS", "CNB", "PRYJ", "DDU", "GAYA", "DHN", "HWH"),
        listOf("--" to "16:50", "21:32" to "21:37", "23:41" to "23:43", "01:38" to "01:48", "03:55" to "03:58", "06:30" to "06:35", "09:55" to "--")),
      buildTrain("12002", "New Delhi - Rani Kamalapati Shatabdi", RakeType.SHATABDI_LHB, "ndls_rkmp", "Central Spine", 89, 150,
        listOf("NDLS", "AGC", "GWL", "VGLJ", "BPL", "RKMP"),
        listOf("--" to "06:00", "07:50" to "07:55", "09:16" to "09:20", "10:35" to "10:40", "14:00" to "14:05", "14:25" to "--")),
    )
    return BundledCatalogPayload(
      stations = fallbackStations,
      trains = fallbackTrains,
      landmarks = listOf(
        BundledLandmarkDto("chenab_bridge", "Chenab Rail Arch Bridge", "Reasi, J&K", "USBRL", 33.1514, 74.8830, 359, "World's highest railway steel arch bridge.", 32f),
      ),
      mysteryPool = listOf(
        BundledMysteryDto("HWH", "Eastern Gateway", "23-platform eastern terminus on the Hooghly River."),
        BundledMysteryDto("NDLS", "Capital Hub", "Central junction linking Rajdhani & Vande Bharat spines."),
        BundledMysteryDto("GHY", "Northeast Rail Hub", "Gateway south of the Brahmaputra."),
        BundledMysteryDto("TVC", "Malabar Terminus", "Southernmost capital terminus on Kerala's coast."),
      ),
    )
  }
}
