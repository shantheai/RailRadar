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
import android.content.Intent
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
internal val ALLOWED_ENGINE_ASSETS = mapOf(
  "mapengine/index.html" to "text/html",
  "mapengine/maplibre-gl.js" to "application/javascript",
  "mapengine/maplibre-gl.css" to "text/css",
  "mapengine/three.min.js" to "application/javascript",
  "mapengine/rail3d_textures.js" to "application/javascript",
  "mapengine/rail3d_world.js" to "application/javascript",
  "mapengine/rail3d_cinema.js" to "application/javascript",
  "mapengine/styles/liberty_fallback.json" to "application/json",
)

internal fun resolveEngineAssetMime(rawAssetPath: String?): String? {
  if (rawAssetPath.isNullOrBlank()) return null
  val normalized = rawAssetPath.trimStart('/')
  if (normalized.contains("..") || normalized.contains('\\') || normalized.contains('\u0000')) {
    return null
  }
  return ALLOWED_ENGINE_ASSETS[normalized]
}

internal fun shouldResetFollowAnchorClock(
  isSameTrain: Boolean,
  prevBaseProgress: Double?,
  nextProgress: Double,
  epsilon: Double = 1e-9,
): Boolean {
  if (!isSameTrain || prevBaseProgress == null) return true
  return kotlin.math.abs(nextProgress - prevBaseProgress) > epsilon
}

internal object MapBridgeInputValidator {
  private val trainNumberRegex = Regex("^[A-Za-z0-9_-]{1,12}$")
  private val stationCodeRegex = Regex("^[A-Za-z0-9]{1,8}$")
  private val controlCharsRegex = Regex("[\\p{Cntrl}]+")

  fun sanitizeTrainNumber(raw: String?): String? {
    val clean = raw?.trim()?.uppercase(java.util.Locale.US) ?: return null
    return clean.takeIf { trainNumberRegex.matches(it) }
  }

  fun sanitizeStationCode(raw: String?): String? {
    val clean = raw?.trim()?.uppercase(java.util.Locale.US) ?: return null
    return clean.takeIf { stationCodeRegex.matches(it) }
  }

  fun validateLatLon(lat: Double, lon: Double): GeoPoint? {
    if (!lat.isFinite() || !lon.isFinite()) return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return GeoPoint(lat, lon)
  }

  fun sanitizeText(raw: String?, maxLength: Int = 80): String {
    if (raw.isNullOrBlank()) return ""
    return raw.replace(controlCharsRegex, " ")
      .replace(Regex("\\s+"), " ")
      .trim()
      .take(maxLength)
  }

  fun sanitizeErrorMessage(raw: String?): String {
    val cleaned = sanitizeText(raw, maxLength = 160)
    return cleaned.ifBlank { "Map engine reported an unspecified error" }
  }
}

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
  attributionBottomOffsetPx: Int = 96,
  satelliteProvider: String = "EOX",
  batterySaver30Fps: Boolean = false,
  isCinemaActive: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isInspection = LocalInspectionMode.current
  var mapReady by remember { mutableStateOf(false) }
  var webViewEpoch by remember { mutableIntStateOf(0) }
  var renderCrashRetries by remember { mutableIntStateOf(0) }
  val sentFullTrainSnapshot = remember(webViewEpoch) { mutableStateOf(false) }
  val lastSentTrainSignatures = remember(webViewEpoch) { mutableStateOf<Map<String, String>>(emptyMap()) }
  val lastSentSelectedTrain = remember(webViewEpoch) { mutableStateOf<String?>(null) }
  val lastSentFollowedPolyTrain = remember(webViewEpoch) { mutableStateOf<String?>(null) }

  // P0-1.1: Always read latest Compose state & callbacks inside WebView JS bridge closures
  val currentMapStyle by rememberUpdatedState(mapStyle)
  val currentIsNight by rememberUpdatedState(isNight)
  val currentAmbientHour by rememberUpdatedState(ambientHour)
  val currentIsOnline by rememberUpdatedState(isOnline)
  val currentOnTrainSelected by rememberUpdatedState(onTrainSelected)
  val currentOnStationSelected by rememberUpdatedState(onStationSelected)
  val currentOnMapLongPress by rememberUpdatedState(onMapLongPress)
  val currentOnPassingPlace by rememberUpdatedState(onPassingPlace)
  val currentOnUserPanStarted by rememberUpdatedState(onUserPanStarted)
  val currentOnEngineError by rememberUpdatedState(onEngineError)

  if (isInspection) {
    Box(modifier = modifier.fillMaxSize())
    return
  }

  val webView = remember(context, webViewEpoch) {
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
        override fun shouldOverrideUrlLoading(
          view: WebView,
          request: WebResourceRequest,
        ): Boolean {
          val uri = request.url ?: return true
          if (uri.scheme.equals("https", ignoreCase = true) && uri.host.equals(VIRTUAL_ASSET_HOST, ignoreCase = true)) {
            return false
          }
          if (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("http", ignoreCase = true)) {
            runCatching {
              context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
          }
          return true
        }

        override fun shouldInterceptRequest(
          view: WebView,
          request: WebResourceRequest,
        ): WebResourceResponse? {
          val uri = request.url
          if (uri.scheme == "https" && uri.host == VIRTUAL_ASSET_HOST) {
            val assetPath = uri.path?.removePrefix("/assets/")?.trimStart('/') ?: return null
            if (assetPath.equals("favicon.ico", ignoreCase = true)) {
              return WebResourceResponse("image/x-icon", "UTF-8", 204, "No Content", emptyMap(), null)
            }
            val mime = resolveEngineAssetMime(assetPath) ?: run {
              Log.w("RailMapEngine", "Blocked non-allowlisted asset: $assetPath")
              return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), null)
            }
            return runCatching {
              val stream = context.assets.open(assetPath)
              WebResourceResponse(mime, "UTF-8", stream)
            }.onFailure {
              Log.e("RailMapEngine", "Asset missing: $assetPath", it)
            }.getOrNull()
          }
          return super.shouldInterceptRequest(view, request)
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
          Log.e("RailMapEngine", "WebView renderer gone (didCrash=${detail.didCrash()}, retries=$renderCrashRetries)")
          view.post {
            mapReady = false
            controller.detachIf(view)
            if (renderCrashRetries < 2) {
              renderCrashRetries += 1
              webViewEpoch += 1
              currentOnEngineError("Map renderer restarted")
            } else {
              currentOnEngineError("Map renderer stopped after repeated crashes. Restart app to retry.")
            }
          }
          return true
        }
      }

      addJavascriptInterface(
        object {
          @JavascriptInterface
          fun onMapReady(styleKey: String) {
            val safeStyle = MapBridgeInputValidator.sanitizeText(styleKey, maxLength = 32)
            post {
              if (!mapReady) {
                Log.d("RailMapEngine", "Engine ready (style=$safeStyle)")
                mapReady = true
                controller.markReady()
              }
            }
          }

          @JavascriptInterface
          fun onTrainSelected(trainNumber: String) {
            val safeTrainNo = MapBridgeInputValidator.sanitizeTrainNumber(trainNumber) ?: return
            post { currentOnTrainSelected(safeTrainNo) }
          }

          @JavascriptInterface
          fun onStationSelected(stationCode: String) {
            val safeCode = MapBridgeInputValidator.sanitizeStationCode(stationCode) ?: return
            post { currentOnStationSelected(safeCode) }
          }

          @JavascriptInterface
          fun onMapLongPress(lat: Double, lon: Double) {
            val point = MapBridgeInputValidator.validateLatLon(lat, lon) ?: return
            post { currentOnMapLongPress(point) }
          }

          @JavascriptInterface
          fun onPassingPlace(placeName: String, waterName: String) {
            val safePlace = MapBridgeInputValidator.sanitizeText(placeName, maxLength = 64)
            val safeWater = MapBridgeInputValidator.sanitizeText(waterName, maxLength = 64)
            post { currentOnPassingPlace(PassingPlaceInfo(safePlace, safeWater)) }
          }

          @JavascriptInterface
          fun onUserPanStarted() {
            post { currentOnUserPanStarted() }
          }

          @JavascriptInterface
          fun onEngineError(message: String) {
            val safeMessage = MapBridgeInputValidator.sanitizeErrorMessage(message)
            post { currentOnEngineError(safeMessage) }
          }
        },
        "RailMapBridge",
      )

      val bootSat = if (satelliteProvider.equals("ESRI", ignoreCase = true)) "ESRI" else "EOX"
      val bootUrl = "$MAP_ENGINE_URL?style=${android.net.Uri.encode(currentMapStyle.jsKey)}&night=$currentIsNight&online=$currentIsOnline&hour=$currentAmbientHour&attribBottom=$attributionBottomOffsetPx&satProvider=$bootSat"
      post { loadUrl(bootUrl) }
    }
  }

  // V-1: Attach controller in keyed LaunchedEffect & detach only if still owner to survive crash recovery
  LaunchedEffect(webView) {
    controller.attach(webView)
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
      controller.detachIf(webView)
      webView.stopLoading()
      webView.destroy()
    }
  }

  LaunchedEffect(webView, isActiveSurface) {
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

  LaunchedEffect(mapReady, satelliteProvider) {
    if (mapReady) controller.setSatelliteProvider(satelliteProvider)
  }

  LaunchedEffect(mapReady, batterySaver30Fps, webViewEpoch) {
    if (mapReady) controller.setBatterySaver30Fps(batterySaver30Fps)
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

  LaunchedEffect(mapReady, attributionBottomOffsetPx) {
    if (mapReady) controller.setAttributionOffset(attributionBottomOffsetPx)
  }

  // Stream corridors GeoJSON (solid verified OSM tracks vs dashed unverified)
  LaunchedEffect(mapReady, corridors, webViewEpoch) {
    if (!mapReady || corridors.isEmpty()) return@LaunchedEffect
    val jsonStr = withContext(Dispatchers.Default) {
      buildCorridorsGeoJson(corridors)
    }
    val quoted = JSONObject.quote(jsonStr)
    controller.execJs("window.RailMapEngine && window.RailMapEngine.setCorridors($quoted);")
  }

  // V-8: Push station geometry once per catalog/language change, then mutate avgDelay in place
  LaunchedEffect(mapReady, stations, showRegionalNames, webViewEpoch) {
    if (!mapReady || stations.isEmpty()) return@LaunchedEffect
    val jsonStr = withContext(Dispatchers.Default) {
      buildStationsGeoJson(stations, stationDelays, showRegionalNames)
    }
    val quoted = JSONObject.quote(jsonStr)
    controller.execJs("window.RailMapEngine && window.RailMapEngine.setStations($quoted);")
  }

  LaunchedEffect(mapReady, stationDelays, webViewEpoch) {
    if (!mapReady || stationDelays.isEmpty()) return@LaunchedEffect
    val delaysJson = withContext(Dispatchers.Default) {
      JSONObject().apply {
        stationDelays.forEach { (code, delay) -> put(code, delay) }
      }.toString()
    }
    controller.setStationDelays(delaysJson)
  }

  // Stream personal Rail Passport journeys overlay
  LaunchedEffect(mapReady, passportJourneys, stations, showPassportOverlay, webViewEpoch) {
    if (!mapReady) return@LaunchedEffect
    val jsonStr = withContext(Dispatchers.Default) {
      buildPassportGeoJson(passportJourneys, stations)
    }
    val quoted = JSONObject.quote(jsonStr)
    controller.execJs(
      "window.RailMapEngine && window.RailMapEngine.setPassportRoutes($quoted, $showPassportOverlay);",
    )
  }

  // P-1 / P0-1.3: Stream initial full GeoJSON once, then compact per-train coordinate delta arrays
  // using an immutable signature map snapshot to prevent ConcurrentModificationException across frames.
  // M-07: Pause full-fleet GeoJSON delta IPC pushes while off-tab or while Cinema 3D covers the map.
  LaunchedEffect(mapReady, trains, selectedTrainNumber, webViewEpoch, isActiveSurface, isCinemaActive) {
    if (!mapReady || !isActiveSurface) return@LaunchedEffect
    if (isCinemaActive && sentFullTrainSnapshot.value) return@LaunchedEffect
    val previousSigs = lastSentTrainSignatures.value
    val countChanged = trains.size != previousSigs.size
    // V-3: Detect size-neutral roster swaps so removed trains never stay pinned as ghost markers
    val rosterChanged = countChanged || trains.any { it.trainNumber !in previousSigs }
    val selectionChanged = selectedTrainNumber != lastSentSelectedTrain.value
    if (!sentFullTrainSnapshot.value || rosterChanged) {
      val (jsonStr, nextSigs) = withContext(Dispatchers.Default) {
        val sigs = HashMap<String, String>(trains.size)
        trains.forEach { tr ->
          val isSel = tr.trainNumber == selectedTrainNumber
          sigs[tr.trainNumber] = "${tr.latitude},${tr.longitude},${tr.bearingDegrees.toInt()},${tr.speedKmh},${tr.isNotRunning},${tr.isHalted},$isSel"
        }
        buildTrainsGeoJson(trains, selectedTrainNumber) to sigs
      }
      lastSentTrainSignatures.value = nextSigs
      lastSentSelectedTrain.value = selectedTrainNumber
      sentFullTrainSnapshot.value = true
      val quoted = JSONObject.quote(jsonStr)
      controller.execJs("window.RailMapEngine && window.RailMapEngine.setTrains($quoted);")
    } else {
      val (deltaPayload, nextSigs) = withContext(Dispatchers.Default) {
        val arr = JSONArray()
        val updatedSigs = HashMap<String, String>(previousSigs)
        trains.forEach { tr ->
          val isSel = tr.trainNumber == selectedTrainNumber
          val sig = "${tr.latitude},${tr.longitude},${tr.bearingDegrees.toInt()},${tr.speedKmh},${tr.isNotRunning},${tr.isHalted},$isSel"
          if (selectionChanged || previousSigs[tr.trainNumber] != sig) {
            updatedSigs[tr.trainNumber] = sig
            arr.put(
              JSONArray()
                .put(tr.trainNumber)
                .put(tr.latitude)
                .put(tr.longitude)
                .put(tr.bearingDegrees.toDouble())
                .put(tr.speedKmh)
                .put(if (tr.isNotRunning) 1 else 0)
                .put(if (isSel) 1 else 0)
                .put(trainMarkerColor(tr, isSel))
                .put(if (tr.isHalted) 1 else 0),
            )
          }
        }
        (if (arr.length() > 0) arr.toString() else null) to updatedSigs
      }
      lastSentTrainSignatures.value = nextSigs
      lastSentSelectedTrain.value = selectedTrainNumber
      if (deltaPayload != null) {
        val quoted = JSONObject.quote(deltaPayload)
        controller.execJs("window.RailMapEngine && window.RailMapEngine.updateTrainsDelta($quoted);")
      }
    }
  }

  // Stream selected train's curved route & active 3D articulated train telemetry
  LaunchedEffect(mapReady, selectedTrainNumber, trains, trainRoutes, corridors, webViewEpoch) {
    if (!mapReady) return@LaunchedEffect
    val selected = selectedTrainNumber?.let { no -> trains.firstOrNull { it.trainNumber == no } }
    if (selected == null) {
      lastSentFollowedPolyTrain.value = null
      controller.execJs(
        "window.RailMapEngine && window.RailMapEngine.setSelectedRoute('{\"type\":\"FeatureCollection\",\"features\":[]}');",
      )
      controller.execJs("window.RailMapEngine && window.RailMapEngine.updateFollowedTrain(null);")
      return@LaunchedEffect
    }
    val poly = trainRoutes[selected.trainNumber].orEmpty()
    val trainChanged = selected.trainNumber != lastSentFollowedPolyTrain.value
    if (trainChanged && poly.isEmpty()) {
      lastSentFollowedPolyTrain.value = null
      controller.execJs(
        "window.RailMapEngine && window.RailMapEngine.setSelectedRoute('{\"type\":\"FeatureCollection\",\"features\":[]}');",
      )
    }
    // N-5: Only re-serialize & re-send the full route polyline when the followed train changes
    val includePoly = trainChanged && poly.isNotEmpty()
    val corridorElec = corridors.firstOrNull { it.corridorId == selected.corridorId }?.electrification ?: "AC_25KV"
    val (routeJson, followJson) = withContext(Dispatchers.Default) {
      val rJson = if (includePoly) buildSingleRouteGeoJson(poly, selected.isVerifiedTrack) else null
      val fObj = JSONObject().apply {
        put("trainNumber", selected.trainNumber)
        put("rakeType", selected.rakeType.name)
        put("lat", selected.latitude)
        put("lon", selected.longitude)
        put("bearing", selected.bearingDegrees.toDouble())
        put("speedKmh", selected.speedKmh)
        put("progress", selected.routeProgressRatio.toDouble())
        put("isNotRunning", selected.isNotRunning)
        put("electrification", corridorElec)
        if (includePoly) {
          val pArr = JSONArray()
          poly.forEach { pt ->
            pArr.put(JSONArray().put(pt.latitude).put(pt.longitude))
          }
          put("polyline", pArr)
        }
      }
      rJson to fObj.toString()
    }
    if (includePoly) {
      lastSentFollowedPolyTrain.value = selected.trainNumber
    }
    if (routeJson != null) {
      controller.execJs(
        "window.RailMapEngine && window.RailMapEngine.setSelectedRoute(${JSONObject.quote(routeJson)});",
      )
    }
    controller.execJs(
      "window.RailMapEngine && window.RailMapEngine.updateFollowedTrain(${JSONObject.quote(followJson)});",
    )
  }

  key(webViewEpoch) {
    AndroidView(
      factory = { webView },
      modifier = modifier.fillMaxSize(),
    )
  }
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

private fun trainMarkerColor(tr: LiveTrainTelemetry, isSel: Boolean): String = when {
  isSel -> "#FFFFFF"
  tr.isNotRunning -> "#EF4444"
  tr.isHalted -> "#FB923C"
  tr.rakeType == RakeType.VANDE_BHARAT -> "#38BDF8"
  tr.rakeType == RakeType.RAJDHANI_LHB -> "#F43F5E"
  tr.rakeType == RakeType.SHATABDI_LHB -> "#3B82F6"
  tr.rakeType == RakeType.EXPRESS_LHB -> "#F59E0B"
  tr.rakeType == RakeType.EXPRESS_ICF -> "#10B981"
  else -> "#94A3B8"
}

private fun buildTrainsGeoJson(
  trains: List<LiveTrainTelemetry>,
  selectedTrainNumber: String?,
): String {
  val features = JSONArray()
  trains.forEach { tr ->
    val isSel = tr.trainNumber == selectedTrainNumber
    val color = trainMarkerColor(tr, isSel)
    val label = when {
      tr.isNotRunning -> "${tr.trainNumber} · Stopped"
      tr.isHalted -> "${tr.trainNumber} · Halted"
      else -> "${tr.trainNumber} · ${tr.speedKmh}"
    }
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
