package com.railradar.android.data.remote

import com.railradar.android.domain.model.RailPhotoItem
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import java.net.URLEncoder
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Fetches real Indian Railways photography from Wikimedia Commons with CC-BY-SA attribution.
 * Zero API keys required; caches resolved URLs in memory and degrades cleanly offline.
 */
class WikimediaPhotoClient {

  private val client = HttpClient(OkHttp) {
    expectSuccess = false
    engine {
      config {
        connectTimeout(6, TimeUnit.SECONDS)
        readTimeout(10, TimeUnit.SECONDS)
        followRedirects(false)
        followSslRedirects(false)
      }
    }
  }

  private val cache = Collections.synchronizedMap(
    object : LinkedHashMap<String, ResolvedPhoto>(64, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedPhoto>?): Boolean = size > 128
    },
  )

  private val allowedMimes = setOf("image/jpeg", "image/png", "image/webp")

  private fun cleanHtmlText(raw: String): String =
    android.text.Html.fromHtml(raw, android.text.Html.FROM_HTML_MODE_LEGACY).toString()
      .replace(Regex("\\s+"), " ")
      .trim()

  private fun sortedPages(pages: JSONObject): List<JSONObject> {
    val list = mutableListOf<JSONObject>()
    val keys = pages.keys()
    while (keys.hasNext()) {
      pages.optJSONObject(keys.next())?.let(list::add)
    }
    list.sortBy { it.optInt("index", Int.MAX_VALUE) }
    return list
  }

  data class ResolvedPhoto(
    val thumbnailUrl: String,
    val fullUrl: String,
    val attribution: String,
  )

  suspend fun searchPhoto(query: String): ResolvedPhoto? = withContext(Dispatchers.IO) {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return@withContext null
    cache[cleanQuery]?.let { return@withContext it }

    try {
      val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
      val url =
        "https://commons.wikimedia.org/w/api.php?action=query&format=json&origin=*" +
          "&generator=search&gsrnamespace=6&gsrlimit=6&gsrsearch=$encoded" +
          "&prop=imageinfo&iiprop=url|mime|extmetadata&iiurlwidth=720"
      val response = client.get(url) {
        header("User-Agent", "RailRadarAndroid/2.0 (IndianRailways3DRadar)")
      }
      if (!response.status.isSuccess()) return@withContext null
      val body = response.bodyAsText()
      val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return@withContext null
      for (page in sortedPages(pages)) {
        val iiArr = page.optJSONArray("imageinfo") ?: continue
        val ii = iiArr.optJSONObject(0) ?: continue
        val mime = ii.optString("mime", "").lowercase(java.util.Locale.US)
        if (mime.isNotBlank() && mime !in allowedMimes) continue
        val thumb = ii.optString("thumburl", "").takeIf { isAllowedImageUrl(it) }.orEmpty()
        val full = ii.optString("url", "").takeIf { isAllowedImageUrl(it) }.orEmpty()
        if (thumb.isBlank() && full.isBlank()) continue
        val ext = ii.optJSONObject("extmetadata")
        val license = ext?.optJSONObject("LicenseShortName")?.optString("value", "CC-BY-SA") ?: "CC-BY-SA"
        val artistRaw = ext?.optJSONObject("Artist")?.optString("value", "Wikimedia Commons") ?: "Wikimedia Commons"
        val artist = cleanHtmlText(artistRaw).take(48).ifBlank { "Wikimedia Commons" }
        val resolved = ResolvedPhoto(
          thumbnailUrl = thumb.ifBlank { full },
          fullUrl = full.ifBlank { thumb },
          attribution = "$artist · $license · Wikimedia Commons",
        )
        cache[cleanQuery] = resolved
        return@withContext resolved
      }
      null
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Throwable) {
      null
    }
  }

  suspend fun searchPhotos(query: String, limit: Int = 8): List<RailPhotoItem> = withContext(Dispatchers.IO) {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return@withContext emptyList()
    val safeLimit = limit.coerceIn(1, 20)

    try {
      val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
      val url =
        "https://commons.wikimedia.org/w/api.php?action=query&format=json&origin=*" +
          "&generator=search&gsrnamespace=6&gsrlimit=$safeLimit&gsrsearch=$encoded" +
          "&prop=imageinfo&iiprop=url|mime|extmetadata|size&iiurlwidth=720"
      val response = client.get(url) {
        header("User-Agent", "RailRadarAndroid/2.0 (IndianRailways3DRadar)")
      }
      if (!response.status.isSuccess()) return@withContext emptyList()
      val body = response.bodyAsText()
      val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return@withContext emptyList()
      val results = mutableListOf<RailPhotoItem>()
      val seenUrls = mutableSetOf<String>()
      for (page in sortedPages(pages)) {
        val titleRaw = page.optString("title", "").removePrefix("File:")
        val iiArr = page.optJSONArray("imageinfo") ?: continue
        val ii = iiArr.optJSONObject(0) ?: continue
        val mime = ii.optString("mime", "").lowercase(java.util.Locale.US)
        if (mime.isNotBlank() && mime !in allowedMimes) continue
        val thumb = ii.optString("thumburl", "").takeIf { isAllowedImageUrl(it) }.orEmpty()
        val full = ii.optString("url", "").takeIf { isAllowedImageUrl(it) }.orEmpty()
        if (thumb.isBlank() && full.isBlank()) continue
        val finalThumb = thumb.ifBlank { full }
        if (!seenUrls.add(finalThumb)) continue
        val ext = ii.optJSONObject("extmetadata")
        val license = ext?.optJSONObject("LicenseShortName")?.optString("value", "CC-BY-SA") ?: "CC-BY-SA"
        val artistRaw = ext?.optJSONObject("Artist")?.optString("value", "Wikimedia Commons") ?: "Wikimedia Commons"
        val artist = cleanHtmlText(artistRaw).take(48).ifBlank { "Wikimedia Commons" }
        val descRaw = ext?.optJSONObject("ImageDescription")?.optString("value", "") ?: ""
        val desc = cleanHtmlText(descRaw).take(120)
        val cleanTitle = titleRaw.substringBeforeLast('.').replace('_', ' ').trim().take(64)
          .ifBlank { cleanQuery }
        val w = ii.optInt("width", 0)
        val h = ii.optInt("height", 0)
        val dims = if (w > 0 && h > 0) "${w}x${h} px · $license" else license
        results.add(
          RailPhotoItem(
            id = "wiki_${page.optLong("pageid", finalThumb.hashCode().toLong())}",
            title = cleanTitle,
            subtitle = desc.ifBlank { "Wikimedia Commons search: $cleanQuery" },
            category = com.railradar.android.domain.model.PhotoCategory.ALL,
            wikiTitle = titleRaw.ifBlank { cleanQuery },
            thumbnailUrl = finalThumb,
            fullUrl = full.ifBlank { finalThumb },
            attribution = "$artist · $license · Wikimedia Commons",
            specs = dims,
          ),
        )
      }
      results
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Throwable) {
      emptyList()
    }
  }

  suspend fun hydrateArchiveItem(item: RailPhotoItem): RailPhotoItem {
    if (item.thumbnailUrl.isNotBlank()) return item
    val resolved = searchPhoto(item.wikiTitle) ?: return item
    return item.copy(
      thumbnailUrl = resolved.thumbnailUrl,
      fullUrl = resolved.fullUrl,
      attribution = resolved.attribution,
    )
  }

  fun close() {
    runCatching { client.close() }
  }

  companion object {
    internal fun isAllowedImageUrl(url: String): Boolean {
      return url.startsWith("https://upload.wikimedia.org/", ignoreCase = true)
    }
  }
}
