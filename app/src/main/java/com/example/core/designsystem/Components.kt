package com.example.core.designsystem

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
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
  applyBackdropBlur: Boolean = false,
  content: @Composable BoxScope.() -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val fill = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ext.glassFill else ext.glassFillFallback
  val blurModifier = if (applyBackdropBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    Modifier.graphicsLayer {
      renderEffect = RenderEffect.createBlurEffect(20f, 20f, Shader.TileMode.CLAMP).asComposeRenderEffect()
    }
  } else {
    Modifier
  }

  Box(
    modifier = modifier
      .clip(shape)
      .background(fill)
      .border(width = 1.dp, color = ext.glassStroke, shape = shape),
  ) {
    if (applyBackdropBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      Box(
        modifier = Modifier
          .matchParentSize()
          .then(blurModifier),
      )
    }
    content()
  }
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
fun StationCodeChip(
  code: String,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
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
      text = code.uppercase(),
      style = StationCodeStyle,
      color = textColor,
      maxLines = 1,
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
  val containerColor = if (selected) {
    MaterialTheme.colorScheme.primary
  } else {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ext.glassFill else ext.glassFillFallback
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
    modifier = modifier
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
