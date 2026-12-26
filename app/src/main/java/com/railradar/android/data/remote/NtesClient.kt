package com.railradar.android.data.remote

import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * HTTP client for the official NTES (CRIS) mobile enquiry API. One method
 * per official sub-service; all of them POST an encrypted envelope to a
 * single endpoint and return the decoded JSON object for pure parsers in
 * [NtesParsers.kt] to consume. Failures surface as [NtesException] with a
 * user-presentable message, including NTES's own AlertMsg strings.
 */
class NtesClient {

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }

  private val client = HttpClient(OkHttp) {
    engine {
      config {
        connectTimeout(15, TimeUnit.SECONDS)
        readTimeout(20, TimeUnit.SECONDS)
        callTimeout(25, TimeUnit.SECONDS)
        followRedirects(false)
        followSslRedirects(false)
        retryOnConnectionFailure(true)
      }
    }
  }

  @Serializable
  private data class Envelope(val jsonIn: String? = null)

  /**
   * Encrypts `payload`, POSTs it, decrypts the response envelope and returns
   * the decoded JSON object. Retries once with brief jittered backoff on
   * transport errors because NTES connections are frequently dropped mid-flight.
   */
  private suspend fun request(payload: String): JsonObject {
    var lastError: Exception? = null
    repeat(2) { attempt ->
      try {
        return doRequest(payload)
      } catch (cancellation: kotlinx.coroutines.CancellationException) {
        throw cancellation
      } catch (failure: Exception) {
        lastError = failure
        if (attempt == 0) {
          val jitter = (0..180).random().toLong()
          kotlinx.coroutines.delay(350L + jitter)
        }
      }
    }
    throw NtesException(
      lastError?.message ?: "NTES could not be reached; try again in a moment",
    )
  }

  private suspend fun doRequest(payload: String): JsonObject {
    val wire = NtesWire.encode(payload)
    val response = client.post(NtesWire.BASE_URL) {
      header(HttpHeaders.UserAgent, NtesWire.MOBILE_USER_AGENT)
      contentType(ContentType.Application.Json)
      setBody(json.encodeToString(Envelope(jsonIn = wire)))
    }
    if (!response.status.isSuccess()) {
      throw NtesException("NTES responded with HTTP ${response.status.value}")
    }
    val text = response.bodyAsText().trim()
    if (text.isEmpty()) {
      throw NtesException("NTES returned an empty response — the service may be busy")
    }
    val envelope = runCatching { json.decodeFromString(Envelope.serializer(), text) }.getOrNull()
    val encryptedBody = envelope?.jsonIn
      ?: (runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()?.get("jsonIn") as? JsonPrimitive)?.content
    return when {
      encryptedBody != null -> {
        val plain = runCatching { NtesWire.decode(encryptedBody) }.getOrElse {
          throw NtesException("NTES response could not be decrypted; the format may have changed")
        }
        runCatching { json.parseToJsonElement(plain).jsonObject }.getOrElse {
          throw NtesException("NTES response was not valid JSON")
        }
      }
      else -> throw NtesException("NTES response format not recognised")
    }
  }

  private fun encoded(value: String): String =
    URLEncoder.encode(value.trim(), Charsets.UTF_8.name())

  /** GetTrainInstance — dated runs with running-state flags. */
  suspend fun getInstances(trainNumber: String): JsonObject =
    request("${NtesWire.SERVICE_PREFIX}GetTrainInstance&trainNo=${encoded(trainNumber)}")

  /** ShowFullRunJson — full official run status for one dated instance. */
  suspend fun liveStatus(trainNumber: String, startDateLabel: String): JsonObject =
    request("${NtesWire.SERVICE_PREFIX}ShowFullRunJson&trainNo=${encoded(trainNumber)}&startDate=${encoded(startDateLabel)}")

  /** TrainsAtStationJson — official arrivals/departures board window. */
  suspend fun stationBoard(stationCode: String, hours: Int): JsonObject =
    request("${NtesWire.SERVICE_PREFIX}TrainsAtStationJson&jStation=${encoded(stationCode)}&nHr=$hours&jToStation=")

  /** TrainBtwStnJson — official direct trains between two stations. */
  suspend fun trainsBetween(fromCode: String, toCode: String, trainType: String = "XXX"): JsonObject =
    request(
      "${NtesWire.SERVICE_PREFIX}TrainBtwStnJson&stnFrom=${encoded(fromCode)}&stnTo=${encoded(toCode)}&trainType=$trainType",
    )

  /** TrainExcpInfo — official cancellation/diversion/reschedule alerts. */
  suspend fun exceptions(trainNumber: String): JsonObject =
    request("${NtesWire.SERVICE_PREFIX}TrainExcpInfo&trainNo=${encoded(trainNumber)}")

  fun close() {
    client.close()
  }
}
