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
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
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
import com.railradar.android.domain.model.ElectrificationType
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.TrainDetail
import com.railradar.android.domain.usecase.ComputeEtaUseCase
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
  RADAR("RADAR", "Radar", Icons.Outlined.Public),
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Train3DSceneView(
  train: LiveTrainTelemetry,
  detail: TrainDetail?,
  isNight: Boolean,
  onBack: () -> Unit,
  onSwitchToMap: () -> Unit,
  onOpenAlongTheWay: () -> Unit,
  onToggleLighting: (LightingMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val isInspection = LocalInspectionMode.current
  val etaUseCase = remember { ComputeEtaUseCase() }

  var activeCamera by remember { mutableStateOf(Train3DCameraAngle.TAIL) }
  var isPlaying by remember { mutableStateOf(true) }
  var speedMultiplier by remember { mutableIntStateOf(1) }
  var isFullscreen by remember { mutableStateOf(false) }
  var railExpanded by remember { mutableStateOf(true) }
  var sceneReady by remember { mutableStateOf(false) }
  var sceneError by remember { mutableStateOf<String?>(null) }
  var useNative3DFallback by remember { mutableStateOf(false) }
  var scrubRatio by remember(train.trainNumber) { mutableFloatStateOf(train.routeProgressRatio) }

  LaunchedEffect(train.routeProgressRatio) {
    scrubRatio = train.routeProgressRatio
  }

  LaunchedEffect(useNative3DFallback, sceneReady) {
    if (!useNative3DFallback && !sceneReady && !isInspection) {
      kotlinx.coroutines.delay(2_800L)
      if (!sceneReady) {
        Log.w("Rail3DWebView", "WebGL 3D scene timed out initializing; switching to native 3D renderer")
        useNative3DFallback = true
      }
    }
  }

  BackHandler(onBack = onBack)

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
                if (matched != null && matched != Train3DCameraAngle.RADAR) {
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

  fun pushStateToJs(wv: WebView?) {
    if (wv == null || !sceneReady) return
    val payload = JSONObject().apply {
      put("trainNumber", train.trainNumber)
      put("trainName", train.trainName)
      put("rakeType", train.rakeType.name)
      put("electrified", electrified)
      put("corridorId", train.corridorId)
      put("speedKmh", train.speedKmh)
      put("isNight", isNight)
      put("isPlaying", isPlaying)
      put("playbackMultiplier", speedMultiplier)
      put("cameraMode", activeCamera.jsKey)
    }.toString()
    wv.evaluateJavascript("window.Rail3D && window.Rail3D.updateState($payload);", null)
  }

  LaunchedEffect(
    sceneReady,
    train.trainNumber,
    train.rakeType,
    train.speedKmh,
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
    if (activeCamera != Train3DCameraAngle.RADAR) {
      wv.evaluateJavascript("window.Rail3D && window.Rail3D.setCameraMode('${activeCamera.jsKey}');", null)
    }
  }

  val origin = train.originCode.ifBlank { detail?.halts?.firstOrNull()?.stationCode ?: "---" }
  val dest = train.destinationCode.ifBlank { detail?.halts?.lastOrNull()?.stationCode ?: "---" }
  val nextHaltName = detail?.halts?.firstOrNull { it.stationCode == train.nextStationCode }?.stationName
    ?: train.nextStationCode
  val etaClock = etaUseCase.formatEtaIst(train.nextStationEtaMillis)

  val obsidianFill = Color(0xDB0A0F1A)
  val hairlineStroke = Color(0x22FFFFFF)
  val amberAccent = RailRadarColors.DarkPrimary
  val emeraldAccent = RailRadarColors.DarkStatusOnTime

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(RailRadarColors.DarkSurface)
      .testTag("train_3d_scene_view"),
  ) {
    if (useNative3DFallback) {
      NativeTrain3DFallbackCanvas(
        rakeType = train.rakeType,
        electrified = electrified,
        speedKmh = train.speedKmh,
        isNight = isNight,
        isPlaying = isPlaying,
        playbackMultiplier = speedMultiplier,
        cameraMode = activeCamera,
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
        modifier = Modifier.fillMaxSize(),
      )

      DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_RESUME -> runCatching {
              webView.onResume()
              webView.resumeTimers()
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
                    if (cam == Train3DCameraAngle.RADAR) {
                      onSwitchToMap()
                    } else {
                      activeCamera = cam
                    }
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
              onValueChange = { scrubRatio = it },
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
                    text = "${train.speedKmh}",
                    style = TelemetryNumericStyle.copy(
                      fontSize = 22.sp,
                      fontWeight = FontWeight.Bold,
                    ),
                    color = amberAccent,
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
                  text = IstAtmosphere.formattedIstClock(),
                  style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                  color = Color(0xFF94A3B8),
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
                  text = nextHaltName,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "ETA $etaClock · ${(scrubRatio * 100).toInt()}%",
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
