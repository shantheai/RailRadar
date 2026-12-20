package com.railradar.android.data.remote

import com.railradar.android.domain.model.RailPhotoItem
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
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
  }

  private val cache = ConcurrentHashMap<String, ResolvedPhoto>()

  data class ResolvedPhoto(
    val thumbnailUrl: String,
    val fullUrl: String,
    val attribution: String,
  )

  suspend fun searchPhoto(query: String): ResolvedPhoto? = withContext(Dispatchers.IO) {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return@withContext null
    cache[cleanQuery]?.let { return@withContext it }

    runCatching {
      val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
      val url =
        "https://commons.wikimedia.org/w/api.php?action=query&format=json&origin=*" +
          "&generator=search&gsrnamespace=6&gsrlimit=3&gsrsearch=$encoded" +
          "&prop=imageinfo&iiprop=url|extmetadata&iiurlwidth=720"
      val body = client.get(url) {
        header("User-Agent", "RailRadarAndroid/2.0 (IndianRailways3DRadar)")
      }.bodyAsText()
      val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return@withContext null
      val keys = pages.keys()
      while (keys.hasNext()) {
        val page = pages.optJSONObject(keys.next()) ?: continue
        val iiArr = page.optJSONArray("imageinfo") ?: continue
        val ii = iiArr.optJSONObject(0) ?: continue
        val thumb = ii.optString("thumburl", "")
        val full = ii.optString("url", thumb)
        if (thumb.isBlank() && full.isBlank()) continue
        if (full.endsWith(".svg", true) || full.endsWith(".pdf", true)) continue
        val ext = ii.optJSONObject("extmetadata")
        val license = ext?.optJSONObject("LicenseShortName")?.optString("value", "CC-BY-SA") ?: "CC-BY-SA"
        val artistRaw = ext?.optJSONObject("Artist")?.optString("value", "Wikimedia Commons") ?: "Wikimedia Commons"
        val artist = artistRaw.replace(Regex("<[^>]*>"), "").trim().take(48).ifBlank { "Wikimedia Commons" }
        val resolved = ResolvedPhoto(
          thumbnailUrl = thumb.ifBlank { full },
          fullUrl = full.ifBlank { thumb },
          attribution = "$artist · $license · Wikimedia Commons",
        )
        cache[cleanQuery] = resolved
        return@withContext resolved
      }
      null
    }.getOrNull()
  }

  suspend fun searchPhotos(query: String, limit: Int = 8): List<RailPhotoItem> = withContext(Dispatchers.IO) {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return@withContext emptyList()
    val safeLimit = limit.coerceIn(1, 20)

    runCatching {
      val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
      val url =
        "https://commons.wikimedia.org/w/api.php?action=query&format=json&origin=*" +
          "&generator=search&gsrnamespace=6&gsrlimit=$safeLimit&gsrsearch=$encoded" +
          "&prop=imageinfo&iiprop=url|extmetadata|size&iiurlwidth=720"
      val body = client.get(url) {
        header("User-Agent", "RailRadarAndroid/2.0 (IndianRailways3DRadar)")
      }.bodyAsText()
      val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return@withContext emptyList()
      val results = mutableListOf<RailPhotoItem>()
      val seenUrls = mutableSetOf<String>()
      val keys = pages.keys()
      while (keys.hasNext()) {
        val page = pages.optJSONObject(keys.next()) ?: continue
        val titleRaw = page.optString("title", "").removePrefix("File:")
        val iiArr = page.optJSONArray("imageinfo") ?: continue
        val ii = iiArr.optJSONObject(0) ?: continue
        val thumb = ii.optString("thumburl", "")
        val full = ii.optString("url", thumb)
        if (thumb.isBlank() && full.isBlank()) continue
        if (full.endsWith(".svg", true) || full.endsWith(".pdf", true)) continue
        val finalThumb = thumb.ifBlank { full }
        if (!seenUrls.add(finalThumb)) continue
        val ext = ii.optJSONObject("extmetadata")
        val license = ext?.optJSONObject("LicenseShortName")?.optString("value", "CC-BY-SA") ?: "CC-BY-SA"
        val artistRaw = ext?.optJSONObject("Artist")?.optString("value", "Wikimedia Commons") ?: "Wikimedia Commons"
        val artist = artistRaw.replace(Regex("<[^>]*>"), "").trim().take(48).ifBlank { "Wikimedia Commons" }
        val descRaw = ext?.optJSONObject("ImageDescription")?.optString("value", "") ?: ""
        val desc = descRaw.replace(Regex("<[^>]*>"), "").replace(Regex("\\s+"), " ").trim().take(120)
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
    }.getOrDefault(emptyList())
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
}
