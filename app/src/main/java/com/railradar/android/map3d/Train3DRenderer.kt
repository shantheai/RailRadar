package com.railradar.android.map3d

import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.TrainExceptionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

data class PreparedFrameGeoJson(
  val markerCollection: FeatureCollection,
  val rerouteCollection: FeatureCollection,
)

class Train3DRenderer {

  private val routeCache = HashMap<String, List<GeoPoint>>()

  fun registerRoutes(routes: Map<String, List<GeoPoint>>) {
    routes.forEach { (trainNo, polyline) ->
      if (polyline.size >= 2) {
        routeCache[trainNo] = polyline
      }
    }
  }

  suspend fun buildFrameGeoJson(
    trains: List<LiveTrainTelemetry>,
    selectedTrainNumber: String?,
  ): PreparedFrameGeoJson = withContext(Dispatchers.Default) {
    val markerFeatures = ArrayList<Feature>(trains.size)
    val rerouteFeatures = ArrayList<Feature>()

    trains.forEach { train ->
      val isSelected = train.trainNumber == selectedTrainNumber
      val iconId = RailStyleBuilder.iconIdFor(train.rakeType, isSelected)

      if (train.reroutePolyline.size >= 2) {
        val lineCoords = train.reroutePolyline.map { Point.fromLngLat(it.longitude, it.latitude) }
        rerouteFeatures.add(
          Feature.fromGeometry(LineString.fromLngLats(lineCoords)).apply {
            addStringProperty("trainNumber", train.trainNumber)
          },
        )
      }

      if (train.exceptionType != TrainExceptionType.CANCELLED) {
        markerFeatures.add(
          Feature.fromGeometry(Point.fromLngLat(train.longitude, train.latitude)).apply {
            addStringProperty("trainNumber", train.trainNumber)
            addStringProperty("label", "${train.trainNumber} · ${train.speedKmh} km/h")
            addStringProperty("iconId", iconId)
            addNumberProperty("bearing", train.bearingDegrees)
          },
        )
      }
    }

    PreparedFrameGeoJson(
      markerCollection = FeatureCollection.fromFeatures(markerFeatures),
      rerouteCollection = FeatureCollection.fromFeatures(rerouteFeatures),
    )
  }

  fun applyPreparedFrame(style: Style, frame: PreparedFrameGeoJson) {
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_TRAIN_MARKERS)?.setGeoJson(frame.markerCollection)
    style.getSourceAs<GeoJsonSource>(RailStyleBuilder.SOURCE_REROUTES)?.setGeoJson(frame.rerouteCollection)
  }
}
