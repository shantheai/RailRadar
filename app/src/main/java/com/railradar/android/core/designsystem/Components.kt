package com.railradar.android.core.designsystem

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

val StateChangeEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
fun LiquidGlassSurface(
  modifier: Modifier = Modifier,
  shape: Shape = MaterialTheme.shapes.medium,
  applyBackdropBlur: Boolean = true,
  onClick: (() -> Unit)? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val reducedMotion = LocalReducedMotion.current
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val pressScale by animateFloatAsState(
    targetValue = if (pressed && !reducedMotion && onClick != null) 0.972f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "glass_press_scale",
  )

  val baseColor = if (applyBackdropBlur) ext.glassFill else ext.glassFillFallback
  val fillBrush = Brush.verticalGradient(
    colors = if (ext.isDark) {
      listOf(
        baseColor.copy(alpha = (baseColor.alpha + 0.08f).coerceAtMost(0.96f)),
        baseColor,
      )
    } else {
      listOf(
        Color.White.copy(alpha = 0.94f),
        baseColor.copy(alpha = 0.88f),
      )
    },
  )
  val rimBrush = Brush.verticalGradient(
    colors = listOf(
      ext.glassSpecular,
      ext.glassStroke.copy(alpha = ext.glassStroke.alpha * 0.85f),
      ext.glassStroke.copy(alpha = ext.glassStroke.alpha * 0.45f),
    ),
  )

  val clickMod = if (onClick != null) {
    Modifier
      .minimumInteractiveComponentSize()
      .clickable(
        interactionSource = interactionSource,
        indication = androidx.compose.material3.ripple(),
        role = Role.Button,
        onClick = onClick,
      )
  } else {
    Modifier
  }

  Box(
    modifier = modifier
      .graphicsLayer {
        scaleX = pressScale
        scaleY = pressScale
      }
      .shadow(
        elevation = if (ext.isDark) 10.dp else 8.dp,
        shape = shape,
        ambientColor = Color.Black.copy(alpha = if (ext.isDark) 0.45f else 0.14f),
        spotColor = Color.Black.copy(alpha = if (ext.isDark) 0.55f else 0.16f),
      )
      .clip(shape)
      .background(fillBrush)
      .border(width = 1.dp, brush = rimBrush, shape = shape)
      .then(clickMod),
    content = content,
  )
}

@Composable
fun DelaySignalBadge(
  delayMinutes: Int,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  val (label, tint) = when {
    delayMinutes <= 4 -> "On time" to ext.statusOnTime
    delayMinutes <= 30 -> "+$delayMinutes min" to ext.statusMinorDelay
    else -> "+$delayMinutes min" to ext.statusDelayed
  }
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = tint.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.38f)),
  ) {
    Text(
      text = label,
      color = tint,
      style = TelemetryNumericStyle,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      maxLines = 1,
    )
  }
}

@Composable
fun ExceptionSignalBadge(
  label: String,
  isCritical: Boolean,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  val tint = if (isCritical) ext.statusDelayed else ext.statusMinorDelay
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = tint.copy(alpha = 0.16f),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
  ) {
    Text(
      text = label,
      color = tint,
      style = TelemetryNumericStyle,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      maxLines = 1,
    )
  }
}

@Composable
fun StationCodeChip(
  code: String,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
  regionalLabel: String? = null,
  onClick: (() -> Unit)? = null,
) {
  val ext = LocalRailRadarColors.current
  val bg = if (highlighted) {
    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
  } else {
    ext.surfaceSubtle
  }
  val border = if (highlighted) {
    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
  } else {
    ext.glassStroke
  }
  val textColor = if (highlighted) {
    MaterialTheme.colorScheme.primary
  } else {
    MaterialTheme.colorScheme.onSurface
  }
  val baseModifier = modifier
    .then(
      if (onClick != null) {
        Modifier
          .minimumInteractiveComponentSize()
          .clip(RoundedCornerShape(8.dp))
          .clickable(role = Role.Button, onClick = onClick)
      } else {
        Modifier.clip(RoundedCornerShape(8.dp))
      }
    )
    .background(bg)
    .border(1.dp, border, RoundedCornerShape(8.dp))
    .padding(horizontal = 10.dp, vertical = 6.dp)

  Box(modifier = baseModifier, contentAlignment = Alignment.Center) {
    Text(
      text = if (!regionalLabel.isNullOrBlank()) "${code.uppercase()} · $regionalLabel" else code.uppercase(),
      style = StationCodeStyle,
      color = textColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun TactileFilterPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  leadingContent: (@Composable () -> Unit)? = null,
) {
  val ext = LocalRailRadarColors.current
  val reducedMotion = LocalReducedMotion.current
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed && !reducedMotion) 0.96f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMedium),
    label = "pill_press_scale",
  )

  val containerColor = if (selected) {
    MaterialTheme.colorScheme.primary
  } else {
    ext.glassFill
  }
  val contentColor = if (selected) {
    MaterialTheme.colorScheme.onPrimary
  } else {
    MaterialTheme.colorScheme.onSurface
  }
  val borderColor = if (selected) {
    MaterialTheme.colorScheme.primary
  } else {
    ext.glassStroke
  }

  Surface(
    onClick = onClick,
    interactionSource = interactionSource,
    modifier = modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .minimumInteractiveComponentSize()
      .defaultMinSize(minHeight = 48.dp),
    shape = CircleShape,
    color = containerColor,
    contentColor = contentColor,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      leadingContent?.invoke()
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
