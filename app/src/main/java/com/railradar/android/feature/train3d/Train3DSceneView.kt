package com.railradar.android.feature.train3d

import android.annotation.SuppressLint
import android.content.Intent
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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.railradar.android.core.designsystem.IstAtmosphere
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.designsystem.RailRadarColors
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.geo.IndiaRailGeography
import com.railradar.android.core.geo.RailGeoFeatureType
import com.railradar.android.core.geo.RealMapContextProvider
import com.railradar.android.core.geo.RealMapContextSnapshot
import com.railradar.android.core.geo.TrackInterpolator
import com.railradar.android.domain.model.ElectrificationType
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.TrainDetail
import com.railradar.android.domain.usecase.ComputeEtaUseCase
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private const val VIRTUAL_ASSET_HOST = "appassets.androidplatform.net"
private const val TRAIN_3D_URL = "https://$VIRTUAL_ASSET_HOST/assets/train3d/index.html"

enum class Train3DCameraAngle(
  val jsKey: String,
  val label: String,
  val icon: ImageVector,
) {
  TAIL("TAIL", "Tail", Icons.Outlined.Videocam),
  LOCO("LOCO", "Loco", Icons.Outlined.Train),
  BERTH("BERTH", "Berth", Icons.Outlined.Window),
  TRACKSIDE("TRACKSIDE", "Trackside", Icons.Outlined.ViewCarousel),
  ORBIT360("ORBIT360", "360°", Icons.Outlined.Autorenew),
  DRONE("DRONE", "Drone", Icons.Outlined.Flight),
  MAP3D("MAP3D", "3D Map", Icons.Outlined.Map),
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Train3DSceneView(
  train: LiveTrainTelemetry,
  detail: TrainDetail?,
  isNight: Boolean,
  onBack: () -> Unit,
  onSwitchToMap: () -> Unit,
  onMapModeChanged: (Boolean) -> Unit = {},
  onOpenAlongTheWay: () -> Unit,
  onToggleLighting: (LightingMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isInspection = LocalInspectionMode.current
  val etaUseCase = remember { ComputeEtaUseCase() }

  var activeCamera by remember { mutableStateOf(Train3DCameraAngle.TAIL) }
  val isMapMode = activeCamera == Train3DCameraAngle.MAP3D
  var isPlaying by remember { mutableStateOf(true) }
  var speedMultiplier by remember { mutableIntStateOf(1) }
  var isFullscreen by remember { mutableStateOf(false) }
  var railExpanded by remember { mutableStateOf(true) }
  var sceneReady by remember { mutableStateOf(false) }
  var sceneError by remember { mutableStateOf<String?>(null) }
  var useNative3DFallback by remember { mutableStateOf(false) }
  var scrubRatio by remember(train.trainNumber) { mutableFloatStateOf(train.routeProgressRatio) }
  var isUserPreviewing by remember(train.trainNumber) { mutableStateOf(false) }
  var realMapSnapshot by remember { mutableStateOf<RealMapContextSnapshot?>(null) }
  var lastSentTileUri by remember { mutableStateOf<String?>(null) }

  DisposableEffect(onMapModeChanged) {
    onDispose { onMapModeChanged(false) }
  }
  LaunchedEffect(isMapMode) {
    onMapModeChanged(isMapMode)
  }

  val routePoly = detail?.polyline.orEmpty()
  val cumMeters = remember(detail?.trainNumber, routePoly) {
    if (routePoly.size >= 2) Haversine.cumulativeDistances(routePoly) else DoubleArray(0)
  }
  val totalRouteMeters = remember(detail?.trainNumber, detail?.distanceKm, cumMeters) {
    cumMeters.lastOrNull()?.takeIf { it > 100.0 }
      ?: ((detail?.distanceKm?.coerceAtLeast(20) ?: 600) * 1000.0)
  }
  val projectedGeoFeatures = remember(detail?.trainNumber, routePoly, cumMeters) {
    IndiaRailGeography.projectFeaturesOntoRoute(routePoly, cumMeters)
  }
  val haltRoutePositions = remember(detail?.trainNumber, detail?.halts, totalRouteMeters) {
    val halts = detail?.halts.orEmpty()
    val maxKm = halts.lastOrNull()?.distanceKm?.coerceAtLeast(1) ?: 1
    halts.mapIndexed { idx, halt ->
      val m = (halt.distanceKm.toDouble() / maxKm.toDouble()) * totalRouteMeters
      Triple(halt, m, idx == 0 || idx == halts.lastIndex || (halt.platformNumber.toIntOrNull() ?: 1) >= 2)
    }
  }

  LaunchedEffect(train.routeProgressRatio, isUserPreviewing, speedMultiplier) {
    if (!isUserPreviewing && speedMultiplier == 1) {
      scrubRatio = train.routeProgressRatio
    }
  }

  LaunchedEffect(isPlaying, speedMultiplier, isUserPreviewing, train.trainNumber, totalRouteMeters) {
    if (isPlaying && (speedMultiplier > 1 || isUserPreviewing) && train.speedKmh > 0 && totalRouteMeters > 100.0) {
      while (true) {
        delay(80L)
        val mps = (train.speedKmh / 3.6) * speedMultiplier.coerceAtLeast(1)
        val dRatio = ((mps * 0.08) / totalRouteMeters).toFloat()
        scrubRatio = ((scrubRatio + dRatio) % 1.0f).coerceIn(0f, 1f)
      }
    }
  }

  LaunchedEffect(useNative3DFallback, sceneReady, isMapMode) {
    if (!isMapMode && !useNative3DFallback && !sceneReady && !isInspection) {
      delay(2_800L)
      if (!sceneReady && !isMapMode) {
        Log.w("Rail3DWebView", "WebGL 3D scene timed out initializing; switching to native 3D renderer")
        useNative3DFallback = true
      }
    }
  }

  BackHandler(onBack = {
    if (isMapMode) {
      activeCamera = Train3DCameraAngle.TAIL
    } else {
      onBack()
    }
  })

  val electrified = detail?.electrification != ElectrificationType.DIESEL_BG &&
    detail?.electrification != ElectrificationType.NARROW_GAUGE

  val webView = remember(context) {
    if (isInspection) {
      null
    } else {
      WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT,
        )
        // Use LAYER_TYPE_NONE (default hardware-accelerated path) so Chromium composites WebGL directly
        setLayerType(View.LAYER_TYPE_NONE, null)
        setBackgroundColor(android.graphics.Color.parseColor("#0A0F1A"))
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mediaPlaybackRequiresUserGesture = false

        addJavascriptInterface(
          object {
            @JavascriptInterface
            fun onSceneReady() {
              post {
                sceneError = null
                sceneReady = true
              }
            }

            @JavascriptInterface
            fun onCameraModeChanged(modeKey: String) {
              post {
                val matched = Train3DCameraAngle.entries.firstOrNull { it.jsKey == modeKey }
                if (matched != null && matched != Train3DCameraAngle.MAP3D) {
                  activeCamera = matched
                }
              }
            }

            @JavascriptInterface
            fun onSceneError(message: String) {
              post {
                Log.e("Rail3DWebView", "WebGL 3D error: $message")
                sceneError = message
                useNative3DFallback = true
              }
            }
          },
          "AndroidBridge",
        )

        webChromeClient = object : WebChromeClient() {
          override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
            if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
              val text = "${msg.message()} (${msg.sourceId()}:${msg.lineNumber()})"
              Log.e("Rail3DConsole", text)
              post {
                if (!sceneReady) {
                  sceneError = msg.message()
                  useNative3DFallback = true
                }
              }
            }
            return true
          }
        }

        webViewClient = object : WebViewClient() {
          override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?,
          ): WebResourceResponse? {
            val url = request?.url ?: return null
            if (url.host == VIRTUAL_ASSET_HOST && url.path?.startsWith("/assets/") == true) {
              val assetPath = url.path!!.removePrefix("/assets/")
              return runCatching {
                val mime = when {
                  assetPath.endsWith(".html") -> "text/html"
                  assetPath.endsWith(".js") -> "application/javascript"
                  assetPath.endsWith(".css") -> "text/css"
                  else -> "application/octet-stream"
                }
                WebResourceResponse(
                  mime,
                  "UTF-8",
                  200,
                  "OK",
                  mapOf(
                    "Access-Control-Allow-Origin" to "*",
                    "Cache-Control" to "no-store",
                  ),
                  context.assets.open(assetPath),
                )
              }.onFailure { err ->
                Log.e("Rail3DAssets", "Failed to load asset $assetPath", err)
              }.getOrNull()
            }
            return null
          }

          override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: android.webkit.WebResourceError?,
          ) {
            if (request?.isForMainFrame == true) {
              val desc = error?.description?.toString() ?: "Failed to load 3D scene"
              Log.e("Rail3DWebView", "Main frame load error: $desc")
              post {
                sceneError = desc
                useNative3DFallback = true
              }
            }
          }

          override fun onRenderProcessGone(
            view: WebView?,
            detail: RenderProcessGoneDetail?,
          ): Boolean {
            Log.e(
              "Rail3DWebView",
              "Chromium renderer process gone (didCrash=${detail?.didCrash()}); switching to native 3D renderer",
            )
            sceneReady = false
            useNative3DFallback = true
            return true
          }
        }
      }
    }
  }

  val origin = train.originCode.ifBlank { detail?.halts?.firstOrNull()?.stationCode ?: "---" }
  val dest = train.destinationCode.ifBlank { detail?.halts?.lastOrNull()?.stationCode ?: "---" }
  val corridorName = detail?.corridorName ?: ""
  val etaClock = etaUseCase.formatEtaIst(train.nextStationEtaMillis)

  val currentMeters = scrubRatio.toDouble() * totalRouteMeters
  val liveSample = remember(scrubRatio, routePoly, cumMeters, train.latitude, train.longitude) {
    if (routePoly.size >= 2 && cumMeters.isNotEmpty()) {
      TrackInterpolator.sampleAlongPolyline(routePoly, cumMeters, scrubRatio)
    } else {
      null
    }
  }
  val terrainProfile = remember(liveSample, train.elevationMeters, train.corridorId, corridorName) {
    IndiaRailGeography.computeTerrainProfile(
      latitude = liveSample?.latitude ?: train.latitude,
      longitude = liveSample?.longitude ?: train.longitude,
      elevationMeters = train.elevationMeters,
      corridorId = train.corridorId,
      corridorName = corridorName,
    )
  }

  val activeStationTuple = haltRoutePositions.minByOrNull { abs(it.second - currentMeters) }
  val stationDeltaMeters = activeStationTuple?.let { (it.second - currentMeters).toFloat() } ?: 9999f
  val stationVisible = activeStationTuple != null && stationDeltaMeters in -220f..440f
  val stationHasFob = activeStationTuple?.third ?: true

  val upcomingHaltTuple = haltRoutePositions.firstOrNull { it.second >= currentMeters - 30.0 }
    ?: haltRoutePositions.lastOrNull()
  val displayStationCode = when {
    stationVisible -> activeStationTuple!!.first.stationCode
    upcomingHaltTuple != null -> upcomingHaltTuple.first.stationCode
    else -> train.nextStationCode
  }
  val displayStationName = when {
    stationVisible -> activeStationTuple!!.first.stationName
    upcomingHaltTuple != null -> upcomingHaltTuple.first.stationName
    else -> train.nextStationCode
  }
  val displayPlatform = when {
    stationVisible -> activeStationTuple!!.first.platformNumber
    upcomingHaltTuple != null -> upcomingHaltTuple.first.platformNumber
    else -> train.platformNumber ?: "1"
  }

  val nearestRiver = projectedGeoFeatures
    .filter { it.feature.type == RailGeoFeatureType.RIVER_BRIDGE || it.feature.type == RailGeoFeatureType.GHAT_VIADUCT }
    .minByOrNull { abs(it.routeMeters - currentMeters) }
  val riverDeltaMeters = nearestRiver?.let { (it.routeMeters - currentMeters).toFloat() } ?: 9999f
  val riverVisible = nearestRiver != null && riverDeltaMeters in -220f..440f

  val nearestRob = projectedGeoFeatures
    .filter { it.feature.type == RailGeoFeatureType.ROAD_OVERBRIDGE }
    .minByOrNull { abs(it.routeMeters - currentMeters) }
  val robDeltaMeters = nearestRob?.let { (it.routeMeters - currentMeters).toFloat() } ?: 9999f
  val robVisible = nearestRob != null && robDeltaMeters in -200f..440f

  val upcomingGeo = projectedGeoFeatures.firstOrNull { it.routeMeters >= currentMeters - 40.0 }
  val upcomingStationDistKm = upcomingHaltTuple?.let { ((it.second - currentMeters).coerceAtLeast(0.0) / 1000.0) }
  val upcomingGeoDistKm = upcomingGeo?.let { ((it.routeMeters - currentMeters).coerceAtLeast(0.0) / 1000.0) }

  fun pushStateToJs(wv: WebView?) {
    if (wv == null || !sceneReady) return
    val payload = JSONObject().apply {
      put("trainNumber", train.trainNumber)
      put("trainName", train.trainName)
      put("rakeType", train.rakeType.name)
      put("electrified", electrified)
      put("corridorId", train.corridorId)
      put("corridorName", corridorName)
      put("nextStationCode", displayStationCode)
      put("nextStationName", displayStationName)
      put("nextPlatform", displayPlatform)
      put("stationVisible", stationVisible)
      put("stationDelta", stationDeltaMeters.toDouble())
      put("stationHasFob", stationHasFob)
      put("riverVisible", riverVisible)
      put("riverDelta", riverDeltaMeters.toDouble())
      put("robVisible", robVisible)
      put("robDelta", robDeltaMeters.toDouble())
      put("hillIntensity", terrainProfile.hillIntensity.toDouble())
      put("routeProgressRatio", scrubRatio.toDouble())
      put("speedKmh", train.speedKmh)
      put("isNight", isNight)
      put("isPlaying", isPlaying)
      put("playbackMultiplier", speedMultiplier)
      put("cameraMode", activeCamera.jsKey)
    }.toString()
    wv.evaluateJavascript("window.Rail3D && window.Rail3D.updateState($payload);", null)
  }

  val liveLat = liveSample?.latitude ?: train.latitude
  val liveLon = liveSample?.longitude ?: train.longitude
  val liveBearing = liveSample?.bearingDegrees ?: train.bearingDegrees

  LaunchedEffect(
    isMapMode,
    isInspection,
    (liveLat * 350.0).toInt(),
    (liveLon * 350.0).toInt(),
    isNight,
  ) {
    if (!isMapMode && !isInspection) {
      realMapSnapshot = RealMapContextProvider.fetchMapContext(
        lat = liveLat,
        lon = liveLon,
        bearingDegrees = liveBearing,
        isNight = isNight,
      )
    }
  }

  val projectedBuildings = remember(realMapSnapshot, liveLat, liveLon, liveBearing) {
    val snap = realMapSnapshot ?: return@remember emptyList()
    snap.buildings.mapNotNull { b ->
      val (xR, zA) = RealMapContextProvider.projectLatLonToTrainLocal(
        trainLat = liveLat,
        trainLon = liveLon,
        bearingDegrees = liveBearing,
        targetLat = b.centerLat,
        targetLon = b.centerLon,
      )
      if (abs(xR) < 12.5f || xR !in -240f..240f || zA !in -200f..340f) {
        null
      } else {
        ProjectedBuildingBox(
          xRight = xR,
          zAhead = zA,
          width = b.widthMeters,
          depth = b.depthMeters,
          height = b.heightMeters,
        )
      }
    }.take(72)
  }

  LaunchedEffect(sceneReady, isMapMode, realMapSnapshot, projectedBuildings, liveLat, liveLon, liveBearing) {
    val wv = webView ?: return@LaunchedEffect
    val snap = realMapSnapshot ?: return@LaunchedEffect
    if (!sceneReady || isMapMode) return@LaunchedEffect

    val (centerR, centerA) = RealMapContextProvider.projectLatLonToTrainLocal(
      trainLat = liveLat,
      trainLon = liveLon,
      bearingDegrees = liveBearing,
      targetLat = snap.tileCenterLat,
      targetLon = snap.tileCenterLon,
    )
    val bArr = JSONArray()
    projectedBuildings.forEach { b ->
      bArr.put(
        JSONObject().apply {
          put("x", b.xRight.toDouble())
          put("z", b.zAhead.toDouble())
          put("w", b.width.toDouble())
          put("d", b.depth.toDouble())
          put("h", b.height.toDouble())
        },
      )
    }
    val json = JSONObject().apply {
      put("mapSpanMeters", snap.mapSpanMeters.toDouble())
      put("centerRightMeters", centerR.toDouble())
      put("centerAheadMeters", centerA.toDouble())
      put("bearingDegrees", liveBearing.toDouble())
      put("buildings", bArr)
      if (snap.tileDataUri != null && snap.tileDataUri != lastSentTileUri) {
        lastSentTileUri = snap.tileDataUri
        put("tileDataUri", snap.tileDataUri)
      }
    }.toString()
    wv.evaluateJavascript("window.Rail3D && window.Rail3D.updateRealMapContext($json);", null)
  }

  LaunchedEffect(
    sceneReady,
    train.trainNumber,
    train.rakeType,
    train.speedKmh,
    scrubRatio,
    displayStationCode,
    displayPlatform,
    stationVisible,
    riverVisible,
    robVisible,
    terrainProfile.hillIntensity,
    electrified,
    isNight,
    isPlaying,
    speedMultiplier,
  ) {
    pushStateToJs(webView)
  }

  LaunchedEffect(sceneReady, activeCamera) {
    val wv = webView ?: return@LaunchedEffect
    if (!sceneReady) return@LaunchedEffect
    if (activeCamera != Train3DCameraAngle.MAP3D) {
      wv.evaluateJavascript("window.Rail3D && window.Rail3D.setCameraMode('${activeCamera.jsKey}');", null)
    }
  }

  LaunchedEffect(isMapMode, webView, useNative3DFallback) {
    val wv = webView ?: return@LaunchedEffect
    if (isMapMode || useNative3DFallback) {
      runCatching {
        wv.visibility = View.INVISIBLE
        wv.onPause()
      }
    } else {
      runCatching {
        wv.visibility = View.VISIBLE
        wv.onResume()
        wv.resumeTimers()
      }
    }
  }

  val obsidianFill = Color(0xDB0A0F1A)
  val hairlineStroke = Color(0x22FFFFFF)
  val amberAccent = RailRadarColors.DarkPrimary
  val emeraldAccent = RailRadarColors.DarkStatusOnTime

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(if (isMapMode) Color.Transparent else RailRadarColors.DarkSurface)
      .testTag("train_3d_scene_view"),
  ) {
    if (!isMapMode && useNative3DFallback) {
      NativeTrain3DFallbackCanvas(
        rakeType = train.rakeType,
        electrified = electrified,
        speedKmh = train.speedKmh,
        isNight = isNight,
        isPlaying = isPlaying,
        playbackMultiplier = speedMultiplier,
        cameraMode = activeCamera,
        scrubRatio = scrubRatio,
        stationVisible = stationVisible,
        stationDeltaMeters = stationDeltaMeters,
        stationHasFob = stationHasFob,
        riverVisible = riverVisible,
        riverDeltaMeters = riverDeltaMeters,
        robVisible = robVisible,
        robDeltaMeters = robDeltaMeters,
        hillIntensity = terrainProfile.hillIntensity,
        nearbyBuildings = projectedBuildings,
        onOrbitGesture = {
          if (activeCamera != Train3DCameraAngle.ORBIT360) {
            activeCamera = Train3DCameraAngle.ORBIT360
          }
        },
        modifier = Modifier.fillMaxSize(),
      )
    } else if (!isInspection && webView != null) {
      LaunchedEffect(webView) {
        runCatching {
          webView.onResume()
          webView.resumeTimers()
          webView.post {
            if (webView.url == null) {
              webView.loadUrl(TRAIN_3D_URL)
            }
          }
        }
      }

      AndroidView(
        factory = { webView },
        update = { view ->
          val targetVis = if (isMapMode || useNative3DFallback) View.INVISIBLE else View.VISIBLE
          if (view.visibility != targetVis) {
            view.visibility = targetVis
          }
        },
        modifier = Modifier.fillMaxSize(),
      )

      DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_RESUME -> if (!isMapMode && !useNative3DFallback) {
              runCatching {
                webView.onResume()
                webView.resumeTimers()
              }
            }
            Lifecycle.Event.ON_PAUSE -> runCatching { webView.onPause() }
            else -> Unit
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
          lifecycleOwner.lifecycle.removeObserver(observer)
          runCatching {
            webView.stopLoading()
            webView.destroy()
          }
        }
      }
    }

    if (sceneError != null && !useNative3DFallback) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = obsidianFill,
        border = BorderStroke(1.dp, RailRadarColors.DarkStatusDelayed.copy(alpha = 0.7f)),
        modifier = Modifier
          .align(Alignment.Center)
          .padding(horizontal = 24.dp)
          .testTag("3d_webgl_error_banner"),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "3D Cab Renderer Warning",
            style = MaterialTheme.typography.titleSmall,
            color = RailRadarColors.DarkStatusDelayed,
          )
          Text(
            text = sceneError ?: "Unable to initialize hardware WebGL2 surface.",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCBD5E1),
          )
          Button(
            onClick = {
              sceneError = null
              sceneReady = false
              webView?.post { webView.loadUrl(TRAIN_3D_URL) }
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = amberAccent,
              contentColor = Color(0xFF0A0F1A),
            ),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Reload 3D Engine")
          }
        }
      }
    }

    // Compact Single-Row Cab Telemetry Strip (Top)
    if (!isFullscreen) {
      Row(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          onClick = onBack,
          shape = RoundedCornerShape(14.dp),
          color = obsidianFill,
          border = BorderStroke(1.dp, hairlineStroke),
          modifier = Modifier
            .size(48.dp)
            .testTag("3d_back_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back to radar",
              tint = Color.White,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Surface(
          onClick = onOpenAlongTheWay,
          shape = RoundedCornerShape(14.dp),
          color = obsidianFill,
          border = BorderStroke(1.dp, hairlineStroke),
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("3d_title_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(
              modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(emeraldAccent),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${train.trainNumber} · ${train.trainName}",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "$origin → $dest",
                style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                color = amberAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        Surface(
          onClick = onOpenAlongTheWay,
          shape = RoundedCornerShape(14.dp),
          color = obsidianFill,
          border = BorderStroke(1.dp, hairlineStroke),
          modifier = Modifier
            .height(48.dp)
            .testTag("3d_route_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Route,
              contentDescription = "Open route timetable and coach map",
              tint = amberAccent,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "Route",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = Color.White,
            )
          }
        }

        Surface(
          onClick = {
            val shareText = "Tracking ${train.trainNumber} ${train.trainName} ($origin -> $dest) at ${train.speedKmh} km/h on RailRadar"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_TEXT, shareText)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share live train"))
          },
          shape = RoundedCornerShape(14.dp),
          color = obsidianFill,
          border = BorderStroke(1.dp, hairlineStroke),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.Share,
              contentDescription = "Share train status",
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
          }
        }

        Surface(
          onClick = {
            onToggleLighting(if (isNight) LightingMode.DAYLIGHT_ATLAS else LightingMode.NIGHT_CAB)
          },
          shape = RoundedCornerShape(14.dp),
          color = obsidianFill,
          border = BorderStroke(1.dp, hairlineStroke),
          modifier = Modifier
            .size(48.dp)
            .testTag("3d_lighting_toggle"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isNight) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
              contentDescription = "Toggle daylight or night cab atmosphere",
              tint = amberAccent,
              modifier = Modifier.size(18.dp),
            )
          }
        }

        Surface(
          onClick = { isFullscreen = true },
          shape = RoundedCornerShape(14.dp),
          color = obsidianFill,
          border = BorderStroke(1.dp, hairlineStroke),
          modifier = Modifier
            .size(48.dp)
            .testTag("3d_fullscreen_toggle"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.Fullscreen,
              contentDescription = "Hide HUD controls",
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      // Live GPS Geography & Upcoming Crossing Strip (directly mirrors map GPS position)
      val activeStructureLabel = when {
        stationVisible -> "At ${activeStationTuple!!.first.stationName} · PF $displayPlatform"
        riverVisible -> "Crossing ${nearestRiver!!.feature.name}"
        robVisible -> "Passing under ${nearestRob!!.feature.name}"
        upcomingGeo != null && (upcomingStationDistKm == null || (upcomingGeoDistKm ?: Double.MAX_VALUE) < upcomingStationDistKm) ->
          String.format(Locale.US, "Next: %s · %.1f km", upcomingGeo.feature.name, upcomingGeoDistKm ?: 0.0)
        upcomingHaltTuple != null ->
          String.format(Locale.US, "Next: %s · %.1f km", upcomingHaltTuple.first.stationName, upcomingStationDistKm ?: 0.0)
        else -> terrainProfile.regionLabel
      }
      val jumpTargetMeters: Double? = when {
        stationVisible || riverVisible || robVisible -> null
        upcomingGeo != null && (upcomingStationDistKm == null || (upcomingGeoDistKm ?: Double.MAX_VALUE) < upcomingStationDistKm) ->
          upcomingGeo.routeMeters
        upcomingHaltTuple != null -> upcomingHaltTuple.second
        else -> null
      }

      Row(
        modifier = Modifier
          .align(Alignment.TopStart)
          .statusBarsPadding()
          .padding(top = 64.dp, start = 12.dp, end = 68.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          onClick = {
            if (jumpTargetMeters != null && totalRouteMeters > 100.0) {
              isUserPreviewing = true
              val nextR = ((jumpTargetMeters - 135.0) / totalRouteMeters).toFloat().coerceIn(0f, 1f)
              scrubRatio = nextR
            }
          },
          enabled = jumpTargetMeters != null,
          shape = RoundedCornerShape(12.dp),
          color = obsidianFill,
          border = BorderStroke(1.dp, hairlineStroke),
          modifier = Modifier
            .weight(1f, fill = false)
            .minimumInteractiveComponentSize()
            .testTag("3d_gps_geography_pill"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = terrainProfile.regionLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = emeraldAccent,
              maxLines = 1,
            )
            Text(
              text = "·",
              color = Color(0xFF64748B),
              style = MaterialTheme.typography.labelSmall,
            )
            Text(
              text = activeStructureLabel,
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFFE2E8F0),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (isUserPreviewing || speedMultiplier > 1) {
          Surface(
            onClick = {
              isUserPreviewing = false
              speedMultiplier = 1
              scrubRatio = train.routeProgressRatio
            },
            shape = RoundedCornerShape(12.dp),
            color = amberAccent,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("3d_reset_live_gps_pill"),
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Live GPS",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFF0A0F1A),
              )
            }
          }
        }
      }

      // Collapsible Right-Edge Vertical Railfan Camera Rail
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = obsidianFill,
        border = BorderStroke(1.dp, hairlineStroke),
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .padding(end = 10.dp, bottom = 36.dp)
          .testTag("3d_vertical_camera_rail"),
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp),
        ) {
          Row(
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(12.dp))
              .clickable { railExpanded = !railExpanded }
              .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (railExpanded) Icons.Outlined.ChevronRight else Icons.Outlined.ChevronLeft,
              contentDescription = if (railExpanded) "Collapse camera rail" else "Expand camera rail",
              tint = amberAccent,
              modifier = Modifier.size(18.dp),
            )
          }

          if (railExpanded) {
            HorizontalDivider(color = hairlineStroke, modifier = Modifier.width(34.dp))
            Train3DCameraAngle.entries.forEach { cam ->
              val selected = activeCamera == cam
              Column(
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(12.dp))
                  .background(if (selected) Color(0xFF1B2538) else Color.Transparent)
                  .clickable {
                    activeCamera = cam
                  }
                  .padding(horizontal = 6.dp, vertical = 6.dp)
                  .testTag("3d_cam_${cam.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Icon(
                  imageVector = cam.icon,
                  contentDescription = cam.label,
                  tint = if (selected) amberAccent else Color(0xFFCBD5E1),
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = cam.label,
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  ),
                  color = if (selected) amberAccent else Color(0xFF94A3B8),
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    } else {
      Surface(
        onClick = { isFullscreen = false },
        shape = RoundedCornerShape(14.dp),
        color = obsidianFill,
        border = BorderStroke(1.dp, hairlineStroke),
        modifier = Modifier
          .align(Alignment.TopEnd)
          .statusBarsPadding()
          .padding(14.dp)
          .size(48.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Outlined.FullscreenExit,
            contentDescription = "Show HUD controls",
            tint = Color.White,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }

    // Bottom Slim Instrument Scrubber Bar + Clean OSM Attribution
    if (!isFullscreen) {
      Column(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = obsidianFill,
          border = BorderStroke(1.dp, hairlineStroke),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Slider(
              value = scrubRatio.coerceIn(0f, 1f),
              onValueChange = { nextRatio ->
                isUserPreviewing = true
                scrubRatio = nextRatio
                if (sceneReady) {
                  webView?.evaluateJavascript("window.Rail3D && window.Rail3D.scrubTo($nextRatio);", null)
                }
              },
              colors = SliderDefaults.colors(
                thumbColor = amberAccent,
                activeTrackColor = amberAccent,
                inactiveTrackColor = Color(0x4564748B),
              ),
              modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Column {
                Row(verticalAlignment = Alignment.Bottom) {
                  Text(
                    text = if (train.isNotRunning) "0" else "${train.speedKmh}",
                    style = TelemetryNumericStyle.copy(
                      fontSize = 22.sp,
                      fontWeight = FontWeight.Bold,
                    ),
                    color = if (train.isNotRunning) RailRadarColors.DarkStatusDelayed else amberAccent,
                  )
                  Spacer(Modifier.width(3.dp))
                  Text(
                    text = "km/h",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFCBD5E1),
                    modifier = Modifier.padding(bottom = 2.dp),
                  )
                }
                Text(
                  text = if (train.isNotRunning) "Not Running" else IstAtmosphere.formattedIstClock(),
                  style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                  color = if (train.isNotRunning) RailRadarColors.DarkStatusDelayed else Color(0xFF94A3B8),
                )
              }

              Box(
                modifier = Modifier
                  .width(1.dp)
                  .height(32.dp)
                  .background(hairlineStroke),
              )

              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = displayStationName,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = if (train.isNotRunning) {
                    "Stabled · $displayStationCode (PF $displayPlatform)"
                  } else {
                    "ETA $etaClock · ${(scrubRatio * 100).toInt()}%"
                  },
                  style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                  color = Color(0xFF94A3B8),
                )
              }

              Surface(
                onClick = { isPlaying = !isPlaying },
                shape = RoundedCornerShape(12.dp),
                color = amberAccent,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("3d_play_pause_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Pause 3D cab motion" else "Resume 3D cab motion",
                    tint = Color(0xFF0A0F1A),
                    modifier = Modifier.size(22.dp),
                  )
                }
              }

              Surface(
                onClick = {
                  speedMultiplier = when (speedMultiplier) {
                    1 -> 2
                    2 -> 5
                    5 -> 10
                    else -> 1
                  }
                },
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF1B2538),
                border = BorderStroke(1.dp, hairlineStroke),
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .height(48.dp)
                  .testTag("3d_speed_multiplier"),
              ) {
                Box(
                  modifier = Modifier.padding(horizontal = 12.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "${speedMultiplier}x",
                    style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                  )
                }
              }
            }
          }
        }

        Text(
          text = "© OpenStreetMap · OpenFreeMap",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = Color(0xFF94A3B8),
          modifier = Modifier.padding(horizontal = 4.dp),
        )
      }
    }
  }
}
