package com.example.map3d

import com.example.core.geo.Haversine
import com.example.core.geo.TrackInterpolator
import com.example.domain.model.GeoPoint
import com.example.domain.model.LiveTrainTelemetry
import com.example.domain.model.RakeType
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

class Train3DRenderer {

  private data class RouteGeometry(
    val polyline: List<GeoPoint>,
    val cumulativeMeters: DoubleArray,
  )

  private val routeCache = HashMap<String, RouteGeometry>()

  fun registerRoutes(routes: Map<String, List<GeoPoint>>) {
    routes.forEach { (trainNo, polyline) ->
      if (polyline.size >= 2) {
        routeCache[trainNo] = RouteGeometry(
          polyline = polyline,
          cumulativeMeters = Haversine.cumulativeDistances(polyline),
        )
      }
    }
  }

  fun renderFrame(
    style: Style,
    trains: List<LiveTrainTelemetry>,
    selectedTrainNumber: String?,
    zoomLevel: Double,
    isNight: Boolean,
  ) {
    val scaleFactor = when {
      zoomLevel >= 11.5 -> 0.55
      zoomLevel >= 8.5 -> 1.0
      else -> 3.6
    }

    val coachFeatures = ArrayList<Feature>(trains.size * 7)
    val headlightFeatures = ArrayList<Feature>(trains.size)
    val markerFeatures = ArrayList<Feature>(trains.size)

    trains.forEach { train ->
      val route = routeCache[train.trainNumber]
      val isSelected = train.trainNumber == selectedTrainNumber
      val primaryColor = rakeColorHex(train.rakeType, isSelected)
      val locoColor = locoColorHex(train.rakeType, isSelected)

      if (route != null) {
        val coaches = TrackInterpolator.buildArticulatedRake(
          polyline = route.polyline,
          cumulativeMeters = route.cumulativeMeters,
          headProgressRatio = train.routeProgressRatio,
          coachCount = if (train.rakeType == RakeType.FREIGHT) 5 else 6,
          coachLengthMeters = 280.0 * scaleFactor,
          coachHalfWidthMeters = 85.0 * scaleFactor,
          couplerGapMeters = 45.0 * scaleFactor,
          aerodynamicNose = train.rakeType == RakeType.VANDE_BHARAT || train.rakeType == RakeType.SHATABDI_LHB,
        )

        coaches.forEach { coach ->
          val ring = coach.polygonCorners.map { Point.fromLngLat(it.longitude, it.latitude) }
          val height = if (coach.isLocomotive) 380.0 * scaleFactor else 290.0 * scaleFactor
          coachFeatures.add(
            Feature.fromGeometry(Polygon.fromLngLats(listOf(ring))).apply {
              addStringProperty("trainNumber", train.trainNumber)
              addStringProperty("color", if (coach.isLocomotive) locoColor else primaryColor)
              addNumberProperty("height", height.coerceAtLeast(18.0))
              addNumberProperty("base", 2.0)
            },
          )
        }

        if (isNight && coaches.isNotEmpty()) {
          val head = coaches.first().center
          val cone = TrackInterpolator.buildHeadlightConePolygon(
            head = head,
            bearingDeg = train.bearingDegrees,
            coneLengthMeters = 1150.0 * scaleFactor,
            coneHalfWidthMeters = 240.0 * scaleFactor,
          ).map { Point.fromLngLat(it.longitude, it.latitude) }
          headlightFeatures.add(
            Feature.fromGeometry(Polygon.fromLngLats(listOf(cone))),
          )
        }
      }

      markerFeatures.add(
        Feature.fromGeometry(Point.fromLngLat(train.longitude, train.latitude)).apply {
          addStringProperty("trainNumber", train.trainNumber)
          addStringProperty("label", "${train.trainNumber} · ${train.speedKmh} km/h")
          addStringProperty("badgeColor", statusColorHex(train.delayMinutes, isSelected))
        },
      )
    }

    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAINS_3D)
      ?.setGeoJson(FeatureCollection.fromFeatures(coachFeatures))
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_HEADLIGHTS)
      ?.setGeoJson(FeatureCollection.fromFeatures(headlightFeatures))
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAIN_MARKERS)
      ?.setGeoJson(FeatureCollection.fromFeatures(markerFeatures))
  }

  private fun rakeColorHex(rakeType: RakeType, selected: Boolean): String {
    if (selected) return "#F59E0B"
    return when (rakeType) {
      RakeType.VANDE_BHARAT -> "#E0F2FE"
      RakeType.RAJDHANI_LHB -> "#DC2626"
      RakeType.SHATABDI_LHB -> "#2563EB"
      RakeType.EXPRESS_LHB -> "#B91C1C"
      RakeType.EXPRESS_ICF -> "#1D4ED8"
      RakeType.FREIGHT -> "#64748B"
    }
  }

  private fun locoColorHex(rakeType: RakeType, selected: Boolean): String {
    if (selected) return "#FFFFFF"
    return when (rakeType) {
      RakeType.VANDE_BHARAT -> "#0284C7"
      RakeType.RAJDHANI_LHB -> "#F8FAFC"
      RakeType.SHATABDI_LHB -> "#0EA5E9"
      RakeType.EXPRESS_LHB -> "#F59E0B"
      RakeType.EXPRESS_ICF -> "#93C5FD"
      RakeType.FREIGHT -> "#1E293B"
    }
  }

  private fun statusColorHex(delayMinutes: Int, selected: Boolean): String {
    if (selected) return "#F59E0B"
    return when {
      delayMinutes <= 4 -> "#10B981"
      delayMinutes <= 30 -> "#F59E0B"
      else -> "#EF4444"
    }
  }
}
