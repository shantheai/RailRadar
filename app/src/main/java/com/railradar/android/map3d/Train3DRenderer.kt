package com.railradar.android.map3d

import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.geo.TrackInterpolator
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.TrainExceptionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.pow

data class PreparedFrameGeoJson(
  val shadowCollection: FeatureCollection,
  val underframeCollection: FeatureCollection,
  val bodyCollection: FeatureCollection,
  val windowCollection: FeatureCollection,
  val roofCollection: FeatureCollection,
  val headlightCollection: FeatureCollection,
  val headlightLedCollection: FeatureCollection,
  val markerCollection: FeatureCollection,
  val nationalCollection: FeatureCollection,
  val nationalArrowsCollection: FeatureCollection,
  val rerouteCollection: FeatureCollection,
)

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

  suspend fun buildFrameGeoJson(
    trains: List<LiveTrainTelemetry>,
    selectedTrainNumber: String?,
    zoomLevel: Double,
    isNight: Boolean,
  ): PreparedFrameGeoJson = withContext(Dispatchers.Default) {
    val shadowFeatures = ArrayList<Feature>(trains.size * 7)
    val underframeFeatures = ArrayList<Feature>(trains.size * 7)
    val bodyFeatures = ArrayList<Feature>(trains.size * 7)
    val windowFeatures = ArrayList<Feature>(trains.size * 7)
    val roofFeatures = ArrayList<Feature>(trains.size * 7)
    val headlightFeatures = ArrayList<Feature>(trains.size)
    val headlightLedFeatures = ArrayList<Feature>(trains.size * 2)
    val markerFeatures = ArrayList<Feature>(trains.size)
    val nationalFeatures = ArrayList<Feature>(trains.size)
    val nationalArrows = ArrayList<Feature>(trains.size)
    val rerouteFeatures = ArrayList<Feature>()

    // Smooth readability interpolation: Corridor 8.0-12.4 scales sprites nicely on screen;
    // Close-up 3D >= 12.5 clamps near real 23.54m x 3.24m x 4.03m Indian Railways dimensions.
    val readabilityScale = when {
      zoomLevel >= 14.5 -> 1.0
      zoomLevel >= 12.5 -> {
        val t = ((14.5 - zoomLevel) / 2.0).coerceIn(0.0, 1.0)
        1.0 + 1.2 * t
      }
      zoomLevel >= 8.0 -> {
        val t = ((12.5 - zoomLevel) / 4.5).coerceIn(0.0, 1.0)
        2.2 * 2.0.pow(t * 2.4)
      }
      else -> 1.0
    }

    val heightBoost = if (zoomLevel >= 14.5) 1.0 else (1.0 + ((14.5 - zoomLevel).coerceIn(0.0, 2.0) * 0.45))

    trains.forEach { train ->
      val isSelected = train.trainNumber == selectedTrainNumber
      val primaryColor = rakeColorHex(train.rakeType, isSelected)
      val locoColor = locoColorHex(train.rakeType, isSelected)
      val roofColor = roofColorHex(train.rakeType, isSelected)
      val badgeColor = statusColorHex(train.delayMinutes, train.exceptionType, isSelected)

      if (train.reroutePolyline.size >= 2) {
        val lineCoords = train.reroutePolyline.map { Point.fromLngLat(it.longitude, it.latitude) }
        rerouteFeatures.add(
          Feature.fromGeometry(LineString.fromLngLats(lineCoords)).apply {
            addStringProperty("trainNumber", train.trainNumber)
          },
        )
      }

      if (zoomLevel < 8.0) {
        nationalFeatures.add(
          Feature.fromGeometry(Point.fromLngLat(train.longitude, train.latitude)).apply {
            addStringProperty("trainNumber", train.trainNumber)
            addStringProperty("badgeColor", badgeColor)
          },
        )
        val arrowRing = buildNationalChevronPolygon(
          center = GeoPoint(train.latitude, train.longitude),
          bearingDeg = train.bearingDegrees.toDouble(),
          zoomLevel = zoomLevel,
        ).map { Point.fromLngLat(it.longitude, it.latitude) }
        nationalArrows.add(
          Feature.fromGeometry(Polygon.fromLngLats(listOf(arrowRing))).apply {
            addStringProperty("trainNumber", train.trainNumber)
            addStringProperty("badgeColor", badgeColor)
          },
        )
      } else {
        val route = routeCache[train.trainNumber]
        if (route != null && train.exceptionType != TrainExceptionType.CANCELLED) {
          val coaches = TrackInterpolator.buildArticulatedRake(
            polyline = route.polyline,
            cumulativeMeters = route.cumulativeMeters,
            headProgressRatio = train.routeProgressRatio,
            coachCount = if (train.rakeType == RakeType.FREIGHT) 6 else 7,
            readabilityScale = if (zoomLevel >= 12.5) readabilityScale else readabilityScale.coerceIn(1.0, 2.2),
            aerodynamicNose = train.rakeType == RakeType.VANDE_BHARAT || train.rakeType == RakeType.SHATABDI_LHB,
          )

          val underframeTop = 1.1 * heightBoost
          val bodyBase = 1.1 * heightBoost
          val bodyTop = (if (train.rakeType == RakeType.FREIGHT) 2.6 else 2.3) * heightBoost
          val windowBase = bodyTop
          val windowTop = 3.3 * heightBoost
          val roofBase = windowTop
          val roofTop = 4.03 * heightBoost

          coaches.forEach { coach ->
            val hullColor = if (coach.isLocomotive) locoColor else primaryColor
            val shadowRing = coach.shadowCorners.map { Point.fromLngLat(it.longitude, it.latitude) }
            val bodyRing = coach.bodyCorners.map { Point.fromLngLat(it.longitude, it.latitude) }
            val windowRing = coach.windowBandCorners.map { Point.fromLngLat(it.longitude, it.latitude) }
            val roofRing = coach.roofAcCorners.map { Point.fromLngLat(it.longitude, it.latitude) }

            shadowFeatures.add(Feature.fromGeometry(Polygon.fromLngLats(listOf(shadowRing))))
            underframeFeatures.add(
              Feature.fromGeometry(Polygon.fromLngLats(listOf(bodyRing))).apply {
                addStringProperty("trainNumber", train.trainNumber)
                addNumberProperty("underframeTop", underframeTop)
              },
            )
            bodyFeatures.add(
              Feature.fromGeometry(Polygon.fromLngLats(listOf(bodyRing))).apply {
                addStringProperty("trainNumber", train.trainNumber)
                addStringProperty("color", hullColor)
                addNumberProperty("bodyBase", bodyBase)
                addNumberProperty("bodyTop", if (coach.isLocomotive) bodyTop + 0.12 * heightBoost else bodyTop)
              },
            )
            windowFeatures.add(
              Feature.fromGeometry(Polygon.fromLngLats(listOf(windowRing))).apply {
                addStringProperty("trainNumber", train.trainNumber)
                addNumberProperty("windowBase", windowBase)
                addNumberProperty("windowTop", windowTop)
              },
            )
            roofFeatures.add(
              Feature.fromGeometry(Polygon.fromLngLats(listOf(roofRing))).apply {
                addStringProperty("trainNumber", train.trainNumber)
                addStringProperty("roofColor", if (coach.isLocomotive) "#CBD5E1" else roofColor)
                addNumberProperty("roofBase", roofBase)
                addNumberProperty("roofTop", if (coach.isLocomotive) roofTop + 0.25 * heightBoost else roofTop)
              },
            )
          }

          if (isNight && coaches.isNotEmpty()) {
            val head = coaches.first().center
            val beam = TrackInterpolator.buildGroundHeadlightBeam(
              head = head,
              bearingDeg = train.bearingDegrees,
              beamLengthMeters = 62.0 * readabilityScale.coerceAtMost(2.2),
              beamHalfWidthMeters = 7.2 * readabilityScale.coerceAtMost(2.2),
            ).map { Point.fromLngLat(it.longitude, it.latitude) }
            headlightFeatures.add(Feature.fromGeometry(Polygon.fromLngLats(listOf(beam))))

            val noseTip = Haversine.destinationPoint(
              head.latitude,
              head.longitude,
              train.bearingDegrees.toDouble(),
              12.0 * readabilityScale.coerceAtMost(2.2),
            )
            val leftLed = Haversine.destinationPoint(noseTip.latitude, noseTip.longitude, train.bearingDegrees - 90.0, 0.9)
            val rightLed = Haversine.destinationPoint(noseTip.latitude, noseTip.longitude, train.bearingDegrees + 90.0, 0.9)
            headlightLedFeatures.add(Feature.fromGeometry(Point.fromLngLat(leftLed.longitude, leftLed.latitude)))
            headlightLedFeatures.add(Feature.fromGeometry(Point.fromLngLat(rightLed.longitude, rightLed.latitude)))
          }
        }
      }

      markerFeatures.add(
        Feature.fromGeometry(Point.fromLngLat(train.longitude, train.latitude)).apply {
          addStringProperty("trainNumber", train.trainNumber)
          addStringProperty("label", "${train.trainNumber} · ${train.speedKmh} km/h")
          addStringProperty("badgeColor", badgeColor)
        },
      )
    }

    PreparedFrameGeoJson(
      shadowCollection = FeatureCollection.fromFeatures(shadowFeatures),
      underframeCollection = FeatureCollection.fromFeatures(underframeFeatures),
      bodyCollection = FeatureCollection.fromFeatures(bodyFeatures),
      windowCollection = FeatureCollection.fromFeatures(windowFeatures),
      roofCollection = FeatureCollection.fromFeatures(roofFeatures),
      headlightCollection = FeatureCollection.fromFeatures(headlightFeatures),
      headlightLedCollection = FeatureCollection.fromFeatures(headlightLedFeatures),
      markerCollection = FeatureCollection.fromFeatures(markerFeatures),
      nationalCollection = FeatureCollection.fromFeatures(nationalFeatures),
      nationalArrowsCollection = FeatureCollection.fromFeatures(nationalArrows),
      rerouteCollection = FeatureCollection.fromFeatures(rerouteFeatures),
    )
  }

  fun applyPreparedFrame(style: Style, frame: PreparedFrameGeoJson) {
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAINS_SHADOW)?.setGeoJson(frame.shadowCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAINS_UNDERFRAME)?.setGeoJson(frame.underframeCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAINS_BODY)?.setGeoJson(frame.bodyCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAINS_WINDOW)?.setGeoJson(frame.windowCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAINS_ROOF)?.setGeoJson(frame.roofCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_HEADLIGHTS)?.setGeoJson(frame.headlightCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_HEADLIGHT_LEDS)?.setGeoJson(frame.headlightLedCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAIN_MARKERS)?.setGeoJson(frame.markerCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAIN_NATIONAL)?.setGeoJson(frame.nationalCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_NATIONAL_ARROWS)?.setGeoJson(frame.nationalArrowsCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_REROUTES)?.setGeoJson(frame.rerouteCollection)
  }

  private fun buildNationalChevronPolygon(
    center: GeoPoint,
    bearingDeg: Double,
    zoomLevel: Double,
  ): List<GeoPoint> {
    val spanMeters = (11_500.0 / 2.0.pow((zoomLevel - 4.0).coerceIn(0.0, 4.0))).coerceIn(850.0, 14_000.0)
    val tip = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg, spanMeters * 1.35)
    val leftWing = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg - 135.0, spanMeters * 0.85)
    val tailNotch = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg + 180.0, spanMeters * 0.35)
    val rightWing = Haversine.destinationPoint(center.latitude, center.longitude, bearingDeg + 135.0, spanMeters * 0.85)
    return listOf(tip, rightWing, tailNotch, leftWing, tip)
  }

  private fun rakeColorHex(rakeType: RakeType, selected: Boolean): String {
    if (selected) return "#F59E0B"
    return when (rakeType) {
      RakeType.VANDE_BHARAT -> "#E2E8F0"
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
      RakeType.EXPRESS_LHB -> "#D97706"
      RakeType.EXPRESS_ICF -> "#93C5FD"
      RakeType.FREIGHT -> "#334155"
    }
  }

  private fun roofColorHex(rakeType: RakeType, selected: Boolean): String {
    if (selected) return "#FEF3C7"
    return when (rakeType) {
      RakeType.VANDE_BHARAT -> "#F8FAFC"
      RakeType.RAJDHANI_LHB -> "#94A3B8"
      RakeType.SHATABDI_LHB -> "#CBD5E1"
      RakeType.EXPRESS_LHB -> "#94A3B8"
      RakeType.EXPRESS_ICF -> "#94A3B8"
      RakeType.FREIGHT -> "#475569"
    }
  }

  private fun statusColorHex(delayMinutes: Int, exception: TrainExceptionType, selected: Boolean): String {
    if (selected) return "#F59E0B"
    if (exception.isSevere) return "#B91C1C"
    if (exception != TrainExceptionType.NONE) return "#D97706"
    return when {
      delayMinutes <= 4 -> "#10B981"
      delayMinutes <= 30 -> "#D97706"
      else -> "#EF4444"
    }
  }
}
