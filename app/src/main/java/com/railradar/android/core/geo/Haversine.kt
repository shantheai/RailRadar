package com.railradar.android.core.geo

import com.railradar.android.domain.model.GeoPoint
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Haversine {
  const val EARTH_RADIUS_METERS = 6_371_000.0

  fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val rLat1 = Math.toRadians(lat1)
    val rLat2 = Math.toRadians(lat2)
    val sinLat = sin(dLat * 0.5)
    val sinLon = sin(dLon * 0.5)
    val a = sinLat * sinLat + cos(rLat1) * cos(rLat2) * sinLon * sinLon
    val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
    return EARTH_RADIUS_METERS * c
  }

  fun destinationPoint(
    lat: Double,
    lon: Double,
    bearingDegrees: Double,
    distanceMeters: Double,
  ): GeoPoint {
    val angularDistance = distanceMeters / EARTH_RADIUS_METERS
    val bearingRad = Math.toRadians(bearingDegrees)
    val latRad = Math.toRadians(lat)
    val lonRad = Math.toRadians(lon)

    val sinLat = sin(latRad) * cos(angularDistance) +
      cos(latRad) * sin(angularDistance) * cos(bearingRad)
    val destLatRad = asin(sinLat.coerceIn(-1.0, 1.0))

    val y = sin(bearingRad) * sin(angularDistance) * cos(latRad)
    val x = cos(angularDistance) - sin(latRad) * sin(destLatRad)
    val destLonRad = lonRad + atan2(y, x)

    return GeoPoint(
      latitude = Math.toDegrees(destLatRad),
      longitude = ((Math.toDegrees(destLonRad) + 540.0) % 360.0) - 180.0,
    )
  }

  fun cumulativeDistances(polyline: List<GeoPoint>): DoubleArray {
    if (polyline.isEmpty()) return DoubleArray(0)
    val distances = DoubleArray(polyline.size)
    distances[0] = 0.0
    for (i in 1 until polyline.size) {
      val prev = polyline[i - 1]
      val curr = polyline[i]
      distances[i] = distances[i - 1] + distanceMeters(
        prev.latitude,
        prev.longitude,
        curr.latitude,
        curr.longitude,
      )
    }
    return distances
  }
}
