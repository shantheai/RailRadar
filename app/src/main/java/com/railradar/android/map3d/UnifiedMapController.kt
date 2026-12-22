package com.railradar.android.map3d

import android.webkit.WebView
import com.railradar.android.domain.model.FollowCameraAngle
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.RealMapStyle
import org.json.JSONArray
import org.json.JSONObject

data class CorridorTrackLine(
  val corridorId: String,
  val electrification: String,
  val points: List<GeoPoint>,
  val isVerifiedTrack: Boolean = false,
)

/**
 * Single controller for the unified MapLibre GL JS + Three.js WebGL2 engine.
 * Dispatches JS commands safely to the hardware-accelerated WebView on the main thread.
 */
class UnifiedMapController {

  private var webView: WebView? = null
  private val pendingQueue = ArrayDeque<String>()
  private var isReady: Boolean = false

  fun attach(view: WebView) {
    webView = view
  }

  fun markReady() {
    isReady = true
    val view = webView ?: return
    while (pendingQueue.isNotEmpty()) {
      val script = pendingQueue.removeFirst()
      view.evaluateJavascript(script, null)
    }
  }

  fun detach() {
    webView = null
    isReady = false
    pendingQueue.clear()
  }

  fun detachIf(view: WebView) {
    if (webView === view) {
      webView = null
      isReady = false
      pendingQueue.clear()
    }
  }

  internal fun execJs(script: String) {
    val view = webView
    if (view != null && isReady) {
      view.post { view.evaluateJavascript(script, null) }
    } else {
      if (pendingQueue.size < 40) pendingQueue.addLast(script)
    }
  }

  fun setMapStyle(style: RealMapStyle, isNight: Boolean) {
    execJs("window.RailMapEngine && window.RailMapEngine.setMapStyle(${JSONObject.quote(style.jsKey)}, $isNight);")
  }

  fun setSatelliteProvider(provider: String) {
    val safe = if (provider.equals("ESRI", ignoreCase = true)) "ESRI" else "EOX"
    execJs("window.RailMapEngine && window.RailMapEngine.setSatelliteProvider(${JSONObject.quote(safe)});")
  }

  fun setStationDelays(delaysJson: String) {
    execJs("window.RailMapEngine && window.RailMapEngine.setStationDelays(${JSONObject.quote(delaysJson)});")
  }

  fun setOnline(isOnline: Boolean) {
    execJs("window.RailMapEngine && window.RailMapEngine.setOnline($isOnline);")
  }

  fun setAmbientHour(hourFloat: Float) {
    if (!hourFloat.isFinite()) return
    val safe = hourFloat.coerceIn(0f, 24f)
    execJs("window.RailMapEngine && window.RailMapEngine.setAmbientHour($safe);")
  }

  fun setPassportVisible(visible: Boolean) {
    execJs("window.RailMapEngine && window.RailMapEngine.setPassportVisible($visible);")
  }

  fun setDelayOverlayVisible(visible: Boolean) {
    execJs("window.RailMapEngine && window.RailMapEngine.setDelayOverlayVisible($visible);")
  }

  fun flyToIndiaOverview(reducedMotion: Boolean = false) {
    execJs("window.RailMapEngine && window.RailMapEngine.flyToIndiaOverview($reducedMotion);")
  }

  fun flyToUserLocation(point: GeoPoint, reducedMotion: Boolean = false) {
    if (!point.latitude.isFinite() || !point.longitude.isFinite()) return
    if (point.latitude !in -90.0..90.0 || point.longitude !in -180.0..180.0) return
    execJs("window.RailMapEngine && window.RailMapEngine.setUserLocation(${point.latitude}, ${point.longitude});")
    flyToPoint(point, zoom = 14.8, pitch = 56.0, bearing = 0f, reducedMotion = reducedMotion)
  }

  fun flyToPoint(
    point: GeoPoint,
    zoom: Double = 14.5,
    pitch: Double = 58.0,
    bearing: Float = 0f,
    reducedMotion: Boolean = false,
  ) {
    if (!point.latitude.isFinite() || !point.longitude.isFinite()) return
    if (point.latitude !in -90.0..90.0 || point.longitude !in -180.0..180.0) return
    val safeZoom = if (zoom.isFinite()) zoom.coerceIn(2.0, 20.0) else 14.5
    val safePitch = if (pitch.isFinite()) pitch.coerceIn(0.0, 85.0) else 58.0
    val safeBearing = if (bearing.isFinite()) bearing else 0f
    execJs(
      "window.RailMapEngine && window.RailMapEngine.flyToPoint(${point.latitude}, ${point.longitude}, $safeZoom, $safePitch, $safeBearing, $reducedMotion);",
    )
  }

  fun toggle3DPerspective(reducedMotion: Boolean = false) {
    execJs("window.RailMapEngine && window.RailMapEngine.toggle3DPerspective($reducedMotion);")
  }

  fun enterFollowMode(mode: FollowCameraAngle, switchToSatellite: Boolean = true) {
    execJs("window.RailMapEngine && window.RailMapEngine.enterFollowMode(${JSONObject.quote(mode.jsKey)}, $switchToSatellite);")
  }

  fun exitFollowMode(keepSelected: Boolean) {
    execJs("window.RailMapEngine && window.RailMapEngine.exitFollowMode($keepSelected);")
  }

  fun setFollowCameraMode(mode: FollowCameraAngle) {
    execJs("window.RailMapEngine && window.RailMapEngine.setFollowCameraMode(${JSONObject.quote(mode.jsKey)});")
  }

  fun setWindowSide(sideKey: String) {
    execJs("window.RailMapEngine && window.RailMapEngine.setWindowSide(${JSONObject.quote(sideKey)});")
  }

  fun setSoundMuted(muted: Boolean) {
    execJs("window.RailMapEngine && window.RailMapEngine.setSoundMuted($muted);")
  }

  fun triggerHorn(isDiesel: Boolean = false) {
    execJs("window.RailMapEngine && window.RailMapEngine.triggerHorn($isDiesel);")
  }

  fun setRouteScrubber(ratio: Float?) {
    val valStr = if (ratio == null || !ratio.isFinite()) "-1" else ratio.coerceIn(0f, 1f).toString()
    execJs("window.RailMapEngine && window.RailMapEngine.setRouteScrubber($valStr);")
  }

  fun setWeatherEffect(fogDensity: Float, rainIntensity: Float) {
    val safeFog = if (fogDensity.isFinite()) fogDensity.coerceIn(0f, 1f) else 0f
    val safeRain = if (rainIntensity.isFinite()) rainIntensity.coerceIn(0f, 1f) else 0f
    execJs(
      "window.RailMapEngine && window.RailMapEngine.setWeatherEffect($safeFog, $safeRain);",
    )
  }

  fun setOncomingTrain(trainNumber: String?, rakeType: String = "EXPRESS_LHB", speedKmh: Int = 85, distanceM: Int = 340) {
    if (trainNumber.isNullOrBlank()) {
      execJs("window.RailMapEngine && window.RailMapEngine.setOncomingTrain(null);")
      return
    }
    val json = JSONObject()
      .put("trainNumber", trainNumber)
      .put("rakeType", rakeType)
      .put("speedKmh", speedKmh)
      .put("distanceM", distanceM)
      .toString()
    execJs("window.RailMapEngine && window.RailMapEngine.setOncomingTrain(${JSONObject.quote(json)});")
  }

  fun setReplayPlayback(playing: Boolean, speedMult: Int) {
    execJs("window.RailMapEngine && window.RailMapEngine.setReplayPlayback($playing, $speedMult);")
  }

  fun startScenicReplay(track: List<GeoPoint>, rakeType: String, title: String) {
    if (track.size < 2) return
    val arr = JSONArray()
    track.forEach { pt ->
      arr.put(JSONArray().put(pt.latitude).put(pt.longitude))
    }
    val jsonLiteral = JSONObject.quote(arr.toString())
    execJs(
      "window.RailMapEngine && window.RailMapEngine.startScenicReplay($jsonLiteral, ${JSONObject.quote(rakeType)}, ${JSONObject.quote(title)});",
    )
  }

  fun setAttributionOffset(bottomPx: Int) {
    val safePx = bottomPx.coerceIn(8, 320)
    execJs("window.RailMapEngine && window.RailMapEngine.setAttributionOffset($safePx);")
  }

  fun setLightingPreset(preset: String) {
    val safe = when (preset.uppercase(java.util.Locale.US)) {
      "DAY", "SUNSET", "NIGHT" -> preset.uppercase(java.util.Locale.US)
      else -> "AUTO"
    }
    execJs("window.RailMapEngine && window.RailMapEngine.setLightingPreset(${JSONObject.quote(safe)});")
  }

  fun setCabDriverView(enabled: Boolean) {
    execJs("window.RailMapEngine && window.RailMapEngine.setCabDriverView($enabled);")
  }

  fun setBatterySaver30Fps(enabled: Boolean) {
    execJs("window.RailMapEngine && window.RailMapEngine.setBatterySaver30Fps($enabled);")
  }

  fun forceResize() {
    execJs("window.RailMapEngine && window.RailMapEngine.forceResize();")
  }
}
