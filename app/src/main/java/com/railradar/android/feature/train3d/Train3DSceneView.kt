package com.railradar.android.feature.train3d

import android.annotation.SuppressLint
import android.content.Intent
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.railradar.android.core.designsystem.IstAtmosphere
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.RailRadarColors
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.ElectrificationType
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.TrainDetail
import com.railradar.android.domain.usecase.ComputeEtaUseCase
import java.util.Locale
import org.json.JSONObject

enum class Train3DCameraAngle(
  val jsKey: String,
  val label: String,
  val icon: ImageVector,
) {
  CHASE("CHASE", "Chase", Icons.Outlined.Navigation),
  FRONT("FRONT", "Front", Icons.Outlined.Train),
  WINDOW("WINDOW", "Window", Icons.Outlined.Window),
  SIDE("SIDE", "Side", Icons.Outlined.ViewCarousel),
  ORBIT("ORBIT", "Orbit", Icons.Outlined.Autorenew),
  AERIAL("AERIAL", "Aerial", Icons.Outlined.Explore),
  MAP("MAP", "Map", Icons.Outlined.Public),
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
  val ext = LocalRailRadarColors.current
  val isInspection = LocalInspectionMode.current
  val etaUseCase = remember { ComputeEtaUseCase() }

  var activeCamera by remember { mutableStateOf(Train3DCameraAngle.CHASE) }
  var isPlaying by remember { mutableStateOf(true) }
  var speedMultiplier by remember { mutableIntStateOf(1) }
  var isFullscreen by remember { mutableStateOf(false) }
  var showAboutDialog by remember { mutableStateOf(false) }
  var sceneReady by remember { mutableStateOf(false) }
  var scrubRatio by remember(train.trainNumber) { mutableFloatStateOf(train.routeProgressRatio) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  LaunchedEffect(train.routeProgressRatio) {
    scrubRatio = train.routeProgressRatio
  }

  BackHandler(onBack = onBack)

  val electrified = detail?.electrification != ElectrificationType.DIESEL_BG &&
    detail?.electrification != ElectrificationType.NARROW_GAUGE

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
    pushStateToJs(webViewRef)
  }

  LaunchedEffect(sceneReady, activeCamera) {
    val wv = webViewRef ?: return@LaunchedEffect
    if (!sceneReady) return@LaunchedEffect
    if (activeCamera != Train3DCameraAngle.MAP) {
      wv.evaluateJavascript("window.Rail3D && window.Rail3D.setCameraMode('${activeCamera.jsKey}');", null)
    }
  }

  val origin = train.originCode.ifBlank { detail?.halts?.firstOrNull()?.stationCode ?: "---" }
  val dest = train.destinationCode.ifBlank { detail?.halts?.lastOrNull()?.stationCode ?: "---" }
  val nextHaltName = detail?.halts?.firstOrNull { it.stationCode == train.nextStationCode }?.stationName
    ?: train.nextStationCode
  val etaClock = etaUseCase.formatEtaIst(train.nextStationEtaMillis)
  val glassFill = Color(0xD6101B2E)
  val glassStroke = Color(0x28FFFFFF)

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(RailRadarColors.DarkSurface)
      .testTag("train_3d_scene_view"),
  ) {
    if (!isInspection) {
      AndroidView(
        factory = { ctx ->
          WebView(ctx).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#0B1324"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.mediaPlaybackRequiresUserGesture = false
            addJavascriptInterface(
              object {
                @JavascriptInterface
                fun onSceneReady() {
                  post {
                    sceneReady = true
                  }
                }

                @JavascriptInterface
                fun onCameraModeChanged(modeKey: String) {
                  post {
                    val matched = Train3DCameraAngle.entries.firstOrNull { it.jsKey == modeKey }
                    if (matched != null && matched != Train3DCameraAngle.MAP) {
                      activeCamera = matched
                    }
                  }
                }
              },
              "AndroidBridge",
            )
            webViewClient = object : WebViewClient() {
              override fun onPageFinished(view: WebView?, url: String?) {
                sceneReady = true
              }
            }
            loadUrl("file:///android_asset/train3d/index.html")
            webViewRef = this
          }
        },
        modifier = Modifier.fillMaxSize(),
      )

      DisposableEffect(Unit) {
        onDispose {
          webViewRef?.apply {
            stopLoading()
            destroy()
          }
          webViewRef = null
        }
      }
    }

    // Top Frosted Glass HUD
    AnimatedVisibility(
      visible = !isFullscreen,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            onClick = onBack,
            shape = CircleShape,
            color = glassFill,
            border = BorderStroke(1.dp, glassStroke),
            modifier = Modifier
              .size(48.dp)
              .testTag("3d_back_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to radar map",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
          }

          Surface(
            onClick = onOpenAlongTheWay,
            shape = RoundedCornerShape(14.dp),
            color = glassFill,
            border = BorderStroke(1.dp, glassStroke),
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("3d_title_pill"),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
              verticalArrangement = Arrangement.Center,
            ) {
              Text(
                text = train.trainName,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${train.trainNumber} · $origin → $dest",
                style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                color = Color(0xFF94A3B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
            shape = CircleShape,
            color = glassFill,
            border = BorderStroke(1.dp, glassStroke),
            modifier = Modifier.size(48.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = "Share train status",
                tint = Color.White,
                modifier = Modifier.size(19.dp),
              )
            }
          }

          Surface(
            onClick = {
              onToggleLighting(if (isNight) LightingMode.DAYLIGHT_ATLAS else LightingMode.NIGHT_CAB)
            },
            shape = CircleShape,
            color = glassFill,
            border = BorderStroke(1.dp, glassStroke),
            modifier = Modifier
              .size(48.dp)
              .testTag("3d_lighting_toggle"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isNight) Icons.Outlined.WbSunny else Icons.Outlined.DarkMode,
                contentDescription = "Toggle day or night sky",
                tint = Color.White,
                modifier = Modifier.size(19.dp),
              )
            }
          }

          Surface(
            onClick = { isFullscreen = true },
            shape = CircleShape,
            color = glassFill,
            border = BorderStroke(1.dp, glassStroke),
            modifier = Modifier
              .size(48.dp)
              .testTag("3d_fullscreen_toggle"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Outlined.Fullscreen,
                contentDescription = "Hide HUD controls",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        // Sub-row: [Along the way v] + Train Preview Thumbnail
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            onClick = onOpenAlongTheWay,
            shape = CircleShape,
            color = glassFill,
            border = BorderStroke(1.dp, glassStroke),
            modifier = Modifier
              .height(48.dp)
              .testTag("3d_along_the_way_pill"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Directions,
                contentDescription = null,
                tint = RailRadarColors.DarkPrimary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Along the way",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
              )
              Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(18.dp),
              )
            }
          }

          TrainRakePreviewBadge(
            rakeType = train.rakeType,
            onClick = onOpenAlongTheWay,
          )
        }
      }
    }

    if (isFullscreen) {
      Surface(
        onClick = { isFullscreen = false },
        shape = CircleShape,
        color = glassFill,
        border = BorderStroke(1.dp, glassStroke),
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

    // Bottom Floating Frosted Glass Dock + Attribution Strip below
    AnimatedVisibility(
      visible = !isFullscreen,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = Color(0xDB111C30),
          border = BorderStroke(1.dp, glassStroke),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Slider(
              value = scrubRatio.coerceIn(0f, 1f),
              onValueChange = { scrubRatio = it },
              colors = SliderDefaults.colors(
                thumbColor = RailRadarColors.DarkPrimary,
                activeTrackColor = RailRadarColors.DarkPrimary,
                inactiveTrackColor = Color(0x4564748B),
              ),
              modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Column {
                Row(verticalAlignment = Alignment.Bottom) {
                  Text(
                    text = "≈${train.speedKmh}",
                    style = TelemetryNumericStyle.copy(
                      fontSize = 22.sp,
                      fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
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
                  .height(34.dp)
                  .background(Color(0x28FFFFFF)),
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
                  text = "Next · $etaClock",
                  style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                  color = Color(0xFF94A3B8),
                )
              }

              Surface(
                onClick = { isPlaying = !isPlaying },
                shape = CircleShape,
                color = RailRadarColors.DarkPrimary,
                modifier = Modifier
                  .size(48.dp)
                  .testTag("3d_play_pause_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Pause 3D motion" else "Play 3D motion",
                    tint = Color.White,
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
                shape = CircleShape,
                color = Color(0xFF1C2942),
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .height(40.dp)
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

            // 7-Camera Segmented Strip
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = Color(0x9909101E),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Train3DCameraAngle.entries.forEach { cam ->
                  val selected = activeCamera == cam
                  Column(
                    modifier = Modifier
                      .weight(1f)
                      .minimumInteractiveComponentSize()
                      .clip(RoundedCornerShape(10.dp))
                      .background(if (selected) Color(0xFF1C2B46) else Color.Transparent)
                      .clickable {
                        if (cam == Train3DCameraAngle.MAP) {
                          onSwitchToMap()
                        } else {
                          activeCamera = cam
                        }
                      }
                      .padding(vertical = 6.dp)
                      .testTag("3d_cam_${cam.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    Icon(
                      imageVector = cam.icon,
                      contentDescription = cam.label,
                      tint = if (selected) RailRadarColors.DarkPrimary else Color(0xFFCBD5E1),
                      modifier = Modifier.size(16.dp),
                    )
                    Text(
                      text = cam.label,
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                      ),
                      color = if (selected) RailRadarColors.DarkPrimary else Color(0xFFCBD5E1),
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        }

        // Attribution clearly below dock with zero overlap
        Surface(
          onClick = { showAboutDialog = true },
          shape = RoundedCornerShape(8.dp),
          color = Color(0xB809101E),
        ) {
          Text(
            text = "© OpenStreetMap · OpenFreeMap · About this view",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = Color(0xFFCBD5E1),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
    }
  }

  if (showAboutDialog) {
    AlertDialog(
      onDismissRequest = { showAboutDialog = false },
      title = { Text("About RailRadar 3D View") },
      text = {
        Text(
          "Real-time WebGL2 3D locomotive & rake visualization calibrated to ${train.trainNumber} (${train.rakeType.displayLabel}), paired with OpenStreetMap and OpenFreeMap rail corridor geometry.",
        )
      },
      confirmButton = {
        TextButton(onClick = { showAboutDialog = false }) {
          Text("Close")
        }
      },
    )
  }
}

@Composable
private fun TrainRakePreviewBadge(
  rakeType: RakeType,
  onClick: () -> Unit,
) {
  val accentColor = when (rakeType) {
    RakeType.VANDE_BHARAT -> Color(0xFF1E56C9)
    RakeType.RAJDHANI_LHB -> Color(0xFFBE262A)
    RakeType.SHATABDI_LHB -> Color(0xFF2563EB)
    RakeType.EXPRESS_LHB -> Color(0xFFD97706)
    RakeType.EXPRESS_ICF -> Color(0xFF10B981)
    RakeType.FREIGHT -> Color(0xFF64748B)
  }
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = Color(0xFF131E33),
    border = BorderStroke(1.dp, Color(0x45FFFFFF)),
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .size(width = 76.dp, height = 46.dp),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
          brush = Brush.verticalGradient(
            listOf(Color(0xFF2D466E), Color(0xFF1B2B45)),
          ),
        )
        drawLine(
          color = Color(0xFF7B8794),
          start = Offset(0f, size.height * 0.85f),
          end = Offset(size.width, size.height * 0.55f),
          strokeWidth = 3f,
        )
        val nose = Path().apply {
          moveTo(size.width * 0.14f, size.height * 0.78f)
          lineTo(size.width * 0.25f, size.height * 0.36f)
          lineTo(size.width * 0.88f, size.height * 0.24f)
          lineTo(size.width * 0.88f, size.height * 0.62f)
          close()
        }
        drawPath(nose, color = Color(0xFFE6EDF6))
        drawRoundRect(
          color = accentColor,
          topLeft = Offset(size.width * 0.20f, size.height * 0.58f),
          size = Size(size.width * 0.66f, size.height * 0.11f),
          cornerRadius = CornerRadius(4f, 4f),
        )
      }
      Box(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(4.dp)
          .clip(CircleShape)
          .background(Color(0xA809101E))
          .padding(3.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.CameraAlt,
          contentDescription = "Inspect train coaches",
          tint = Color.White,
          modifier = Modifier.size(11.dp),
        )
      }
    }
  }
}
