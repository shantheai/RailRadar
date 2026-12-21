package com.railradar.android.feature.station

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.PunctualityDayStat

@Composable
fun DelayHeatmap(
  stats: List<PunctualityDayStat>,
  isLiveData: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("station_punctuality_heatmap"),
    shape = MaterialTheme.shapes.medium,
    color = ext.surfaceElevated,
    border = BorderStroke(1.dp, ext.glassStroke),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "7-day recorded punctuality",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = (if (isLiveData) ext.statusOnTime else MaterialTheme.colorScheme.primary).copy(alpha = 0.14f),
          ) {
            Text(
              text = if (isLiveData) "✓ LIVE" else "DEMO",
              style = MaterialTheme.typography.labelSmall,
              color = if (isLiveData) ext.statusOnTime else MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
          }
        }
        if (stats.isNotEmpty()) {
          val avgOnTime = stats.map { it.onTimePercent }.average().toInt()
          Text(
            text = "$avgOnTime% on time",
            style = TelemetryNumericStyle,
            color = if (avgOnTime >= 85) ext.statusOnTime else ext.statusMinorDelay,
          )
        }
      }

      if (stats.isEmpty()) {
        Text(
          text = "No historical telemetry recorded yet for this station. Observations log automatically as live feeds update.",
          style = MaterialTheme.typography.bodySmall,
          color = ext.onSurfaceMuted,
        )
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          stats.forEach { day ->
            val cellColor = when {
              day.onTimePercent >= 85 -> ext.statusOnTime
              day.onTimePercent >= 74 -> ext.statusMinorDelay
              else -> ext.statusDelayed
            }
            Column(
              modifier = Modifier.weight(1f),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(38.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(cellColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "${day.onTimePercent}%",
                  style = TelemetryNumericStyle,
                  color = cellColor,
                )
              }
              Text(
                text = day.dayLabel,
                style = MaterialTheme.typography.labelSmall,
                color = ext.onSurfaceMuted,
              )
              Spacer(Modifier.height(1.dp))
              Text(
                text = if (day.averageDelayMinutes <= 0) "0m" else "+${day.averageDelayMinutes}m",
                style = MaterialTheme.typography.labelSmall,
                color = ext.onSurfaceMuted,
              )
            }
          }
        }
      }
    }
  }
}
