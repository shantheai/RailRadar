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
import java.util.concurrent.TimeUnit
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
  val bearingDegrees: Float = 0f,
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
  val lastUpdatedMillis: Long = System.currentTimeMillis(),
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
)

interface TelemetryDataSource {
  val lastError: StateFlow<String?>

  fun streamTelemetry(
    trains: List<TrainEntity>,
    frameIntervalMillis: Long,
    apiEndpoint: String,
    apiKey: String,
    isOnline: Boolean,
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
      }
    }
    install(ContentNegotiation) {
      json(jsonConfig)
    }
  }

  private val _lastError = MutableStateFlow<String?>(null)
  override val lastError: StateFlow<String?> = _lastError

  @Volatile
  private var lastETag: String? = null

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

  override fun streamTelemetry(
    trains: List<TrainEntity>,
    frameIntervalMillis: Long,
    apiEndpoint: String,
    apiKey: String,
    isOnline: Boolean,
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
      )
    }

    val progressByTrain = corridors.associate { it.train.trainNumber to it.train.initialProgressRatio }.toMutableMap()
    val lastRealByTrain = HashMap<String, CachedRealObservation>()
    var lastTickMillis = System.currentTimeMillis()
    var lastApiPollMillis = 0L
    var activeMode = if (isOnline) DataSourceMode.SIMULATOR_ACTIVE else DataSourceMode.OFFLINE_DEAD_RECKONING

    while (currentCoroutineContext().isActive) {
      val now = System.currentTimeMillis()
      val elapsed = (now - lastTickMillis).coerceIn(16L, 2_000L)
      lastTickMillis = now

      if (apiEndpoint.isBlank()) {
        _lastError.value = null
        lastRealByTrain.clear()
        activeMode = if (isOnline) DataSourceMode.SIMULATOR_ACTIVE else DataSourceMode.OFFLINE_DEAD_RECKONING
      } else if (isOnline && now - lastApiPollMillis >= DEFAULT_POLL_INTERVAL_MS) {
        lastApiPollMillis = now
        if (!isValidHttpsUrl(apiEndpoint)) {
          _lastError.value = "Live telemetry endpoint must use https://"
          activeMode = if (lastRealByTrain.isNotEmpty()) DataSourceMode.OFFLINE_DEAD_RECKONING else DataSourceMode.SIMULATOR_ACTIVE
        } else {
          val fetchResult = runCatching {
            val response = httpClient.get(apiEndpoint.trim()) {
              if (apiKey.isNotBlank()) {
                header(HttpHeaders.Authorization, "Bearer $apiKey")
              }
            }
            if (!response.status.isSuccess()) {
              error("Telemetry HTTP ${response.status.value}")
            }
            response.body<List<RemoteTrainTelemetryDto>>()
          }
          fetchResult.onSuccess { fetched ->
            _lastError.value = null
            val defaultProvider = runCatching { URI(apiEndpoint.trim()).host.orEmpty() }.getOrDefault("custom-api")
            var validCount = 0
            val validatedByTrain = HashMap<String, RemoteTrainTelemetryDto>()
            fetched.forEach { rawDto ->
              val valid = validateRemoteTrainDto(rawDto, now) ?: return@forEach
              validatedByTrain[valid.trainNumber] = valid
              validCount += 1
            }
            if (validCount > 0) {
              corridors.forEach { corridor ->
                val dto = validatedByTrain[corridor.train.trainNumber] ?: return@forEach
                val hasValidCoords = hasUsableCoordinates(dto)
                val snappedRatio = when {
                  hasValidCoords -> {
                    TrackInterpolator.projectPointOntoPolyline(
                      polyline = corridor.polyline,
                      cumulativeMeters = corridor.cumulativeMeters,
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
                  else -> now
                }
                lastRealByTrain[corridor.train.trainNumber] = CachedRealObservation(
                  dto = dto,
                  observedAtMillis = obsTime,
                  receivedAtMillis = now,
                  providerId = dto.providerId.ifBlank { defaultProvider },
                  snappedRatio = snappedRatio,
                )
              }
              activeMode = DataSourceMode.LIVE_API_CONNECTED
            } else {
              _lastError.value = "Telemetry response contained no valid records"
              activeMode = if (lastRealByTrain.isNotEmpty()) DataSourceMode.OFFLINE_DEAD_RECKONING else DataSourceMode.SIMULATOR_ACTIVE
            }
          }.onFailure { err ->
            _lastError.value = err.message ?: "Live telemetry request failed"
            // Retain lastRealByTrain so trains degrade honestly to STALE instead of reverting to simulated positions
            activeMode = if (lastRealByTrain.isNotEmpty()) DataSourceMode.OFFLINE_DEAD_RECKONING else DataSourceMode.SIMULATOR_ACTIVE
          }
        }
      } else {
        val anyFresh = lastRealByTrain.values.any { isObservationFresh(it.observedAtMillis, it.receivedAtMillis, now) }
        activeMode = when {
          !isOnline -> DataSourceMode.OFFLINE_DEAD_RECKONING
          anyFresh && isValidHttpsUrl(apiEndpoint) -> DataSourceMode.LIVE_API_CONNECTED
          else -> DataSourceMode.SIMULATOR_ACTIVE
        }
      }

      val frame = corridors.map { corridor ->
        val cachedReal = lastRealByTrain[corridor.train.trainNumber]
        val isRealFresh = cachedReal != null && isOnline &&
          isObservationFresh(cachedReal.observedAtMillis, cachedReal.receivedAtMillis, now)
        val remote = cachedReal?.dto

        val exceptionType = remote?.exceptionType?.let {
          runCatching { TrainExceptionType.valueOf(it) }.getOrNull()
        } ?: corridor.exceptionType

        val currentRatio = progressByTrain[corridor.train.trainNumber] ?: corridor.train.initialProgressRatio
        val speedVariation = ((now / 9000L + corridor.train.trainNumber.hashCode()) % 7).toInt() - 3

        val hasReportedSpeed = remote?.speedKmh != null
        val candidateSpeed = when {
          exceptionType.stopsTrain -> 0
          hasReportedSpeed -> remote!!.speedKmh!!.coerceIn(0, corridor.train.maxSpeedKmh.coerceAtLeast(160))
          cachedReal != null && !isRealFresh -> 0 // Do not invent motion speed for a stale real record without speed
          else -> (corridor.train.averageSpeedKmh + speedVariation).coerceIn(12, corridor.train.maxSpeedKmh)
        }

        // Advance simulated progress ONLY for trains without a cached real observation.
        // Real observations keep their last known snapped position between polls and while STALE.
        val nextRatio = when {
          cachedReal != null -> cachedReal.snappedRatio
          exceptionType.stopsTrain || currentRatio >= 0.999f -> currentRatio
          else -> TrackInterpolator.advanceProgress(
            currentProgressRatio = currentRatio,
            speedKmh = candidateSpeed,
            totalRouteMeters = corridor.totalMeters,
            elapsedMillis = elapsed,
          )
        }
        progressByTrain[corridor.train.trainNumber] = nextRatio

        val arrived = !exceptionType.stopsTrain && nextRatio >= 0.999f
        val effectiveExceptionType = if (arrived) TrainExceptionType.TERMINATED else exceptionType
        val liveSpeed = if (arrived) 0 else candidateSpeed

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

        val useRealCoords = cachedReal != null && hasUsableCoordinates(remote!!)
        val outLat = if (useRealCoords) remote!!.latitude else sample.latitude
        val outLon = if (useRealCoords) remote!!.longitude else sample.longitude
        val outBearing = if (useRealCoords && remote!!.bearingDegrees.isFinite() && remote.bearingDegrees != 0f) {
          remote.bearingDegrees
        } else {
          sample.bearingDegrees
        }

        val (trainSource, trainFreshness) = classifyProvenance(
          hasCachedReal = cachedReal != null,
          isFresh = isRealFresh,
          isOnline = isOnline,
        )

        val coveredMeters = nextRatio.toDouble() * corridor.totalMeters
        val nextIdx = corridor.haltDistancesMeters.indexOfFirst { it > coveredMeters }
          .let { if (it < 0) corridor.haltCodes.lastIndex else it }
          .coerceAtLeast(0)
        val nextCode = remote?.nextStationCode?.takeIf { it.isNotBlank() }
          ?: corridor.haltCodes.getOrElse(nextIdx) { corridor.train.destinationCode }
        val remainingMeters = (corridor.haltDistancesMeters.getOrElse(nextIdx) { corridor.totalMeters } - coveredMeters)
          .coerceAtLeast(200.0)
        val etaMillis = if (arrived || liveSpeed <= 0) {
          0L
        } else {
          remote?.nextStationEtaMillis?.takeIf { it > 0L }
            ?: (now + ((remainingMeters / (liveSpeed / 3.6)) * 1000.0).toLong())
        }

        val prevHaltIdx = (nextIdx - 1).coerceAtLeast(0)
        val prevStElev = stationsByCode[corridor.haltCodes.getOrElse(prevHaltIdx) { "" }]?.elevationMeters ?: 120
        val nextStElev = stationsByCode[nextCode]?.elevationMeters ?: 120
        val blendedElev = (prevStElev + ((nextStElev - prevStElev) * 0.5)).toInt()
        val segMeters = (corridor.haltDistancesMeters.getOrElse(nextIdx) { corridor.totalMeters } -
          corridor.haltDistancesMeters.getOrElse(prevHaltIdx) { 0.0 }).coerceAtLeast(5_000.0)
        val segKm = (segMeters / 1000.0).toInt().coerceAtLeast(5)

        val outPlatform = when {
          !remote?.platformNumber.isNullOrBlank() -> remote!!.platformNumber
          trainSource == TelemetrySource.DEMO || trainSource == TelemetrySource.ESTIMATED -> ((nextIdx % 6) + 1).toString()
          else -> null
        }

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
          exceptionSummary = if (arrived) {
            "Arrived at ${corridor.train.destinationCode} · Terminated"
          } else {
            remote?.exceptionSummary?.ifBlank { corridor.train.exceptionSummary } ?: corridor.train.exceptionSummary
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
      delay(frameIntervalMillis)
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
    return runCatching {
      val response = httpClient.get(apiEndpoint.trim()) {
        if (apiKey.isNotBlank()) {
          header(HttpHeaders.Authorization, "Bearer $apiKey")
        }
        lastETag?.let { header(HttpHeaders.IfNoneMatch, it) }
      }
      when {
        response.status == HttpStatusCode.NotModified -> {
          _lastError.value = null
          SyncOutcome.NotModified
        }
        response.status.isSuccess() -> {
          lastETag = response.headers[HttpHeaders.ETag] ?: lastETag
          _lastError.value = null
          SyncOutcome.Success
        }
        else -> {
          val msg = "Sync failed with HTTP ${response.status.value}"
          _lastError.value = msg
          SyncOutcome.Error(msg)
        }
      }
    }.getOrElse { err ->
      val msg = err.message ?: "Network error while syncing telemetry"
      _lastError.value = msg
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
    return runCatching {
      val response = httpClient.get(pnrUrl) {
        if (apiKey.isNotBlank()) {
          header(HttpHeaders.Authorization, "Bearer $apiKey")
        }
      }
      if (!response.status.isSuccess()) {
        error("PNR endpoint returned HTTP ${response.status.value}")
      }
      val dto = jsonConfig.decodeFromString<RemotePnrDto>(response.bodyAsText())
      if (dto.trainNumber.isBlank() || dto.fromCode.isBlank() || dto.toCode.isBlank() || dto.currentStatus.isBlank()) {
        error("PNR endpoint returned incomplete data")
      }
      dto
    }
  }

  override fun close() {
    runCatching { httpClient.close() }
  }

  companion object {
    const val DEFAULT_POLL_INTERVAL_MS = 15_000L
    const val LIVE_FRESHNESS_THRESHOLD_MS = 45_000L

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
      if (dto.observedAtMillis < 0L || dto.observedAtMillis > nowMillis + 300_000L) return null
      if (dto.lastUpdatedMillis < 0L || dto.lastUpdatedMillis > nowMillis + 300_000L) return null
      return dto.copy(trainNumber = cleanNo)
    }

    internal fun isObservationFresh(
      observedAtMillis: Long,
      receivedAtMillis: Long,
      nowMillis: Long,
      thresholdMs: Long = LIVE_FRESHNESS_THRESHOLD_MS,
    ): Boolean {
      if (receivedAtMillis <= 0L) return false
      val receiptAge = (nowMillis - receivedAtMillis).coerceAtLeast(0L)
      if (receiptAge > thresholdMs) return false
      if (observedAtMillis > 0L) {
        val observedAge = (nowMillis - observedAtMillis).coerceAtLeast(0L)
        if (observedAge > thresholdMs) return false
      }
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
      val parsed = runCatching { URI(cleanBase) }.getOrNull()
      val segments = parsed?.path?.split('/')?.filter { it.isNotBlank() }.orEmpty()
      val endsOrHasPnrSegment = segments.any { it.equals("pnr", ignoreCase = true) }
      return if (endsOrHasPnrSegment) "$cleanBase/$pnrNumber" else "$cleanBase/pnr/$pnrNumber"
    }
  }
}
