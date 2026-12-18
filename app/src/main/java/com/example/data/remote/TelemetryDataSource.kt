package com.example.data.remote

import com.example.core.geo.Haversine
import com.example.core.geo.TrackInterpolator
import com.example.data.local.IndiaRailCatalog
import com.example.data.local.TrainEntity
import com.example.domain.model.DataSourceMode
import com.example.domain.model.GeoPoint
import com.example.domain.model.LiveTrainTelemetry
import com.example.domain.model.RakeType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.serialization.kotlinx.json.json
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class RemoteTrainTelemetryDto(
  val trainNumber: String,
  val trainName: String,
  val rakeType: String = "EXPRESS_LHB",
  val latitude: Double,
  val longitude: Double,
  val bearingDegrees: Float = 0f,
  val speedKmh: Int = 0,
  val delayMinutes: Int = 0,
  val nextStationCode: String = "",
  val nextStationEtaMillis: Long = 0L,
  val platformNumber: String? = null,
  val routeProgressRatio: Float = 0.5f,
  val lastUpdatedMillis: Long = System.currentTimeMillis(),
)

interface TelemetryDataSource {
  fun streamTelemetry(
    trains: List<TrainEntity>,
    frameIntervalMillis: Long,
    apiEndpoint: String,
    apiKey: String,
    isOnline: Boolean,
  ): Flow<Pair<DataSourceMode, List<LiveTrainTelemetry>>>
}

class KtorAndSimulatedTelemetryDataSource : TelemetryDataSource {

  private val httpClient = HttpClient(OkHttp) {
    engine {
      config {
        connectTimeout(5, TimeUnit.SECONDS)
        readTimeout(5, TimeUnit.SECONDS)
      }
    }
    install(ContentNegotiation) {
      json(
        Json {
          ignoreUnknownKeys = true
          isLenient = true
        },
      )
    }
  }

  private data class CachedCorridor(
    val train: TrainEntity,
    val rakeType: RakeType,
    val polyline: List<GeoPoint>,
    val cumulativeMeters: DoubleArray,
    val totalMeters: Double,
    val haltCodes: List<String>,
    val haltDistancesMeters: List<Double>,
  )

  override fun streamTelemetry(
    trains: List<TrainEntity>,
    frameIntervalMillis: Long,
    apiEndpoint: String,
    apiKey: String,
    isOnline: Boolean,
  ): Flow<Pair<DataSourceMode, List<LiveTrainTelemetry>>> = flow {
    val corridors = trains.map { entity ->
      val poly = IndiaRailCatalog.decodePolyline(entity.polylineJson)
      val cum = Haversine.cumulativeDistances(poly)
      val halts = IndiaRailCatalog.decodeHalts(entity.haltsJson, entity.initialProgressRatio)
      val totalMeters = cum.lastOrNull()?.coerceAtLeast(1000.0) ?: 1000.0
      val maxKm = halts.lastOrNull()?.distanceKm?.coerceAtLeast(1) ?: 1
      CachedCorridor(
        train = entity,
        rakeType = runCatching { RakeType.valueOf(entity.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB),
        polyline = poly,
        cumulativeMeters = cum,
        totalMeters = totalMeters,
        haltCodes = halts.map { it.stationCode },
        haltDistancesMeters = halts.map { (it.distanceKm.toDouble() / maxKm.toDouble()) * totalMeters },
      )
    }

    val progressByTrain = corridors.associate { it.train.trainNumber to it.train.initialProgressRatio }.toMutableMap()
    var lastTickMillis = System.currentTimeMillis()
    var lastApiPollMillis = 0L
    var remoteSnapshot: Map<String, RemoteTrainTelemetryDto> = emptyMap()
    var activeMode = if (isOnline) DataSourceMode.SIMULATOR_ACTIVE else DataSourceMode.OFFLINE_DEAD_RECKONING

    while (currentCoroutineContext().isActive) {
      val now = System.currentTimeMillis()
      val elapsed = (now - lastTickMillis).coerceIn(16L, 250L)
      lastTickMillis = now

      if (apiEndpoint.isNotBlank() && isOnline && now - lastApiPollMillis >= 15_000L) {
        lastApiPollMillis = now
        val fetched = runCatching {
          httpClient.get(apiEndpoint) {
            if (apiKey.isNotBlank()) {
              header("X-Api-Key", apiKey)
              header("Authorization", "Bearer $apiKey")
            }
          }.body<List<RemoteTrainTelemetryDto>>()
        }.getOrNull()

        if (!fetched.isNullOrEmpty()) {
          remoteSnapshot = fetched.associateBy { it.trainNumber }
          fetched.forEach { dto ->
            progressByTrain[dto.trainNumber] = dto.routeProgressRatio.coerceIn(0f, 1f)
          }
          activeMode = DataSourceMode.LIVE_API_CONNECTED
        } else {
          activeMode = DataSourceMode.SIMULATOR_ACTIVE
        }
      } else {
        activeMode = when {
          !isOnline -> DataSourceMode.OFFLINE_DEAD_RECKONING
          remoteSnapshot.isNotEmpty() && apiEndpoint.isNotBlank() -> DataSourceMode.LIVE_API_CONNECTED
          else -> DataSourceMode.SIMULATOR_ACTIVE
        }
      }

      val frame = corridors.map { corridor ->
        val remote = remoteSnapshot[corridor.train.trainNumber]
        val currentRatio = progressByTrain[corridor.train.trainNumber] ?: corridor.train.initialProgressRatio
        val speedVariation = ((now / 7000L + corridor.train.trainNumber.hashCode()) % 9).toInt() - 4
        val liveSpeed = (remote?.speedKmh ?: (corridor.train.averageSpeedKmh + speedVariation))
          .coerceIn(18, corridor.train.maxSpeedKmh)

        val visualSpeedMultiplier = 22
        val nextRatio = TrackInterpolator.advanceProgress(
          currentProgressRatio = currentRatio,
          speedKmh = liveSpeed * visualSpeedMultiplier,
          totalRouteMeters = corridor.totalMeters,
          elapsedMillis = elapsed,
        )
        progressByTrain[corridor.train.trainNumber] = nextRatio

        val sample = TrackInterpolator.sampleAlongPolyline(
          polyline = corridor.polyline,
          cumulativeMeters = corridor.cumulativeMeters,
          progressRatio = nextRatio,
        )

        val coveredMeters = nextRatio.toDouble() * corridor.totalMeters
        val nextIdx = corridor.haltDistancesMeters.indexOfFirst { it > coveredMeters }
          .let { if (it < 0) corridor.haltCodes.lastIndex else it }
          .coerceAtLeast(0)
        val nextCode = remote?.nextStationCode?.takeIf { it.isNotBlank() }
          ?: corridor.haltCodes.getOrElse(nextIdx) { corridor.train.destinationCode }
        val remainingMeters = (corridor.haltDistancesMeters.getOrElse(nextIdx) { corridor.totalMeters } - coveredMeters)
          .coerceAtLeast(500.0)
        val etaMillis = remote?.nextStationEtaMillis?.takeIf { it > 0L }
          ?: (now + ((remainingMeters / ((liveSpeed / 3.6).coerceAtLeast(5.0))) * 1000.0).toLong())

        LiveTrainTelemetry(
          trainNumber = corridor.train.trainNumber,
          trainName = corridor.train.trainName,
          rakeType = corridor.rakeType,
          latitude = sample.latitude,
          longitude = sample.longitude,
          bearingDegrees = sample.bearingDegrees,
          speedKmh = liveSpeed,
          delayMinutes = remote?.delayMinutes ?: corridor.train.defaultDelayMinutes,
          nextStationCode = nextCode,
          nextStationEtaMillis = etaMillis,
          platformNumber = remote?.platformNumber ?: ((nextIdx % 6) + 1).toString(),
          routeProgressRatio = nextRatio,
          lastUpdatedMillis = now,
          originCode = corridor.train.originCode,
          destinationCode = corridor.train.destinationCode,
          corridorId = corridor.train.corridorId,
        )
      }

      emit(activeMode to frame)
      delay(frameIntervalMillis)
    }
  }.flowOn(Dispatchers.Default)
}
