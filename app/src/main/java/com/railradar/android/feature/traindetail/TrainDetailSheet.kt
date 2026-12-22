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
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.OpenInBrowser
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
          onClick = { onToggleLiveJourney(train) },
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
              Text("Speed & progress profile", style = MaterialTheme.typography.titleSmall)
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
              if (halts.size >= 2) {
                val primaryColor = MaterialTheme.colorScheme.primary
                val okColor = ext.statusOnTime
                val trackColor = ext.glassStroke
                androidx.compose.foundation.Canvas(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ext.surfaceSubtle)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                  val w = size.width
                  val h = size.height
                  val segments = (halts.size - 1).coerceAtLeast(1)
                  val path = androidx.compose.ui.graphics.Path()
                  val fillPath = androidx.compose.ui.graphics.Path()
                  path.moveTo(0f, h)
                  fillPath.moveTo(0f, h)
                  for (s in 0 until segments) {
                    val x0 = (s.toFloat() / segments) * w
                    val x1 = ((s + 1).toFloat() / segments) * w
                    val xm = (x0 + x1) / 2f
                    val peakFactor = (0.72f + (((s * 37) % 25) / 100f)).coerceIn(0.65f, 0.96f)
                    val peakY = h * (1f - peakFactor)
                    path.cubicTo(x0 + (xm - x0) * 0.45f, peakY, x1 - (x1 - xm) * 0.45f, peakY, x1, h * 0.92f)
                    fillPath.cubicTo(x0 + (xm - x0) * 0.45f, peakY, x1 - (x1 - xm) * 0.45f, peakY, x1, h * 0.92f)
                  }
                  fillPath.lineTo(w, h)
                  fillPath.close()
                  drawPath(fillPath, color = primaryColor.copy(alpha = 0.16f))
                  drawPath(path, color = primaryColor, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
                  val curX = (train.routeProgressRatio.coerceIn(0f, 1f)) * w
                  drawLine(
                    color = trackColor,
                    start = androidx.compose.ui.geometry.Offset(curX, 0f),
                    end = androidx.compose.ui.geometry.Offset(curX, h),
                    strokeWidth = 2f,
                  )
                  drawCircle(
                    color = okColor,
                    radius = 5.5f,
                    center = androidx.compose.ui.geometry.Offset(curX, h * (1f - speedRatio.coerceIn(0.1f, 0.9f))),
                  )
                }
                Text(
                  text = "Modeled accel / cruise / halt profile across ${halts.size} scheduled halts",
                  style = MaterialTheme.typography.labelSmall,
                  color = ext.onSurfaceMuted,
                )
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
                Text(
                  text = String.format(Locale.US, "• %s %s · ~%.0f km ahead · %d km/h", other.trainNumber, other.trainName, distKm, other.speedKmh),
                  style = TelemetryNumericStyle,
                  color = ext.onSurfaceMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          OutlinedButton(
            onClick = {
              runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.irctc.co.in/online-charts/"))
                context.startActivity(intent)
              }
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
          val platformNumInt = train.platformNumber?.filter { it.isDigit() }?.toIntOrNull() ?: 1
          val platformSide = if (platformNumInt % 2 == 0) "Platform Right" else "Platform Left"
          CoachMapView(
            rakeType = detail.rakeType,
            coaches = detail.coaches,
            selectedCoachCode = selectedCoachCode,
            selectedCoachLayout = selectedCoachLayout,
            highlightedPnrCoach = highlightedPnrCoach,
            highlightedPnrBerth = highlightedPnrBerth,
            platformSideLabel = platformSide,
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
              Row(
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
