package com.railradar.android.data.repository

import com.railradar.android.core.network.NetworkMonitor
import com.railradar.android.data.remote.NtesClient
import com.railradar.android.data.remote.NtesException
import com.railradar.android.data.remote.ntesAlertMessage
import com.railradar.android.data.remote.parseNtesExceptions
import com.railradar.android.data.remote.parseNtesInstances
import com.railradar.android.data.remote.parseNtesLiveStatus
import com.railradar.android.data.remote.parseNtesStationBoard
import com.railradar.android.data.remote.parseNtesTrainsBetween
import com.railradar.android.domain.model.NtesBetweenRow
import com.railradar.android.domain.model.NtesExceptionCategory
import com.railradar.android.domain.model.NtesExceptionEntry
import com.railradar.android.domain.model.NtesExceptionInfo
import com.railradar.android.domain.model.NtesExceptionSummary
import com.railradar.android.domain.model.NtesRunStatus
import com.railradar.android.domain.model.NtesStationBoard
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

  @Suppress("UNCHECKED_CAST")
  private suspend fun <T> cached(key: String, ttlMillis: Long, loader: suspend () -> T): T {
    val now = System.currentTimeMillis()
    (cache[key] as? CacheEntry<T>)?.let { hit ->
      if (now < hit.expiresAtMillis) return hit.value
    }
    if (cache.size >= 120) {
      cache.entries.removeIf { now >= it.value.expiresAtMillis }
      if (cache.size >= 120) {
        cache.keys.firstOrNull()?.let { cache.remove(it) }
      }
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

  private fun requireLivePayload(payload: JsonObject) {
    // NTES answers HTTP 200 with AlertMsg instead of error codes. A live
    // status without its STNS list plus an alert is a genuine failure;
    // anything else is usable.
    val alert = ntesAlertMessage(payload)
    if (alert != null && payload.get("STNS") == null) {
      throw NtesException(alert)
    }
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

  override suspend fun getHubExceptionSummary(
    stationCodes: List<String>,
    probeTrainNumbers: List<String>,
  ): Result<NtesExceptionSummary> = guarded {
    val hubs = stationCodes
      .map { it.trim().uppercase(Locale.US) }
      .filter { it.length in 2..6 }
      .distinct()
      .take(4)
      .ifEmpty { listOf("NDLS", "HWH", "CSMT", "MAS") }

    val probes = probeTrainNumbers
      .map { it.trim().filter(Char::isDigit) }
      .filter { it.length == 5 }
      .distinct()
      .take(4)

    val cacheKey = "hub_excp:${hubs.joinToString(",")}|${probes.joinToString(",")}"
    cached(cacheKey, 2 * 60_000L) {
      val now = System.currentTimeMillis()
      val deduped = LinkedHashMap<String, NtesExceptionEntry>()
      val succeededHubs = mutableListOf<String>()
      var lastError: Exception? = null

      hubs.forEach { code ->
        try {
          val payload = cached("board:$code:4", 45_000L) { client.stationBoard(code, 4) }
          val board = parseNtesStationBoard(payload)
          succeededHubs += code
          board.rows.forEach { row ->
            val route = listOf(row.sourceCode, row.destinationCode)
              .filter { it.isNotBlank() }
              .joinToString(" → ")
            if (row.isCancelled) {
              val key = "${row.trainNumber}|CANCELLED"
              deduped.putIfAbsent(
                key,
                NtesExceptionEntry(
                  trainNumber = row.trainNumber,
                  trainName = row.trainName.ifBlank { "Train ${row.trainNumber}" },
                  category = NtesExceptionCategory.CANCELLED,
                  routeLabel = route,
                  detail = "Reported cancelled on NTES live board at $code",
                  stationCode = code,
                  detectedAtMillis = now,
                ),
              )
            }
            if (row.isDiverted) {
              val key = "${row.trainNumber}|DIVERTED"
              deduped.putIfAbsent(
                key,
                NtesExceptionEntry(
                  trainNumber = row.trainNumber,
                  trainName = row.trainName.ifBlank { "Train ${row.trainNumber}" },
                  category = NtesExceptionCategory.DIVERTED,
                  routeLabel = route,
                  detail = "Reported diverted on NTES live board at $code",
                  stationCode = code,
                  detectedAtMillis = now,
                ),
              )
            }
          }
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
          throw cancellation
        } catch (failure: Exception) {
          lastError = failure
        }
      }

      probes.forEach { number ->
        try {
          val payload = cached("excp:$number", 5 * 60_000L) { client.exceptions(number) }
          val info = parseNtesExceptions(payload)
          if (info.hasExceptions) {
            val category = classifyExceptionMessage(info.message)
            val key = "${info.trainNumber.ifBlank { number }}|${category.name}"
            deduped.putIfAbsent(
              key,
              NtesExceptionEntry(
                trainNumber = info.trainNumber.ifBlank { number },
                trainName = info.trainName.ifBlank { "Train $number" },
                category = category,
                routeLabel = info.daysOfRun,
                detail = info.message,
                stationCode = hubs.firstOrNull().orEmpty(),
                detectedAtMillis = now,
              ),
            )
          }
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          // Non-fatal: keep hub scan results even if a single train probe times out.
        }
      }

      if (succeededHubs.isEmpty()) {
        lastError?.let { throw it }
      }

      val entries = deduped.values.toList()
      NtesExceptionSummary(
        cancelledCount = entries.count { it.category == NtesExceptionCategory.CANCELLED },
        divertedCount = entries.count { it.category == NtesExceptionCategory.DIVERTED },
        rescheduledCount = entries.count { it.category == NtesExceptionCategory.RESCHEDULED },
        partCancelCount = entries.count { it.category == NtesExceptionCategory.PART_CANCEL },
        entries = entries,
        scannedStations = succeededHubs,
        scannedAtMillis = now,
      )
    }
  }

  private fun classifyExceptionMessage(message: String): NtesExceptionCategory {
    val lower = message.lowercase(Locale.US)
    return when {
      lower.contains("part") && lower.contains("cancel") -> NtesExceptionCategory.PART_CANCEL
      lower.contains("short term") || lower.contains("short orig") -> NtesExceptionCategory.PART_CANCEL
      lower.contains("cancel") -> NtesExceptionCategory.CANCELLED
      lower.contains("divert") -> NtesExceptionCategory.DIVERTED
      else -> NtesExceptionCategory.RESCHEDULED
    }
  }

  fun close() = client.close()
}
