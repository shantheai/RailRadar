package com.example.feature.traindetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.LocalRailRadarColors
import com.example.core.designsystem.RailRadarColors
import com.example.core.designsystem.TelemetryNumericStyle
import com.example.domain.model.CoachClass
import com.example.domain.model.CoachLayout
import com.example.domain.model.CoachPosition
import com.example.domain.model.RakeType

@Composable
fun CoachMapView(
  rakeType: RakeType,
  coaches: List<CoachPosition>,
  selectedCoachCode: String?,
  selectedCoachLayout: CoachLayout?,
  onCoachClick: (CoachPosition) -> Unit,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Coach composition",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "${coaches.size} units · ${rakeType.locoClass}",
        style = TelemetryNumericStyle,
        color = ext.onSurfaceMuted,
      )
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      contentPadding = PaddingValues(vertical = 2.dp),
    ) {
      items(coaches, key = { "${it.positionIndex}_${it.coachCode}" }) { coach ->
        val selected = coach.coachCode == selectedCoachCode
        val accent = coachColor(coach.coachClass, rakeType)
        val shape = if (coach.coachClass == CoachClass.LOCO) {
          RoundedCornerShape(topStart = 18.dp, bottomStart = 10.dp, topEnd = 8.dp, bottomEnd = 8.dp)
        } else {
          RoundedCornerShape(8.dp)
        }

        Column(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .width(68.dp)
            .clip(shape)
            .background(
              if (selected) accent.copy(alpha = 0.24f) else ext.surfaceSubtle,
            )
            .border(
              width = if (selected) 1.5.dp else 1.dp,
              color = if (selected) MaterialTheme.colorScheme.primary else ext.glassStroke,
              shape = shape,
            )
            .clickable(role = Role.Button) { onCoachClick(coach) }
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag("coach_item_${coach.coachCode}"),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(4.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(accent),
          )
          Text(
            text = coach.coachCode,
            style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
          )
          Text(
            text = coach.coachClass.code,
            style = MaterialTheme.typography.labelSmall,
            color = ext.onSurfaceMuted,
            maxLines = 1,
          )
        }
      }
    }

    if (selectedCoachLayout != null) {
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("coach_berth_map"),
        shape = MaterialTheme.shapes.medium,
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.glassStroke),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${selectedCoachLayout.coachCode} · ${selectedCoachLayout.coachClass.title}",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${selectedCoachLayout.totalBerths} berths",
              style = TelemetryNumericStyle,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Text(
            text = selectedCoachLayout.rakeDesign,
            style = MaterialTheme.typography.bodySmall,
            color = ext.onSurfaceMuted,
          )

          if (selectedCoachLayout.berths.isEmpty()) {
            Text(
              text = "Traction / power car unit — no passenger berths.",
              style = MaterialTheme.typography.bodySmall,
              color = ext.onSurfaceMuted,
            )
          } else {
            val previewBays = selectedCoachLayout.berths.take(16).chunked(4)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              previewBays.forEach { bay ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  bay.forEach { slot ->
                    Column(
                      modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(ext.surfaceSubtle)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                      horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                      Text(
                        text = "#${slot.number}",
                        style = TelemetryNumericStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      Spacer(Modifier.height(2.dp))
                      Text(
                        text = slot.berthType,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.onSurfaceMuted,
                        maxLines = 1,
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
  }
}

private fun coachColor(coachClass: CoachClass, rakeType: RakeType): Color {
  return when (coachClass) {
    CoachClass.LOCO -> if (rakeType == RakeType.VANDE_BHARAT) {
      RailRadarColors.RakeVandeBharatAccent
    } else {
      Color(0xFFF59E0B)
    }
    CoachClass.EC, CoachClass.H1 -> Color(0xFF0EA5E9)
    CoachClass.A1 -> Color(0xFFDC2626)
    CoachClass.B1, CoachClass.CC -> Color(0xFF2563EB)
    CoachClass.SL -> Color(0xFF10B981)
    CoachClass.GEN -> Color(0xFF64748B)
    CoachClass.EOG -> Color(0xFF94A3B8)
  }
}
