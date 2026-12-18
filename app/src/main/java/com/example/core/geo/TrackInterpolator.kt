package com.example.core.geo

import com.example.domain.model.GeoPoint
import kotlin.math.max

data class TrackSample(
  val latitude: Double,
  val longitude: Double,
  val bearingDegrees: Float,
)

data class ArticulatedCoachGeometry(
  val coachIndex: Int,
  val isLocomotive: Boolean,
  val center: GeoPoint,
  val bearingDegrees: Float,
  val polygonCorners: List<GeoPoint>,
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

  fun buildArticulatedRake(
    polyline: List<GeoPoint>,
    cumulativeMeters: DoubleArray,
    headProgressRatio: Float,
    coachCount: Int = 7,
    coachLengthMeters: Double = 260.0,
    coachHalfWidthMeters: Double = 78.0,
    couplerGapMeters: Double = 42.0,
    aerodynamicNose: Boolean = false,
  ): List<ArticulatedCoachGeometry> {
    if (polyline.size < 2 || cumulativeMeters.isEmpty()) return emptyList()
    val totalMeters = cumulativeMeters.last()
    if (totalMeters <= 0.0) return emptyList()

    val coaches = ArrayList<ArticulatedCoachGeometry>(coachCount)
    val stepMeters = coachLengthMeters + couplerGapMeters

    for (index in 0 until coachCount) {
      val offsetMeters = index * stepMeters
      val coachRatio = (headProgressRatio - (offsetMeters / totalMeters).toFloat()).coerceAtLeast(0f)
      val sample = sampleAlongPolyline(polyline, cumulativeMeters, coachRatio)
      val halfLen = coachLengthMeters * 0.5
      val bearing = sample.bearingDegrees.toDouble()
      val center = GeoPoint(sample.latitude, sample.longitude)
      val polygon = if (index == 0 && aerodynamicNose) {
        buildAerodynamicNosePolygon(center, bearing, halfLen, coachHalfWidthMeters)
      } else {
        buildBoxCoachPolygon(center, bearing, halfLen, coachHalfWidthMeters)
      }
      coaches.add(
        ArticulatedCoachGeometry(
          coachIndex = index,
          isLocomotive = index == 0,
          center = center,
          bearingDegrees = sample.bearingDegrees,
          polygonCorners = polygon,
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
    val tip = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg, halfLenMeters * 1.25)
    val shoulder = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg, halfLenMeters * 0.45)
    val backCenter = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg + 180.0, halfLenMeters)

    val shoulderLeft = Haversine.destinationPoint(shoulder.latitude, shoulder.longitude, bearingDeg - 90.0, halfWidthMeters * 0.85)
    val shoulderRight = Haversine.destinationPoint(shoulder.latitude, shoulder.longitude, bearingDeg + 90.0, halfWidthMeters * 0.85)
    val backRight = Haversine.destinationPoint(backCenter.latitude, backCenter.longitude, bearingDeg + 90.0, halfWidthMeters)
    val backLeft = Haversine.destinationPoint(backCenter.latitude, backCenter.longitude, bearingDeg - 90.0, halfWidthMeters)
    return listOf(tip, shoulderRight, backRight, backLeft, shoulderLeft, tip)
  }

  fun buildHeadlightConePolygon(
    head: GeoPoint,
    bearingDeg: Float,
    coneLengthMeters: Double = 950.0,
    coneHalfWidthMeters: Double = 230.0,
  ): List<GeoPoint> {
    val b = bearingDeg.toDouble()
    val farCenter = Haversine.destinationPoint(head.latitude, head.longitude, b, coneLengthMeters)
    val farLeft = Haversine.destinationPoint(farCenter.latitude, farCenter.longitude, b - 90.0, coneHalfWidthMeters)
    val farRight = Haversine.destinationPoint(farCenter.latitude, farCenter.longitude, b + 90.0, coneHalfWidthMeters)
    return listOf(head, farRight, farLeft, head)
  }
}
