package com.railradar.android.data.repository

import com.railradar.android.core.network.NetworkMonitor
import com.railradar.android.data.remote.NtesClient
import com.railradar.android.data.remote.NtesException
import com.railradar.android.data.remote.ntesAlertMessage
import com.railradar.android.data.remote.parseNtesExceptions
import com.railradar.android.data.remote.parseNtesInstances
import com.railradar.android.data.remote.parseNtesLiveStatus
import com.railradar.android.data.remote.parseNtesSearch
import com.railradar.android.data.remote.parseNtesStationBoard
import com.railradar.android.data.remote.parseNtesTrainsBetween
import com.railradar.android.domain.model.NtesBetweenRow
import com.railradar.android.domain.model.NtesExceptionInfo
import com.railradar.android.domain.model.NtesRunStatus
import com.railradar.android.domain.model.NtesSearchHit
import com.railradar.android.domain.model.NtesStationBoard
import com.railradar.android.domain.model.NtesTrainInstances
import com.railradar.android.domain.repository.NtesRepository
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/**
 * Cached gateway to the official NTES (CRIS) realtime source. TTLs are
 * deliberately short for live values (20-45s) and long for schedule-shaped
 * values, so the app stays a polite citizen of a government endpoint while
 * still feeling instant across screens. Every call is honest about failure:
 * callers get a [Result.failure] with a user-readable message instead of
 * silently degrading live data into estimates.
 */
class NtesRepositoryImpl(
  private val client: NtesClient,
  private val networkMonitor: NetworkMonitor,
) : NtesRepository {

  private val istZone = ZoneId.of("Asia/Kolkata")
  private val cache = ConcurrentHashMap<String, CacheEntry<*>>()

  private data class CacheEntry<T>(val value: T, val expiresAtMillis: Long)

  private suspend fun <T> cached(key: String, ttlMillis: Long, loader: suspend () -> T): T {
    (cache[key] as? CacheEntry<T>)?.let { hit ->
      if (System.currentTimeMillis() < hit.expiresAtMillis) return hit.value
    }
    val value = loader()
    cache[key] = CacheEntry(value, System.currentTimeMillis() + ttlMillis)
    return value
  }

  private fun ensureOnline() {
    if (!networkMonitor.checkCurrentlyOnline()) {
      throw NtesException("Offline — official NTES live data needs internet; the bundled catalog keeps the radar working meanwhile")
    }
  }

  private suspend fun <T> guarded(block: suspend () -> T): Result<T> = withContext(Dispatchers.IO) {
    try {
      ensureOnline()
      Result.success(block())
    } catch (cancellation: kotlinx.coroutines.CancellationException) {
      throw cancellation
    } catch (failure: Exception) {
      Result.failure(failure)
    }
  }

  private fun istTodayLabel(): String =
    LocalDate.now(istZone).format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.US))

  private fun normalizeTrainNumber(raw: String): String {
    val digits = raw.trim().filter { it.isDigit() }
    require(digits.length == 5) { "Enter a 5-digit train number for official NTES lookups" }
    return digits
  }

  /** NTES start dates arrive in several shapes; canonical form is dd-MMM-yyyy. */
  private fun normalizeStartDate(raw: String): String {
    val value = raw.trim()
    if (value.isEmpty()) return istTodayLabel()
    val inputFormats = listOf("dd-MMM-yyyy", "yyyy-MM-dd", "dd-MM-yyyy", "dd/MM/yyyy", "d-MMM-yyyy", "MMM d, yyyy")
    for (format in inputFormats) {
      runCatching {
        LocalDate.parse(value, DateTimeFormatter.ofPattern(format, Locale.US))
      }.getOrNull()?.let { parsed ->
        return parsed.format(DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.US))
      }
    }
    return value
  }

  private fun requireLivePayload(payload: JsonObject) {
    // NTES answers HTTP 200 with AlertMsg instead of error codes. A live
    // status without its STNS list plus an alert is a genuine failure;
    // anything else is usable.
    val alert = ntesAlertMessage(payload)
    if (alert != null && payload.get("STNS") == null) {
      throw NtesException(alert)
    }
  }

  override suspend fun searchTrains(query: String): Result<List<NtesSearchHit>> = guarded {
    val trimmed = query.trim()
    require(trimmed.length >= 2) { "Type at least two characters to search NTES" }
    val payload = cached("search:$trimmed", 5 * 60_000L) { client.searchTrains(trimmed) }
    ntesAlertMessage(payload)?.let { alert -> require(payload.get("Trains") != null) { alert } }
    parseNtesSearch(payload)
  }

  override suspend fun getTrainInstances(trainNumber: String): Result<NtesTrainInstances> = guarded {
    val number = normalizeTrainNumber(trainNumber)
    val payload = cached("inst:$number", 60_000L) { client.getInstances(number) }
    ntesAlertMessage(payload)?.let { alert -> require(payload.get("vInstanceList") != null) { alert } }
    parseNtesInstances(payload)
  }

  override suspend fun getLiveRunStatus(
    trainNumber: String,
    startDateLabel: String,
  ): Result<NtesRunStatus> = guarded {
    val number = normalizeTrainNumber(trainNumber)
    val date = normalizeStartDate(startDateLabel.ifBlank { istTodayLabel() })
    val payload = cached("live:$number:$date", 20_000L) { client.liveStatus(number, date) }
    requireLivePayload(payload)
    parseNtesLiveStatus(payload)
  }

  override suspend fun getActiveRunStatus(trainNumber: String): Result<NtesRunStatus> = guarded {
    val number = normalizeTrainNumber(trainNumber)
    val instances = cached("inst:$number", 60_000L) { client.getInstances(number) }
    ntesAlertMessage(instances)?.let { alert -> require(instances.get("vInstanceList") != null) { alert } }
    val parsed = parseNtesInstances(instances)
    val activeDate = parsed.activeStartDate ?: istTodayLabel()
    val payload = cached("live:$number:$activeDate", 20_000L) { client.liveStatus(number, activeDate) }
    requireLivePayload(payload)
    parseNtesLiveStatus(payload)
  }

  override suspend fun getStationBoard(
    stationCode: String,
    windowHours: Int,
  ): Result<NtesStationBoard> = guarded {
    val code = stationCode.trim().uppercase(Locale.US)
    require(code.length in 2..6) { "Enter a valid station code (2-6 letters)" }
    val hours = windowHours.coerceIn(1, 12)
    val payload = cached("board:$code:$hours", 45_000L) { client.stationBoard(code, hours) }
    ntesAlertMessage(payload)?.let { alert -> require(payload.get("TrainsAtStation") != null) { alert } }
    parseNtesStationBoard(payload)
  }

  override suspend fun getTrainsBetween(
    fromCode: String,
    toCode: String,
  ): Result<List<NtesBetweenRow>> = guarded {
    val from = fromCode.trim().uppercase(Locale.US)
    val to = toCode.trim().uppercase(Locale.US)
    require(from.length in 2..6 && to.length in 2..6) { "Enter valid station codes (2-6 letters)" }
    require(from != to) { "Origin and destination must differ" }
    val payload = cached("btw:$from:$to", 10 * 60_000L) { client.trainsBetween(from, to) }
    parseNtesTrainsBetween(payload)
  }

  override suspend fun getTrainExceptions(trainNumber: String): Result<NtesExceptionInfo> = guarded {
    val number = normalizeTrainNumber(trainNumber)
    val payload = cached("excp:$number", 5 * 60_000L) { client.exceptions(number) }
    parseNtesExceptions(payload)
  }

  fun close() = client.close()
}
