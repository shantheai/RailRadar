package com.railradar.android.feature.traindetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
  platformSideLabel: String = "",
  onCoachClick: (CoachPosition) -> Unit,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  var reversed by remember { mutableStateOf(false) }
  val orderedCoaches = remember(coaches, reversed) {
    if (reversed) coaches.asReversed() else coaches
  }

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
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "${coaches.size} units · ${rakeType.locoClass}",
          style = TelemetryNumericStyle,
          color = ext.onSurfaceMuted,
        )
        Surface(
          onClick = { reversed = !reversed },
          shape = RoundedCornerShape(8.dp),
          color = ext.surfaceSubtle,
          border = BorderStroke(1.dp, ext.glassStroke),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("coach_reverse_toggle"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Icon(
              Icons.Outlined.SwapHoriz,
              contentDescription = "Reverse coach order",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = if (reversed) "Rev" else "Flip",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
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
          text = if (reversed) "LOCO HEAD ->" else "<- LOCO HEAD",
          style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = if (platformSideLabel.isNotBlank()) "$platformSideLabel · Direction of travel" else "Direction of travel",
          style = MaterialTheme.typography.labelSmall,
          color = ext.onSurfaceMuted,
        )
      }
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      contentPadding = PaddingValues(vertical = 4.dp),
    ) {
      items(orderedCoaches, key = { "${it.positionIndex}_${it.coachCode}" }) { coach ->
        val selected = coach.coachCode.equals(selectedCoachCode, ignoreCase = true)
        val isPnrCoach = highlightedPnrCoach != null && coach.coachCode.equals(highlightedPnrCoach, ignoreCase = true)
        val accent = coachColor(coach.coachClass, rakeType)
        val borderColor = when {
          selected -> MaterialTheme.colorScheme.primary
          isPnrCoach -> ext.statusOnTime
          else -> ext.glassStroke
        }
        val bgColor = when {
          selected -> accent.copy(alpha = 0.22f)
          isPnrCoach -> ext.statusOnTime.copy(alpha = 0.14f)
          else -> ext.surfaceSubtle
        }

        Column(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .width(if (coach.coachClass == CoachClass.LOCO) 84.dp else 76.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
              width = if (selected || isPnrCoach) 1.5.dp else 1.dp,
              color = borderColor,
              shape = RoundedCornerShape(10.dp),
            )
            .clickable(role = Role.Button) { onCoachClick(coach) }
            .padding(horizontal = 5.dp, vertical = 6.dp)
            .testTag("coach_item_${coach.coachCode}"),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          CoachSilhouetteCanvas(
            coachClass = coach.coachClass,
            rakeType = rakeType,
            accent = accent,
            facingRight = reversed,
            isDark = ext.isDark,
            modifier = Modifier
              .fillMaxWidth()
              .height(32.dp),
          )
          Text(
            text = coach.coachCode,
            style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = if (isPnrCoach) "${coach.coachClass.code} · PNR" else coach.coachClass.code,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = if (isPnrCoach) ext.statusOnTime else ext.onSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
            text = if (platformSideLabel.isNotBlank()) {
              "${selectedCoachLayout.rakeDesign} · ~$distMeters m from loco · $platformSideLabel"
            } else {
              "${selectedCoachLayout.rakeDesign} · ~$distMeters m from loco"
            },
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
            val mySeatSlot = highlightBerth?.let { num ->
              selectedCoachLayout.berths.firstOrNull { it.number == num }
            }
            if (mySeatSlot != null) {
              val guide = remember(mySeatSlot, selectedCoachLayout.totalBerths, selectedCoachLayout.coachClass) {
                buildMySeatGuide(mySeatSlot, selectedCoachLayout.totalBerths, selectedCoachLayout.coachClass)
              }
              Surface(
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("my_seat_guide_card"),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Text(
                    text = "MY SEAT GUIDE · ${selectedCoachLayout.coachCode} / ${mySeatSlot.number} · ${guide.berthFullName}",
                    style = TelemetryNumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = "${guide.positionLabel} · ${guide.doorProximity} · ${guide.powerHint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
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

internal data class MySeatGuide(
  val berthFullName: String,
  val positionLabel: String,
  val powerHint: String,
  val doorProximity: String,
)

internal fun buildMySeatGuide(
  slot: BerthSlot,
  totalBerths: Int,
  coachClass: CoachClass,
): MySeatGuide {
  val code = slot.berthType.trim().uppercase(java.util.Locale.US)
  val berthFullName = when (code) {
    "LB", "L" -> "Lower Berth"
    "MB", "M" -> "Middle Berth"
    "UB", "U" -> "Upper Berth"
    "SL" -> "Side Lower Berth"
    "SU" -> "Side Upper Berth"
    "WS", "W" -> "Window Seat"
    "AS", "A" -> "Aisle Seat"
    "MS" -> "Middle Seat"
    "CP" -> "Cabin / Coupe Berth"
    else -> slot.berthType.ifBlank { "Assigned Berth" }
  }
  val positionLabel = when (code) {
    "SL", "SU" -> "Side bay (single window)"
    "WS", "W" -> "Window side"
    "AS", "A" -> "Aisle side"
    "MS" -> "Center seat"
    "LB", "MB", "UB", "L", "M", "U" -> "Main bay"
    else -> if (coachClass == CoachClass.CC || coachClass == CoachClass.EC) "Chair car row" else "Compartment"
  }
  val powerHint = when (code) {
    "SL", "SU", "WS", "W" -> "Window wall socket nearby"
    "AS", "A" -> "Shared bay / under-seat socket"
    else -> "Bay pillar socket (near window)"
  }
  val denom = totalBerths.coerceAtLeast(1)
  val ratio = slot.number.toFloat() / denom.toFloat()
  val doorProximity = if (ratio <= 0.18f || ratio >= 0.82f) {
    "Near coach door & washroom"
  } else {
    "Mid-coach (quieter)"
  }
  return MySeatGuide(
    berthFullName = berthFullName,
    positionLabel = positionLabel,
    powerHint = powerHint,
    doorProximity = doorProximity,
  )
}

/** Authentic vector side-profile silhouette for Indian Railways locos (aero VB nose / WAP-7 pantograph) and passenger coaches. */
@Composable
private fun CoachSilhouetteCanvas(
  coachClass: CoachClass,
  rakeType: RakeType,
  accent: Color,
  facingRight: Boolean,
  isDark: Boolean,
  modifier: Modifier = Modifier,
) {
  val bodyBase = if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)
  val glass = if (isDark) Color(0xFF0F172A) else Color(0xFF334155)
  val steel = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val wheelR = h * 0.105f
    val railY = h - 2f
    val bodyTop = h * 0.24f
    val bodyBot = railY - wheelR * 1.8f
    val bodyH = bodyBot - bodyTop

    // Subtle track line under wheels
    drawLine(
      color = steel.copy(alpha = 0.45f),
      start = Offset(0f, railY),
      end = Offset(w, railY),
      strokeWidth = 1.6f,
    )

    if (coachClass == CoachClass.LOCO) {
      val isAero = rakeType == RakeType.VANDE_BHARAT
      if (isAero) {
        // Sculpted Vande Bharat bullet profile
        val path = Path().apply {
          if (!facingRight) {
            moveTo(w * 0.04f, bodyBot)
            quadraticTo(w * 0.08f, bodyTop + bodyH * 0.15f, w * 0.28f, bodyTop)
            lineTo(w * 0.96f, bodyTop)
            lineTo(w * 0.96f, bodyBot)
          } else {
            moveTo(w * 0.96f, bodyBot)
            quadraticTo(w * 0.92f, bodyTop + bodyH * 0.15f, w * 0.72f, bodyTop)
            lineTo(w * 0.04f, bodyTop)
            lineTo(w * 0.04f, bodyBot)
          }
          close()
        }
        drawPath(path, color = bodyBase)
        drawPath(path, color = accent, style = Stroke(width = 1.8f))
        // Aero stripe
        drawRect(
          color = accent,
          topLeft = Offset(w * 0.12f, bodyTop + bodyH * 0.56f),
          size = Size(w * 0.78f, bodyH * 0.20f),
        )
        // Panoramic windshield
        val wx = if (!facingRight) w * 0.16f else w * 0.62f
        drawRoundRect(
          color = glass,
          topLeft = Offset(wx, bodyTop + bodyH * 0.16f),
          size = Size(w * 0.22f, bodyH * 0.34f),
          cornerRadius = CornerRadius(3f, 3f),
        )
      } else {
        // WAP-7 / WAP-5 box locomotive + twin-arm diamond pantograph
        drawRoundRect(
          color = bodyBase,
          topLeft = Offset(w * 0.06f, bodyTop),
          size = Size(w * 0.88f, bodyH),
          cornerRadius = CornerRadius(4f, 4f),
        )
        // Raised diamond pantograph
        val px = w * 0.5f
        val pBase = bodyTop
        val pTop = h * 0.04f
        drawLine(color = steel, start = Offset(px - 6f, pBase), end = Offset(px - 10f, (pBase + pTop) / 2f), strokeWidth = 1.6f)
        drawLine(color = steel, start = Offset(px + 6f, pBase), end = Offset(px + 10f, (pBase + pTop) / 2f), strokeWidth = 1.6f)
        drawLine(color = steel, start = Offset(px - 10f, (pBase + pTop) / 2f), end = Offset(px - 4f, pTop), strokeWidth = 1.6f)
        drawLine(color = steel, start = Offset(px + 10f, (pBase + pTop) / 2f), end = Offset(px + 4f, pTop), strokeWidth = 1.6f)
        drawLine(color = accent, start = Offset(px - 11f, pTop), end = Offset(px + 11f, pTop), strokeWidth = 2.2f)
        // Crimson / livery band
        drawRect(
          color = accent,
          topLeft = Offset(w * 0.06f, bodyTop + bodyH * 0.52f),
          size = Size(w * 0.88f, bodyH * 0.24f),
        )
        // Cab windows at both ends
        drawRoundRect(color = glass, topLeft = Offset(w * 0.12f, bodyTop + bodyH * 0.18f), size = Size(w * 0.14f, bodyH * 0.28f), cornerRadius = CornerRadius(2f, 2f))
        drawRoundRect(color = glass, topLeft = Offset(w * 0.74f, bodyTop + bodyH * 0.18f), size = Size(w * 0.14f, bodyH * 0.28f), cornerRadius = CornerRadius(2f, 2f))
      }
    } else {
      // Passenger coach body + vestibule bellows + livery stripe + tinted windows
      drawRoundRect(
        color = accent.copy(alpha = if (isDark) 0.35f else 0.22f),
        topLeft = Offset(w * 0.04f, bodyTop),
        size = Size(w * 0.92f, bodyH),
        cornerRadius = CornerRadius(4f, 4f),
      )
      drawRoundRect(
        color = accent,
        topLeft = Offset(w * 0.04f, bodyTop),
        size = Size(w * 0.92f, bodyH * 0.18f),
        cornerRadius = CornerRadius(3f, 3f),
      )
      // Lower skirt stripe
      drawRect(
        color = accent,
        topLeft = Offset(w * 0.04f, bodyTop + bodyH * 0.78f),
        size = Size(w * 0.92f, bodyH * 0.18f),
      )
      // Vestibule couplers
      drawRect(color = steel, topLeft = Offset(0f, bodyTop + bodyH * 0.25f), size = Size(w * 0.04f, bodyH * 0.55f))
      drawRect(color = steel, topLeft = Offset(w * 0.96f, bodyTop + bodyH * 0.25f), size = Size(w * 0.04f, bodyH * 0.55f))
      // Crisp bay windows (5 icons along coach side)
      val winStart = w * 0.12f
      val winSpan = w * 0.76f
      val step = winSpan / 5f
      for (i in 0 until 5) {
        drawRoundRect(
          color = glass,
          topLeft = Offset(winStart + i * step + 1.5f, bodyTop + bodyH * 0.28f),
          size = Size(step - 4f, bodyH * 0.38f),
          cornerRadius = CornerRadius(2f, 2f),
        )
      }
      // Subtle rooftop HVAC pods
      drawRoundRect(color = steel.copy(alpha = 0.7f), topLeft = Offset(w * 0.20f, bodyTop - 3f), size = Size(w * 0.16f, 3f), cornerRadius = CornerRadius(1.5f, 1.5f))
      drawRoundRect(color = steel.copy(alpha = 0.7f), topLeft = Offset(w * 0.64f, bodyTop - 3f), size = Size(w * 0.16f, 3f), cornerRadius = CornerRadius(1.5f, 1.5f))
    }

    // Twin bogie wheelsets
    listOf(0.20f, 0.30f, 0.70f, 0.80f).forEach { rx ->
      drawCircle(color = steel, radius = wheelR, center = Offset(w * rx, railY - wheelR))
      drawCircle(color = bodyBase, radius = wheelR * 0.42f, center = Offset(w * rx, railY - wheelR))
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
            val left = slots.take(2)
            val right = slots.drop(2).take(2)
            SeatRowWithAisle(left = left, right = right, highlightedBerth = highlightedBerth)
          }
          CoachClass.CC -> {
            val left = slots.take(3)
            val right = slots.drop(3).take(2)
            SeatRowWithAisle(left = left, right = right, highlightedBerth = highlightedBerth)
          }
          CoachClass.A1 -> {
            val main = slots.take(4)
            val side = slots.drop(4)
            SeatRowWithAisle(left = main, right = side, highlightedBerth = highlightedBerth)
          }
          CoachClass.H1 -> {
            SeatRowWithAisle(left = slots, right = emptyList(), highlightedBerth = highlightedBerth)
          }
          else -> {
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
