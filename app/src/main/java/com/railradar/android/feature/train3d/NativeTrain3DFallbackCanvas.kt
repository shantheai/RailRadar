package com.railradar.android.feature.train3d

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import com.railradar.android.domain.model.RakeType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class ProjectedPt(val x: Float, val y: Float, val depth: Float)

data class ProjectedBuildingBox(
  val xRight: Float,
  val zAhead: Float,
  val width: Float,
  val depth: Float,
  val height: Float,
)

private data class LiveryPalette(
  val body: Color,
  val stripe: Color,
  val skirt: Color,
  val roof: Color,
  val loco: Color,
)

/**
 * Pure Jetpack Compose 3D perspective software renderer used as an automatic
 * crash-proof fallback whenever WebView's Chromium renderer process crashes
 * or hardware WebGL is unavailable on the device/emulator.
 */
@Composable
fun NativeTrain3DFallbackCanvas(
  rakeType: RakeType,
  electrified: Boolean,
  speedKmh: Int,
  isNight: Boolean,
  isPlaying: Boolean,
  playbackMultiplier: Int,
  cameraMode: Train3DCameraAngle,
  scrubRatio: Float = 0f,
  stationVisible: Boolean = false,
  stationDeltaMeters: Float = 9999f,
  stationHasFob: Boolean = true,
  riverVisible: Boolean = false,
  riverDeltaMeters: Float = 9999f,
  robVisible: Boolean = false,
  robDeltaMeters: Float = 9999f,
  hillIntensity: Float = 0f,
  nearbyBuildings: List<ProjectedBuildingBox> = emptyList(),
  onOrbitGesture: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var travelMeters by remember { mutableFloatStateOf(0f) }
  var orbitYaw by remember { mutableFloatStateOf(-0.55f) }
  var orbitPitch by remember { mutableFloatStateOf(0.28f) }

  LaunchedEffect(isPlaying, speedKmh, playbackMultiplier) {
    var lastNs = withFrameNanos { it }
    while (true) {
      val nowNs = withFrameNanos { it }
      val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
      lastNs = nowNs
      if (isPlaying && speedKmh > 0) {
        val mps = (speedKmh / 3.6f) * playbackMultiplier.coerceAtLeast(1)
        travelMeters = (travelMeters + mps * dt) % 10_000f
      }
    }
  }

  val effectiveTravel = travelMeters + (scrubRatio * 1400f)

  val palette = remember(rakeType) {
    when (rakeType) {
      RakeType.VANDE_BHARAT -> LiveryPalette(
        body = Color(0xFFE6EDF6),
        stripe = Color(0xFF1E56C9),
        skirt = Color(0xFF1F3668),
        roof = Color(0xFFC2CBD6),
        loco = Color(0xFFE6EDF6),
      )
      RakeType.RAJDHANI_LHB -> LiveryPalette(
        body = Color(0xFFBE262A),
        stripe = Color(0xFFD9DCE2),
        skirt = Color(0xFF2A313C),
        roof = Color(0xFFA4ACB7),
        loco = Color(0xFFEDEFF4),
      )
      RakeType.SHATABDI_LHB -> LiveryPalette(
        body = Color(0xFF1E60C7),
        stripe = Color(0xFFE2E8F0),
        skirt = Color(0xFF1B2738),
        roof = Color(0xFFC5CDD8),
        loco = Color(0xFF1E60C7),
      )
      RakeType.FREIGHT -> LiveryPalette(
        body = Color(0xFF5C3E32),
        stripe = Color(0xFF9C7B56),
        skirt = Color(0xFF242A34),
        roof = Color(0xFF454D59),
        loco = Color(0xFF4A6B48),
      )
      else -> LiveryPalette(
        body = Color(0xFF1F4CA8),
        stripe = Color(0xFFCAD5E4),
        skirt = Color(0xFF222933),
        roof = Color(0xFF9DA6B3),
        loco = Color(0xFFC44820),
      )
    }
  }

  Canvas(
    modifier = modifier
      .fillMaxSize()
      .pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
          change.consume()
          orbitYaw -= dragAmount.x * 0.0055f
          orbitPitch = (orbitPitch + dragAmount.y * 0.004f).coerceIn(0.08f, 1.05f)
          onOrbitGesture()
        }
      },
  ) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return@Canvas

    val (camPos, lookTarget) = when (cameraMode) {
      Train3DCameraAngle.LOCO -> Vec3(1.5f, 3.8f, 22f) to Vec3(0f, 2.1f, -24f)
      Train3DCameraAngle.BERTH -> Vec3(-1.75f, 3.1f, -22f) to Vec3(-13f, 2.3f, 20f)
      Train3DCameraAngle.TRACKSIDE -> Vec3(-21f, 6.8f, -14f) to Vec3(1.5f, 2.2f, -32f)
      Train3DCameraAngle.DRONE -> Vec3(-28f, 36f, -16f) to Vec3(2f, 0.8f, -54f)
      Train3DCameraAngle.ORBIT360 -> {
        val r = 42f
        val cx = 0f
        val cy = 2.2f
        val cz = -46f
        val sx = r * cos(orbitPitch) * sin(orbitYaw)
        val sy = r * sin(orbitPitch)
        val sz = r * cos(orbitPitch) * cos(orbitYaw)
        Vec3(cx + sx, (cy + sy).coerceAtLeast(2.2f), cz + sz) to Vec3(cx, cy, cz)
      }
      else -> Vec3(4.8f, 11.2f, -138f) to Vec3(0.8f, 2.2f, 26f)
    }

    val f = normalize(Vec3(lookTarget.x - camPos.x, lookTarget.y - camPos.y, lookTarget.z - camPos.z))
    val r = normalize(cross(f, Vec3(0f, 1f, 0f)))
    val u = cross(r, f)
    val focal = (h * 0.5f) / tan(Math.toRadians(23.0)).toFloat()

    fun project(p: Vec3): ProjectedPt? {
      val dx = p.x - camPos.x
      val dy = p.y - camPos.y
      val dz = p.z - camPos.z
      val cx = dx * r.x + dy * r.y + dz * r.z
      val cy = dx * u.x + dy * u.y + dz * u.z
      val cz = dx * f.x + dy * f.y + dz * f.z
      if (cz <= 0.45f) return null
      return ProjectedPt(
        x = w * 0.5f + (cx / cz) * focal,
        y = h * 0.5f - (cy / cz) * focal,
        depth = cz,
      )
    }

    val horizonY = (h * 0.5f + (f.y / (1f - f.y * f.y).coerceAtLeast(0.05f)) * focal * 0.35f)
      .coerceIn(h * 0.15f, h * 0.72f)

    val skyTop = if (isNight) Color(0xFF151E3B) else Color(0xFF2D6CC0)
    val skyBottom = if (isNight) Color(0xFF3E4D6B) else Color(0xFFB5D6F4)
    val groundTop = if (isNight) Color(0xFF283A32) else Color(0xFF42683A)
    val groundBottom = if (isNight) Color(0xFF1B2722) else Color(0xFF314D2B)

    drawRect(
      brush = Brush.verticalGradient(listOf(skyTop, skyBottom), startY = 0f, endY = horizonY),
      size = androidx.compose.ui.geometry.Size(w, horizonY + 2f),
    )

    // Horizon silhouette hills only in genuine plateau/ghat/himalayan terrain
    if (hillIntensity > 0.06f) {
      val hillColor = if (isNight) Color(0xFF212D3E) else Color(0xFF3B5A49)
      val hScale = hillIntensity.coerceIn(0.2f, 1.3f)
      val hillPath = Path().apply {
        moveTo(0f, horizonY)
        lineTo(w * 0.16f, horizonY - 22f * hScale)
        lineTo(w * 0.34f, horizonY - 8f * hScale)
        lineTo(w * 0.54f, horizonY - 32f * hScale)
        lineTo(w * 0.74f, horizonY - 12f * hScale)
        lineTo(w * 0.90f, horizonY - 24f * hScale)
        lineTo(w, horizonY - 5f * hScale)
        lineTo(w, horizonY + 2f)
        close()
      }
      drawPath(hillPath, color = hillColor)
    }

    drawRect(
      brush = Brush.verticalGradient(listOf(groundTop, groundBottom), startY = horizonY, endY = h),
      topLeft = Offset(0f, horizonY),
      size = androidx.compose.ui.geometry.Size(w, h - horizonY),
    )

    fun drawQuad(p0: Vec3, p1: Vec3, p2: Vec3, p3: Vec3, color: Color) {
      val a = project(p0) ?: return
      val b = project(p1) ?: return
      val c = project(p2) ?: return
      val d = project(p3) ?: return
      val path = Path().apply {
        moveTo(a.x, a.y)
        lineTo(b.x, b.y)
        lineTo(c.x, c.y)
        lineTo(d.x, d.y)
        close()
      }
      drawPath(path, color = color)
    }

    val stationZ = stationDeltaMeters
    val riverZ = riverDeltaMeters
    val robZ = robDeltaMeters
    val showStation = stationVisible && stationZ in -220f..440f
    val showRiver = riverVisible && riverZ in -220f..440f
    val showRob = robVisible && robZ in -200f..440f

    // Nearby real-world OSM 3D architectural buildings flanking the corridor
    if (nearbyBuildings.isNotEmpty()) {
      val bWall = if (isNight) Color(0xFF28374E) else Color(0xFFC2CDDB)
      val bRoof = if (isNight) Color(0xFF394D6B) else Color(0xFFE2E8F0)
      nearbyBuildings
        .sortedByDescending { b ->
          val dx = (-b.xRight) - camPos.x
          val dz = b.zAhead - camPos.z
          dx * f.x + dz * f.z
        }
        .take(36)
        .forEach { b ->
          val cx = -b.xRight
          val cz = b.zAhead
          val hw = b.width * 0.5f
          val hd = b.depth * 0.5f
          val hTop = b.height
          if (camPos.x > cx) {
            drawQuad(Vec3(cx + hw, 0f, cz - hd), Vec3(cx + hw, 0f, cz + hd), Vec3(cx + hw, hTop, cz + hd), Vec3(cx + hw, hTop, cz - hd), bWall)
          } else {
            drawQuad(Vec3(cx - hw, 0f, cz - hd), Vec3(cx - hw, 0f, cz + hd), Vec3(cx - hw, hTop, cz + hd), Vec3(cx - hw, hTop, cz - hd), bWall)
          }
          drawQuad(Vec3(cx - hw, hTop, cz - hd), Vec3(cx + hw, hTop, cz - hd), Vec3(cx + hw, hTop, cz + hd), Vec3(cx - hw, hTop, cz + hd), bRoof)
        }
    }

    // Flowing River Channel & Concrete Bridge Piers
    val waterColor = if (isNight) Color(0xFF14456C) else Color(0xFF1E76AB)
    val bankColor = if (isNight) Color(0xFF4B4738) else Color(0xFF7D745C)
    val pierColor = if (isNight) Color(0xFF4E5766) else Color(0xFF6B7584)
    val trussColor = if (isNight) Color(0xFF67758A) else Color(0xFF515E70)
    val parallelX = 5.2f

    if (showRiver) {
      drawQuad(
        Vec3(-160f, 0.02f, riverZ - 32f),
        Vec3(160f, 0.02f, riverZ - 32f),
        Vec3(160f, 0.02f, riverZ + 32f),
        Vec3(-160f, 0.02f, riverZ + 32f),
        waterColor,
      )
      listOf(riverZ - 33f, riverZ + 33f).forEach { bz ->
        drawQuad(
          Vec3(-160f, 0.14f, bz - 2f),
          Vec3(160f, 0.14f, bz - 2f),
          Vec3(160f, 0.14f, bz + 2f),
          Vec3(-160f, 0.14f, bz + 2f),
          bankColor,
        )
      }
    }

    // Track ballast (continuous unless a real river bridge gap exists)
    val ballastColor = if (isNight) Color(0xFF4B525C) else Color(0xFF727880)
    val railColor = if (isNight) Color(0xFFBFC8D6) else Color(0xFFE2E8F0)
    val sleeperColor = if (isNight) Color(0xFF6B6D6A) else Color(0xFF9A9A94)

    for (seg in -16..14) {
      val z0 = seg * 14f
      val z1 = (seg + 1) * 14f
      val zMid = (z0 + z1) * 0.5f
      if (!showRiver || abs(zMid - riverZ) > 32f) {
        drawQuad(Vec3(-2.5f, 0.45f, z0), Vec3(2.5f, 0.45f, z0), Vec3(2.5f, 0.45f, z1), Vec3(-2.5f, 0.45f, z1), ballastColor)
        drawQuad(
          Vec3(parallelX - 2.4f, 0.45f, z0),
          Vec3(parallelX + 2.4f, 0.45f, z0),
          Vec3(parallelX + 2.4f, 0.45f, z1),
          Vec3(parallelX - 2.4f, 0.45f, z1),
          ballastColor,
        )
      }
    }

    if (showRiver) {
      listOf(-18f, 0f, 18f).forEach { pz ->
        drawQuad(Vec3(-2.0f, 0.04f, riverZ + pz - 1.5f), Vec3(7.2f, 0.04f, riverZ + pz - 1.5f), Vec3(7.2f, 0.55f, riverZ + pz - 1.5f), Vec3(-2.0f, 0.55f, riverZ + pz - 1.5f), pierColor)
      }
    }

    // Scrolling concrete sleepers on Main & Parallel tracks
    val sleeperOffset = effectiveTravel % 1.2f
    for (i in -140..44) {
      val z = i * 1.2f - sleeperOffset
      listOf(0f, parallelX).forEach { tx ->
        val pL = project(Vec3(tx - 1.32f, 0.56f, z))
        val pR = project(Vec3(tx + 1.32f, 0.56f, z))
        if (pL != null && pR != null) {
          drawLine(sleeperColor, Offset(pL.x, pL.y), Offset(pR.x, pR.y), strokeWidth = (180f / pL.depth).coerceIn(1f, 6f))
        }
      }
    }

    // Dual steel rails on Main & Parallel tracks
    for (seg in -16..14) {
      val z0 = seg * 14f
      val z1 = (seg + 1) * 14f
      listOf(-0.84f, 0.84f, parallelX - 0.84f, parallelX + 0.84f).forEach { rx ->
        val a = project(Vec3(rx, 0.68f, z0))
        val b = project(Vec3(rx, 0.68f, z1))
        if (a != null && b != null) {
          drawLine(railColor, Offset(a.x, a.y), Offset(b.x, b.y), strokeWidth = (120f / a.depth).coerceIn(1.5f, 5f))
        }
      }
    }

    // Warren Steel Truss Bridge Girders spanning riverZ
    if (showRiver) {
      listOf(-2.25f, 2.5f, parallelX + 2.3f).forEach { gx ->
        val b0 = project(Vec3(gx, 0.6f, riverZ - 32f))
        val b1 = project(Vec3(gx, 0.6f, riverZ + 32f))
        val t0 = project(Vec3(gx, 6.2f, riverZ - 32f))
        val t1 = project(Vec3(gx, 6.2f, riverZ + 32f))
        if (t0 != null && t1 != null) {
          drawLine(trussColor, Offset(t0.x, t0.y), Offset(t1.x, t1.y), strokeWidth = 3f)
        }
        if (b0 != null && b1 != null) {
          drawLine(trussColor, Offset(b0.x, b0.y), Offset(b1.x, b1.y), strokeWidth = 2.5f)
        }
        for (tStep in -3..3) {
          val tz = riverZ + tStep * 10f
          val vp0 = project(Vec3(gx, 0.6f, tz))
          val vp1 = project(Vec3(gx, 6.2f, tz))
          if (vp0 != null && vp1 != null) {
            drawLine(trussColor, Offset(vp0.x, vp0.y), Offset(vp1.x, vp1.y), strokeWidth = 2.2f)
          }
        }
      }
    }

    // 3D Station Platforms, Yellow Safety Edge, Canopies & Foot-Over-Bridge
    if (showStation) {
      val pfColor = if (isNight) Color(0xFF5D6777) else Color(0xFF838D9D)
      val yellowSafety = Color(0xFFFACC15)
      val canopyColor = if (isNight) Color(0xFF475569) else Color(0xFF64748B)
      val bldgColor = if (isNight) Color(0xFF6E4335) else Color(0xFF9E614B)

      drawQuad(
        Vec3(-7.4f, 1.24f, stationZ - 42f),
        Vec3(-2.4f, 1.24f, stationZ - 42f),
        Vec3(-2.4f, 1.24f, stationZ + 42f),
        Vec3(-7.4f, 1.24f, stationZ + 42f),
        pfColor,
      )
      drawQuad(
        Vec3(-2.72f, 1.26f, stationZ - 42f),
        Vec3(-2.40f, 1.26f, stationZ - 42f),
        Vec3(-2.40f, 1.26f, stationZ + 42f),
        Vec3(-2.72f, 1.26f, stationZ + 42f),
        yellowSafety,
      )
      drawQuad(
        Vec3(-7.2f, 4.95f, stationZ - 26f),
        Vec3(-2.5f, 4.95f, stationZ - 26f),
        Vec3(-2.5f, 4.95f, stationZ + 26f),
        Vec3(-7.2f, 4.95f, stationZ + 26f),
        canopyColor,
      )
      drawQuad(
        Vec3(-9.5f, 1.24f, stationZ - 16f),
        Vec3(-7.4f, 1.24f, stationZ - 16f),
        Vec3(-7.4f, 5.1f, stationZ - 16f),
        Vec3(-9.5f, 5.1f, stationZ - 16f),
        bldgColor,
      )
      drawQuad(
        Vec3(parallelX + 2.5f, 1.24f, stationZ - 42f),
        Vec3(parallelX + 7.0f, 1.24f, stationZ - 42f),
        Vec3(parallelX + 7.0f, 1.24f, stationZ + 42f),
        Vec3(parallelX + 2.5f, 1.24f, stationZ + 42f),
        pfColor,
      )
      drawQuad(
        Vec3(parallelX + 2.5f, 1.26f, stationZ - 42f),
        Vec3(parallelX + 2.82f, 1.26f, stationZ - 42f),
        Vec3(parallelX + 2.82f, 1.26f, stationZ + 42f),
        Vec3(parallelX + 2.5f, 1.26f, stationZ + 42f),
        yellowSafety,
      )
      if (stationHasFob) {
        drawQuad(
          Vec3(-7.5f, 7.0f, stationZ - 1.3f),
          Vec3(parallelX + 7.0f, 7.0f, stationZ - 1.3f),
          Vec3(parallelX + 7.0f, 7.0f, stationZ + 1.3f),
          Vec3(-7.5f, 7.0f, stationZ + 1.3f),
          canopyColor,
        )
      }
    }

    // Highway Road Overbridge (ROB) spanning above tracks
    if (showRob) {
      val deckColor = Color(0xFF2B313C)
      val parapetColor = Color(0xFF94A3B8)
      drawQuad(
        Vec3(-40f, 7.1f, robZ - 5.2f),
        Vec3(45f, 7.1f, robZ - 5.2f),
        Vec3(45f, 7.1f, robZ + 5.2f),
        Vec3(-40f, 7.1f, robZ + 5.2f),
        deckColor,
      )
      drawQuad(
        Vec3(-40f, 7.2f, robZ - 5.2f),
        Vec3(45f, 7.2f, robZ - 5.2f),
        Vec3(45f, 8.0f, robZ - 5.2f),
        Vec3(-40f, 8.0f, robZ - 5.2f),
        parapetColor,
      )
      listOf(-11.5f, 15.0f).forEach { px ->
        drawQuad(
          Vec3(px - 1.0f, 0.0f, robZ - 3.0f),
          Vec3(px + 1.0f, 0.0f, robZ - 3.0f),
          Vec3(px + 1.0f, 7.1f, robZ - 3.0f),
          Vec3(px - 1.0f, 7.1f, robZ - 3.0f),
          pierColor,
        )
      }
    }

    // 25 kV OHE masts
    if (electrified) {
      val mastOffset = effectiveTravel % 38f
      val mastColor = if (isNight) Color(0xFF5D677A) else Color(0xFF475569)
      for (m in -4..3) {
        val mz = m * 38f - mastOffset
        val base = project(Vec3(-2.65f, 0f, mz))
        val top = project(Vec3(-2.65f, 6.2f, mz))
        val armTip = project(Vec3(0.1f, 5.2f, mz))
        if (base != null && top != null) {
          drawLine(mastColor, Offset(base.x, base.y), Offset(top.x, top.y), strokeWidth = (140f / base.depth).coerceIn(1.5f, 5f))
          if (armTip != null) {
            val mid = project(Vec3(-2.65f, 5.2f, mz))
            if (mid != null) {
              drawLine(mastColor, Offset(mid.x, mid.y), Offset(armTip.x, armTip.y), strokeWidth = 2.5f)
            }
          }
        }
      }
    }

    // Trackside green colour-light signals
    val sigOffset = effectiveTravel % 120f
    for (s in -1..2) {
      val sz = s * 120f - sigOffset
      val sb = project(Vec3(-3.35f, 0f, sz))
      val st = project(Vec3(-3.35f, 4.4f, sz))
      if (sb != null && st != null) {
        drawLine(Color(0xFF1E293B), Offset(sb.x, sb.y), Offset(st.x, st.y), strokeWidth = 2.6f)
        drawCircle(Color(0xFF10B981), radius = (55f / st.depth).coerceIn(2f, 6f), center = Offset(st.x, st.y))
      }
    }

    // Sort 9 coaches back-to-front relative to camera depth (painter's algorithm)
    val coachCount = 9
    val pitch = 15.8f
    val coachIndices = (0 until coachCount).sortedByDescending { idx ->
      val cz = -idx * pitch
      val dx = -camPos.x
      val dy = 2.2f - camPos.y
      val dz = cz - camPos.z
      dx * f.x + dy * f.y + dz * f.z
    }

    val halfW = 1.46f
    val halfL = 7.4f
    val yBottom = 1.25f
    val yTop = 4.05f
    val windowColor = if (isNight) Color(0xFFFFCA68) else Color(0xFF1E293B)

    coachIndices.forEach { idx ->
      val cz = -idx * pitch
      val isLead = idx == 0
      val bodyColor = if (isLead && rakeType != RakeType.VANDE_BHARAT) palette.loco else palette.body
      val zFront = cz + halfL
      val zBack = cz - halfL

      drawQuad(
        Vec3(-halfW, yTop, zBack),
        Vec3(halfW, yTop, zBack),
        Vec3(halfW, yTop, zFront),
        Vec3(-halfW, yTop, zFront),
        palette.roof,
      )
      val drawLeft = camPos.x <= 0.2f
      val drawRight = camPos.x >= -0.2f
      if (drawLeft) {
        drawQuad(Vec3(-halfW, yBottom, zBack), Vec3(-halfW, yBottom, zFront), Vec3(-halfW, yTop, zFront), Vec3(-halfW, yTop, zBack), bodyColor)
        drawQuad(Vec3(-halfW - 0.02f, 1.55f, zBack), Vec3(-halfW - 0.02f, 1.55f, zFront), Vec3(-halfW - 0.02f, 2.05f, zFront), Vec3(-halfW - 0.02f, 2.05f, zBack), palette.stripe)
        drawQuad(Vec3(-halfW - 0.02f, 2.65f, zBack + 0.6f), Vec3(-halfW - 0.02f, 2.65f, zFront - 0.6f), Vec3(-halfW - 0.02f, 3.25f, zFront - 0.6f), Vec3(-halfW - 0.02f, 3.25f, zBack + 0.6f), windowColor)
      }
      if (drawRight) {
        drawQuad(Vec3(halfW, yBottom, zBack), Vec3(halfW, yBottom, zFront), Vec3(halfW, yTop, zFront), Vec3(halfW, yTop, zBack), bodyColor)
        drawQuad(Vec3(halfW + 0.02f, 1.55f, zBack), Vec3(halfW + 0.02f, 1.55f, zFront), Vec3(halfW + 0.02f, 2.05f, zFront), Vec3(halfW + 0.02f, 2.05f, zBack), palette.stripe)
        drawQuad(Vec3(halfW + 0.02f, 2.65f, zBack + 0.6f), Vec3(halfW + 0.02f, 2.65f, zFront - 0.6f), Vec3(halfW + 0.02f, 3.25f, zFront - 0.6f), Vec3(halfW + 0.02f, 3.25f, zBack + 0.6f), windowColor)
      }
      if (camPos.z > zFront) {
        drawQuad(Vec3(-halfW, yBottom, zFront), Vec3(halfW, yBottom, zFront), Vec3(halfW, yTop, zFront), Vec3(-halfW, yTop, zFront), bodyColor)
        drawQuad(Vec3(-1.1f, 2.7f, zFront + 0.03f), Vec3(1.1f, 2.7f, zFront + 0.03f), Vec3(1.1f, 3.45f, zFront + 0.03f), Vec3(-1.1f, 3.45f, zFront + 0.03f), Color(0xFF0F172A))
        if (isLead) {
          val hlL = project(Vec3(-0.85f, 1.95f, zFront + 0.05f))
          val hlR = project(Vec3(0.85f, 1.95f, zFront + 0.05f))
          if (hlL != null) drawCircle(Color(0xFFFFF5CC), radius = (90f / hlL.depth).coerceIn(3f, 12f), center = Offset(hlL.x, hlL.y))
          if (hlR != null) drawCircle(Color(0xFFFFF5CC), radius = (90f / hlR.depth).coerceIn(3f, 12f), center = Offset(hlR.x, hlR.y))
        }
      } else if (camPos.z < zBack) {
        drawQuad(Vec3(-halfW, yBottom, zBack), Vec3(halfW, yBottom, zBack), Vec3(halfW, yTop, zBack), Vec3(-halfW, yTop, zBack), palette.skirt)
      }
    }
  }
}

private fun cross(a: Vec3, b: Vec3): Vec3 = Vec3(
  a.y * b.z - a.z * b.y,
  a.z * b.x - a.x * b.z,
  a.x * b.y - a.y * b.x,
)

private fun normalize(v: Vec3): Vec3 {
  val len = kotlin.math.sqrt(v.x * v.x + v.y * v.y + v.z * v.z).coerceAtLeast(1e-5f)
  return Vec3(v.x / len, v.y / len, v.z / len)
}
