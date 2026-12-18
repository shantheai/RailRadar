package com.railradar.android.core.geo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class OsmBuildingFootprint(
  val centerLat: Double,
  val centerLon: Double,
  val widthMeters: Float,
  val depthMeters: Float,
  val heightMeters: Float,
)

data class RealMapContextSnapshot(
  val tileDataUri: String?,
  val mapSpanMeters: Float,
  val centerRightMeters: Float,
  val centerAheadMeters: Float,
  val tileCenterLat: Double,
  val tileCenterLon: Double,
  val buildings: List<OsmBuildingFootprint>,
)

/**
 * Streams real slippy map tiles (Carto Voyager / Dark Matter + OSM) and Overpass 3D building
 * footprints around a train's live GPS coordinates so Three.js and the native 3D fallback
 * mirror real streets, rivers, blocks, and structures aligned to true train heading.
 */
object RealMapContextProvider {
  private const val TILE_ZOOM = 16
  private const val MOSAIC_PX = 512

  private val tileMosaicCache = LruCache<String, CachedTileMosaic>(12)
  private val buildingsCache = LruCache<String, List<OsmBuildingFootprint>>(16)

  private data class CachedTileMosaic(
    val dataUri: String,
    val centerLat: Double,
    val centerLon: Double,
    val spanMeters: Float,
  )

  /**
   * Projects a geographic coordinate into the train's local horizontal plane:
   *  - first: `xRightMeters` (+ = starboard / right side of forward direction)
   *  - second: `zAheadMeters` (+ = directly ahead along `bearingDegrees`)
   */
  fun projectLatLonToTrainLocal(
    trainLat: Double,
    trainLon: Double,
    bearingDegrees: Float,
    targetLat: Double,
    targetLon: Double,
  ): Pair<Float, Float> {
    val cosLat = cos(Math.toRadians(trainLat)).coerceAtLeast(0.2)
    val dNorth = (targetLat - trainLat) * 111_320.0
    val dEast = (targetLon - trainLon) * 111_320.0 * cosLat
    val rad = Math.toRadians(bearingDegrees.toDouble())
    val sinB = sin(rad)
    val cosB = cos(rad)
    val zAhead = (dEast * sinB + dNorth * cosB).toFloat()
    val xRight = (dEast * cosB - dNorth * sinB).toFloat()
    return xRight to zAhead
  }

  suspend fun fetchMapContext(
    lat: Double,
    lon: Double,
    bearingDegrees: Float,
    isNight: Boolean,
  ): RealMapContextSnapshot = withContext(Dispatchers.IO) {
    val n = 2.0.pow(TILE_ZOOM)
    val xFrac = ((lon + 180.0) / 360.0) * n
    val latRad = Math.toRadians(lat.coerceIn(-85.0, 85.0))
    val yFrac = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0) * n
    val cxTile = floor(xFrac).toInt()
    val cyTile = floor(yFrac).toInt()

    val tileKey = "${TILE_ZOOM}_${cxTile}_${cyTile}_${if (isNight) "dark" else "day"}"
    val bldgKey = "${(lat * 250.0).roundToInt()}_${(lon * 250.0).roundToInt()}"

    val cachedMosaic = tileMosaicCache.get(tileKey)
    val cachedBuildings = buildingsCache.get(bldgKey)

    val (mosaic, buildings) = coroutineScope {
      val mosaicDeferred = async {
        cachedMosaic ?: fetchAndCompositeMosaic(cxTile, cyTile, lat, isNight)?.also {
          tileMosaicCache.put(tileKey, it)
        }
      }
      val buildingsDeferred = async {
        cachedBuildings ?: fetchNearbyOsmBuildings(lat, lon).also { list ->
          if (list.isNotEmpty()) buildingsCache.put(bldgKey, list)
        }
      }
      mosaicDeferred.await() to buildingsDeferred.await()
    }

    val tileCenterLat = mosaic?.centerLat ?: tileYToLat(cyTile + 0.5, n)
    val tileCenterLon = mosaic?.centerLon ?: tileXToLon(cxTile + 0.5, n)
    val spanMeters = mosaic?.spanMeters
      ?: ((40_075_016.686 * cos(latRad) / n) * 3.0).toFloat()

    val (centerRight, centerAhead) = projectLatLonToTrainLocal(
      trainLat = lat,
      trainLon = lon,
      bearingDegrees = bearingDegrees,
      targetLat = tileCenterLat,
      targetLon = tileCenterLon,
    )

    RealMapContextSnapshot(
      tileDataUri = mosaic?.dataUri,
      mapSpanMeters = spanMeters,
      centerRightMeters = centerRight,
      centerAheadMeters = centerAhead,
      tileCenterLat = tileCenterLat,
      tileCenterLon = tileCenterLon,
      buildings = buildings,
    )
  }

  private fun tileXToLon(x: Double, n: Double): Double = (x / n) * 360.0 - 180.0

  private fun tileYToLat(y: Double, n: Double): Double {
    val a = PI * (1.0 - 2.0 * y / n)
    return Math.toDegrees(kotlin.math.atan(kotlin.math.sinh(a)))
  }

  private suspend fun fetchAndCompositeMosaic(
    cxTile: Int,
    cyTile: Int,
    centerLat: Double,
    isNight: Boolean,
  ): CachedTileMosaic? = coroutineScope {
    val n = 2.0.pow(TILE_ZOOM)
    val maxTile = n.toInt() - 1
    val subHost = if (isNight) "a.basemaps.cartocdn.com/dark_all" else "a.basemaps.cartocdn.com/rastertiles/voyager"

    val jobs = (-1..1).flatMap { dy ->
      (-1..1).map { dx ->
        val tx = (cxTile + dx).coerceIn(0, maxTile)
        val ty = (cyTile + dy).coerceIn(0, maxTile)
        async {
          val bmp = downloadBitmap("https://$subHost/$TILE_ZOOM/$tx/$ty.png")
            ?: if (!isNight) downloadBitmap("https://tile.openstreetmap.org/$TILE_ZOOM/$tx/$ty.png") else null
          Triple(dx + 1, dy + 1, bmp)
        }
      }
    }

    val bitmaps = jobs.map { it.await() }
    val anyDownloaded = bitmaps.any { it.third != null }
    if (!anyDownloaded) return@coroutineScope null

    val out = Bitmap.createBitmap(MOSAIC_PX, MOSAIC_PX, Bitmap.Config.RGB_565)
    val canvas = Canvas(out)
    canvas.drawColor(if (isNight) 0xFF152033.toInt() else 0xFFDCE6DC.toInt())

    val cellSize = MOSAIC_PX / 3f
    bitmaps.forEach { (gx, gy, bmp) ->
      if (bmp != null) {
        val dst = Rect(
          (gx * cellSize).toInt(),
          (gy * cellSize).toInt(),
          ((gx + 1) * cellSize).toInt() + 1,
          ((gy + 1) * cellSize).toInt() + 1,
        )
        canvas.drawBitmap(bmp, null, dst, null)
        bmp.recycle()
      }
    }

    val baos = ByteArrayOutputStream()
    out.compress(Bitmap.CompressFormat.JPEG, 78, baos)
    out.recycle()
    val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

    val latRad = Math.toRadians(centerLat.coerceIn(-85.0, 85.0))
    val metersPerTile = (40_075_016.686 * cos(latRad)) / n
    CachedTileMosaic(
      dataUri = "data:image/jpeg;base64,$b64",
      centerLat = tileYToLat(cyTile + 0.5, n),
      centerLon = tileXToLon(cxTile + 0.5, n),
      spanMeters = (metersPerTile * 3.0).toFloat(),
    )
  }

  private fun downloadBitmap(urlStr: String): Bitmap? {
    var conn: HttpURLConnection? = null
    return try {
      conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        connectTimeout = 3_200
        readTimeout = 4_000
        setRequestProperty("User-Agent", "RailRadarAndroid/1.3 (+https://railradar.app)")
        setRequestProperty("Accept", "image/png,image/jpeg,image/*")
      }
      if (conn.responseCode in 200..299) {
        conn.inputStream.use { stream -> BitmapFactory.decodeStream(stream) }
      } else {
        null
      }
    } catch (_: Throwable) {
      null
    } finally {
      conn?.disconnect()
    }
  }

  private fun fetchNearbyOsmBuildings(lat: Double, lon: Double): List<OsmBuildingFootprint> {
    var conn: HttpURLConnection? = null
    return try {
      val latStr = "%.5f".format(java.util.Locale.US, lat)
      val lonStr = "%.5f".format(java.util.Locale.US, lon)
      val query = "[out:json][timeout:4];way[\"building\"](around:480,$latStr,$lonStr);out center bb qt 80;"
      val encoded = URLEncoder.encode(query, "UTF-8")
      conn = (URL("https://overpass-api.de/api/interpreter?data=$encoded").openConnection() as HttpURLConnection).apply {
        connectTimeout = 3_500
        readTimeout = 4_500
        setRequestProperty("User-Agent", "RailRadarAndroid/1.3 (+https://railradar.app)")
      }
      if (conn.responseCode !in 200..299) return emptyList()
      val raw = conn.inputStream.bufferedReader().use { it.readText() }
      val root = JSONObject(raw)
      val elements = root.optJSONArray("elements") ?: return emptyList()
      val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.2)
      val result = ArrayList<OsmBuildingFootprint>(elements.length())
      for (i in 0 until elements.length()) {
        val el = elements.optJSONObject(i) ?: continue
        val center = el.optJSONObject("center") ?: continue
        val bounds = el.optJSONObject("bounds") ?: continue
        val cLat = center.optDouble("lat", Double.NaN)
        val cLon = center.optDouble("lon", Double.NaN)
        if (cLat.isNaN() || cLon.isNaN()) continue
        val wM = ((bounds.optDouble("maxlon", cLon) - bounds.optDouble("minlon", cLon)) * 111_320.0 * cosLat)
          .toFloat()
          .coerceIn(6f, 64f)
        val dM = ((bounds.optDouble("maxlat", cLat) - bounds.optDouble("minlat", cLat)) * 111_320.0)
          .toFloat()
          .coerceIn(6f, 64f)
        val tags = el.optJSONObject("tags")
        val rawH = tags?.optString("height", "")?.replace("m", "", ignoreCase = true)?.trim()?.toFloatOrNull()
        val levels = tags?.optString("building:levels", "")?.trim()?.toFloatOrNull()
        val hM = (rawH ?: levels?.times(3.5f) ?: (8.5f + ((i * 3) % 14))).coerceIn(5f, 58f)
        result.add(
          OsmBuildingFootprint(
            centerLat = cLat,
            centerLon = cLon,
            widthMeters = wM,
            depthMeters = dM,
            heightMeters = hM,
          ),
        )
      }
      result
    } catch (_: Throwable) {
      emptyList()
    } finally {
      conn?.disconnect()
    }
  }
}
