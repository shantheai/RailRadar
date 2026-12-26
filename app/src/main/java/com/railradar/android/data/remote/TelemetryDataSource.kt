package com.railradar.android.data.remote

import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.geo.TrackInterpolator
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.data.local.TrainEntity
import com.railradar.android.domain.model.DataSourceMode
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.domain.repository.SyncOutcome
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

import com.railradar.android.domain.model.TelemetryFreshness
import com.railradar.android.domain.model.TelemetrySource

@Serializable
data class RemoteTrainTelemetryDto(
  val trainNumber: String,
  val trainName: String,
  val rakeType: String = "EXPRESS_LHB",
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  val bearingDegrees: Float? = null,
  val speedKmh: Int? = null,
  val delayMinutes: Int = 0,
  val nextStationCode: String = "",
  val nextStationEtaMillis: Long = 0L,
  val platformNumber: String? = null,
  val routeProgressRatio: Float = -1f,
  val exceptionType: String = "NONE",
  val exceptionSummary: String = "",
  val providerId: String = "",
  val observedAtMillis: Long = 0L,
  val lastUpdatedMillis: Long = 0L,
)

@Serializable
data class RemotePnrPassengerDto(
  val passengerNumber: Int = 1,
  val bookingStatus: String = "",
  val currentStatus: String = "",
  val coachCode: String = "",
  val berthNumber: Int = 0,
  val berthType: String = "",
)

@Serializable
data class RemotePnrDto(
  val pnrNumber: String,
  val trainNumber: String,
  val trainName: String,
  val journeyDateLabel: String,
  val fromCode: String,
  val toCode: String,
  val boardingClass: String,
  val bookingStatus: String,
  val currentStatus: String,
  val coachCode: String = "",
  val berthNumber: Int = 0,
  val chartPrepared: Boolean = false,
  val passengers: List<RemotePnrPassengerDto> = emptyList(),
  val quota: String = "",
  val boardingPoint: String = "",
  val reservationUpto: String = "",
  val chartStatus: String = "",
)

interface TelemetryDataSource {
  val lastError: StateFlow<String?>

  fun streamTelemetry(
    trains: List<TrainEntity>,
    frameIntervalMillis: Long,
    apiEndpoint: String,
    apiKey: String,
    isOnline: Boolean,
    isOnlineFlow: StateFlow<Boolean>? = null,
    frameIntervalFlow: StateFlow<Long>? = null,
  ): Flow<Pair<DataSourceMode, List<LiveTrainTelemetry>>>

  suspend fun fetchSyncSnapshot(
    apiEndpoint: String,
    apiKey: String,
  ): SyncOutcome

  suspend fun fetchRemotePnr(
    apiEndpoint: String,
    apiKey: String,
    pnrNumber: String,
  ): Result<RemotePnrDto>

  fun close()
}

class KtorAndSimulatedTelemetryDataSource : TelemetryDataSource {

  private val jsonConfig = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }

  private val httpClient = HttpClient(OkHttp) {
    engine {
      config {
        connectTimeout(6, TimeUnit.SECONDS)
        readTimeout(8, TimeUnit.SECONDS)
        callTimeout(12, TimeUnit.SECONDS)
        followRedirects(false)
        followSslRedirects(false)
      }
    }
    install(ContentNegotiation) {
      json(jsonConfig)
    }
  }

  private val _lastError = MutableStateFlow<String?>(null)
  override val lastError: StateFlow<String?> = _lastError

  private val eTagsByEndpoint = ConcurrentHashMap<String, String>()

  private data class CachedCorridor(
    val train: TrainEntity,
    val rakeType: RakeType,
    val exceptionType: TrainExceptionType,
    val polyline: List<GeoPoint>,
    val reroutePolyline: List<GeoPoint>,
    val cumulativeMeters: DoubleArray,
    val rerouteCumulativeMeters: DoubleArray,
    val totalMeters: Double,
    val haltCodes: List<String>,
    val haltDistancesMeters: List<Double>,
    val runningDaysMask: Int,
    val haltArrAbsMin: IntArray,
    val haltDepAbsMin: IntArray,
    val haltRatios: FloatArray,
    val firstDepMinOfDay: Int,
    val totalDurationMin: Int,
    val hasScheduleTimes: Boolean,
    val isInitiallyTerminated: Boolean,
  )

  internal data class IstSchedulePosition(
    val progressRatio: Float,
    val speedKmh: Int,
    val isHalted: Boolean,
    val isRunning: Boolean,
    val nextHaltIdx: Int,
    val etaMillis: Long,
  )

  internal data class CachedRealObservation(
    val dto: RemoteTrainTelemetryDto,
    val observedAtMillis: Long,
    val receivedAtMillis: Long,
    val providerId: String,
    val snappedRatio: Float,
  )

  private fun isValidHttpsUrl(url: String): Boolean {
    if (url.isBlank()) return false
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
  }

  private fun parseClockMin(hhMm: String): Int? {
    if (hhMm.isBlank() || hhMm == "--" || !hhMm.contains(':')) return null
    val colon = hhMm.indexOf(':')
    val h = hhMm.substring(0, colon).trim().toIntOrNull() ?: return null
    val m = hhMm.substring(colon + 1).take(2).trim().toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
  }

  override fun streamTelemetry(
    trains: List<TrainEntity>,
    frameIntervalMillis: Long,
    apiEndpoint: String,
    apiKey: String,
    isOnline: Boolean,
    isOnlineFlow: StateFlow<Boolean>?,
    frameIntervalFlow: StateFlow<Long>?,
  ): Flow<Pair<DataSourceMode, List<LiveTrainTelemetry>>> = flow {
    val stationsByCode = IndiaRailCatalog.stations.associateBy { it.code }
    val polyCache = HashMap<String, Pair<List<GeoPoint>, DoubleArray>>()
    val corridors = trains.map { entity ->
      val (poly, cum) = polyCache.getOrPut(entity.polylineJson) {
        val p = IndiaRailCatalog.decodePolyline(entity.polylineJson)
        p to Haversine.cumulativeDistances(p)
      }
      val (reroutePoly, rerouteCum) = if (entity.reroutePolylineJson.length <= 2) {
        emptyList<GeoPoint>() to DoubleArray(0)
      } else {
        polyCache.getOrPut(entity.reroutePolylineJson) {
          val rp = IndiaRailCatalog.decodePolyline(entity.reroutePolylineJson)
          val rc = if (rp.size >= 2) Haversine.cumulativeDistances(rp) else DoubleArray(0)
          rp to rc
        }
      }
      val halts = IndiaRailCatalog.decodeHalts(entity.haltsJson, entity.initialProgressRatio)
      val totalMeters = cum.lastOrNull()?.coerceAtLeast(1000.0) ?: 1000.0
      val maxKm = halts.lastOrNull()?.distanceKm?.coerceAtLeast(1) ?: 1
      val exceptionType = runCatching { TrainExceptionType.valueOf(entity.exceptionType) }
        .getOrDefault(TrainExceptionType.NONE)
      val haltArrAbs = IntArray(halts.size) { -1 }
      val haltDepAbs = IntArray(halts.size) { -1 }
      val haltRatios = FloatArray(halts.size)
      var prevAbs = -1
      halts.forEachIndexed { idx, h ->
        haltRatios[idx] = (h.distanceKm.toFloat() / maxKm.toFloat()).coerceIn(0f, 1f)
        val arrBase = parseClockMin(h.scheduledArrival)?.let { h.dayOffset * 1440 + it }
        val rawDepBase = parseClockMin(h.scheduledDeparture)?.let { h.dayOffset * 1440 + it }
        val depBase = if (arrBase != null && rawDepBase != null && rawDepBase < arrBase) rawDepBase + 1440 else rawDepBase
        var arrAdj = arrBase
        var depAdj = depBase
        if (prevAbs >= 0) {
          if (arrAdj != null && arrAdj < prevAbs) arrAdj += 1440
          if (depAdj != null && depAdj < (arrAdj ?: prevAbs)) depAdj += 1440
        }
        haltArrAbs[idx] = arrAdj ?: depAdj ?: -1
        haltDepAbs[idx] = depAdj ?: arrAdj ?: -1
        val last = haltDepAbs[idx].takeIf { it >= 0 } ?: haltArrAbs[idx]
        if (last >= 0) prevAbs = last
      }
      // Linearly interpolate missing intermediate halt timestamps from distance ratios between known anchors (M-03).
      interpolateMissingHaltTimes(haltArrAbs, haltDepAbs, haltRatios)
      val firstDep = if (halts.size >= 2) haltDepAbs[0] else -1
      val lastArr = if (halts.size >= 2) haltArrAbs[halts.lastIndex] else -1
      val totalDur = if (firstDep >= 0 && lastArr > firstDep) lastArr - firstDep else 0
      val hasSchedule = halts.size >= 2 && firstDep in 0..1439 && totalDur in 10..5760
      CachedCorridor(
        train = entity,
        rakeType = runCatching { RakeType.valueOf(entity.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB),
        exceptionType = exceptionType,
        polyline = poly,
        reroutePolyline = reroutePoly,
        cumulativeMeters = cum,
        rerouteCumulativeMeters = rerouteCum,
        totalMeters = totalMeters,
        haltCodes = halts.map { it.stationCode },
        haltDistancesMeters = halts.map { (it.distanceKm.toDouble() / maxKm.toDouble()) * totalMeters },
        runningDaysMask = IndiaRailCatalog.runningDaysMaskForTrain(entity.trainNumber),
        haltArrAbsMin = haltArrAbs,
        haltDepAbsMin = haltDepAbs,
        haltRatios = haltRatios,
        firstDepMinOfDay = firstDep,
        totalDurationMin = totalDur,
        hasScheduleTimes = hasSchedule,
        isInitiallyTerminated = entity.initialProgressRatio >= 0.999f,
      )
    }

    val progressByTrain = corridors.associate { it.train.trainNumber to it.train.initialProgressRatio }.toMutableMap()
    val lastRealByTrain = HashMap<String, CachedRealObservation>()
    var lastTickElapsed = android.os.SystemClock.elapsedRealtime()
    var lastApiPollElapsed = -DEFAULT_POLL_INTERVAL_MS
    var activeMode = if (isOnlineFlow?.value ?: isOnline) {
      DataSourceMode.SIMULATOR_ACTIVE
    } else {
      DataSourceMode.OFFLINE_DEAD_RECKONING
    }

    while (currentCoroutineContext().isActive) {
      val currentlyOnline = isOnlineFlow?.value ?: isOnline
      val effectiveIntervalMs = (frameIntervalFlow?.value ?: frameIntervalMillis).coerceAtLeast(16L)
      val now = System.currentTimeMillis()
      val nowElapsed = android.os.SystemClock.elapsedRealtime()
      val elapsed = (nowElapsed - lastTickElapsed).coerceIn(16L, 2_000L)
      lastTickElapsed = nowElapsed

      if (apiEndpoint.isBlank()) {
        _lastError.value = null
        lastRealByTrain.clear()
        activeMode = if (currentlyOnline) DataSourceMode.SIMULATOR_ACTIVE else DataSourceMode.OFFLINE_DEAD_RECKONING
      } else if (isRailRadarBaseEndpoint(apiEndpoint)) {
        // api.railradar.in/v1 uses per-train/per-PNR REST paths with strict monthly quotas
        // (500 req/mo free tier); never blindly poll the base URL every 15 seconds.
        _lastError.value = null
        lastRealByTrain.clear()
        activeMode = if (currentlyOnline) DataSourceMode.SIMULATOR_ACTIVE else DataSourceMode.OFFLINE_DEAD_RECKONING
      } else if (currentlyOnline && nowElapsed - lastApiPollElapsed >= DEFAULT_POLL_INTERVAL_MS) {
        lastApiPollElapsed = nowElapsed
        if (!isValidHttpsUrl(apiEndpoint)) {
          _lastError.value = "Live telemetry endpoint must use https://"
          activeMode = if (lastRealByTrain.isNotEmpty()) DataSourceMode.OFFLINE_DEAD_RECKONING else DataSourceMode.SIMULATOR_ACTIVE
        } else {
          val cleanUrl = apiEndpoint.trim()
          val fetchResult = try {
            val response = httpClient.get(cleanUrl) {
              if (apiKey.isNotBlank()) {
                header(HttpHeaders.Authorization, "Bearer $apiKey")
              }
              eTagsByEndpoint[cleanUrl]?.let { header(HttpHeaders.IfNoneMatch, it) }
            }
            when {
              response.status == HttpStatusCode.NotModified -> {
                Result.success(null) // Unchanged; preserve lastRealByTrain without re-parsing
              }
              !response.status.isSuccess() -> {
                error("Telemetry HTTP ${response.status.value}")
              }
              else -> {
                response.headers[HttpHeaders.ETag]?.let { eTagsByEndpoint[cleanUrl] = it }
                Result.success(decodeTelemetryPayload(response.bodyAsText()))
              }
            }
          } catch (ce: CancellationException) {
            throw ce
          } catch (t: Throwable) {
            Result.failure(t)
          }
          fetchResult.onSuccess { fetched ->
            if (fetched == null) {
              if (currentCoroutineContext().isActive) _lastError.value = null
              val anyFresh = lastRealByTrain.values.any { isObservationFresh(it.observedAtMillis, it.receivedAtMillis, now) }
              activeMode = when {
                anyFresh -> DataSourceMode.LIVE_API_CONNECTED
                lastRealByTrain.isNotEmpty() -> DataSourceMode.OFFLINE_DEAD_RECKONING
                else -> DataSourceMode.SIMULATOR_ACTIVE
              }
              return@onSuccess
            }
            val defaultProvider = runCatching { URI(apiEndpoint.trim()).host.orEmpty() }.getOrDefault("custom-api")
            val validatedByTrain = HashMap<String, RemoteTrainTelemetryDto>()
            fetched.forEach { rawDto ->
              val valid = validateRemoteTrainDto(rawDto, now) ?: return@forEach
              validatedByTrain[valid.trainNumber] = valid
            }
            var matchedCount = 0
            if (validatedByTrain.isNotEmpty()) {
              corridors.forEach { corridor ->
                val dto = validatedByTrain[corridor.train.trainNumber] ?: return@forEach
                matchedCount += 1
                val dtoExc = runCatching { TrainExceptionType.valueOf(dto.exceptionType) }.getOrNull() ?: corridor.exceptionType
                val snapPoly = if (dtoExc == TrainExceptionType.DIVERTED && corridor.reroutePolyline.size >= 2) {
                  corridor.reroutePolyline
                } else {
                  corridor.polyline
                }
                val snapCum = if (snapPoly === corridor.polyline) {
                  corridor.cumulativeMeters
                } else {
                  corridor.rerouteCumulativeMeters
                }
                val hasValidCoords = hasUsableCoordinates(dto)
                val snappedRatio = when {
                  hasValidCoords -> {
                    TrackInterpolator.projectPointOntoPolyline(
                      polyline = snapPoly,
                      cumulativeMeters = snapCum,
                      lat = dto.latitude,
                      lon = dto.longitude,
                    ).progressRatio
                  }
                  dto.routeProgressRatio in 0f..1f -> dto.routeProgressRatio
                  else -> progressByTrain[corridor.train.trainNumber] ?: corridor.train.initialProgressRatio
                }
                progressByTrain[corridor.train.trainNumber] = snappedRatio
                val obsTime = when {
                  dto.observedAtMillis > 0L -> dto.observedAtMillis
                  dto.lastUpdatedMillis > 0L -> dto.lastUpdatedMillis
                  else -> 0L
                }
                lastRealByTrain[corridor.train.trainNumber] = CachedRealObservation(
                  dto = dto,
                  observedAtMillis = obsTime,
                  receivedAtMillis = now,
                  providerId = dto.providerId.ifBlank { defaultProvider },
                  snappedRatio = snappedRatio,
                )
              }
            }
            if (matchedCount > 0) {
              if (currentCoroutineContext().isActive) _lastError.value = null
              activeMode = DataSourceMode.LIVE_API_CONNECTED
            } else {
              if (currentCoroutineContext().isActive) {
                _lastError.value = if (validatedByTrain.isEmpty()) {
                  "Telemetry response contained no valid records"
                } else {
                  "Telemetry records did not match any catalog trains"
                }
              }
              activeMode = if (lastRealByTrain.isNotEmpty()) DataSourceMode.OFFLINE_DEAD_RECKONING else DataSourceMode.SIMULATOR_ACTIVE
            }
          }.onFailure { err ->
            if (currentCoroutineContext().isActive) {
              _lastError.value = err.message ?: "Live telemetry request failed"
            }
            // Retain lastRealByTrain so trains degrade honestly to STALE instead of reverting to simulated positions
            activeMode = if (lastRealByTrain.isNotEmpty()) DataSourceMode.OFFLINE_DEAD_RECKONING else DataSourceMode.SIMULATOR_ACTIVE
          }
        }
      } else {
        val anyFresh = lastRealByTrain.values.any { isObservationFresh(it.observedAtMillis, it.receivedAtMillis, now) }
        activeMode = when {
          !currentlyOnline -> DataSourceMode.OFFLINE_DEAD_RECKONING
          anyFresh && isValidHttpsUrl(apiEndpoint) -> DataSourceMode.LIVE_API_CONNECTED
          lastRealByTrain.isNotEmpty() -> DataSourceMode.OFFLINE_DEAD_RECKONING
          else -> DataSourceMode.SIMULATOR_ACTIVE
        }
      }

      val nowIst = java.time.ZonedDateTime.now(IST_ZONE)
      val istMinOfDay = nowIst.hour * 60.0 + nowIst.minute + nowIst.second / 60.0
      val frame = corridors.map { corridor ->
        val cachedReal = lastRealByTrain[corridor.train.trainNumber]
        val isRealFresh = cachedReal != null && currentlyOnline &&
          isObservationFresh(cachedReal.observedAtMillis, cachedReal.receivedAtMillis, now)
        val remote = cachedReal?.dto

        val baseExceptionType = remote?.exceptionType?.let {
          runCatching { TrainExceptionType.valueOf(it) }.getOrNull()
        } ?: corridor.exceptionType

        // Synchronized real-time IST schedule lookup across all 5,177+ real Indian Railways trains
        val istPos = if (cachedReal == null && !baseExceptionType.stopsTrain && !corridor.isInitiallyTerminated && corridor.hasScheduleTimes) {
          computeIstPosition(corridor, istMinOfDay, nowIst.dayOfWeek.value, now)
        } else {
          null
        }
        val exceptionType = when {
          baseExceptionType.stopsTrain -> baseExceptionType
          istPos != null && !istPos.isRunning -> TrainExceptionType.NOT_RUNNING
          else -> baseExceptionType
        }

        val currentRatio = progressByTrain[corridor.train.trainNumber] ?: corridor.train.initialProgressRatio
        val speedVariation = Math.floorMod(now / 9000L + corridor.train.trainNumber.hashCode().toLong(), 7L).toInt() - 3

        val reportedSpeed = remote?.speedKmh
        val hasReportedSpeed = reportedSpeed != null
        val candidateSpeed = when {
          exceptionType.stopsTrain -> 0
          reportedSpeed != null -> reportedSpeed.coerceIn(0, corridor.train.maxSpeedKmh.coerceAtLeast(160))
          cachedReal != null -> 0
          istPos != null -> istPos.speedKmh
          else -> (corridor.train.averageSpeedKmh + speedVariation).coerceIn(12, corridor.train.maxSpeedKmh.coerceAtLeast(12))
        }

        val nextRatio = when {
          cachedReal != null -> cachedReal.snappedRatio
          baseExceptionType.stopsTrain || corridor.isInitiallyTerminated -> currentRatio
          istPos != null -> istPos.progressRatio
          currentRatio >= 0.999f -> currentRatio
          else -> TrackInterpolator.advanceProgress(
            currentProgressRatio = currentRatio,
            speedKmh = candidateSpeed,
            totalRouteMeters = corridor.totalMeters,
            elapsedMillis = elapsed,
          )
        }
        progressByTrain[corridor.train.trainNumber] = nextRatio

        val arrived = !baseExceptionType.stopsTrain && (corridor.isInitiallyTerminated || (istPos == null && nextRatio >= 0.999f))
        val effectiveExceptionType = if (arrived) TrainExceptionType.TERMINATED else exceptionType
        val liveSpeed = if (arrived || effectiveExceptionType.stopsTrain) 0 else candidateSpeed

        val activePolyline = if (effectiveExceptionType == TrainExceptionType.DIVERTED && corridor.reroutePolyline.size >= 2) {
          corridor.reroutePolyline
        } else {
          corridor.polyline
        }
        val activeCum = if (activePolyline === corridor.polyline) {
          corridor.cumulativeMeters
        } else {
          corridor.rerouteCumulativeMeters
        }
        val sample = TrackInterpolator.sampleAlongPolyline(
          polyline = activePolyline,
          cumulativeMeters = activeCum,
          progressRatio = nextRatio,
        )

        val useRealCoords = remote != null && hasUsableCoordinates(remote)
        val outLat = if (useRealCoords) remote.latitude else sample.latitude
        val outLon = if (useRealCoords) remote.longitude else sample.longitude
        val remoteBearing = remote?.bearingDegrees
        val outBearing = if (useRealCoords && remoteBearing != null && remoteBearing.isFinite()) {
          remoteBearing
        } else {
          sample.bearingDegrees
        }

        val (trainSource, trainFreshness) = classifyProvenance(
          hasCachedReal = cachedReal != null,
          isFresh = isRealFresh,
          isOnline = currentlyOnline,
        )

        val coveredMeters = nextRatio.toDouble() * corridor.totalMeters
        val defaultNextIdx = istPos?.nextHaltIdx ?: corridor.haltDistancesMeters.indexOfFirst { it > coveredMeters }
          .let { if (it < 0) corridor.haltCodes.lastIndex else it }
          .coerceAtLeast(0)
        val overrideIdx = remote?.nextStationCode?.takeIf { it.isNotBlank() }?.let { code ->
          corridor.haltCodes.indexOfFirst { it.equals(code, ignoreCase = true) }.takeIf { it >= 0 }
        }
        val nextIdx = (overrideIdx ?: defaultNextIdx).coerceIn(0, (corridor.haltCodes.size - 1).coerceAtLeast(0))
        val nextCode = remote?.nextStationCode?.takeIf { it.isNotBlank() }
          ?: corridor.haltCodes.getOrElse(nextIdx) { corridor.train.destinationCode }
        val remainingMeters = (corridor.haltDistancesMeters.getOrElse(nextIdx) { corridor.totalMeters } - coveredMeters)
          .coerceAtLeast(200.0)
        val etaMillis = if (arrived || effectiveExceptionType.stopsTrain || liveSpeed <= 0) {
          0L
        } else {
          remote?.nextStationEtaMillis?.takeIf { it > 0L }
            ?: istPos?.etaMillis?.takeIf { it > 0L }
            ?: (now + ((remainingMeters / (liveSpeed / 3.6)) * 1000.0).toLong())
        }

        val prevHaltIdx = (nextIdx - 1).coerceAtLeast(0)
        val prevStElev = stationsByCode[corridor.haltCodes.getOrElse(prevHaltIdx) { "" }]?.elevationMeters ?: 120
        val nextStElev = stationsByCode[nextCode]?.elevationMeters ?: 120
        val blendedElev = (prevStElev + ((nextStElev - prevStElev) * 0.5)).toInt()
        val segMeters = (corridor.haltDistancesMeters.getOrElse(nextIdx) { corridor.totalMeters } -
          corridor.haltDistancesMeters.getOrElse(prevHaltIdx) { 0.0 }).coerceAtLeast(5_000.0)
        val segKm = (segMeters / 1000.0).toInt().coerceAtLeast(5)

        val remotePlatform = remote?.platformNumber
        val outPlatform = remotePlatform?.takeIf { it.isNotBlank() }

        LiveTrainTelemetry(
          trainNumber = corridor.train.trainNumber,
          trainName = corridor.train.trainName,
          rakeType = corridor.rakeType,
          latitude = outLat,
          longitude = outLon,
          bearingDegrees = outBearing,
          speedKmh = liveSpeed,
          delayMinutes = remote?.delayMinutes ?: corridor.train.defaultDelayMinutes,
          nextStationCode = nextCode,
          nextStationEtaMillis = etaMillis,
          platformNumber = outPlatform,
          routeProgressRatio = nextRatio,
          lastUpdatedMillis = cachedReal?.observedAtMillis?.takeIf { it > 0L } ?: now,
          originCode = corridor.train.originCode,
          destinationCode = corridor.train.destinationCode,
          corridorId = corridor.train.corridorId,
          exceptionType = effectiveExceptionType,
          exceptionSummary = when {
            arrived -> "Arrived at ${corridor.train.destinationCode} · Terminated"
            effectiveExceptionType == TrainExceptionType.NOT_RUNNING && !baseExceptionType.stopsTrain ->
              "Next scheduled run at ${formatHhMm(corridor.firstDepMinOfDay)} IST"
            else -> remote?.exceptionSummary?.ifBlank { corridor.train.exceptionSummary } ?: corridor.train.exceptionSummary
          },
          reroutePolyline = corridor.reroutePolyline,
          isLiveApiFeed = trainSource == TelemetrySource.LIVE_API && trainFreshness == TelemetryFreshness.LIVE,
          source = trainSource,
          freshness = trainFreshness,
          observedAtMillis = cachedReal?.observedAtMillis ?: 0L,
          receivedAtMillis = cachedReal?.receivedAtMillis ?: 0L,
          providerId = cachedReal?.providerId.orEmpty(),
          hasReportedSpeed = hasReportedSpeed,
          elevationMeters = blendedElev,
          gradientLabel = corridor.train.maxGradientLabel.ifBlank {
            TrackInterpolator.estimateGradientMetersPerKm(prevStElev, nextStElev, segKm)
          },
          isVerifiedTrack = IndiaRailCatalog.isTrainVerifiedTrack(corridor.train.trainNumber),
        )
      }

      emit(activeMode to frame)
      delay(effectiveIntervalMs)
    }
  }.flowOn(Dispatchers.Default)

  override suspend fun fetchSyncSnapshot(apiEndpoint: String, apiKey: String): SyncOutcome {
    if (apiEndpoint.isBlank()) {
      return SyncOutcome.Success
    }
    if (!isValidHttpsUrl(apiEndpoint)) {
      val msg = "Sync aborted: endpoint must start with https://"
      _lastError.value = msg
      return SyncOutcome.Error(msg)
    }
    val cleanEndpoint = apiEndpoint.trim()
    val probeUrl = buildHealthCheckUrl(cleanEndpoint)
    return try {
      val response = httpClient.get(probeUrl) {
        if (apiKey.isNotBlank()) {
          header(HttpHeaders.Authorization, "Bearer $apiKey")
        }
        eTagsByEndpoint[probeUrl]?.let { header(HttpHeaders.IfNoneMatch, it) }
      }
      when {
        response.status == HttpStatusCode.NotModified -> {
          _lastError.value = null
          SyncOutcome.NotModified
        }
        response.status.isSuccess() -> {
          val body = response.bodyAsText()
          val parsed = runCatching { decodeTelemetryPayload(body) }.getOrNull()
          val now = System.currentTimeMillis()
          val validCount = parsed?.count { validateRemoteTrainDto(it, now) != null } ?: 0
          val envelopeOk = isRailRadarSuccessEnvelope(body)
          if ((parsed == null || validCount == 0) && !envelopeOk) {
            val msg = "Sync endpoint returned invalid or empty telemetry payload"
            _lastError.value = msg
            SyncOutcome.Error(msg)
          } else {
            response.headers[HttpHeaders.ETag]?.let { eTagsByEndpoint[probeUrl] = it }
            _lastError.value = null
            SyncOutcome.Success
          }
        }
        else -> {
          val msg = friendlyHttpError("Sync", response.status.value)
          _lastError.value = msg
          SyncOutcome.Error(msg)
        }
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (err: Throwable) {
      val msg = err.message ?: "Network error while syncing telemetry"
      if (currentCoroutineContext().isActive) _lastError.value = msg
      SyncOutcome.Error(msg)
    }
  }

  override suspend fun fetchRemotePnr(
    apiEndpoint: String,
    apiKey: String,
    pnrNumber: String,
  ): Result<RemotePnrDto> {
    if (!isValidHttpsUrl(apiEndpoint)) {
      return Result.failure(IllegalStateException("No valid https:// PNR endpoint configured"))
    }
    val base = apiEndpoint.trim().trimEnd('/')
    val pnrUrl = buildPnrUrl(base, pnrNumber)
    return try {
      val response = httpClient.get(pnrUrl) {
        if (apiKey.isNotBlank()) {
          header(HttpHeaders.Authorization, "Bearer $apiKey")
        }
      }
      if (!response.status.isSuccess()) {
        error(friendlyHttpError("PNR", response.status.value))
      }
      val dto = decodeRemotePnrPayload(response.bodyAsText(), pnrNumber)
      if (dto.trainNumber.isBlank() || dto.fromCode.isBlank() || dto.toCode.isBlank() || dto.currentStatus.isBlank()) {
        error("PNR endpoint returned incomplete data")
      }
      if (dto.pnrNumber.isNotBlank() && dto.pnrNumber.trim() != pnrNumber.trim()) {
        error("PNR endpoint returned mismatched PNR record")
      }
      Result.success(dto)
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  override fun close() {
    runCatching { httpClient.close() }
  }

  private fun decodeTelemetryPayload(rawBody: String): List<RemoteTrainTelemetryDto> {
    val trimmed = rawBody.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed.startsWith("[")) {
      return jsonConfig.decodeFromString<List<RemoteTrainTelemetryDto>>(trimmed)
    }
    val obj = runCatching { org.json.JSONObject(trimmed) }.getOrNull() ?: return emptyList()
    val dataNode = obj.opt("data")
    return when (dataNode) {
      is org.json.JSONArray -> jsonConfig.decodeFromString<List<RemoteTrainTelemetryDto>>(dataNode.toString())
      is org.json.JSONObject -> {
        val list = ArrayList<RemoteTrainTelemetryDto>(1)
        val tNo = dataNode.optString("trainNumber").ifBlank { obj.optString("trainNumber") }
        if (tNo.isNotBlank()) {
          val lat = dataNode.optDouble("latitude", dataNode.optDouble("lat", 0.0))
          val lon = dataNode.optDouble("longitude", dataNode.optDouble("lon", dataNode.optDouble("lng", 0.0)))
          list.add(
            RemoteTrainTelemetryDto(
              trainNumber = tNo,
              trainName = dataNode.optString("trainName").ifBlank { tNo },
              latitude = if (lat.isFinite()) lat else 0.0,
              longitude = if (lon.isFinite()) lon else 0.0,
              speedKmh = if (dataNode.has("speedKmh") && !dataNode.isNull("speedKmh")) dataNode.optInt("speedKmh") else null,
              delayMinutes = dataNode.optInt("delayMinutes", dataNode.optInt("delay", 0)),
              nextStationCode = dataNode.optString("nextStationCode"),
              observedAtMillis = dataNode.optLong("observedAtMillis", 0L),
              lastUpdatedMillis = dataNode.optLong("lastUpdatedMillis", 0L),
              providerId = dataNode.optString("providerId", "railradar-api"),
            ),
          )
        }
        list
      }
      null -> emptyList()
      else -> emptyList()
    }
  }

  private fun formatHhMm(minOfDay: Int): String {
    val mod = ((minOfDay % 1440) + 1440) % 1440
    return String.format(java.util.Locale.US, "%02d:%02d", mod / 60, mod % 60)
  }

  private fun computeIstPosition(
    corridor: CachedCorridor,
    istMinOfDay: Double,
    isoDayOfWeek: Int, // 1=Mon..7=Sun
    nowMillis: Long,
  ): IstSchedulePosition {
    val startMin = corridor.firstDepMinOfDay
    val totalDur = corridor.totalDurationMin
    val mask = corridor.runningDaysMask
    val arr = corridor.haltArrAbsMin
    val dep = corridor.haltDepAbsMin
    val ratios = corridor.haltRatios
    val dists = corridor.haltDistancesMeters

    for (dayAgo in 0..3) {
      val dow = ((isoDayOfWeek - 1 - dayAgo) % 7 + 7) % 7 // 0=Mon..6=Sun
      if ((mask and (1 shl dow)) == 0) continue
      val elapsedSinceDepMin = dayAgo * 1440.0 + istMinOfDay - startMin
      if (elapsedSinceDepMin < 0.0 || elapsedSinceDepMin > totalDur.toDouble()) continue

      val absMin = startMin + elapsedSinceDepMin
      for (i in 0 until arr.size - 1) {
        val segDep = dep[i].toDouble()
        val segArr = arr[i + 1].toDouble()
        val arrHere = arr[i].toDouble()
        if (absMin in arrHere..segDep && i > 0) {
          return IstSchedulePosition(
            progressRatio = ratios[i],
            speedKmh = 0,
            isHalted = true,
            isRunning = true,
            nextHaltIdx = i + 1,
            etaMillis = nowMillis + ((segArr - absMin).coerceAtLeast(1.0) * 60_000.0).toLong(),
          )
        }
        if (absMin >= segDep && absMin <= segArr) {
          val segDur = (segArr - segDep).coerceAtLeast(1.0)
          val frac = ((absMin - segDep) / segDur).coerceIn(0.0, 1.0)
          val ratio = (ratios[i] + (ratios[i + 1] - ratios[i]) * frac.toFloat()).coerceIn(0f, 0.998f)
          val segDistKm = ((dists[i + 1] - dists[i]).coerceAtLeast(500.0)) / 1000.0
          val segSpeed = ((segDistKm / (segDur / 60.0)).toInt()).coerceIn(24, corridor.train.maxSpeedKmh.coerceAtLeast(95))
          return IstSchedulePosition(
            progressRatio = ratio,
            speedKmh = segSpeed,
            isHalted = false,
            isRunning = true,
            nextHaltIdx = i + 1,
            etaMillis = nowMillis + ((segArr - absMin).coerceAtLeast(0.5) * 60_000.0).toLong(),
          )
        }
      }
      val fallbackRatio = (elapsedSinceDepMin / totalDur.toDouble()).toFloat().coerceIn(0f, 0.998f)
      return IstSchedulePosition(
        progressRatio = fallbackRatio,
        speedKmh = corridor.train.averageSpeedKmh.coerceIn(24, corridor.train.maxSpeedKmh.coerceAtLeast(95)),
        isHalted = false,
        isRunning = true,
        nextHaltIdx = (arr.size - 1).coerceAtLeast(0),
        etaMillis = nowMillis + (((totalDur - elapsedSinceDepMin).coerceAtLeast(1.0)) * 60_000.0).toLong(),
      )
    }
    return IstSchedulePosition(
      progressRatio = 0f,
      speedKmh = 0,
      isHalted = true,
      isRunning = false,
      nextHaltIdx = 1.coerceAtMost((arr.size - 1).coerceAtLeast(0)),
      etaMillis = 0L,
    )
  }

  companion object {
    private val IST_ZONE: java.time.ZoneId = java.time.ZoneId.of("Asia/Kolkata")
    const val DEFAULT_POLL_INTERVAL_MS = 15_000L
    const val LIVE_FRESHNESS_THRESHOLD_MS = 600_000L

    internal fun interpolateMissingHaltTimes(
      haltArrAbs: IntArray,
      haltDepAbs: IntArray,
      haltRatios: FloatArray,
    ) {
      val n = haltArrAbs.size
      if (n < 2) return
      var i = 0
      while (i < n) {
        if (haltArrAbs[i] >= 0 && haltDepAbs[i] >= 0) {
          i++
          continue
        }
        val prevIdx = (i - 1).takeIf { it >= 0 && haltDepAbs[it] >= 0 }
        var nextIdx = i + 1
        while (nextIdx < n && haltArrAbs[nextIdx] < 0) nextIdx++
        val validNext = nextIdx.takeIf { it < n && haltArrAbs[it] >= 0 }
        if (prevIdx != null && validNext != null) {
          val t0 = haltDepAbs[prevIdx]
          val t1 = haltArrAbs[validNext].coerceAtLeast(t0)
          val r0 = haltRatios[prevIdx]
          val r1 = haltRatios[validNext]
          val rSpan = (r1 - r0).coerceAtLeast(0.0001f)
          for (k in i until validNext) {
            val frac = ((haltRatios[k] - r0) / rSpan).coerceIn(0f, 1f)
            val est = (t0 + ((t1 - t0) * frac)).toInt()
            if (haltArrAbs[k] < 0) haltArrAbs[k] = est
            if (haltDepAbs[k] < 0) haltDepAbs[k] = est
          }
          i = validNext
        } else {
          i++
        }
      }
    }

    internal fun hasUsableCoordinates(dto: RemoteTrainTelemetryDto): Boolean {
      return dto.latitude.isFinite() && dto.longitude.isFinite() &&
        dto.latitude in -90.0..90.0 && dto.longitude in -180.0..180.0 &&
        (dto.latitude != 0.0 || dto.longitude != 0.0)
    }

    internal fun validateRemoteTrainDto(
      dto: RemoteTrainTelemetryDto,
      nowMillis: Long,
    ): RemoteTrainTelemetryDto? {
      val cleanNo = dto.trainNumber.trim()
      if (cleanNo.isEmpty() || cleanNo.length > 12) return null
      if (!dto.latitude.isFinite() || !dto.longitude.isFinite()) return null
      if (dto.latitude !in -90.0..90.0 || dto.longitude !in -180.0..180.0) return null
      val validSpeed = dto.speedKmh
      if (validSpeed != null && validSpeed !in 0..350) return null
      if (dto.delayMinutes !in -120..2880) return null
      if (dto.observedAtMillis < 0L || dto.observedAtMillis > nowMillis + 60_000L) return null
      if (dto.lastUpdatedMillis < 0L || dto.lastUpdatedMillis > nowMillis + 60_000L) return null
      return dto.copy(trainNumber = cleanNo)
    }

    internal fun isObservationFresh(
      observedAtMillis: Long,
      receivedAtMillis: Long,
      nowMillis: Long,
      thresholdMs: Long = LIVE_FRESHNESS_THRESHOLD_MS,
    ): Boolean {
      if (receivedAtMillis <= 0L) return false
      if (observedAtMillis <= 0L) return false
      val receiptAge = (nowMillis - receivedAtMillis).coerceAtLeast(0L)
      if (receiptAge > thresholdMs) return false
      val observedAge = (nowMillis - observedAtMillis).coerceAtLeast(0L)
      if (observedAge > thresholdMs) return false
      return true
    }

    internal fun classifyProvenance(
      hasCachedReal: Boolean,
      isFresh: Boolean,
      isOnline: Boolean,
    ): Pair<TelemetrySource, TelemetryFreshness> = when {
      hasCachedReal && isFresh && isOnline -> TelemetrySource.LIVE_API to TelemetryFreshness.LIVE
      hasCachedReal -> TelemetrySource.CACHE to TelemetryFreshness.STALE
      !isOnline -> TelemetrySource.ESTIMATED to TelemetryFreshness.ESTIMATED
      else -> TelemetrySource.DEMO to TelemetryFreshness.DEMO
    }

    internal fun buildPnrUrl(baseEndpoint: String, pnrNumber: String): String {
      val cleanBase = baseEndpoint.trim().trimEnd('/')
      val parsed = runCatching { URI(cleanBase) }.getOrNull() ?: return "$cleanBase/pnr/$pnrNumber"
      val basePath = parsed.path.orEmpty().trimEnd('/')
      val segments = basePath.split('/').filter { it.isNotBlank() }
      val hasPnrSegment = segments.any { it.equals("pnr", ignoreCase = true) }
      val nextPath = if (hasPnrSegment) "$basePath/$pnrNumber" else "$basePath/pnr/$pnrNumber"
      return runCatching {
        URI(parsed.scheme, parsed.userInfo, parsed.host, parsed.port, nextPath, null, null).toString()
      }.getOrElse { "$cleanBase/pnr/$pnrNumber" }
    }

    internal fun isRailRadarBaseEndpoint(baseEndpoint: String): Boolean {
      val parsed = runCatching { URI(baseEndpoint.trim().trimEnd('/')) }.getOrNull() ?: return false
      val host = parsed.host.orEmpty().lowercase(java.util.Locale.US)
      val path = parsed.path.orEmpty().trimEnd('/')
      return host == "api.railradar.in" && (path.isEmpty() || path.equals("/v1", ignoreCase = true))
    }

    internal fun buildHealthCheckUrl(baseEndpoint: String): String {
      val cleanBase = baseEndpoint.trim().trimEnd('/')
      val parsed = runCatching { URI(cleanBase) }.getOrNull() ?: return cleanBase
      val path = parsed.path.orEmpty().trimEnd('/')
      if (isRailRadarBaseEndpoint(cleanBase)) {
        val nextPath = if (path.isEmpty()) "/v1/trains/exceptions/summary" else "$path/trains/exceptions/summary"
        return runCatching {
          URI(parsed.scheme, parsed.userInfo, parsed.host, parsed.port, nextPath, null, null).toString()
        }.getOrElse { "$cleanBase/trains/exceptions/summary" }
      }
      return cleanBase
    }

    internal fun friendlyHttpError(scope: String, statusCode: Int): String = when (statusCode) {
      401 -> "$scope API key missing or invalid (HTTP 401). Check Settings."
      403 -> "$scope access denied for this API key/plan (HTTP 403)."
      404 -> "$scope record or endpoint not found (HTTP 404)."
      429 -> "$scope rate limit reached (HTTP 429). Retry shortly."
      502, 503, 504 -> "$scope upstream service temporarily unavailable (HTTP $statusCode)."
      else -> "$scope endpoint returned HTTP $statusCode"
    }

    internal fun isRailRadarSuccessEnvelope(rawBody: String): Boolean {
      val obj = runCatching { org.json.JSONObject(rawBody.trim()) }.getOrNull() ?: return false
      return obj.optBoolean("success", false) && !obj.isNull("data")
    }

    /**
     * Decodes either a flat [RemotePnrDto] JSON object (custom REST proxies)
     * OR the documented `api.railradar.in/v1/pnr/{pnr}` `{ success, data, meta }` envelope.
     */
    internal fun decodeRemotePnrPayload(rawBody: String, fallbackPnr: String): RemotePnrDto {
      val trimmed = rawBody.trim()
      require(trimmed.isNotEmpty()) { "PNR endpoint returned an empty response" }
      val root = org.json.JSONObject(trimmed)
      if (root.has("success") && !root.optBoolean("success", true)) {
        val errObj = root.optJSONObject("error")
        val msg = errObj?.optString("message").orEmpty()
          .ifBlank { root.optString("message") }
          .ifBlank { "PNR lookup rejected by provider" }
        error(msg)
      }
      val data = root.optJSONObject("data") ?: root
      val trainObj = data.optJSONObject("train")
      val journeyObj = data.optJSONObject("journey")
      val chartingObj = data.optJSONObject("charting")

      fun codeFromNode(obj: org.json.JSONObject?, key: String): String {
        if (obj == null || obj.isNull(key)) return ""
        return obj.optJSONObject(key)?.optString("code").orEmpty()
          .ifBlank { obj.optString(key) }
      }

      val pnrNo = data.optString("pnrNumber").ifBlank { data.optString("pnr") }.ifBlank { fallbackPnr }
      val trainNo = data.optString("trainNumber").ifBlank { trainObj?.optString("number").orEmpty() }
      val trainName = data.optString("trainName").ifBlank { trainObj?.optString("name").orEmpty() }
      val journeyDate = data.optString("journeyDateLabel")
        .ifBlank { journeyObj?.optString("date").orEmpty() }
        .ifBlank { data.optString("dateOfJourney") }
      val fromCode = data.optString("fromCode")
        .ifBlank { codeFromNode(trainObj, "source") }
        .ifBlank { codeFromNode(trainObj, "boardingPoint") }
      val toCode = data.optString("toCode")
        .ifBlank { codeFromNode(trainObj, "destination") }
        .ifBlank { codeFromNode(trainObj, "reservationUpto") }
      val boardingPoint = data.optString("boardingPoint")
        .ifBlank { codeFromNode(trainObj, "boardingPoint") }
      val reservationUpto = data.optString("reservationUpto")
        .ifBlank { codeFromNode(trainObj, "reservationUpto") }
      val boardingClass = data.optString("boardingClass")
        .ifBlank { journeyObj?.optString("class").orEmpty() }
      val quota = data.optString("quota")
        .ifBlank { journeyObj?.optString("quota").orEmpty() }
      val chartPrepared = if (chartingObj != null && chartingObj.has("isPrepared")) {
        chartingObj.optBoolean("isPrepared", false)
      } else {
        data.optBoolean("chartPrepared", false)
      }
      val chartStatus = data.optString("chartStatus")
        .ifBlank { chartingObj?.optString("status").orEmpty() }

      val paxList = mutableListOf<RemotePnrPassengerDto>()
      val paxArr = data.optJSONArray("passengers")
      if (paxArr != null) {
        for (i in 0 until paxArr.length()) {
          val p = paxArr.optJSONObject(i) ?: continue
          val berthNum = p.optInt("berthNumber", p.optInt("berth", 0))
          paxList += RemotePnrPassengerDto(
            passengerNumber = p.optInt("passengerNumber", p.optInt("number", i + 1)),
            bookingStatus = p.optString("bookingStatus"),
            currentStatus = p.optString("currentStatus"),
            coachCode = p.optString("coachCode").ifBlank { p.optString("coach") },
            berthNumber = berthNum.coerceAtLeast(0),
            berthType = p.optString("berthType").ifBlank { p.optString("berthCode") },
          )
        }
      }
      val firstPax = paxList.firstOrNull { it.coachCode.isNotBlank() && it.berthNumber > 0 } ?: paxList.firstOrNull()
      val bookingStatus = data.optString("bookingStatus").ifBlank { firstPax?.bookingStatus.orEmpty() }
      val currentStatus = data.optString("currentStatus").ifBlank { firstPax?.currentStatus.orEmpty() }
      val coachCode = data.optString("coachCode").ifBlank { firstPax?.coachCode.orEmpty() }
      val berthNumber = data.optInt("berthNumber", 0).takeIf { it > 0 } ?: (firstPax?.berthNumber ?: 0)

      return RemotePnrDto(
        pnrNumber = pnrNo.trim(),
        trainNumber = trainNo.trim(),
        trainName = trainName.trim(),
        journeyDateLabel = journeyDate.trim(),
        fromCode = fromCode.trim().uppercase(java.util.Locale.US),
        toCode = toCode.trim().uppercase(java.util.Locale.US),
        boardingClass = boardingClass.trim(),
        bookingStatus = bookingStatus.trim(),
        currentStatus = currentStatus.trim(),
        coachCode = coachCode.trim(),
        berthNumber = berthNumber,
        chartPrepared = chartPrepared,
        passengers = paxList,
        quota = quota.trim(),
        boardingPoint = boardingPoint.trim().uppercase(java.util.Locale.US),
        reservationUpto = reservationUpto.trim().uppercase(java.util.Locale.US),
        chartStatus = chartStatus.trim(),
      )
    }
  }
}
