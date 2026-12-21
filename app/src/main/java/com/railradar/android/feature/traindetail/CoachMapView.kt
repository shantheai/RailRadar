package com.railradar.android.feature.traindetail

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.RailRadarColors
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.BerthSlot
import com.railradar.android.domain.model.CoachClass
import com.railradar.android.domain.model.CoachLayout
import com.railradar.android.domain.model.CoachPosition
import com.railradar.android.domain.model.RakeType

@Composable
fun CoachMapView(
  rakeType: RakeType,
  coaches: List<CoachPosition>,
  selectedCoachCode: String?,
  selectedCoachLayout: CoachLayout?,
  highlightedPnrCoach: String? = null,
  highlightedPnrBerth: Int? = null,
  platformSideLabel: String = "Platform Left",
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

    Surface(
      shape = RoundedCornerShape(8.dp),
      color = ext.surfaceSubtle,
      border = BorderStroke(1.dp, ext.glassStroke),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "<- LOCO HEAD",
          style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "$platformSideLabel · Direction of travel",
          style = MaterialTheme.typography.labelSmall,
          color = ext.onSurfaceMuted,
        )
      }
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      contentPadding = PaddingValues(vertical = 2.dp),
    ) {
      items(coaches, key = { "${it.positionIndex}_${it.coachCode}" }) { coach ->
        val selected = coach.coachCode.equals(selectedCoachCode, ignoreCase = true)
        val isPnrCoach = highlightedPnrCoach != null && coach.coachCode.equals(highlightedPnrCoach, ignoreCase = true)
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
              when {
                selected -> accent.copy(alpha = 0.24f)
                isPnrCoach -> ext.statusOnTime.copy(alpha = 0.16f)
                else -> ext.surfaceSubtle
              },
            )
            .border(
              width = if (selected || isPnrCoach) 1.5.dp else 1.dp,
              color = when {
                selected -> MaterialTheme.colorScheme.primary
                isPnrCoach -> ext.statusOnTime
                else -> ext.glassStroke
              },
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
            text = if (isPnrCoach) "${coach.coachClass.code} · PNR" else coach.coachClass.code,
            style = MaterialTheme.typography.labelSmall,
            color = if (isPnrCoach) ext.statusOnTime else ext.onSurfaceMuted,
            maxLines = 1,
          )
        }
      }
    }

    if (selectedCoachLayout != null) {
      val highlightBerth = if (
        highlightedPnrCoach != null &&
        selectedCoachLayout.coachCode.equals(highlightedPnrCoach, ignoreCase = true)
      ) {
        highlightedPnrBerth
      } else {
        null
      }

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
          val selectedPos = coaches.firstOrNull { it.coachCode.equals(selectedCoachLayout.coachCode, ignoreCase = true) }?.positionIndex ?: 0
          val distMeters = selectedPos * 22
          Text(
            text = "${selectedCoachLayout.rakeDesign} · ~$distMeters m from loco · $platformSideLabel",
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
            FullCoachBayGrid(
              layout = selectedCoachLayout,
              highlightedBerth = highlightBerth,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FullCoachBayGrid(
  layout: CoachLayout,
  highlightedBerth: Int?,
) {
  val bays = layout.berths.groupBy { it.bayIndex }.toSortedMap()
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    bays.forEach { (bayNum, slots) ->
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Bay $bayNum",
          style = MaterialTheme.typography.labelSmall,
          color = LocalRailRadarColors.current.onSurfaceMuted,
        )
        when (layout.coachClass) {
          CoachClass.EC -> {
            // Authentic 2+2 Executive Chair Car seating
            val left = slots.take(2)
            val right = slots.drop(2).take(2)
            SeatRowWithAisle(left = left, right = right, highlightedBerth = highlightedBerth)
          }
          CoachClass.CC -> {
            // Authentic 3+2 Chair Car seating
            val left = slots.take(3)
            val right = slots.drop(3).take(2)
            SeatRowWithAisle(left = left, right = right, highlightedBerth = highlightedBerth)
          }
          CoachClass.A1 -> {
            // Authentic 2AC: LB/UB | LB/UB + SL/SU
            val main = slots.take(4)
            val side = slots.drop(4)
            SeatRowWithAisle(left = main, right = side, highlightedBerth = highlightedBerth)
          }
          CoachClass.H1 -> {
            SeatRowWithAisle(left = slots, right = emptyList(), highlightedBerth = highlightedBerth)
          }
          else -> {
            // Authentic 3AC / SL 8-berth bay: 3+3 main berths | aisle | SL + SU
            val mainRowA = slots.take(3)
            val mainRowB = slots.drop(3).take(3)
            val sideBerths = slots.drop(6)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              SeatRowWithAisle(left = mainRowA, right = sideBerths.take(1), highlightedBerth = highlightedBerth)
              if (mainRowB.isNotEmpty() || sideBerths.size > 1) {
                SeatRowWithAisle(left = mainRowB, right = sideBerths.drop(1), highlightedBerth = highlightedBerth)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SeatRowWithAisle(
  left: List<BerthSlot>,
  right: List<BerthSlot>,
  highlightedBerth: Int?,
) {
  val ext = LocalRailRadarColors.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    left.forEach { slot ->
      BerthCell(
        slot = slot,
        highlighted = highlightedBerth == slot.number,
        modifier = Modifier.weight(1f),
      )
    }
    if (right.isNotEmpty()) {
      Box(
        modifier = Modifier
          .width(8.dp)
          .height(26.dp)
          .background(ext.glassStroke.copy(alpha = 0.25f), RoundedCornerShape(2.dp)),
      )
      right.forEach { slot ->
        BerthCell(
          slot = slot,
          highlighted = highlightedBerth == slot.number,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun BerthCell(
  slot: BerthSlot,
  highlighted: Boolean,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(6.dp))
      .background(if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else ext.surfaceSubtle)
      .border(
        width = if (highlighted) 1.5.dp else 0.5.dp,
        color = if (highlighted) MaterialTheme.colorScheme.primary else ext.glassStroke,
        shape = RoundedCornerShape(6.dp),
      )
      .padding(horizontal = 4.dp, vertical = 5.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = "${slot.number}",
      style = TelemetryNumericStyle.copy(
        fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
      ),
      color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(1.dp))
    Text(
      text = slot.berthType,
      style = MaterialTheme.typography.labelSmall,
      color = if (highlighted) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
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
