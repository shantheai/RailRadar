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

  private fun execJs(script: String) {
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
    execJs("window.RailMapEngine && window.RailMapEngine.setAmbientHour($hourFloat);")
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
    execJs(
      "window.RailMapEngine && window.RailMapEngine.flyToPoint(${point.latitude}, ${point.longitude}, $zoom, $pitch, $bearing, $reducedMotion);",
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
    val valStr = if (ratio == null) "-1" else ratio.coerceIn(0f, 1f).toString()
    execJs("window.RailMapEngine && window.RailMapEngine.setRouteScrubber($valStr);")
  }

  fun setWeatherEffect(fogDensity: Float, rainIntensity: Float) {
    execJs(
      "window.RailMapEngine && window.RailMapEngine.setWeatherEffect(${fogDensity.coerceIn(0f, 1f)}, ${rainIntensity.coerceIn(0f, 1f)});",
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

  fun forceResize() {
    execJs("window.RailMapEngine && window.RailMapEngine.forceResize();")
  }
}
