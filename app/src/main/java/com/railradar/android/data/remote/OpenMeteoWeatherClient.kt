package com.railradar.android.data.remote

import com.railradar.android.domain.model.WeatherSnapshot
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Free, keyless Open-Meteo client fetching live temperature, fog, and precipitation
 * along the followed train's coordinate to drive 3D fog/mist and monsoon rain particles.
 */
class OpenMeteoWeatherClient {

  private val client = HttpClient(OkHttp) {
    expectSuccess = false
    engine {
      config {
        connectTimeout(6, TimeUnit.SECONDS)
        readTimeout(8, TimeUnit.SECONDS)
        callTimeout(10, TimeUnit.SECONDS)
        followRedirects(false)
        followSslRedirects(false)
      }
    }
  }

  private data class CachedWeather(val snapshot: WeatherSnapshot, val fetchedAtMillis: Long)
  private val cache = ConcurrentHashMap<String, CachedWeather>()

  suspend fun fetchWeather(lat: Double, lon: Double): WeatherSnapshot = withContext(Dispatchers.IO) {
    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
      return@withContext WeatherSnapshot(conditionLabel = "Clear", isOfflineFallback = true)
    }
    val gridKey = "${(lat * 4).roundToInt() / 4.0},${(lon * 4).roundToInt() / 4.0}"
    val now = System.currentTimeMillis()
    cache[gridKey]?.let { hit ->
      if (now - hit.fetchedAtMillis < CACHE_TTL_MS) return@withContext hit.snapshot
    }
    if (cache.size > 128) {
      cache.entries.removeIf { now - it.value.fetchedAtMillis >= CACHE_TTL_MS }
    }

    try {
      val url =
        "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
          "&current=temperature_2m,precipitation,weather_code,visibility&timezone=Asia%2FKolkata"
      val response = client.get(url)
      if (!response.status.isSuccess()) {
        return@withContext WeatherSnapshot(conditionLabel = "Clear", isOfflineFallback = true)
      }
      val body = response.bodyAsText()
      val root = JSONObject(body)
      val current = root.optJSONObject("current") ?: return@withContext WeatherSnapshot(isOfflineFallback = true)
      val tempC = if (!current.isNull("temperature_2m")) {
        current.optDouble("temperature_2m").takeIf { it.isFinite() }?.roundToInt()
      } else {
        null
      }
      val precip = if (!current.isNull("precipitation")) current.optDouble("precipitation", 0.0).takeIf { it.isFinite() } ?: 0.0 else 0.0
      val code = current.optInt("weather_code", 0)
      val visM = if (!current.isNull("visibility")) current.optDouble("visibility", 10_000.0).takeIf { it.isFinite() } ?: 10_000.0 else 10_000.0
      val snapshot = mapWmoToWeather(code, tempC, precip, visM)
      cache[gridKey] = CachedWeather(snapshot, now)
      snapshot
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Throwable) {
      WeatherSnapshot(conditionLabel = "Clear", isOfflineFallback = true)
    }
  }

  fun close() {
    runCatching { client.close() }
  }

  companion object {
    private const val CACHE_TTL_MS = 5 * 60 * 1000L

    fun mapWmoToWeather(wmoCode: Int, tempC: Int?, precipitationMm: Double, visibilityMeters: Double): WeatherSnapshot {
      val (label, baseFog, baseRain) = when (wmoCode) {
        0 -> Triple("Clear", 0.0f, 0.0f)
        1, 2 -> Triple("Partly Cloudy", 0.04f, 0.0f)
        3 -> Triple("Overcast", 0.14f, 0.0f)
        45, 48 -> Triple("Fog / Mist", 0.85f, 0.0f)
        51, 53, 55 -> Triple("Drizzle", 0.30f, 0.32f)
        56, 57 -> Triple("Mist & Drizzle", 0.52f, 0.35f)
        61, 63, 66, 80, 81 -> Triple("Rain", 0.36f, 0.65f)
        65, 67, 82 -> Triple("Monsoon Rain", 0.50f, 0.95f)
        95, 96, 99 -> Triple("Thunderstorm", 0.58f, 1.0f)
        71, 73, 75, 77, 85, 86 -> Triple("Snow", 0.42f, 0.40f)
        else -> Triple("Clear", 0.0f, 0.0f)
      }
      val visFogBoost = when {
        visibilityMeters < 1000 -> 0.88f
        visibilityMeters < 3000 -> 0.55f
        visibilityMeters < 6000 -> 0.25f
        else -> 0.0f
      }
      val precipBoost = when {
        precipitationMm >= 4.0 -> 0.92f
        precipitationMm >= 1.0 -> 0.62f
        precipitationMm > 0.1 -> 0.32f
        else -> 0.0f
      }
      return WeatherSnapshot(
        conditionLabel = label,
        temperatureC = tempC,
        fogDensity = maxOf(baseFog, visFogBoost).coerceIn(0f, 1f),
        rainIntensity = maxOf(baseRain, precipBoost).coerceIn(0f, 1f),
        isOfflineFallback = false,
      )
    }
  }
}
