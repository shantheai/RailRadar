package com.railradar.android.feature.traindetail

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AlarmAdd
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.ExceptionSignalBadge
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryHeroStyle
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.core.geo.BearingCalc
import com.railradar.android.core.geo.Haversine
import com.railradar.android.data.local.RailwayStoriesAndArchive
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.CoachLayout
import com.railradar.android.domain.model.CoachPosition
import com.railradar.android.domain.model.CrossingAlert
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.StationHalt
import com.railradar.android.domain.model.TelemetryFreshness
import com.railradar.android.domain.model.TrainDetail
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.domain.usecase.ComputeEtaUseCase
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainDetailSheet(
  train: LiveTrainTelemetry?,
  detail: TrainDetail?,
  cameraMode: CameraMode,
  selectedCoachCode: String?,
  selectedCoachLayout: CoachLayout?,
  highlightedPnrCoach: String?,
  highlightedPnrBerth: Int?,
  crossingAlert: CrossingAlert?,
  showRegionalNames: Boolean,
  isLiveJourneyActive: Boolean,
  onDismiss: () -> Unit,
  onToggleCabRide: () -> Unit,
  onFollowTrain: () -> Unit,
  onToggleLiveJourney: (LiveTrainTelemetry) -> Unit,
  onCoachClick: (CoachPosition) -> Unit,
  onScheduleAlarm: (StationHalt, Int) -> Unit,
  onLogJourney: () -> Unit,
  onLogCustomJourney: (trainNumber: String, fromCode: String, toCode: String, dateLabel: String) -> Unit = { _, _, _, _ -> onLogJourney() },
  isBookmarked: Boolean = false,
  onToggleBookmark: () -> Unit = {},
  allTrains: List<LiveTrainTelemetry> = emptyList(),
  onSelectTrain: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val ext = LocalRailRadarColors.current
  val etaFormatter = remember { ComputeEtaUseCase() }
  val trainKey = train?.trainNumber
  var showAlarmPicker by remember(trainKey) { mutableStateOf(false) }
  var showCustomLogDialog by remember(trainKey) { mutableStateOf(false) }
  var showStatsTab by remember(trainKey) { mutableStateOf(false) }
  var leadMinutes by remember { mutableIntStateOf(15) }
  var expanded by remember(trainKey) { mutableStateOf(false) }
  var dragAccumulator by remember(trainKey) { mutableFloatStateOf(0f) }
  var pendingAlarmHalt by remember(trainKey) { mutableStateOf<Pair<String, StationHalt>?>(null) }

  var pendingLiveJourneyTrain by remember(trainKey) { mutableStateOf<LiveTrainTelemetry?>(null) }

  val notificationLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    val pending = pendingAlarmHalt
    pendingAlarmHalt = null
    if (granted && pending != null && pending.first == train?.trainNumber) {
      onScheduleAlarm(pending.second, leadMinutes)
      showAlarmPicker = false
    }
  }

  val liveJourneyPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { grants ->
    val pending = pendingLiveJourneyTrain
    pendingLiveJourneyTrain = null
    val hasLoc = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    if (pending != null && hasLoc) {
      onToggleLiveJourney(pending)
    }
  }

  if (train != null) {
    BackHandler(onBack = onDismiss)
  }

  AnimatedVisibility(
    visible = train != null,
    enter = slideInVertically(
      animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
      initialOffsetY = { it },
    ),
    exit = slideOutVertically(targetOffsetY = { it }),
    modifier = modifier,
  ) {
    if (train == null) return@AnimatedVisibility
    val isCabRide = cameraMode is CameraMode.ScenicCabRide

    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = if (expanded) 580.dp else 400.dp)
        .testTag("train_inspector_sheet"),
      shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, ext.glassStroke),
      tonalElevation = 4.dp,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 10.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .draggable(
              orientation = Orientation.Vertical,
              state = rememberDraggableState { delta ->
                dragAccumulator += delta
                if (dragAccumulator < -45f) {
                  expanded = true
                  dragAccumulator = 0f
                } else if (dragAccumulator > 45f) {
                  expanded = false
                  dragAccumulator = 0f
                }
              },
              onDragStopped = { dragAccumulator = 0f },
            )
            .clickable { expanded = !expanded }
            .padding(vertical = 8.dp),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier = Modifier
              .width(42.dp)
              .height(4.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(ext.onSurfaceMuted.copy(alpha = 0.45f)),
          )
        }

        NtesLiveStrip(
          trainNumber = train.trainNumber,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = train.trainNumber,
                style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = train.rakeType.displayLabel,
                style = MaterialTheme.typography.labelMedium,
                color = ext.onSurfaceMuted,
              )
              if (!train.isNotRunning) {
                DelaySignalBadge(delayMinutes = train.delayMinutes)
              }
              if (train.exceptionType != TrainExceptionType.NONE) {
                ExceptionSignalBadge(
                  label = train.exceptionType.label,
                  isCritical = train.exceptionType.isSevere,
                )
              } else if (train.isNotRunning) {
                ExceptionSignalBadge(
                  label = "Not Running",
                  isCritical = true,
                )
              }
              val provenanceLabel = when (train.freshness) {
                TelemetryFreshness.LIVE -> "✓ Live"
                TelemetryFreshness.STALE -> "⏱ Stale"
                TelemetryFreshness.ESTIMATED -> "≈ Est"
                TelemetryFreshness.DEMO -> "DEMO · ≈ Est"
                TelemetryFreshness.UNAVAILABLE -> "Unavailable"
              }
              val provenanceColor = when (train.freshness) {
                TelemetryFreshness.LIVE -> ext.statusOnTime
                TelemetryFreshness.STALE -> ext.statusMinorDelay
                TelemetryFreshness.UNAVAILABLE -> ext.statusDelayed
                else -> MaterialTheme.colorScheme.primary
              }
              Text(
                text = provenanceLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = provenanceColor,
              )
              if (train.observedAtMillis > 0L &&
                (train.freshness == TelemetryFreshness.LIVE || train.freshness == TelemetryFreshness.STALE)
              ) {
                val ageSec = ((System.currentTimeMillis() - train.observedAtMillis) / 1000L).coerceAtLeast(0L)
                val ageText = if (ageSec < 60L) "${ageSec}s ago" else "${ageSec / 60L}m ago"
                Text(
                  text = "· $ageText",
                  style = MaterialTheme.typography.labelSmall,
                  color = ext.onSurfaceMuted,
                )
              }
              if (train.isVerifiedTrack) {
                Text(
                  text = "· OSM Rail",
                  style = MaterialTheme.typography.labelSmall,
                  color = ext.statusOnTime,
                )
              }
            }
            Text(
              text = train.trainName,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = {
                val pct = (train.routeProgressRatio.coerceIn(0f, 1f) * 100).roundToInt()
                val statusStr = when {
                  train.isNotRunning -> train.exceptionType.label
                  train.isHalted -> "Halted at ${train.nextStationCode}"
                  train.delayMinutes <= 4 -> "On time"
                  else -> "+${train.delayMinutes}m delay"
                }
                val midnights = detail?.let { computeMidnightCrossings(it.halts).size } ?: 0
                val summary = buildString {
                  append("${train.trainNumber} · ${train.trainName} (${train.rakeType.displayLabel})")
                  if (train.originCode.isNotBlank() && train.destinationCode.isNotBlank()) {
                    append("\nRoute: ${train.originCode} → ${train.destinationCode}")
                  }
                  append("\nStatus: $statusStr · ${train.speedKmh} km/h · $pct% complete")
                  if (!train.isNotRunning && train.nextStationCode.isNotBlank()) {
                    append("\nNext stop: ${train.nextStationCode} · ETA ${etaFormatter.formatEtaIst(train.nextStationEtaMillis)} IST")
                  }
                  if (midnights > 0) {
                    append("\nOvernight crossings: $midnights midnight${if (midnights == 1) "" else "s"}")
                  }
                  append("\n\nShared via RailRadar")
                }
                val share = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_SUBJECT, "${train.trainNumber} ${train.trainName}")
                  putExtra(Intent.EXTRA_TEXT, summary)
                }
                runCatching {
                  context.startActivity(Intent.createChooser(share, "Share Live Train Status"))
                }
              },
              modifier = Modifier.testTag("train_share_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = "Share live journey",
                tint = ext.onSurfaceMuted,
                modifier = Modifier.size(22.dp),
              )
            }
            IconButton(
              onClick = onToggleBookmark,
              modifier = Modifier.testTag("train_bookmark_button"),
            ) {
              Icon(
                imageVector = if (isBookmarked) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = if (isBookmarked) "Remove train bookmark" else "Bookmark train",
                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
                modifier = Modifier.size(22.dp),
              )
            }
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.testTag("close_inspector_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Close train inspector",
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }

        if (train.exceptionType != TrainExceptionType.NONE && train.exceptionSummary.isNotBlank()) {
          val excColor = if (train.exceptionType.isSevere) ext.statusDelayed else ext.statusMinorDelay
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = excColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, excColor.copy(alpha = 0.4f)),
          ) {
            Text(
              text = "${train.exceptionType.label}: ${train.exceptionSummary}",
              style = MaterialTheme.typography.bodySmall,
              color = excColor,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }

        if (crossingAlert != null) {
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("crossing_radar_banner"),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = String.format(
                  Locale.US,
                  "Crossing Radar: %s (%s) %.1f km ahead · %d km/h closing",
                  crossingAlert.otherTrainNumber,
                  crossingAlert.otherTrainName,
                  crossingAlert.distanceKm,
                  crossingAlert.closingSpeedKmh,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(ext.surfaceSubtle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = when {
                train.isNotRunning -> "STATUS"
                train.isHalted -> "HALTED"
                else -> "LIVE SPEED"
              },
              style = MaterialTheme.typography.labelSmall,
              color = ext.onSurfaceMuted,
            )
            Text(
              text = when {
                train.isNotRunning -> "Not Running"
                train.isHalted -> "At Station"
                else -> "${train.speedKmh} km/h"
              },
              style = TelemetryHeroStyle,
              color = when {
                train.isNotRunning -> ext.statusDelayed
                train.isHalted -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
              },
            )
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = if (train.isNotRunning) "STABLED AT" else "NEXT HALT",
              style = MaterialTheme.typography.labelSmall,
              color = ext.onSurfaceMuted,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              StationCodeChip(code = train.nextStationCode, highlighted = true)
              val pfPrefix = if (train.isStrictlyLive) "PF" else "PF ≈"
              Text(
                text = "$pfPrefix ${train.platformNumber ?: "—"}",
                style = TelemetryNumericStyle,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = if (train.isNotRunning) "SCHEDULE" else "ETA",
              style = MaterialTheme.typography.labelSmall,
              color = ext.onSurfaceMuted,
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = if (train.isNotRunning) "Stationary" else if (train.isHalted) "Halted" else etaFormatter.formatEtaIst(train.nextStationEtaMillis),
              style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
              color = if (train.isNotRunning) ext.onSurfaceMuted else MaterialTheme.colorScheme.primary,
            )
            Text(
              text = if (train.isNotRunning || train.isHalted) "0 km/h" else "IST",
              style = MaterialTheme.typography.labelSmall,
              color = ext.onSurfaceMuted,
            )
          }
        }

        if (train.elevationMeters > 0 || (detail != null && detail.scenicHighlight.isNotBlank())) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(ext.surfaceSubtle)
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Landscape,
              contentDescription = null,
              tint = ext.statusOnTime,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = buildString {
                if (train.elevationMeters > 0) append("${train.elevationMeters}m ASL")
                if (train.gradientLabel.isNotBlank()) append(" · ${train.gradientLabel}")
                if (detail != null && detail.scenicHighlight.isNotBlank()) {
                  append(" · ${detail.scenicHighlight}")
                }
              },
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // Curated 2-line Railway Story card
        val story = remember(train.trainNumber, train.trainName, train.rakeType) {
          RailwayStoriesAndArchive.storyForTrain(train.trainNumber, train.trainName, train.rakeType)
        }
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("railway_story_card"),
          shape = MaterialTheme.shapes.small,
          color = ext.surfaceElevated,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = "${story.tag} · ${story.title}",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = story.summary,
              style = MaterialTheme.typography.bodySmall,
              color = ext.onSurfaceMuted,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onToggleCabRide,
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("lock_cab_view_button"),
            colors = ButtonDefaults.buttonColors(
              containerColor = if (isCabRide) ext.statusOnTime else MaterialTheme.colorScheme.primary,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(Icons.Outlined.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              text = if (isCabRide) "Return to 3D view" else "3D View",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          OutlinedButton(
            onClick = onFollowTrain,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("follow_train_button"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(Icons.Outlined.GpsFixed, contentDescription = "Follow train", modifier = Modifier.size(18.dp))
          }

          OutlinedButton(
            onClick = { showAlarmPicker = !showAlarmPicker },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("set_arrival_alarm_button"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(Icons.Outlined.AlarmAdd, contentDescription = "Set arrival alarm", modifier = Modifier.size(18.dp))
          }

          OutlinedButton(
            onClick = { showCustomLogDialog = true },
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("log_journey_button"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Log to Rail Passport", modifier = Modifier.size(18.dp))
          }
        }

        OutlinedButton(
          onClick = {
            if (isLiveJourneyActive) {
              onToggleLiveJourney(train)
            } else {
              val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
              ) == PackageManager.PERMISSION_GRANTED
              val hasCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
              ) == PackageManager.PERMISSION_GRANTED
              val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                androidx.core.content.ContextCompat.checkSelfPermission(
                  context,
                  Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
              if ((!hasFine && !hasCoarse) || needsNotif) {
                val req = buildList {
                  if (!hasFine && !hasCoarse) {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                  }
                  if (needsNotif) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                  }
                }
                pendingLiveJourneyTrain = train
                liveJourneyPermLauncher.launch(req.toTypedArray())
              } else {
                onToggleLiveJourney(train)
              }
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("live_journey_notification_button"),
          border = BorderStroke(
            1.dp,
            if (isLiveJourneyActive) ext.statusOnTime else ext.glassStroke,
          ),
        ) {
          Icon(
            imageVector = Icons.Outlined.NotificationsActive,
            contentDescription = null,
            tint = if (isLiveJourneyActive) ext.statusOnTime else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (isLiveJourneyActive) {
              "Live Journey notification active (tap to stop)"
            } else {
              "Pin live journey notification & Glance widget"
            },
          )
        }

        if (showAlarmPicker && detail != null) {
          val upcomingHalts = detail.halts.filter { !it.isPassed }.ifEmpty { detail.halts.takeLast(1) }
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Set ETA + 10 km geofenced arrival alarm",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 15, 30).forEach { mins ->
                  OutlinedButton(
                    onClick = { leadMinutes = mins },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(
                      1.dp,
                      if (leadMinutes == mins) MaterialTheme.colorScheme.primary else ext.glassStroke,
                    ),
                  ) {
                    Text("$mins min prior", style = TelemetryNumericStyle)
                  }
                }
              }
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .heightIn(max = 220.dp)
                  .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                upcomingHalts.forEach { halt ->
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(8.dp))
                      .clickable {
                        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                          ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                            PackageManager.PERMISSION_GRANTED
                        } else {
                          true
                        }
                        if (notifGranted) {
                          onScheduleAlarm(halt, leadMinutes)
                          showAlarmPicker = false
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                          pendingAlarmHalt = train.trainNumber to halt
                          notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                      }
                      .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(
                      modifier = Modifier.weight(1f),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      StationCodeChip(
                        code = halt.stationCode,
                        regionalLabel = if (showRegionalNames) halt.regionalName else null,
                      )
                      Text(
                        text = halt.stationName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Text(
                      text = "Set alarm",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.padding(start = 8.dp),
                    )
                  }
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TactileFilterPill(
            label = "Route & Coaches",
            selected = !showStatsTab,
            onClick = { showStatsTab = false },
            modifier = Modifier.testTag("train_tab_route"),
          )
          TactileFilterPill(
            label = "Stats & Crossings",
            selected = showStatsTab,
            onClick = { showStatsTab = true },
            modifier = Modifier.testTag("train_tab_stats"),
          )
        }

        if (showStatsTab) {
          val totalDist = detail?.distanceKm?.coerceAtLeast(1) ?: 100
          val coveredDist = (totalDist * train.routeProgressRatio.coerceIn(0f, 1f)).roundToInt()
          val remainingDist = (totalDist - coveredDist).coerceAtLeast(0)
          val avgSpeed = detail?.averageSpeedKmh ?: train.speedKmh.coerceAtLeast(1)
          val maxSpeed = detail?.maxSpeedKmh ?: maxOf(train.speedKmh, 110)
          val speedRatio = (train.speedKmh.toFloat() / maxSpeed.coerceAtLeast(1)).coerceIn(0f, 1f)
          val halts = detail?.halts.orEmpty()
          val passedHalts = halts.filter { it.isPassed }
          val onTimeHalts = passedHalts.count { it.expectedDelayMinutes <= 4 }
          val speedSegments = remember(halts, maxSpeed) {
            computeSegmentSpeedProfile(halts, maxSpeed.coerceAtLeast(110))
          }
          val midnightCrossings = remember(halts) {
            computeMidnightCrossings(halts)
          }
          val twinRuns = remember(train.trainNumber, train.originCode, train.destinationCode, allTrains.size) {
            computeTwinRunEncounters(train, allTrains)
          }
          val upcomingCrossings = remember(train.trainNumber, train.latitude, train.longitude, train.bearingDegrees, allTrains.size, remainingDist) {
            computeUpcomingCrossings(train, allTrains, remainingDist.toDouble())
          }

          Surface(
            modifier = Modifier.fillMaxWidth().testTag("train_stats_card"),
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text("Segment speed & progress profile", style = MaterialTheme.typography.titleSmall)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text("Now: ${train.speedKmh} km/h", style = TelemetryNumericStyle, color = MaterialTheme.colorScheme.primary)
                Text("Avg: $avgSpeed km/h", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
                Text("Max: $maxSpeed km/h", style = TelemetryNumericStyle, color = MaterialTheme.colorScheme.onSurface)
              }
              LinearProgressIndicator(
                progress = { speedRatio },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
              )
              if (speedSegments.isNotEmpty()) {
                val primaryColor = MaterialTheme.colorScheme.primary
                val okColor = ext.statusOnTime
                val trackColor = ext.glassStroke
                val fastestSeg = speedSegments.maxByOrNull { it.speedKmh }
                val chartMaxSpeed = (speedSegments.maxOfOrNull { it.speedKmh } ?: maxSpeed).coerceAtLeast(maxSpeed)
                val routeSpanKm = (speedSegments.last().endKm - speedSegments.first().startKm).coerceAtLeast(1)
                val originKm = speedSegments.first().startKm

                Canvas(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ext.surfaceSubtle)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .testTag("speed_profile_chart"),
                ) {
                  val w = size.width
                  val h = size.height
                  // Subtle mid-speed guide line (50% max)
                  drawLine(
                    color = trackColor.copy(alpha = 0.55f),
                    start = Offset(0f, h * 0.5f),
                    end = Offset(w, h * 0.5f),
                    strokeWidth = 1f,
                  )
                  val fillPath = Path()
                  val linePath = Path()
                  var started = false
                  speedSegments.forEach { seg ->
                    val x0 = ((seg.startKm - originKm).toFloat() / routeSpanKm) * w
                    val x1 = ((seg.endKm - originKm).toFloat() / routeSpanKm) * w
                    val normSpd = (seg.speedKmh.toFloat() / chartMaxSpeed.toFloat()).coerceIn(0.08f, 1f)
                    val topY = h * (1f - normSpd)
                    val barW = (x1 - x0 - 2f).coerceAtLeast(2f)
                    drawRoundRect(
                      color = primaryColor.copy(alpha = if (seg == fastestSeg) 0.55f else 0.24f),
                      topLeft = Offset(x0 + 1f, topY),
                      size = Size(barW, h - topY),
                      cornerRadius = CornerRadius(3f, 3f),
                    )
                    if (!started) {
                      linePath.moveTo(x0, topY)
                      fillPath.moveTo(x0, h)
                      fillPath.lineTo(x0, topY)
                      started = true
                    } else {
                      linePath.lineTo(x0, topY)
                      fillPath.lineTo(x0, topY)
                    }
                    linePath.lineTo(x1, topY)
                    fillPath.lineTo(x1, topY)
                  }
                  if (started) {
                    fillPath.lineTo(w, h)
                    fillPath.close()
                    drawPath(fillPath, color = primaryColor.copy(alpha = 0.08f))
                    drawPath(linePath, color = primaryColor, style = Stroke(width = 2.4f))
                  }
                  val curX = (train.routeProgressRatio.coerceIn(0f, 1f)) * w
                  drawLine(
                    color = okColor.copy(alpha = 0.8f),
                    start = Offset(curX, 0f),
                    end = Offset(curX, h),
                    strokeWidth = 2f,
                  )
                  val dotY = h * (1f - (train.speedKmh.toFloat() / chartMaxSpeed.toFloat()).coerceIn(0.08f, 0.96f))
                  drawCircle(color = Color.White, radius = 7f, center = Offset(curX, dotY))
                  drawCircle(color = okColor, radius = 4.5f, center = Offset(curX, dotY))
                }
                if (fastestSeg != null) {
                  Text(
                    text = "Fastest leg: ${fastestSeg.fromCode}→${fastestSeg.toCode} at ${fastestSeg.speedKmh} km/h avg (${fastestSeg.endKm - fastestSeg.startKm} km · ${fastestSeg.durationMin}m)",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.onSurfaceMuted,
                  )
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "Journey: ${(train.routeProgressRatio.coerceIn(0f, 1f) * 100).roundToInt()}% ($coveredDist / $totalDist km)",
                  style = TelemetryNumericStyle,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                val punctLabel = if (passedHalts.isNotEmpty()) {
                  "$onTimeHalts/${passedHalts.size} on time"
                } else {
                  if (train.delayMinutes <= 4) "On time" else "+${train.delayMinutes}m delay"
                }
                Text(
                  text = punctLabel,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (train.delayMinutes <= 4) ext.statusOnTime else ext.statusMinorDelay,
                )
              }
            }
          }

          if (midnightCrossings.isNotEmpty()) {
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("midnight_crossings_card"),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.NightsStay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Overnight journey · ${midnightCrossings.size} midnight${if (midnightCrossings.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.titleSmall,
                  )
                }
                midnightCrossings.forEach { mc ->
                  Text(
                    text = "• Day ${mc.dayNumber} begins after ${mc.beforeStationCode} → arrives ${mc.afterStationCode} (${mc.afterStationName})",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.onSurfaceMuted,
                  )
                }
              }
            }
          }

          if (twinRuns.isNotEmpty()) {
            Surface(
              modifier = Modifier.fillMaxWidth().testTag("twin_runs_card"),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text("Return / twin-run services", style = MaterialTheme.typography.titleSmall)
                twinRuns.forEach { other ->
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(8.dp))
                      .background(ext.surfaceSubtle)
                      .clickable { onSelectTrain(other.trainNumber) }
                      .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(
                        text = "${other.trainNumber} · ${other.trainName}",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = "${other.originCode} → ${other.destinationCode} · ${other.speedKmh} km/h · Next ${other.nextStationCode}",
                        style = TelemetryNumericStyle,
                        color = ext.onSurfaceMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                      text = "Follow",
                      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }

          Surface(
            modifier = Modifier.fillMaxWidth().testTag("whole_journey_crossings_card"),
            shape = MaterialTheme.shapes.medium,
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text("Whole-journey crossing prediction", style = MaterialTheme.typography.titleSmall)
              Text(
                text = if (upcomingCrossings.isEmpty()) {
                  "No oncoming trains predicted along your remaining $remainingDist km route right now."
                } else {
                  "May cross ${upcomingCrossings.size} oncoming train${if (upcomingCrossings.size == 1) "" else "s"} on remaining route (~$remainingDist km)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
              )
              upcomingCrossings.take(3).forEach { (other, distKm) ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTrain(other.trainNumber) }
                    .padding(vertical = 2.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = String.format(Locale.US, "• %s %s · ~%.0f km ahead · %d km/h", other.trainNumber, other.trainName, distKm, other.speedKmh),
                    style = TelemetryNumericStyle,
                    color = ext.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Text(
                    text = "Track",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp),
                  )
                }
              }
            }
          }

          OutlinedButton(
            onClick = {
              com.railradar.android.core.links.OfficialRailApps.openChartVacancy(context, train.trainNumber)
            },
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("irctc_chart_button"),
          ) {
            Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open IRCTC Reservation Chart")
          }
        }

        if (!showStatsTab && detail != null) {
          CoachMapView(
            rakeType = detail.rakeType,
            coaches = detail.coaches,
            selectedCoachCode = selectedCoachCode,
            selectedCoachLayout = selectedCoachLayout,
            highlightedPnrCoach = highlightedPnrCoach,
            highlightedPnrBerth = highlightedPnrBerth,
            platformSideLabel = "",
            onCoachClick = onCoachClick,
          )

          HorizontalDivider(color = ext.glassStroke)

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Corridor schedule · ${detail.corridorName}",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = if (train.isLiveApiFeed) "✓ Reported" else "≈ Estimated",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = if (train.isLiveApiFeed) ext.statusOnTime else MaterialTheme.colorScheme.primary,
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            detail.halts.forEach { halt ->
              val isReported = halt.isReported
              val mealLabel = if (!halt.isPassed && !halt.isSkipped) {
                mealWindowForTime(halt.scheduledArrival.ifBlank { halt.scheduledDeparture })
              } else {
                null
              }
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .background(
                    if (!halt.isPassed && halt.stationCode == train.nextStationCode) {
                      ext.surfaceSubtle
                    } else {
                      MaterialTheme.colorScheme.surface
                    },
                  )
                  .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    StationCodeChip(
                      code = halt.stationCode,
                      highlighted = halt.stationCode == train.nextStationCode,
                      regionalLabel = if (showRegionalNames) halt.regionalName else null,
                    )
                    Column {
                      Text(
                        text = halt.stationName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (halt.isPassed || halt.isSkipped) ext.onSurfaceMuted else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = buildString {
                          append("${halt.distanceKm} km · PF ${halt.platformNumber}")
                          if (halt.isSkipped) append(" · SKIPPED")
                          else if (halt.isPassed) append(" · Departed")
                          append(if (isReported) " · ✓ Reported" else " · ≈ Est")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (halt.isSkipped) ext.statusDelayed else ext.onSurfaceMuted,
                      )
                    }
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      text = halt.scheduledDeparture,
                      style = TelemetryNumericStyle,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = if (halt.isSkipped) "Skipped" else if (halt.expectedDelayMinutes <= 4) "On time" else "+${halt.expectedDelayMinutes}m",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (halt.isSkipped || halt.expectedDelayMinutes > 4) ext.statusDelayed else ext.statusOnTime,
                    )
                  }
                }
                if (mealLabel != null) {
                  Surface(
                    onClick = { com.railradar.android.core.links.OfficialRailApps.openECatering(context) },
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                  ) {
                    Text(
                      text = "$mealLabel stop · Order eCatering",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (showCustomLogDialog) {
      val halts = detail?.halts.orEmpty()
      val defaultFrom = train.originCode.ifBlank { halts.firstOrNull()?.stationCode ?: "NDLS" }
      val defaultTo = train.destinationCode.ifBlank { halts.lastOrNull()?.stationCode ?: "CSMT" }
      var selectedFrom by remember(train.trainNumber) { mutableStateOf(defaultFrom) }
      var selectedTo by remember(train.trainNumber) { mutableStateOf(defaultTo) }
      var dateInput by remember(train.trainNumber) {
        mutableStateOf(LocalDate.now(ZoneId.of("Asia/Kolkata")).toString())
      }

      AlertDialog(
        onDismissRequest = { showCustomLogDialog = false },
        title = { Text("Log ${train.trainNumber} to Passport") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (halts.isNotEmpty()) {
              Text("Boarding Station", style = MaterialTheme.typography.labelMedium)
              androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(halts.size) { idx ->
                  val code = halts[idx].stationCode
                  TactileFilterPill(
                    label = code,
                    selected = selectedFrom == code,
                    onClick = { selectedFrom = code },
                  )
                }
              }
              Text("Alighting Station", style = MaterialTheme.typography.labelMedium)
              androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(halts.size) { idx ->
                  val code = halts[idx].stationCode
                  TactileFilterPill(
                    label = code,
                    selected = selectedTo == code,
                    onClick = { selectedTo = code },
                  )
                }
              }
            } else {
              OutlinedTextField(
                value = selectedFrom,
                onValueChange = { selectedFrom = it.uppercase(Locale.US).take(5) },
                label = { Text("Boarding station code") },
                singleLine = true,
              )
              OutlinedTextField(
                value = selectedTo,
                onValueChange = { selectedTo = it.uppercase(Locale.US).take(5) },
                label = { Text("Alighting station code") },
                singleLine = true,
              )
            }
            OutlinedTextField(
              value = dateInput,
              onValueChange = { dateInput = it.take(12) },
              label = { Text("Journey date (YYYY-MM-DD)") },
              singleLine = true,
              modifier = Modifier.testTag("custom_log_date_input"),
            )
          }
        },
        confirmButton = {
          Button(
            onClick = {
              onLogCustomJourney(train.trainNumber, selectedFrom, selectedTo, dateInput)
              showCustomLogDialog = false
            },
            modifier = Modifier.testTag("confirm_custom_log_button"),
          ) {
            Text("Save Ride")
          }
        },
        dismissButton = {
          TextButton(onClick = { showCustomLogDialog = false }) {
            Text("Cancel")
          }
        },
      )
    }
  }
}

private fun angularDiffDegrees(a: Float, b: Float): Float {
  val d = abs(a - b) % 360f
  return if (d > 180f) 360f - d else d
}

private fun computeUpcomingCrossings(
  train: LiveTrainTelemetry,
  allTrains: List<LiveTrainTelemetry>,
  remainingDistanceKm: Double,
): List<Pair<LiveTrainTelemetry, Double>> {
  if (train.isNotRunning || allTrains.isEmpty() || remainingDistanceKm <= 1.0) return emptyList()
  val searchCapKm = remainingDistanceKm.coerceAtMost(1200.0)
  return allTrains
    .asSequence()
    .filter { other ->
      other.trainNumber != train.trainNumber &&
        !other.isNotRunning &&
        angularDiffDegrees(train.bearingDegrees, other.bearingDegrees) >= 120f
    }
    .mapNotNull { other ->
      val distKm = Haversine.distanceMeters(train.latitude, train.longitude, other.latitude, other.longitude) / 1000.0
      if (distKm < 0.5 || distKm > searchCapKm) return@mapNotNull null
      val bearingToOther = BearingCalc.initialBearingDegrees(train.latitude, train.longitude, other.latitude, other.longitude)
      if (angularDiffDegrees(train.bearingDegrees, bearingToOther) > 50f) return@mapNotNull null
      other to distKm
    }
    .sortedBy { it.second }
    .take(12)
    .toList()
}

internal data class SpeedProfileSegment(
  val fromCode: String,
  val toCode: String,
  val startKm: Int,
  val endKm: Int,
  val speedKmh: Int,
  val durationMin: Int,
)

internal data class MidnightCrossing(
  val dayNumber: Int,
  val beforeStationCode: String,
  val afterStationCode: String,
  val afterStationName: String,
)

private fun parseHaltMinutes(hhMm: String): Int? {
  val trimmed = hhMm.trim()
  if (trimmed == "--" || !trimmed.contains(":")) return null
  val parts = trimmed.split(":")
  if (parts.size != 2) return null
  val h = parts[0].toIntOrNull() ?: return null
  val m = parts[1].toIntOrNull() ?: return null
  return h.coerceIn(0, 23) * 60 + m.coerceIn(0, 59)
}

internal fun computeSegmentSpeedProfile(
  halts: List<StationHalt>,
  maxSpeedCapKmh: Int = 160,
): List<SpeedProfileSegment> {
  if (halts.size < 2) return emptyList()
  val cap = maxSpeedCapKmh.coerceIn(80, 200)
  val segments = ArrayList<SpeedProfileSegment>(halts.size - 1)
  for (i in 0 until halts.size - 1) {
    val a = halts[i]
    val b = halts[i + 1]
    val distKm = (b.distanceKm - a.distanceKm)
    if (distKm <= 0) continue
    val depMin = parseHaltMinutes(a.scheduledDeparture) ?: parseHaltMinutes(a.scheduledArrival)
    val arrMin = parseHaltMinutes(b.scheduledArrival) ?: parseHaltMinutes(b.scheduledDeparture)
    if (depMin == null || arrMin == null) continue
    var durMin = (b.dayOffset * 1440 + arrMin) - (a.dayOffset * 1440 + depMin)
    if (durMin <= 0) durMin += 1440
    if (durMin <= 0 || durMin > 1440) continue
    val rawSpeed = (distKm.toDouble() / (durMin.toDouble() / 60.0)).roundToInt()
    segments.add(
      SpeedProfileSegment(
        fromCode = a.stationCode,
        toCode = b.stationCode,
        startKm = a.distanceKm,
        endKm = b.distanceKm,
        speedKmh = rawSpeed.coerceIn(15, cap),
        durationMin = durMin,
      ),
    )
  }
  return segments
}

internal fun computeMidnightCrossings(halts: List<StationHalt>): List<MidnightCrossing> {
  if (halts.size < 2) return emptyList()
  val crossings = mutableListOf<MidnightCrossing>()
  var prevDay = halts.first().dayOffset
  for (i in 1 until halts.size) {
    val cur = halts[i]
    if (cur.dayOffset > prevDay) {
      for (day in (prevDay + 1)..cur.dayOffset) {
        crossings.add(
          MidnightCrossing(
            dayNumber = day + 1,
            beforeStationCode = halts[i - 1].stationCode,
            afterStationCode = cur.stationCode,
            afterStationName = cur.stationName,
          ),
        )
      }
      prevDay = cur.dayOffset
    }
  }
  return crossings
}

internal fun computeTwinRunEncounters(
  train: LiveTrainTelemetry,
  allTrains: List<LiveTrainTelemetry>,
): List<LiveTrainTelemetry> {
  if (allTrains.isEmpty()) return emptyList()
  val selfNum = train.trainNumber.trim().toIntOrNull()
  val selfOrig = train.originCode.trim().uppercase(Locale.US)
  val selfDest = train.destinationCode.trim().uppercase(Locale.US)
  return allTrains
    .asSequence()
    .filter { other ->
      if (other.trainNumber == train.trainNumber) return@filter false
      val otherNum = other.trainNumber.trim().toIntOrNull()
      val oOrig = other.originCode.trim().uppercase(Locale.US)
      val oDest = other.destinationCode.trim().uppercase(Locale.US)
      val isSwappedEndpoints = selfOrig.isNotBlank() && selfDest.isNotBlank() &&
        oOrig == selfDest && oDest == selfOrig
      val sharesAnyEndpoint = (selfOrig.isNotBlank() && (oOrig == selfOrig || oDest == selfOrig)) ||
        (selfDest.isNotBlank() && (oOrig == selfDest || oDest == selfDest))
      val isAdjacentPair = selfNum != null && otherNum != null && abs(selfNum - otherNum) == 1 && sharesAnyEndpoint
      isSwappedEndpoints || isAdjacentPair
    }
    .sortedWith(
      compareByDescending<LiveTrainTelemetry> { other ->
        val oOrig = other.originCode.trim().uppercase(Locale.US)
        val oDest = other.destinationCode.trim().uppercase(Locale.US)
        selfOrig.isNotBlank() && selfDest.isNotBlank() && oOrig == selfDest && oDest == selfOrig
      }.thenByDescending { !it.isNotRunning },
    )
    .take(3)
    .toList()
}

private val haltClockRegex = Regex("""\b(\d{1,2}):(\d{2})\b""")

/** Returns `"Breakfast"`, `"Lunch"`, or `"Dinner"` when [hhMm] falls inside an IRCTC meal window. */
internal fun mealWindowForTime(hhMm: String): String? {
  val m = haltClockRegex.find(hhMm.trim()) ?: return null
  val hour = m.groupValues[1].toIntOrNull() ?: return null
  val minute = m.groupValues[2].toIntOrNull() ?: return null
  if (hour !in 0..23 || minute !in 0..59) return null
  val total = hour * 60 + minute
  return when (total) {
    in (7 * 60)..(9 * 60 + 30) -> "Breakfast"
    in (12 * 60)..(14 * 60 + 30) -> "Lunch"
    in (19 * 60)..(21 * 60 + 30) -> "Dinner"
    else -> null
  }
}
