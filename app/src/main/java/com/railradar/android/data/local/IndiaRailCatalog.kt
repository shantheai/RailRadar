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

  @Volatile
  private var cachedPayload: BundledCatalogPayload? = null

  @Volatile
  private var cachedFromAssets: Boolean = false

  @Volatile
  private var cachedVerifiedTrackNumbers: Set<String> = emptySet()

  fun loadCatalog(context: Context? = null): BundledCatalogPayload {
    val existing = cachedPayload
    if (existing != null && (cachedFromAssets || context == null)) {
      return existing
    }
    val rawLoaded = if (context != null) {
      readAssetCatalog(context, "india_rail_catalog.json")
        ?: readAssetCatalog(context, "india_rail_catalog.json.gz")
    } else {
      null
    }
    if (rawLoaded != null) {
      val expanded = expandPanIndiaFleet(rawLoaded, targetTrainCount = 3480)
      cachedFromAssets = true
      cachedVerifiedTrackNumbers = expanded.trains.asSequence().filter { it.isVerifiedTrack }.map { it.trainNumber }.toSet()
      cachedPayload = expanded
      return expanded
    }
    return existing ?: expandPanIndiaFleet(buildFallbackPayload(), targetTrainCount = 3480).also {
      cachedVerifiedTrackNumbers = it.trains.asSequence().filter { dto -> dto.isVerifiedTrack }.map { dto -> dto.trainNumber }.toSet()
      cachedPayload = it
    }
  }

  private fun expandPanIndiaFleet(
    payload: BundledCatalogPayload,
    targetTrainCount: Int,
  ): BundledCatalogPayload {
    if (payload.trains.size >= targetTrainCount || payload.trains.isEmpty()) {
      return payload
    }

    val stationsByCode = payload.stations.associateBy { it.code }
    val usedNumbers = payload.trains.map { it.trainNumber }.toMutableSet()
    val expanded = ArrayList<BundledTrainDto>(targetTrainCount + 64)
    expanded.addAll(payload.trains)

    fun nextUniqueNumber(preferredPrefix: Int, seed: Int): String {
      var band = preferredPrefix.coerceIn(10, 97)
      var candidate = (band * 1000) + ((seed * 37 + 11) % 900) + 100
      var tries = 0
      while (!usedNumbers.add(candidate.toString())) {
        candidate += 1
        tries += 1
        if (tries >= 990) {
          band = 10 + ((band - 9) % 88)
          candidate = band * 1000 + 1
          tries = 0
        } else if (candidate >= (band + 1) * 1000) {
          candidate = band * 1000 + 1
        }
      }
      return candidate.toString()
    }

    fun shiftClock(hhMm: String, offsetMinutes: Int): String {
      if (hhMm == "--" || !hhMm.contains(":")) return hhMm
      val parts = hhMm.split(":")
      val h = parts.getOrNull(0)?.toIntOrNull() ?: return hhMm
      val m = parts.getOrNull(1)?.toIntOrNull() ?: return hhMm
      val total = ((h * 60 + m + offsetMinutes) % 1440 + 1440) % 1440
      return String.format(java.util.Locale.US, "%02d:%02d", total / 60, total % 60)
    }

    fun reverseHaltsAndWaypoints(
      base: BundledTrainDto,
      timeShiftMin: Int,
      delayMin: Int,
    ): Pair<List<GeoPoint>, List<SerializedHalt>> {
      val revWaypoints = base.waypoints.asReversed()
      val totalKm = base.distanceKm.coerceAtLeast(
        base.halts.lastOrNull()?.distanceKm ?: 120,
      )
      val revHaltsRaw = base.halts.asReversed()
      val revHalts = revHaltsRaw.mapIndexed { idx, h ->
        val distFromNewOrigin = (totalKm - h.distanceKm).coerceAtLeast(0)
        val arr = if (idx == 0) "--" else shiftClock(h.scheduledDeparture, timeShiftMin + idx * 45)
        val dep = if (idx == revHaltsRaw.lastIndex) "--" else shiftClock(h.scheduledArrival, timeShiftMin + idx * 45 + 4)
        h.copy(
          scheduledArrival = if (arr == "--" && idx > 0) shiftClock("08:00", timeShiftMin + idx * 55) else arr,
          scheduledDeparture = if (dep == "--" && idx < revHaltsRaw.lastIndex) shiftClock("08:05", timeShiftMin + idx * 55) else dep,
          expectedDelayMinutes = delayMin,
          platformNumber = ((idx + delayMin + 1) % 8 + 1).toString(),
          distanceKm = distFromNewOrigin,
          dayOffset = distFromNewOrigin / 900,
        )
      }
      return revWaypoints to revHalts
    }

    // 1. Add natural return (Up/Down) pair for every bundled corridor train
    for ((idx, base) in payload.trains.withIndex()) {
      if (expanded.size >= targetTrainCount) break
      if (base.halts.size < 2 || base.waypoints.size < 2) continue

      val baseNumInt = base.trainNumber.toIntOrNull()
      val pairNum = if (baseNumInt != null) {
        val candidate = if (baseNumInt % 2 == 0) baseNumInt - 1 else baseNumInt + 1
        if (usedNumbers.add(candidate.toString())) candidate.toString()
        else nextUniqueNumber((baseNumInt / 1000).coerceIn(11, 29), idx + 7)
      } else {
        nextUniqueNumber(12, idx + 19)
      }

      val delayMin = if (idx % 9 == 0) ((idx % 4) + 1) * 6 else 0
      val (revWaypoints, revHalts) = reverseHaltsAndWaypoints(base, (idx * 35) % 720, delayMin)
      val origName = stationsByCode[base.destinationCode]?.name?.substringBefore(" Junction")?.substringBefore(" Central") ?: base.destinationCode
      val destName = stationsByCode[base.originCode]?.name?.substringBefore(" Junction")?.substringBefore(" Central") ?: base.originCode
      val serviceTitle = base.trainName.substringAfter(" - ", base.trainName)
      val returnName = if (serviceTitle != base.trainName && !serviceTitle.contains("Express", ignoreCase = true)) {
        "$origName - $destName Express"
      } else {
        "$origName - $destName ${serviceTitle.substringAfterLast(" ", "Express")}".trim()
      }

      expanded.add(
        base.copy(
          trainNumber = pairNum,
          trainName = returnName,
          originCode = base.destinationCode,
          destinationCode = base.originCode,
          initialProgressRatio = ((base.initialProgressRatio + 0.53f) % 0.94f).coerceIn(0.03f, 0.97f),
          defaultDelayMinutes = delayMin,
          waypoints = revWaypoints,
          halts = revHalts,
          reroutePolyline = base.reroutePolyline.asReversed(),
        ),
      )
    }

    // 2. Synthesize pan-India staggered trunk, regional Intercity, Superfast, MEMU, and DFC Freight runs
    val serviceTiers = listOf(
      Triple(RakeType.EXPRESS_LHB, "Superfast Express", 12),
      Triple(RakeType.EXPRESS_ICF, "Mail Express", 15),
      Triple(RakeType.EXPRESS_LHB, "Jan Shatabdi", 12),
      Triple(RakeType.VANDE_BHARAT, "Vande Bharat", 22),
      Triple(RakeType.EXPRESS_ICF, "MEMU Passenger", 65),
      Triple(RakeType.RAJDHANI_LHB, "Sampark Kranti", 12),
      Triple(RakeType.SHATABDI_LHB, "Tejas Intercity", 20),
      Triple(RakeType.FREIGHT, "DFC Container Freight", 91),
      Triple(RakeType.EXPRESS_LHB, "Humsafar Express", 22),
      Triple(RakeType.EXPRESS_ICF, "Antyodaya Express", 19),
    )

    val baseList = payload.trains.filter { it.halts.size >= 2 && it.waypoints.size >= 2 }
    var slot = 0
    while (expanded.size < targetTrainCount && baseList.isNotEmpty()) {
      val template = baseList[slot % baseList.size]
      val tier = serviceTiers[(slot / baseList.size + slot) % serviceTiers.size]
      val reverseDir = (slot % 2 == 1)
      val (rakeType, classLabel, prefixBand) = tier

      // Alternate between full corridor runs and regional sub-corridor legs so intermediate corridors stay dense
      val useSubLeg = template.halts.size >= 4 && (slot % 3 != 0)
      val rawHalts = if (reverseDir) template.halts.asReversed() else template.halts
      val subHaltsBase = if (useSubLeg) {
        val span = (rawHalts.size / 2).coerceAtLeast(2)
        val start = (slot % (rawHalts.size - span + 1)).coerceAtLeast(0)
        rawHalts.subList(start, (start + span).coerceAtMost(rawHalts.size))
      } else {
        rawHalts
      }

      val timeShift = ((slot * 47) % 1380)
      val delayMin = when {
        slot % 14 == 0 -> ((slot % 5) + 1) * 7
        slot % 7 == 0 -> 4
        else -> 0
      }

      val legOrigin = subHaltsBase.first()
      val legDest = subHaltsBase.last()
      val baseOriginKm = legOrigin.distanceKm

      val legHalts = subHaltsBase.mapIndexed { idx, h ->
        val relKm = kotlin.math.abs(h.distanceKm - baseOriginKm)
        val arr = if (idx == 0) "--" else shiftClock(h.scheduledArrival.takeIf { it != "--" } ?: "07:20", timeShift)
        val dep = if (idx == subHaltsBase.lastIndex) "--" else shiftClock(h.scheduledDeparture.takeIf { it != "--" } ?: "07:25", timeShift)
        h.copy(
          scheduledArrival = arr,
          scheduledDeparture = dep,
          expectedDelayMinutes = delayMin,
          platformNumber = ((idx + slot) % 10 + 1).toString(),
          distanceKm = relKm,
          dayOffset = relKm / 900,
        )
      }

      val legWaypoints = if (useSubLeg) {
        legHalts.map { GeoPoint(it.latitude, it.longitude) }
      } else if (reverseDir) {
        template.waypoints.asReversed()
      } else {
        template.waypoints
      }

      val trainNo = nextUniqueNumber(prefixBand, slot + 101)
      val origCity = legOrigin.stationName.substringBefore(" Junction").substringBefore(" Central").substringBefore(" Terminus")
      val destCity = legDest.stationName.substringBefore(" Junction").substringBefore(" Central").substringBefore(" Terminus")
      val avgSpeed = when (rakeType) {
        RakeType.VANDE_BHARAT -> 94
        RakeType.RAJDHANI_LHB -> 86
        RakeType.SHATABDI_LHB -> 84
        RakeType.FREIGHT -> 54
        RakeType.EXPRESS_ICF -> 58
        RakeType.EXPRESS_LHB -> 72
      }
      val maxSpeed = when (rakeType) {
        RakeType.VANDE_BHARAT -> 160
        RakeType.RAJDHANI_LHB, RakeType.SHATABDI_LHB -> 130
        RakeType.FREIGHT -> 85
        RakeType.EXPRESS_ICF -> 110
        RakeType.EXPRESS_LHB -> 130
      }

      val spreadProgressRaw = (((slot * 0.6180339887f) + template.initialProgressRatio) % 0.94f + 0.03f)
        .coerceIn(0.03f, 0.97f)

      val legDistKm = legHalts.lastOrNull()?.distanceKm?.coerceAtLeast(45) ?: template.distanceKm
      val excType = when {
        slot % 19 == 4 -> "NOT_RUNNING"
        slot % 79 == 13 -> "CANCELLED"
        slot % 73 == 0 && template.reroutePolyline.size >= 2 -> "DIVERTED"
        else -> "NONE"
      }
      val excSummary = when (excType) {
        "NOT_RUNNING" -> when (slot % 3) {
          0 -> "Scheduled off-day · Next departure tomorrow ${legHalts.firstOrNull()?.scheduledDeparture ?: "06:15"}"
          1 -> "Stabled at ${legOrigin.stationCode} coaching yard · Turnaround maintenance"
          else -> "Trip terminated at ${legDest.stationCode} · Chart awaiting next cycle"
        }
        "CANCELLED" -> "Service cancelled today · Engineering mega-block corridor advisory"
        "DIVERTED" -> "Track maintenance block · Running via chord diversion"
        else -> ""
      }
      val spreadProgress = if (excType == "NOT_RUNNING" || excType == "CANCELLED") {
        if (slot % 3 == 2) 1.0f else 0.0f
      } else {
        spreadProgressRaw
      }

      expanded.add(
        BundledTrainDto(
          trainNumber = trainNo,
          trainName = "$origCity - $destCity $classLabel",
          rakeType = rakeType.name,
          corridorId = template.corridorId,
          corridorName = template.corridorName,
          electrification = template.electrification,
          originCode = legOrigin.stationCode,
          destinationCode = legDest.stationCode,
          averageSpeedKmh = avgSpeed,
          maxSpeedKmh = maxSpeed,
          distanceKm = legDistKm,
          initialProgressRatio = spreadProgress,
          defaultDelayMinutes = if (excType == "NOT_RUNNING" || excType == "CANCELLED") 0 else delayMin,
          waypoints = legWaypoints,
          halts = legHalts,
          exceptionType = excType,
          exceptionSummary = excSummary,
          reroutePolyline = if (excType == "DIVERTED") template.reroutePolyline else emptyList(),
          scenicHighlight = template.scenicHighlight,
          maxGradientLabel = template.maxGradientLabel,
        ),
      )
      slot++

      // Every 4th slot, also add a direct regional connector between bundled stations so all 171 hubs have dense live traffic
      if (expanded.size < targetTrainCount && slot % 4 == 0 && payload.stations.size >= 4) {
        val stA = payload.stations[(slot * 7) % payload.stations.size]
        val stB = payload.stations[(slot * 7 + 3 + (slot % 9)) % payload.stations.size]
        if (stA.code != stB.code) {
          val rawKm = (Haversine.distanceMeters(stA.latitude, stA.longitude, stB.latitude, stB.longitude) / 1000.0 * 1.15)
            .toInt()
            .coerceIn(60, 1400)
          val regNo = nextUniqueNumber(50 + (slot % 45), slot + 503)
          val regRake = if (slot % 5 == 0) RakeType.VANDE_BHARAT else if (slot % 3 == 0) RakeType.EXPRESS_ICF else RakeType.EXPRESS_LHB
          val depTime = shiftClock("05:15", (slot * 23) % 1200)
          val arrTime = shiftClock(depTime, (rawKm * 60 / 68).coerceIn(45, 960))
          val cityA = stA.name.substringBefore(" Junction").substringBefore(" Central")
          val cityB = stB.name.substringBefore(" Junction").substringBefore(" Central")
          val suffix = when (regRake) {
            RakeType.VANDE_BHARAT -> "Vande Bharat"
            RakeType.EXPRESS_ICF -> "MEMU Express"
            else -> "Intercity Exp"
          }
          val regStopped = (slot % 20 == 0)
          expanded.add(
            BundledTrainDto(
              trainNumber = regNo,
              trainName = "$cityA - $cityB $suffix",
              rakeType = regRake.name,
              corridorId = "${stA.zone.lowercase()}_${stB.zone.lowercase()}",
              corridorName = "${stA.zone} - ${stB.zone} Regional Link",
              electrification = ElectrificationType.AC_25KV.name,
              originCode = stA.code,
              destinationCode = stB.code,
              averageSpeedKmh = if (regRake == RakeType.VANDE_BHARAT) 92 else 66,
              maxSpeedKmh = if (regRake == RakeType.VANDE_BHARAT) 160 else 110,
              distanceKm = rawKm,
              initialProgressRatio = if (regStopped) 0.0f else (((slot * 0.381966f) + 0.17f) % 0.92f + 0.04f).coerceIn(0.04f, 0.96f),
              defaultDelayMinutes = if (regStopped) 0 else if (slot % 12 == 0) 8 else 0,
              waypoints = buildCurvedConnectorArc(
                start = GeoPoint(stA.latitude, stA.longitude),
                end = GeoPoint(stB.latitude, stB.longitude),
                curvature = if (slot % 2 == 0) 0.08 else -0.08,
                segments = 8,
              ),
              halts = listOf(
                SerializedHalt(stA.code, stA.name, stA.regionalName, "--", depTime, 0, "1", 0, 0, stA.latitude, stA.longitude),
                SerializedHalt(stB.code, stB.name, stB.regionalName, arrTime, "--", 0, "2", rawKm, rawKm / 900, stB.latitude, stB.longitude),
              ),
              exceptionType = if (regStopped) "NOT_RUNNING" else "NONE",
              exceptionSummary = if (regStopped) "Scheduled off-day · Departs ${stA.code} at $depTime next operational day" else "",
            ),
          )
        }
      }
    }

    val curvedExpanded = expanded.mapIndexed { idx, dto ->
      if (dto.waypoints.size == 2 && dto.distanceKm > 50) {
        dto.copy(
          waypoints = buildCurvedConnectorArc(
            start = dto.waypoints[0],
            end = dto.waypoints[1],
            curvature = if (idx % 2 == 0) 0.08 else -0.08,
            segments = 8,
          ),
        )
      } else {
        dto
      }
    }

    return payload.copy(trains = curvedExpanded)
  }

  private fun buildCurvedConnectorArc(
    start: GeoPoint,
    end: GeoPoint,
    curvature: Double,
    segments: Int,
  ): List<GeoPoint> {
    val dLat = end.latitude - start.latitude
    val dLon = end.longitude - start.longitude
    val ctrlLat = (start.latitude + end.latitude) / 2.0 + (-dLon * curvature)
    val ctrlLon = (start.longitude + end.longitude) / 2.0 + (dLat * curvature)
    return (0..segments).map { i ->
      val t = i.toDouble() / segments
      val oneMinus = 1.0 - t
      GeoPoint(
        latitude = oneMinus * oneMinus * start.latitude + 2 * oneMinus * t * ctrlLat + t * t * end.latitude,
        longitude = oneMinus * oneMinus * start.longitude + 2 * oneMinus * t * ctrlLon + t * t * end.longitude,
      )
    }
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
    if (cachedPayload == null) loadCatalog()
    return trainNumber in cachedVerifiedTrackNumbers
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
        isPassed = ratio <= currentProgress,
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
    val pool = trains.ifEmpty { buildSeedTrains() }
    val picked = pool[seed % pool.size]
    val halts = decodeHalts(picked.haltsJson, 0f)
    val from = halts.firstOrNull()?.stationCode ?: picked.originCode
    val to = halts.lastOrNull()?.stationCode ?: picked.destinationCode
    val confirmed = seed % 4 != 0
    return PnrRecordEntity(
      pnrNumber = clean,
      trainNumber = picked.trainNumber,
      trainName = picked.trainName,
      journeyDateLabel = "Demo Schedule · IST",
      fromCode = from,
      toCode = to,
      boardingClass = if (picked.rakeType == RakeType.VANDE_BHARAT.name) "CC" else "3A",
      bookingStatus = if (confirmed) "CNF / B${(seed % 3) + 1} / ${(seed % 58) + 1}" else "WL 12",
      currentStatus = if (confirmed) "Demo CNF" else "Demo RAC ${(seed % 18) + 1}",
      coachCode = if (picked.rakeType == RakeType.VANDE_BHARAT.name) "C${(seed % 4) + 1}" else "B${(seed % 3) + 1}",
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
