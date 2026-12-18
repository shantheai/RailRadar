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

data class ArticulatedCoachGeometry(
  val coachIndex: Int,
  val isLocomotive: Boolean,
  val center: GeoPoint,
  val bearingDegrees: Float,
  val shadowCorners: List<GeoPoint>,
  val bodyCorners: List<GeoPoint>,
  val windowBandCorners: List<GeoPoint>,
  val roofAcCorners: List<GeoPoint>,
)

object TrackInterpolator {

  // Real Indian Railways LHB dimensions (23.54m length x 3.24m width)
  const val REAL_LHB_LENGTH_METERS = 23.54
  const val REAL_LHB_HALF_WIDTH_METERS = 1.62
  const val REAL_COUPLER_GAP_METERS = 0.85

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
    return if (next >= 1f) (next - 1f).coerceIn(0f, 1f) else next.coerceIn(0f, 1f)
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

  fun buildArticulatedRake(
    polyline: List<GeoPoint>,
    cumulativeMeters: DoubleArray,
    headProgressRatio: Float,
    coachCount: Int = 7,
    readabilityScale: Double = 1.0,
    aerodynamicNose: Boolean = false,
  ): List<ArticulatedCoachGeometry> {
    if (polyline.size < 2 || cumulativeMeters.isEmpty()) return emptyList()
    val totalMeters = cumulativeMeters.last()
    if (totalMeters <= 0.0) return emptyList()

    val clampedScale = readabilityScale.coerceIn(1.0, 2.2)
    val coachLength = REAL_LHB_LENGTH_METERS * clampedScale
    val halfWidth = REAL_LHB_HALF_WIDTH_METERS * clampedScale
    val gap = REAL_COUPLER_GAP_METERS * clampedScale
    val stepMeters = coachLength + gap

    val coaches = ArrayList<ArticulatedCoachGeometry>(coachCount)
    for (index in 0 until coachCount) {
      val offsetMeters = index * stepMeters
      val coachRatio = headProgressRatio - (offsetMeters / totalMeters).toFloat()
      if (coachRatio < 0f) continue

      val sample = sampleAlongPolyline(polyline, cumulativeMeters, coachRatio)
      val halfLen = coachLength * 0.5
      val bearing = sample.bearingDegrees.toDouble()
      val center = GeoPoint(sample.latitude, sample.longitude)
      val isLoco = index == 0

      val bodyCorners = if (isLoco && aerodynamicNose) {
        buildAerodynamicNosePolygon(center, bearing, halfLen, halfWidth)
      } else {
        buildBoxCoachPolygon(center, bearing, halfLen, halfWidth)
      }
      val shadowCorners = buildBoxCoachPolygon(
        center = center,
        bearingDeg = bearing,
        halfLenMeters = halfLen * 1.06,
        halfWidthMeters = halfWidth * 1.32,
      )
      val windowCorners = if (isLoco && aerodynamicNose) {
        buildAerodynamicNosePolygon(center, bearing, halfLen * 0.90, halfWidth * 0.86)
      } else {
        buildBoxCoachPolygon(center, bearing, halfLen * 0.94, halfWidth * 0.86)
      }
      val roofAcCorners = buildBoxCoachPolygon(
        center = center,
        bearingDeg = bearing,
        halfLenMeters = halfLen * 0.72,
        halfWidthMeters = halfWidth * 0.52,
      )

      coaches.add(
        ArticulatedCoachGeometry(
          coachIndex = index,
          isLocomotive = isLoco,
          center = center,
          bearingDegrees = sample.bearingDegrees,
          shadowCorners = shadowCorners,
          bodyCorners = bodyCorners,
          windowBandCorners = windowCorners,
          roofAcCorners = roofAcCorners,
        ),
      )
    }
    return coaches
  }

  private fun buildBoxCoachPolygon(
    center: GeoPoint,
    bearingDeg: Double,
    halfLenMeters: Double,
    halfWidthMeters: Double,
  ): List<GeoPoint> {
    val frontCenter = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg, halfLenMeters)
    val backCenter = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg + 180.0, halfLenMeters)

    val frontLeft = Haversine.destinationPoint(frontCenter.latitude, frontCenter.longitude, bearingDeg - 90.0, halfWidthMeters)
    val frontRight = Haversine.destinationPoint(frontCenter.latitude, frontCenter.longitude, bearingDeg + 90.0, halfWidthMeters)
    val backRight = Haversine.destinationPoint(backCenter.latitude, backCenter.longitude, bearingDeg + 90.0, halfWidthMeters)
    val backLeft = Haversine.destinationPoint(backCenter.latitude, backCenter.longitude, bearingDeg - 90.0, halfWidthMeters)
    return listOf(frontLeft, frontRight, backRight, backLeft, frontLeft)
  }

  private fun buildAerodynamicNosePolygon(
    center: GeoPoint,
    bearingDeg: Double,
    halfLenMeters: Double,
    halfWidthMeters: Double,
  ): List<GeoPoint> {
    val tip = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg, halfLenMeters * 1.18)
    val shoulder = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg, halfLenMeters * 0.35)
    val backCenter = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg + 180.0, halfLenMeters)

    val shoulderLeft = Haversine.destinationPoint(shoulder.latitude, shoulder.longitude, bearingDeg - 90.0, halfWidthMeters * 0.82)
    val shoulderRight = Haversine.destinationPoint(shoulder.latitude, shoulder.longitude, bearingDeg + 90.0, halfWidthMeters * 0.82)
    val backRight = Haversine.destinationPoint(backCenter.latitude, backCenter.longitude, bearingDeg + 90.0, halfWidthMeters)
    val backLeft = Haversine.destinationPoint(backCenter.latitude, backCenter.longitude, bearingDeg - 90.0, halfWidthMeters)
    return listOf(tip, shoulderRight, backRight, backLeft, shoulderLeft, tip)
  }

  fun buildGroundHeadlightBeam(
    head: GeoPoint,
    bearingDeg: Float,
    beamLengthMeters: Double = 65.0,
    beamHalfWidthMeters: Double = 7.5,
  ): List<GeoPoint> {
    val b = bearingDeg.toDouble()
    val startOffset = Haversine.destinationPoint(head.latitude, head.longitude, b, 12.0)
    val farCenter = Haversine.destinationPoint(startOffset.latitude, startOffset.longitude, b, beamLengthMeters)
    val nearLeft = Haversine.destinationPoint(startOffset.latitude, startOffset.longitude, b - 90.0, 1.4)
    val nearRight = Haversine.destinationPoint(startOffset.latitude, startOffset.longitude, b + 90.0, 1.4)
    val farLeft = Haversine.destinationPoint(farCenter.latitude, farCenter.longitude, b - 90.0, beamHalfWidthMeters)
    val farRight = Haversine.destinationPoint(farCenter.latitude, farCenter.longitude, b + 90.0, beamHalfWidthMeters)
    return listOf(nearLeft, nearRight, farRight, farLeft, nearLeft)
  }

  fun estimateGradientMetersPerKm(startElev: Int, endElev: Int, distanceKm: Int): String {
    if (distanceKm <= 0) return "Level"
    val rise = kotlin.math.abs(endElev - startElev)
    if (rise < 20) return "Flat"
    val ratio = ((distanceKm * 1000.0) / rise).toInt().coerceAtLeast(12)
    return "1:$ratio grade"
  }
}
