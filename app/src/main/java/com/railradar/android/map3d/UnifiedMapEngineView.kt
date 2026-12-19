package com.railradar.android.map3d

import android.annotation.SuppressLint
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.JourneyLogEntry
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.PassingPlaceInfo
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.RealMapStyle
import com.railradar.android.domain.model.StationInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val VIRTUAL_ASSET_HOST = "appassets.androidplatform.net"
private const val MAP_ENGINE_URL = "https://$VIRTUAL_ASSET_HOST/assets/mapengine/index.html"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun UnifiedMapEngineView(
  trains: List<LiveTrainTelemetry>,
  corridors: List<CorridorTrackLine>,
  trainRoutes: Map<String, List<GeoPoint>>,
  stations: List<StationInfo>,
  stationDelays: Map<String, Int>,
  passportJourneys: List<JourneyLogEntry>,
  selectedTrainNumber: String?,
  mapStyle: RealMapStyle,
  isNight: Boolean,
  ambientHour: Float,
  isOnline: Boolean,
  showRegionalNames: Boolean,
  showPassportOverlay: Boolean,
  showDelayOverlay: Boolean,
  isActiveSurface: Boolean,
  controller: UnifiedMapController,
  onTrainSelected: (String) -> Unit,
  onStationSelected: (String) -> Unit,
  onMapLongPress: (GeoPoint) -> Unit,
  onPassingPlace: (PassingPlaceInfo) -> Unit,
  onUserPanStarted: () -> Unit,
  onEngineError: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isInspection = LocalInspectionMode.current
  var mapReady by remember { mutableStateOf(false) }

  if (isInspection) {
    Box(modifier = modifier.fillMaxSize())
    return
  }

  val webView = remember(context) {
    WebView(context).apply {
      layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
      )
      setLayerType(View.LAYER_TYPE_NONE, null)
      setBackgroundColor(android.graphics.Color.parseColor("#0A0F1A"))
      settings.javaScriptEnabled = true
      settings.domStorageEnabled = true
      settings.allowFileAccess = false
      settings.allowContentAccess = false
      settings.mediaPlaybackRequiresUserGesture = false
      settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW

      webChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
          Log.d("RailMapEngine", "[${msg.messageLevel()}] ${msg.message()}")
          return true
        }
      }

      webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(
          view: WebView,
          request: WebResourceRequest,
        ): WebResourceResponse? {
          val uri = request.url
          if (uri.scheme == "https" && uri.host == VIRTUAL_ASSET_HOST) {
            val assetPath = uri.path?.removePrefix("/assets/")?.trimStart('/') ?: return null
            val mime = when {
              assetPath.endsWith(".html") -> "text/html"
              assetPath.endsWith(".js") -> "application/javascript"
              assetPath.endsWith(".css") -> "text/css"
              assetPath.endsWith(".json") -> "application/json"
              assetPath.endsWith(".png") -> "image/png"
              else -> "application/octet-stream"
            }
            return runCatching {
              val stream = context.assets.open(assetPath)
              WebResourceResponse(mime, "UTF-8", stream).apply {
                responseHeaders = mapOf("Access-Control-Allow-Origin" to "*")
              }
            }.onFailure {
              Log.e("RailMapEngine", "Asset missing: $assetPath", it)
            }.getOrNull()
          }
          return super.shouldInterceptRequest(view, request)
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
          Log.e("RailMapEngine", "WebView renderer gone (didCrash=${detail.didCrash()})")
          onEngineError("Map renderer restarted")
          return true
        }
      }

      addJavascriptInterface(
        object {
          @JavascriptInterface
          fun onMapReady(styleKey: String) {
            post {
              mapReady = true
              controller.markReady()
              controller.setMapStyle(mapStyle, isNight)
              controller.setAmbientHour(ambientHour)
              controller.setOnline(isOnline)
            }
          }

          @JavascriptInterface
          fun onTrainSelected(trainNumber: String) {
            post { onTrainSelected(trainNumber) }
          }

          @JavascriptInterface
          fun onStationSelected(stationCode: String) {
            post { onStationSelected(stationCode) }
          }

          @JavascriptInterface
          fun onMapLongPress(lat: Double, lon: Double) {
            post { onMapLongPress(GeoPoint(lat, lon)) }
          }

          @JavascriptInterface
          fun onPassingPlace(placeName: String, waterName: String) {
            post { onPassingPlace(PassingPlaceInfo(placeName.trim(), waterName.trim())) }
          }

          @JavascriptInterface
          fun onUserPanStarted() {
            post { onUserPanStarted() }
          }

          @JavascriptInterface
          fun onEngineError(message: String) {
            post { onEngineError(message) }
          }
        },
        "RailMapBridge",
      )

      controller.attach(this)
      post { loadUrl(MAP_ENGINE_URL) }
    }
  }

  DisposableEffect(lifecycleOwner, webView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          webView.onResume()
          webView.resumeTimers()
        }
        Lifecycle.Event.ON_PAUSE -> {
          webView.onPause()
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      controller.detach()
      webView.stopLoading()
      webView.destroy()
    }
  }

  LaunchedEffect(isActiveSurface) {
    webView.visibility = if (isActiveSurface) View.VISIBLE else View.INVISIBLE
    if (isActiveSurface) {
      webView.onResume()
      controller.forceResize()
    } else {
      webView.onPause()
    }
  }

  LaunchedEffect(mapReady, mapStyle, isNight) {
    if (mapReady) controller.setMapStyle(mapStyle, isNight)
  }

  LaunchedEffect(mapReady, isOnline) {
    if (mapReady) controller.setOnline(isOnline)
  }

  LaunchedEffect(mapReady, ambientHour) {
    if (mapReady) controller.setAmbientHour(ambientHour)
  }

  LaunchedEffect(mapReady, showPassportOverlay) {
    if (mapReady) controller.setPassportVisible(showPassportOverlay)
  }

  LaunchedEffect(mapReady, showDelayOverlay) {
    if (mapReady) controller.setDelayOverlayVisible(showDelayOverlay)
  }

  // Stream corridors GeoJSON (solid verified OSM tracks vs dashed unverified)
  LaunchedEffect(mapReady, corridors) {
    if (!mapReady || corridors.isEmpty()) return@LaunchedEffect
    val jsonStr = withContext(Dispatchers.Default) {
      buildCorridorsGeoJson(corridors)
    }
    val quoted = JSONObject.quote(jsonStr)
    webView.evaluateJavascript("window.RailMapEngine && window.RailMapEngine.setCorridors($quoted);", null)
  }

  // Stream stations GeoJSON with real 7-day average delay values
  LaunchedEffect(mapReady, stations, stationDelays, showRegionalNames) {
    if (!mapReady || stations.isEmpty()) return@LaunchedEffect
    val jsonStr = withContext(Dispatchers.Default) {
      buildStationsGeoJson(stations, stationDelays, showRegionalNames)
    }
    val quoted = JSONObject.quote(jsonStr)
    webView.evaluateJavascript("window.RailMapEngine && window.RailMapEngine.setStations($quoted);", null)
  }

  // Stream personal Rail Passport journeys overlay
  LaunchedEffect(mapReady, passportJourneys, stations, showPassportOverlay) {
    if (!mapReady) return@LaunchedEffect
    val jsonStr = withContext(Dispatchers.Default) {
      buildPassportGeoJson(passportJourneys, stations)
    }
    val quoted = JSONObject.quote(jsonStr)
    webView.evaluateJavascript(
      "window.RailMapEngine && window.RailMapEngine.setPassportRoutes($quoted, $showPassportOverlay);",
      null,
    )
  }

  // Stream ALL 3,480 trains cleanly off the main thread
  LaunchedEffect(mapReady, trains, selectedTrainNumber) {
    if (!mapReady) return@LaunchedEffect
    val jsonStr = withContext(Dispatchers.Default) {
      buildTrainsGeoJson(trains, selectedTrainNumber)
    }
    val quoted = JSONObject.quote(jsonStr)
    webView.evaluateJavascript("window.RailMapEngine && window.RailMapEngine.setTrains($quoted);", null)
  }

  // Stream selected train's curved route & active 3D articulated train telemetry
  LaunchedEffect(mapReady, selectedTrainNumber, trains, trainRoutes) {
    if (!mapReady) return@LaunchedEffect
    val selected = selectedTrainNumber?.let { no -> trains.firstOrNull { it.trainNumber == no } }
    if (selected == null) {
      webView.evaluateJavascript(
        "window.RailMapEngine && window.RailMapEngine.setSelectedRoute('{\"type\":\"FeatureCollection\",\"features\":[]}');",
        null,
      )
      return@LaunchedEffect
    }
    val poly = trainRoutes[selected.trainNumber].orEmpty()
    val (routeJson, followJson) = withContext(Dispatchers.Default) {
      val rJson = buildSingleRouteGeoJson(poly, selected.isVerifiedTrack)
      val fObj = JSONObject().apply {
        put("trainNumber", selected.trainNumber)
        put("rakeType", selected.rakeType.name)
        put("lat", selected.latitude)
        put("lon", selected.longitude)
        put("bearing", selected.bearingDegrees.toDouble())
        put("speedKmh", selected.speedKmh)
        put("progress", selected.routeProgressRatio.toDouble())
        put("isNotRunning", selected.isNotRunning)
        val pArr = JSONArray()
        poly.forEach { pt ->
          pArr.put(JSONArray().put(pt.latitude).put(pt.longitude))
        }
        put("polyline", pArr)
      }
      rJson to fObj.toString()
    }
    webView.evaluateJavascript(
      "window.RailMapEngine && window.RailMapEngine.setSelectedRoute(${JSONObject.quote(routeJson)});",
      null,
    )
    webView.evaluateJavascript(
      "window.RailMapEngine && window.RailMapEngine.updateFollowedTrain(${JSONObject.quote(followJson)});",
      null,
    )
  }

  AndroidView(
    factory = { webView },
    modifier = modifier.fillMaxSize(),
  )
}

private fun buildCorridorsGeoJson(corridors: List<CorridorTrackLine>): String {
  val features = JSONArray()
  corridors.forEach { c ->
    if (c.points.size < 2) return@forEach
    val coords = JSONArray()
    c.points.forEach { pt ->
      coords.put(JSONArray().put(pt.longitude).put(pt.latitude))
    }
    val feat = JSONObject()
      .put("type", "Feature")
      .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
      .put("properties", JSONObject().put("corridorId", c.corridorId).put("verified", c.isVerifiedTrack))
    features.put(feat)
  }
  return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
}

private fun buildSingleRouteGeoJson(poly: List<GeoPoint>, verified: Boolean): String {
  val features = JSONArray()
  if (poly.size >= 2) {
    val coords = JSONArray()
    poly.forEach { pt -> coords.put(JSONArray().put(pt.longitude).put(pt.latitude)) }
    features.put(
      JSONObject()
        .put("type", "Feature")
        .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
        .put("properties", JSONObject().put("verified", verified)),
    )
  }
  return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
}

private fun buildStationsGeoJson(
  stations: List<StationInfo>,
  delays: Map<String, Int>,
  showRegionalNames: Boolean,
): String {
  val features = JSONArray()
  stations.forEach { st ->
    val label = if (showRegionalNames && st.regionalName.isNotBlank()) "${st.code} · ${st.regionalName}" else st.code
    val feat = JSONObject()
      .put("type", "Feature")
      .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(st.longitude).put(st.latitude)))
      .put(
        "properties",
        JSONObject()
          .put("code", st.code)
          .put("name", st.name)
          .put("label", label)
          .put("major", st.isMajorJunction)
          .put("avgDelay", delays[st.code] ?: 0),
      )
    features.put(feat)
  }
  return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
}

private fun buildPassportGeoJson(
  journeys: List<JourneyLogEntry>,
  stations: List<StationInfo>,
): String {
  val byCode = stations.associateBy { it.code.uppercase() }
  val features = JSONArray()
  journeys.forEach { j ->
    val from = byCode[j.fromCode.uppercase()] ?: return@forEach
    val to = byCode[j.toCode.uppercase()] ?: return@forEach
    val coords = JSONArray()
      .put(JSONArray().put(from.longitude).put(from.latitude))
      .put(JSONArray().put(to.longitude).put(to.latitude))
    features.put(
      JSONObject()
        .put("type", "Feature")
        .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
        .put("properties", JSONObject().put("trainNumber", j.trainNumber).put("distanceKm", j.distanceKm)),
    )
  }
  return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
}

private fun buildTrainsGeoJson(
  trains: List<LiveTrainTelemetry>,
  selectedTrainNumber: String?,
): String {
  val features = JSONArray()
  trains.forEach { tr ->
    val isSel = tr.trainNumber == selectedTrainNumber
    val color = when {
      isSel -> "#FFFFFF"
      tr.isNotRunning -> "#EF4444"
      tr.rakeType == RakeType.VANDE_BHARAT -> "#38BDF8"
      tr.rakeType == RakeType.RAJDHANI_LHB -> "#F43F5E"
      tr.rakeType == RakeType.SHATABDI_LHB -> "#3B82F6"
      tr.rakeType == RakeType.EXPRESS_LHB -> "#F59E0B"
      tr.rakeType == RakeType.EXPRESS_ICF -> "#10B981"
      else -> "#94A3B8"
    }
    val label = if (tr.isNotRunning) "${tr.trainNumber} · Stopped" else "${tr.trainNumber} · ${tr.speedKmh}"
    val feat = JSONObject()
      .put("type", "Feature")
      .put("geometry", JSONObject().put("type", "Point").put("coordinates", JSONArray().put(tr.longitude).put(tr.latitude)))
      .put(
        "properties",
        JSONObject()
          .put("trainNumber", tr.trainNumber)
          .put("bearing", tr.bearingDegrees.toDouble())
          .put("color", color)
          .put("selected", isSel)
          .put("notRunning", tr.isNotRunning)
          .put("label", label),
      )
    features.put(feat)
  }
  return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
}
