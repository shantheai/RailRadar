package com.railradar.android.core.geo

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

object BearingCalc {
  fun initialBearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val rLat1 = Math.toRadians(lat1)
    val rLat2 = Math.toRadians(lat2)
    val dLon = Math.toRadians(lon2 - lon1)
    val y = sin(dLon) * cos(rLat2)
    val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
    val deg = Math.toDegrees(atan2(y, x)).toFloat()
    return normalizeDegrees(deg)
  }

  fun normalizeDegrees(degrees: Float): Float {
    val mod = degrees % 360f
    return if (mod < 0f) mod + 360f else mod
  }

  fun interpolateAngle(fromDegrees: Float, toDegrees: Float, fraction: Float): Float {
    val delta = ((toDegrees - fromDegrees + 540f) % 360f) - 180f
    return normalizeDegrees(fromDegrees + delta * fraction.coerceIn(0f, 1f))
  }
}
