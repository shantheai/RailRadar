package com.example.feature.traindetail

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.AlarmAdd
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.DelaySignalBadge
import com.example.core.designsystem.LocalRailRadarColors
import com.example.core.designsystem.StationCodeChip
import com.example.core.designsystem.TelemetryHeroStyle
import com.example.core.designsystem.TelemetryNumericStyle
import com.example.domain.model.CameraMode
import com.example.domain.model.CoachLayout
import com.example.domain.model.CoachPosition
import com.example.domain.model.LiveTrainTelemetry
import com.example.domain.model.StationHalt
import com.example.domain.model.TrainDetail
import com.example.domain.usecase.ComputeEtaUseCase

@Composable
fun TrainDetailSheet(
  train: LiveTrainTelemetry?,
  detail: TrainDetail?,
  cameraMode: CameraMode,
  selectedCoachCode: String?,
  selectedCoachLayout: CoachLayout?,
  onDismiss: () -> Unit,
  onToggleCabRide: () -> Unit,
  onFollowTrain: () -> Unit,
  onCoachClick: (CoachPosition) -> Unit,
  onScheduleAlarm: (StationHalt, Int) -> Unit,
  onLogJourney: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  val etaFormatter = remember { ComputeEtaUseCase() }
  var showAlarmPicker by remember { mutableStateOf(false) }
  var leadMinutes by remember { mutableIntStateOf(15) }
  var expanded by remember { mutableStateOf(false) }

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
        .heightIn(max = if (expanded) 560.dp else 390.dp)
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
            .clickable { expanded = !expanded }
            .padding(vertical = 4.dp),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier = Modifier
              .width(42.dp)
              .height(4.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(ext.onSurfaceMuted.copy(alpha = 0.4f)),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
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
              DelaySignalBadge(delayMinutes = train.delayMinutes)
            }
            Text(
              text = train.trainName,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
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
            Text("LIVE SPEED", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
            Text(
              text = "${train.speedKmh} km/h",
              style = TelemetryHeroStyle,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NEXT HALT", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              StationCodeChip(code = train.nextStationCode, highlighted = true)
              Text(
                text = "PF ${train.platformNumber ?: "-"}",
                style = TelemetryNumericStyle,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
          Column(horizontalAlignment = Alignment.End) {
            Text("ETA", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
            Spacer(Modifier.height(4.dp))
            Text(
              text = etaFormatter.formatEtaIst(train.nextStationEtaMillis),
              style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "IST",
              style = MaterialTheme.typography.labelSmall,
              color = ext.onSurfaceMuted,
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
              text = if (isCabRide) "Exit 3D cab view" else "Lock 3D cab view",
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
            onClick = onLogJourney,
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("log_journey_button"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Log to Rail Passport", modifier = Modifier.size(18.dp))
          }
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
                text = "Set offline arrival wake-up alarm",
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
              upcomingHalts.take(3).forEach { halt ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                      onScheduleAlarm(halt, leadMinutes)
                      showAlarmPicker = false
                    }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    StationCodeChip(code = halt.stationCode)
                    Text(halt.stationName, style = MaterialTheme.typography.bodyMedium)
                  }
                  Text(
                    text = "Set alarm",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }

        if (detail != null) {
          CoachMapView(
            rakeType = detail.rakeType,
            coaches = detail.coaches,
            selectedCoachCode = selectedCoachCode,
            selectedCoachLayout = selectedCoachLayout,
            onCoachClick = onCoachClick,
          )

          HorizontalDivider(color = ext.glassStroke)

          Text(
            text = "Corridor schedule · ${detail.corridorName}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            detail.halts.forEach { halt ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (!halt.isPassed && halt.stationCode == train.nextStationCode) ext.surfaceSubtle else MaterialTheme.colorScheme.surface)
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
                  )
                  Column {
                    Text(
                      text = halt.stationName,
                      style = MaterialTheme.typography.bodyMedium,
                      color = if (halt.isPassed) ext.onSurfaceMuted else MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${halt.distanceKm} km · PF ${halt.platformNumber}",
                      style = MaterialTheme.typography.labelSmall,
                      color = ext.onSurfaceMuted,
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
                    text = if (halt.expectedDelayMinutes <= 4) "On time" else "+${halt.expectedDelayMinutes}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (halt.expectedDelayMinutes <= 4) ext.statusOnTime else ext.statusDelayed,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
