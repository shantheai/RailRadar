package com.railradar.android.core.geo

import com.railradar.android.domain.model.GeoPoint
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sqrt

data class TrackSample(
  val latitude: Double,
  val longitude: Double,
  val bearingDegrees: Float,
)

data class TrackProjection(
  val progressRatio: Float,
  val distanceToTrackMeters: Double,
  val bearingDegrees: Float,
)

object TrackInterpolator {

  fun advanceProgress(
    currentProgressRatio: Float,
    speedKmh: Int,
    totalRouteMeters: Double,
    elapsedMillis: Long,
  ): Float {
    if (totalRouteMeters <= 1.0 || elapsedMillis <= 0L || speedKmh <= 0) {
      return currentProgressRatio.coerceIn(0f, 1f)
    }
    val metersPerSecond = speedKmh / 3.6
    val deltaMeters = metersPerSecond * (elapsedMillis / 1000.0)
    val next = currentProgressRatio + (deltaMeters / totalRouteMeters).toFloat()
    return next.coerceIn(0f, 1f)
  }

  fun sampleAlongPolyline(
    polyline: List<GeoPoint>,
    cumulativeMeters: DoubleArray,
    progressRatio: Float,
  ): TrackSample {
    if (polyline.isEmpty()) return TrackSample(21.1458, 79.0882, 0f)
    if (polyline.size == 1 || cumulativeMeters.isEmpty()) {
      return TrackSample(polyline[0].latitude, polyline[0].longitude, 0f)
    }
    val total = cumulativeMeters.last()
    if (total <= 0.0) {
      return TrackSample(polyline[0].latitude, polyline[0].longitude, 0f)
    }
    val targetDist = progressRatio.coerceIn(0f, 1f).toDouble() * total

    var low = 0
    var high = cumulativeMeters.size - 1
    while (low < high - 1) {
      val mid = (low + high) ushr 1
      if (cumulativeMeters[mid] <= targetDist) low = mid else high = mid
    }

    val segStart = cumulativeMeters[low]
    val segEnd = cumulativeMeters[high]
    val segLength = max(segEnd - segStart, 1e-6)
    val t = ((targetDist - segStart) / segLength).coerceIn(0.0, 1.0)

    val p1 = polyline[low]
    val p2 = polyline[high]
    val lat = p1.latitude + (p2.latitude - p1.latitude) * t
    val lon = p1.longitude + (p2.longitude - p1.longitude) * t
    val bearing = BearingCalc.initialBearingDegrees(p1.latitude, p1.longitude, p2.latitude, p2.longitude)
    return TrackSample(lat, lon, bearing)
  }

  fun projectPointOntoPolyline(
    polyline: List<GeoPoint>,
    cumulativeMeters: DoubleArray,
    lat: Double,
    lon: Double,
  ): TrackProjection {
    if (polyline.isEmpty()) return TrackProjection(0f, Double.MAX_VALUE, 0f)
    if (polyline.size == 1 || cumulativeMeters.isEmpty() || cumulativeMeters.last() <= 0.0) {
      val dist = Haversine.distanceMeters(polyline[0].latitude, polyline[0].longitude, lat, lon)
      return TrackProjection(0f, dist, 0f)
    }

    val totalMeters = cumulativeMeters.last()
    var bestDist = Double.MAX_VALUE
    var bestAlongMeters = 0.0
    var bestBearing = 0f

    val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.1)
    for (i in 0 until polyline.lastIndex) {
      val a = polyline[i]
      val b = polyline[i + 1]
      val ax = (a.longitude - lon) * cosLat
      val ay = a.latitude - lat
      val bx = (b.longitude - lon) * cosLat
      val by = b.latitude - lat
      val dx = bx - ax
      val dy = by - ay
      val lenSq = dx * dx + dy * dy
      val t = if (lenSq <= 1e-12) 0.0 else (-(ax * dx + ay * dy) / lenSq).coerceIn(0.0, 1.0)
      val projLat = a.latitude + (b.latitude - a.latitude) * t
      val projLon = a.longitude + (b.longitude - a.longitude) * t
      val dist = Haversine.distanceMeters(lat, lon, projLat, projLon)
      if (dist < bestDist) {
        bestDist = dist
        val segStart = cumulativeMeters[i]
        val segEnd = cumulativeMeters[i + 1]
        bestAlongMeters = segStart + (segEnd - segStart) * t
        bestBearing = BearingCalc.initialBearingDegrees(a.latitude, a.longitude, b.latitude, b.longitude)
      }
    }

    return TrackProjection(
      progressRatio = (bestAlongMeters / totalMeters).toFloat().coerceIn(0f, 1f),
      distanceToTrackMeters = bestDist,
      bearingDegrees = bestBearing,
    )
  }

  fun estimateGradientMetersPerKm(startElev: Int, endElev: Int, distanceKm: Int): String {
    if (distanceKm <= 0) return "Level"
    val rise = kotlin.math.abs(endElev - startElev)
    if (rise < 20) return "Flat"
    val ratio = ((distanceKm * 1000.0) / rise).toInt().coerceAtLeast(12)
    return "1:$ratio grade"
  }
}
