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
  val expectedDelayMinutes: Int = 0,
  val platformNumber: String = "1",
  val distanceKm: Int,
  val dayOffset: Int = 0,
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

  private val compactJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
  }

  private const val EMPTY_JSON_ARRAY = "[]"

  @Volatile
  internal var lastCompactLoadError: String? = null
    private set

  private fun logWarn(message: String, error: Throwable? = null) {
    runCatching {
      if (error != null) {
        android.util.Log.w("IndiaRailCatalog", message, error)
      } else {
        android.util.Log.w("IndiaRailCatalog", message)
      }
    }.onFailure {
      System.err.println("IndiaRailCatalog WARN: $message${error?.let { " (${it.message})" }.orEmpty()}")
    }
  }

  private data class CatalogSnapshot(
    val fromAssets: Boolean,
    val hasCompactDataset: Boolean,
    val verifiedTrackNumbers: Set<String>,
    val runningDaysByTrain: Map<String, Int>,
    val stationEntities: List<StationEntity>,
    val landmarks: List<RailwayLandmark>,
    val mysteryPool: List<Triple<String, String, String>>,
  )

  private fun mapStations(dtos: List<BundledStationDto>): List<StationEntity> = dtos.map {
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

  private fun mapLandmarks(dtos: List<BundledLandmarkDto>): List<RailwayLandmark> = dtos.map {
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

  private fun mapMysteryPool(dtos: List<BundledMysteryDto>): List<Triple<String, String, String>> =
    dtos.map { Triple(it.code, it.title, it.clue) }

  private fun buildSnapshot(
    fromAssets: Boolean,
    hasCompact: Boolean,
    stations: List<BundledStationDto>,
    verified: Set<String>,
    runningDays: Map<String, Int>,
    landmarks: List<BundledLandmarkDto>,
    mysteryPool: List<BundledMysteryDto>,
  ): CatalogSnapshot = CatalogSnapshot(
    fromAssets = fromAssets,
    hasCompactDataset = hasCompact,
    verifiedTrackNumbers = verified,
    runningDaysByTrain = runningDays,
    stationEntities = mapStations(stations),
    landmarks = mapLandmarks(landmarks),
    mysteryPool = mapMysteryPool(mysteryPool),
  )

  @Volatile
  private var cachedSnapshot: CatalogSnapshot? = null

  @Volatile
  private var cachedFallbackPayload: BundledCatalogPayload? = null

  private fun getOrBuildFallbackPayload(): BundledCatalogPayload {
    cachedFallbackPayload?.let { return it }
    return synchronized(this) {
      cachedFallbackPayload?.let { return@synchronized it }
      val fallback = addAuthenticReturnPairs(
        CuratedSuburbanAndRegionalRoutes.mergeIntoCatalog(buildFallbackPayload()),
      )
      cachedFallbackPayload = fallback
      if (cachedSnapshot == null) {
        val verified = fallback.trains.asSequence()
          .filter { it.isVerifiedTrack }
          .map { it.trainNumber }
          .toSet()
        val runningDays = HashMap<String, Int>(fallback.trains.size)
        fallback.trains.forEach { runningDays[it.trainNumber] = it.runningDaysMask }
        cachedSnapshot = buildSnapshot(
          fromAssets = false,
          hasCompact = false,
          stations = fallback.stations,
          verified = verified,
          runningDays = runningDays,
          landmarks = fallback.landmarks,
          mysteryPool = fallback.mysteryPool,
        )
      }
      fallback
    }
  }

  private fun initFallbackSnapshot(): CatalogSnapshot {
    getOrBuildFallbackPayload()
    return cachedSnapshot ?: synchronized(this) {
      cachedSnapshot ?: run {
        val fallback = getOrBuildFallbackPayload()
        val verified = fallback.trains.asSequence()
          .filter { it.isVerifiedTrack }
          .map { it.trainNumber }
          .toSet()
        val runningDays = HashMap<String, Int>(fallback.trains.size)
        fallback.trains.forEach { runningDays[it.trainNumber] = it.runningDaysMask }
        buildSnapshot(
          fromAssets = false,
          hasCompact = false,
          stations = fallback.stations,
          verified = verified,
          runningDays = runningDays,
          landmarks = fallback.landmarks,
          mysteryPool = fallback.mysteryPool,
        ).also { cachedSnapshot = it }
      }
    }
  }

  fun loadCatalog(context: Context? = null): BundledCatalogPayload {
    val assetContext = context?.applicationContext ?: context ?: return getOrBuildFallbackPayload()
    val trains = ArrayList<BundledTrainDto>(5200)
    val meta = streamCatalogFromAssets(assetContext) { dto ->
      trains.add(dto)
    } ?: return getOrBuildFallbackPayload()
    return BundledCatalogPayload(
      stations = meta.stations,
      trains = trains,
      landmarks = meta.landmarks,
      mysteryPool = meta.mysteryPool,
    )
  }

  private data class LoadedCatalogMeta(
    val stations: List<BundledStationDto>,
    val landmarks: List<BundledLandmarkDto>,
    val mysteryPool: List<BundledMysteryDto>,
  )

  private fun streamCatalogFromAssets(
    assetContext: Context,
    onTrain: (BundledTrainDto) -> Unit,
  ): LoadedCatalogMeta? {
    return synchronized(this) {
      val rawLoaded = readAssetCatalog(assetContext, "india_rail_catalog.json")
        ?: readAssetCatalog(assetContext, "india_rail_catalog.json.gz")
        ?: return@synchronized null

      val curated = CuratedSuburbanAndRegionalRoutes.mergeIntoCatalog(rawLoaded)
      val usedTrainNos = HashSet<String>(curated.trains.size + 5200)
      val verified = HashSet<String>(curated.trains.size)
      val runningDays = HashMap<String, Int>(curated.trains.size + 5200)

      curated.trains.forEach { dto ->
        usedTrainNos.add(dto.trainNumber)
        if (dto.isVerifiedTrack) verified.add(dto.trainNumber)
        runningDays[dto.trainNumber] = dto.runningDaysMask
        onTrain(dto)
      }

      val (mergedStations, compactAdded) = streamCompactOpenDataset(
        context = assetContext,
        baseStations = curated.stations,
        usedTrainNos = usedTrainNos,
      ) { compactTrain ->
        if (compactTrain.isVerifiedTrack) verified.add(compactTrain.trainNumber)
        runningDays[compactTrain.trainNumber] = compactTrain.runningDaysMask
        onTrain(compactTrain)
      }

      val totalBeforePairs = curated.trains.size + compactAdded
      val hasCompact = totalBeforePairs >= 1000
      if (!hasCompact) {
        val withPairs = addAuthenticReturnPairs(curated.copy(stations = mergedStations))
        for (i in curated.trains.size until withPairs.trains.size) {
          val pair = withPairs.trains[i]
          if (usedTrainNos.add(pair.trainNumber)) {
            if (pair.isVerifiedTrack) verified.add(pair.trainNumber)
            runningDays[pair.trainNumber] = pair.runningDaysMask
            onTrain(pair)
          }
        }
      }

      cachedSnapshot = buildSnapshot(
        fromAssets = true,
        hasCompact = hasCompact,
        stations = mergedStations,
        verified = verified,
        runningDays = runningDays,
        landmarks = curated.landmarks,
        mysteryPool = curated.mysteryPool,
      )

      LoadedCatalogMeta(
        stations = mergedStations,
        landmarks = curated.landmarks,
        mysteryPool = curated.mysteryPool,
      )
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

  internal fun openMaybeGzippedStream(raw: java.io.InputStream): java.io.InputStream {
    val buffered = java.io.BufferedInputStream(raw)
    buffered.mark(2)
    val b0 = buffered.read()
    val b1 = buffered.read()
    buffered.reset()
    val isGzip = (b0 == 0x1F && b1 == 0x8B)
    return if (isGzip) GZIPInputStream(buffered) else buffered
  }

  private fun readAssetCatalog(context: Context, assetName: String): BundledCatalogPayload? {
    return try {
      context.assets.open(assetName).use { raw ->
        openMaybeGzippedStream(raw).bufferedReader(Charsets.UTF_8).use { reader ->
          json.decodeFromString<BundledCatalogPayload>(reader.readText())
        }
      }
    } catch (_: java.io.FileNotFoundException) {
      null
    } catch (err: Exception) {
      logWarn("Failed to load bundled catalog asset '$assetName'", err)
      null
    }
  }

  private fun nextStringOrEmpty(reader: android.util.JsonReader): String {
    return if (reader.peek() == android.util.JsonToken.NULL) {
      reader.nextNull()
      ""
    } else {
      reader.nextString()
    }
  }

  private fun nextIntOrDefault(reader: android.util.JsonReader, default: Int): Int {
    return if (reader.peek() == android.util.JsonToken.NULL) {
      reader.nextNull()
      default
    } else {
      reader.nextInt()
    }
  }

  private fun nextDoubleOrNaN(reader: android.util.JsonReader): Double {
    return if (reader.peek() == android.util.JsonToken.NULL) {
      reader.nextNull()
      Double.NaN
    } else {
      reader.nextDouble()
    }
  }

  private data class RawCompactHalt(
    val stationCode: String,
    val arrival: String,
    val departure: String,
    val distanceKm: Int,
    val dayOffset: Int,
  )

  private data class RawCompactTrain(
    val number: String,
    val name: String,
    val rakeIdx: Int,
    val isDiesel: Boolean,
    val distanceKm: Int,
    val runMask: Int,
    val halts: List<RawCompactHalt>,
  )

  private fun emitCompactTrain(
    raw: RawCompactTrain,
    stByCode: Map<String, BundledStationDto>,
    usedTrainNos: MutableSet<String>,
    rakeNames: Array<String>,
    onTrain: (BundledTrainDto) -> Unit,
  ): Boolean {
    if (raw.number.isEmpty() || raw.halts.size < 2 || !usedTrainNos.add(raw.number)) return false
    val rakeName = rakeNames[raw.rakeIdx.coerceIn(0, rakeNames.lastIndex)]
    val halts = ArrayList<SerializedHalt>(raw.halts.size)
    for (h in raw.halts) {
      val st = stByCode[h.stationCode] ?: continue
      halts.add(
        SerializedHalt(
          stationCode = st.code,
          stationName = st.name,
          regionalName = st.regionalName,
          scheduledArrival = h.arrival.ifEmpty { "--" },
          scheduledDeparture = h.departure.ifEmpty { "--" },
          expectedDelayMinutes = 0,
          platformNumber = "1",
          distanceKm = h.distanceKm,
          dayOffset = h.dayOffset.coerceAtLeast(0),
          latitude = st.latitude,
          longitude = st.longitude,
        ),
      )
    }
    if (halts.size < 2) return false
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
    val runMask = if (raw.runMask in 1..127) raw.runMask else 127
    onTrain(
      BundledTrainDto(
        trainNumber = raw.number,
        trainName = raw.name.ifBlank { "Train ${raw.number}" },
        rakeType = rakeName,
        corridorId = "${orig.stationCode.lowercase(java.util.Locale.US)}_${dest.stationCode.lowercase(java.util.Locale.US)}",
        corridorName = "${orig.stationName} – ${dest.stationName}",
        electrification = if (raw.isDiesel) ElectrificationType.DIESEL_BG.name else ElectrificationType.AC_25KV.name,
        originCode = orig.stationCode,
        destinationCode = dest.stationCode,
        averageSpeedKmh = avgSpeed,
        maxSpeedKmh = maxSpeed,
        distanceKm = raw.distanceKm.coerceAtLeast(10),
        initialProgressRatio = 0f,
        defaultDelayMinutes = 0,
        waypoints = halts.map { GeoPoint(it.latitude, it.longitude) },
        halts = halts,
        isVerifiedTrack = false,
        runningDaysMask = runMask,
      ),
    )
    return true
  }

  private fun readRawCompactTrain(reader: android.util.JsonReader): RawCompactTrain? {
    reader.beginArray()
    if (!reader.hasNext()) {
      reader.endArray()
      return null
    }
    val num = nextStringOrEmpty(reader).trim()
    val name = if (reader.hasNext()) nextStringOrEmpty(reader) else ""
    val rakeIdx = if (reader.hasNext()) nextIntOrDefault(reader, 4) else 4
    val isDiesel = if (reader.hasNext()) nextIntOrDefault(reader, 0) == 1 else false
    val distKm = if (reader.hasNext()) nextIntOrDefault(reader, 100) else 100
    val runMask = if (reader.hasNext()) nextIntOrDefault(reader, 127) else 127
    val halts = ArrayList<RawCompactHalt>(16)
    if (reader.hasNext() && reader.peek() == android.util.JsonToken.BEGIN_ARRAY) {
      reader.beginArray()
      while (reader.hasNext()) {
        if (reader.peek() != android.util.JsonToken.BEGIN_ARRAY) {
          reader.skipValue()
          continue
        }
        reader.beginArray()
        val sc = if (reader.hasNext()) nextStringOrEmpty(reader).uppercase(java.util.Locale.US) else ""
        val arrS = if (reader.hasNext()) nextStringOrEmpty(reader) else ""
        val depS = if (reader.hasNext()) nextStringOrEmpty(reader) else ""
        val km = if (reader.hasNext()) nextIntOrDefault(reader, 0) else 0
        val dayOff = if (reader.hasNext()) nextIntOrDefault(reader, 0) else 0
        while (reader.hasNext()) reader.skipValue()
        reader.endArray()
        if (sc.isNotEmpty()) {
          halts.add(RawCompactHalt(sc, arrS, depS, km, dayOff))
        }
      }
      reader.endArray()
    }
    while (reader.hasNext()) reader.skipValue()
    reader.endArray()
    return RawCompactTrain(num, name, rakeIdx, isDiesel, distKm, runMask, halts)
  }

  private fun streamCompactOpenDataset(
    context: Context,
    baseStations: List<BundledStationDto>,
    usedTrainNos: MutableSet<String>,
    onTrain: (BundledTrainDto) -> Unit,
  ): Pair<List<BundledStationDto>, Int> {
    val candidates = listOf("ir_network_compact.json", "ir_network_compact.json.gz")
    var foundAssetName: String? = null
    var openedStream: java.io.InputStream? = null
    for (candidate in candidates) {
      try {
        openedStream = context.assets.open(candidate)
        foundAssetName = candidate
        break
      } catch (_: java.io.FileNotFoundException) {
        // AAPT2 strips .gz during APK packaging; Robolectric/source assets may keep .gz.
      } catch (err: Exception) {
        val msg = "Failed to open compact open dataset '$candidate': ${err.message}"
        logWarn(msg, err)
        lastCompactLoadError = msg
        throw IllegalStateException(msg, err)
      }
    }
    val rawStream = openedStream
    if (rawStream == null || foundAssetName == null) {
      val msg = "Compact open dataset not found in assets (tried ${candidates.joinToString()})"
      logWarn(msg)
      lastCompactLoadError = msg
      return baseStations to 0
    }

    val rakeNames = arrayOf(
      RakeType.VANDE_BHARAT.name,
      RakeType.RAJDHANI_LHB.name,
      RakeType.SHATABDI_LHB.name,
      RakeType.EXPRESS_LHB.name,
      RakeType.EXPRESS_ICF.name,
      RakeType.FREIGHT.name,
    )

    return try {
      rawStream.use { raw ->
        android.util.JsonReader(openMaybeGzippedStream(raw).bufferedReader(Charsets.UTF_8)).use { reader ->
          val baseCodes = HashSet<String>(baseStations.size * 2)
          val stByCode = HashMap<String, BundledStationDto>(baseStations.size + 9000)
          val mergedStations = ArrayList<BundledStationDto>(baseStations.size + 9000)
          baseStations.forEach { st ->
            val codeUpper = st.code.uppercase(java.util.Locale.US)
            baseCodes.add(codeUpper)
            stByCode[codeUpper] = st
            mergedStations.add(st)
          }
          val majorSet = HashSet<String>(2400)
          var seenStations = false
          var deferredTrains: ArrayList<RawCompactTrain>? = null
          var addedTrains = 0

          reader.beginObject()
          while (reader.hasNext()) {
            when (reader.nextName()) {
              "s" -> {
                seenStations = true
                reader.beginArray()
                while (reader.hasNext()) {
                  if (reader.peek() != android.util.JsonToken.BEGIN_ARRAY) {
                    reader.skipValue()
                    continue
                  }
                  reader.beginArray()
                  val code = if (reader.hasNext()) nextStringOrEmpty(reader).trim().uppercase(java.util.Locale.US) else ""
                  val name = if (reader.hasNext()) nextStringOrEmpty(reader) else ""
                  val zone = if (reader.hasNext()) nextStringOrEmpty(reader) else ""
                  val state = if (reader.hasNext()) nextStringOrEmpty(reader) else ""
                  val lat = if (reader.hasNext()) nextDoubleOrNaN(reader) else Double.NaN
                  val lon = if (reader.hasNext()) nextDoubleOrNaN(reader) else Double.NaN
                  while (reader.hasNext()) reader.skipValue()
                  reader.endArray()
                  if (code.isEmpty() || code in stByCode || !lat.isFinite() || !lon.isFinite()) continue
                  val isMajor = code in majorSet
                  val dto = BundledStationDto(
                    code = code,
                    name = name.ifBlank { code },
                    regionalName = "",
                    zone = zone.ifBlank { "IR" },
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
                reader.endArray()
              }
              "m" -> {
                reader.beginArray()
                while (reader.hasNext()) {
                  val code = nextStringOrEmpty(reader).uppercase(java.util.Locale.US)
                  if (code.isNotEmpty()) majorSet.add(code)
                }
                reader.endArray()
                for (idx in mergedStations.indices) {
                  val st = mergedStations[idx]
                  val codeUpper = st.code.uppercase(java.util.Locale.US)
                  if (codeUpper in majorSet && !st.isMajorJunction) {
                    val updated = st.copy(
                      isMajorJunction = true,
                      platformsCount = if (codeUpper in baseCodes) st.platformsCount else 6,
                    )
                    mergedStations[idx] = updated
                    stByCode[codeUpper] = updated
                  }
                }
              }
              "t" -> {
                reader.beginArray()
                while (reader.hasNext()) {
                  if (reader.peek() != android.util.JsonToken.BEGIN_ARRAY) {
                    reader.skipValue()
                    continue
                  }
                  val rawTrain = readRawCompactTrain(reader) ?: continue
                  if (seenStations) {
                    if (emitCompactTrain(rawTrain, stByCode, usedTrainNos, rakeNames, onTrain)) {
                      addedTrains++
                    }
                  } else {
                    val bucket = deferredTrains ?: ArrayList<RawCompactTrain>(5000).also { deferredTrains = it }
                    bucket.add(rawTrain)
                  }
                }
                reader.endArray()
              }
              else -> reader.skipValue()
            }
          }
          reader.endObject()

          if (deferredTrains != null) {
            for (rawTrain in deferredTrains) {
              if (emitCompactTrain(rawTrain, stByCode, usedTrainNos, rakeNames, onTrain)) {
                addedTrains++
              }
            }
          }
          lastCompactLoadError = null
          mergedStations to addedTrains
        }
      }
    } catch (err: Exception) {
      val msg = "Failed to load compact open dataset '$foundAssetName': ${err.message}"
      logWarn(msg, err)
      lastCompactLoadError = msg
      throw IllegalStateException(msg, err)
    }
  }

  private fun currentSnapshot(): CatalogSnapshot = cachedSnapshot ?: initFallbackSnapshot()

  fun runningDaysMaskForTrain(trainNumber: String): Int =
    currentSnapshot().runningDaysByTrain[trainNumber] ?: 127

  val stations: List<StationEntity>
    get() = currentSnapshot().stationEntities

  fun isTrainVerifiedTrack(trainNumber: String): Boolean =
    trainNumber in currentSnapshot().verifiedTrackNumbers

  val landmarks: List<RailwayLandmark>
    get() = currentSnapshot().landmarks

  val mysteryPool: List<Triple<String, String, String>>
    get() = currentSnapshot().mysteryPool

  private fun toTrainEntity(
    dto: BundledTrainDto,
    coachesJsonCache: MutableMap<RakeType, String>,
  ): TrainEntity {
    val rakeType = runCatching { RakeType.valueOf(dto.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB)
    val coachesJson = coachesJsonCache.getOrPut(rakeType) {
      compactJson.encodeToString(buildDefaultCoaches(rakeType))
    }
    return TrainEntity(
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
      polylineJson = compactJson.encodeToString(dto.waypoints),
      haltsJson = compactJson.encodeToString(dto.halts),
      coachesJson = coachesJson,
      exceptionType = dto.exceptionType,
      exceptionSummary = dto.exceptionSummary,
      reroutePolylineJson = if (dto.reroutePolyline.isEmpty()) {
        EMPTY_JSON_ARRAY
      } else {
        compactJson.encodeToString(dto.reroutePolyline)
      },
      scenicHighlight = dto.scenicHighlight,
      maxGradientLabel = dto.maxGradientLabel,
    )
  }

  fun buildSeedTrains(context: Context? = null): List<TrainEntity> {
    val coachesJsonCache = HashMap<RakeType, String>(RakeType.entries.size)
    val assetContext = context?.applicationContext ?: context
    if (assetContext == null) {
      return getOrBuildFallbackPayload().trains.map { toTrainEntity(it, coachesJsonCache) }
    }
    val entities = ArrayList<TrainEntity>(5200)
    val loaded = streamCatalogFromAssets(assetContext) { dto ->
      entities.add(toTrainEntity(dto, coachesJsonCache))
    }
    if (loaded == null) {
      return getOrBuildFallbackPayload().trains.map { toTrainEntity(it, coachesJsonCache) }
    }
    return entities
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
