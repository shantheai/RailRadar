package com.example.map3d

import com.example.core.geo.Haversine
import com.example.domain.model.GeoPoint
import com.example.domain.model.StationInfo
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

data class CorridorTrackLine(
  val corridorId: String,
  val electrification: String,
  val points: List<GeoPoint>,
)

object RailStyleBuilder {
  const val OPENFREEMAP_DAY_STYLE = "https://tiles.openfreemap.org/styles/liberty"
  const val OPENFREEMAP_NIGHT_STYLE = "https://tiles.openfreemap.org/styles/dark"

  const val SOURCE_CORRIDORS = "railradar-corridors-src"
  const val SOURCE_JUNCTIONS_3D = "railradar-junctions-3d-src"
  const val SOURCE_STATIONS = "railradar-stations-src"
  const val SOURCE_HEADLIGHTS = "railradar-headlights-src"
  const val SOURCE_TRAINS_3D = "railradar-trains-3d-src"
  const val SOURCE_TRAIN_MARKERS = "railradar-train-markers-src"

  const val LAYER_CORRIDOR_CASING = "railradar-corridors-casing"
  const val LAYER_CORRIDOR_CORE = "railradar-corridors-core"
  const val LAYER_JUNCTIONS_3D = "railradar-junctions-3d"
  const val LAYER_STATIONS_CIRCLE = "railradar-stations-circle"
  const val LAYER_STATIONS_LABEL = "railradar-stations-label"
  const val LAYER_HEADLIGHTS = "railradar-headlights"
  const val LAYER_TRAINS_3D = "railradar-trains-3d"
  const val LAYER_TRAIN_HIT_CIRCLE = "railradar-train-hit-circle"
  const val LAYER_TRAIN_LABEL = "railradar-train-label"

  fun styleBuilder(isNight: Boolean, isOnline: Boolean): Style.Builder {
    return if (isOnline) {
      val url = if (isNight) OPENFREEMAP_NIGHT_STYLE else OPENFREEMAP_DAY_STYLE
      Style.Builder().fromUri(url)
    } else {
      offlineFallbackStyleBuilder(isNight)
    }
  }

  fun offlineFallbackStyleBuilder(isNight: Boolean): Style.Builder {
    val bg = if (isNight) "#090E1A" else "#F8FAFC"
    val gridColor = if (isNight) "#162238" else "#E2E8F0"
    val outlineFeatures = buildIndiaSubcontinentGridFeatures()
    val json = """
      {
        "version": 8,
        "name": "RailRadar Offline Atlas",
        "sources": {
          "india-grid": {
            "type": "geojson",
            "data": ${outlineFeatures.toJson()}
          }
        },
        "layers": [
          {
            "id": "background",
            "type": "background",
            "paint": { "background-color": "$bg" }
          },
          {
            "id": "india-graticule",
            "type": "line",
            "source": "india-grid",
            "paint": {
              "line-color": "$gridColor",
              "line-width": 1.0,
              "line-opacity": 0.65
            }
          }
        ]
      }
    """.trimIndent()
    return Style.Builder().fromJson(json)
  }

  fun attachRailOverlays(
    style: Style,
    isNight: Boolean,
    corridors: List<CorridorTrackLine>,
    stations: List<StationInfo>,
    includeTextLabels: Boolean = true,
  ) {
    val corridorCollection = FeatureCollection.fromFeatures(
      corridors.mapNotNull { line ->
        if (line.points.size < 2) return@mapNotNull null
        val coords = line.points.map { Point.fromLngLat(it.longitude, it.latitude) }
        Feature.fromGeometry(LineString.fromLngLats(coords)).apply {
          addStringProperty("corridorId", line.corridorId)
          addStringProperty("electrification", line.electrification)
        }
      },
    )

    val stationCollection = FeatureCollection.fromFeatures(
      stations.map { st ->
        Feature.fromGeometry(Point.fromLngLat(st.longitude, st.latitude)).apply {
          addStringProperty("code", st.code)
          addStringProperty("name", st.name)
          addBooleanProperty("major", st.isMajorJunction)
        }
      },
    )

    val junctionBuildings = buildMajorJunctionExtrusions(stations.filter { it.isMajorJunction })

    upsertGeoJsonSource(style, SOURCE_CORRIDORS, corridorCollection)
    upsertGeoJsonSource(style, SOURCE_JUNCTIONS_3D, junctionBuildings)
    upsertGeoJsonSource(style, SOURCE_STATIONS, stationCollection)
    upsertGeoJsonSource(style, SOURCE_HEADLIGHTS, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_TRAINS_3D, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_TRAIN_MARKERS, FeatureCollection.fromFeatures(emptyArray()))

    if (style.getLayer(LAYER_CORRIDOR_CASING) == null) {
      style.addLayer(
        LineLayer(LAYER_CORRIDOR_CASING, SOURCE_CORRIDORS).withProperties(
          PropertyFactory.lineColor(if (isNight) "#0F172A" else "#CBD5E1"),
          PropertyFactory.lineWidth(5.0f),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
          PropertyFactory.lineOpacity(0.85f),
        ),
      )
    }

    if (style.getLayer(LAYER_CORRIDOR_CORE) == null) {
      style.addLayer(
        LineLayer(LAYER_CORRIDOR_CORE, SOURCE_CORRIDORS).withProperties(
          PropertyFactory.lineColor(
            Expression.match(
              Expression.get("electrification"),
              Expression.literal("AC_25KV"), Expression.color(if (isNight) 0xFFF59E0B.toInt() else 0xFFC2410C.toInt()),
              Expression.literal("KONKAN_ELECTRIFIED"), Expression.color(0xFF10B981.toInt()),
              Expression.literal("DIESEL_BG"), Expression.color(0xFF64748B.toInt()),
              Expression.literal("NARROW_GAUGE"), Expression.color(0xFF38BDF8.toInt()),
              Expression.color(0xFFF59E0B.toInt()),
            ),
          ),
          PropertyFactory.lineWidth(2.4f),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
          PropertyFactory.lineOpacity(0.92f),
        ),
      )
    }

    if (style.getLayer(LAYER_JUNCTIONS_3D) == null) {
      style.addLayer(
        FillExtrusionLayer(LAYER_JUNCTIONS_3D, SOURCE_JUNCTIONS_3D).withProperties(
          PropertyFactory.fillExtrusionColor(if (isNight) "#1E293B" else "#CBD5E1"),
          PropertyFactory.fillExtrusionHeight(Expression.get("height")),
          PropertyFactory.fillExtrusionBase(0f),
          PropertyFactory.fillExtrusionOpacity(0.75f),
        ),
      )
    }

    if (style.getLayer(LAYER_STATIONS_CIRCLE) == null) {
      style.addLayer(
        CircleLayer(LAYER_STATIONS_CIRCLE, SOURCE_STATIONS).withProperties(
          PropertyFactory.circleColor(if (isNight) "#0F172A" else "#FFFFFF"),
          PropertyFactory.circleStrokeColor(if (isNight) "#F59E0B" else "#C2410C"),
          PropertyFactory.circleStrokeWidth(2.0f),
          PropertyFactory.circleRadius(
            Expression.switchCase(
              Expression.get("major"), Expression.literal(5.5f),
              Expression.literal(3.8f),
            ),
          ),
        ),
      )
    }

    if (includeTextLabels && style.getLayer(LAYER_STATIONS_LABEL) == null) {
      style.addLayer(
        SymbolLayer(LAYER_STATIONS_LABEL, SOURCE_STATIONS).withProperties(
          PropertyFactory.textField(Expression.get("code")),
          PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
          PropertyFactory.textSize(10.5f),
          PropertyFactory.textOffset(arrayOf(0f, 1.3f)),
          PropertyFactory.textColor(if (isNight) "#F1F5F9" else "#0F172A"),
          PropertyFactory.textHaloColor(if (isNight) "#090E1A" else "#F8FAFC"),
          PropertyFactory.textHaloWidth(1.4f),
          PropertyFactory.textAllowOverlap(false),
        ),
      )
    }

    if (style.getLayer(LAYER_HEADLIGHTS) == null) {
      style.addLayer(
        FillExtrusionLayer(LAYER_HEADLIGHTS, SOURCE_HEADLIGHTS).withProperties(
          PropertyFactory.fillExtrusionColor("#FDE68A"),
          PropertyFactory.fillExtrusionHeight(24f),
          PropertyFactory.fillExtrusionBase(0f),
          PropertyFactory.fillExtrusionOpacity(if (isNight) 0.34f else 0.0f),
        ),
      )
    }

    if (style.getLayer(LAYER_TRAINS_3D) == null) {
      style.addLayer(
        FillExtrusionLayer(LAYER_TRAINS_3D, SOURCE_TRAINS_3D).withProperties(
          PropertyFactory.fillExtrusionColor(Expression.get("color")),
          PropertyFactory.fillExtrusionHeight(Expression.get("height")),
          PropertyFactory.fillExtrusionBase(Expression.get("base")),
          PropertyFactory.fillExtrusionOpacity(0.96f),
        ),
      )
    }

    if (style.getLayer(LAYER_TRAIN_HIT_CIRCLE) == null) {
      style.addLayer(
        CircleLayer(LAYER_TRAIN_HIT_CIRCLE, SOURCE_TRAIN_MARKERS).withProperties(
          PropertyFactory.circleColor(Expression.get("badgeColor")),
          PropertyFactory.circleStrokeColor("#FFFFFF"),
          PropertyFactory.circleStrokeWidth(1.6f),
          PropertyFactory.circleRadius(6.5f),
          PropertyFactory.circleOpacity(0.92f),
        ),
      )
    }

    if (includeTextLabels && style.getLayer(LAYER_TRAIN_LABEL) == null) {
      style.addLayer(
        SymbolLayer(LAYER_TRAIN_LABEL, SOURCE_TRAIN_MARKERS).withProperties(
          PropertyFactory.textField(Expression.get("label")),
          PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
          PropertyFactory.textSize(10.0f),
          PropertyFactory.textOffset(arrayOf(0f, -1.45f)),
          PropertyFactory.textColor(if (isNight) "#F8FAFC" else "#0F172A"),
          PropertyFactory.textHaloColor(if (isNight) "#090E1A" else "#FFFFFF"),
          PropertyFactory.textHaloWidth(1.6f),
          PropertyFactory.textAllowOverlap(true),
        ),
      )
    }
  }

  fun updateAtmosphereLighting(style: Style, isNight: Boolean) {
    style.getLayerAs<FillExtrusionLayer>(LAYER_HEADLIGHTS)?.setProperties(
      PropertyFactory.fillExtrusionOpacity(if (isNight) 0.36f else 0.0f),
    )
  }

  private fun upsertGeoJsonSource(style: Style, id: String, data: FeatureCollection) {
    val existing = style.getSourceAs<GeoJsonSource>(id)
    if (existing != null) {
      existing.setGeoJson(data)
    } else {
      style.addSource(GeoJsonSource(id, data))
    }
  }

  private fun buildMajorJunctionExtrusions(majors: List<StationInfo>): FeatureCollection {
    val features = majors.flatMap { station ->
      val offsets = listOf(
        0.004 to 0.004,
        -0.005 to 0.003,
        0.003 to -0.005,
      )
      offsets.mapIndexed { idx, (dLat, dLon) ->
        val cLat = station.latitude + dLat
        val cLon = station.longitude + dLon
        val span = 0.0018
        val ring = listOf(
          Point.fromLngLat(cLon - span, cLat - span),
          Point.fromLngLat(cLon + span, cLat - span),
          Point.fromLngLat(cLon + span, cLat + span),
          Point.fromLngLat(cLon - span, cLat + span),
          Point.fromLngLat(cLon - span, cLat - span),
        )
        Feature.fromGeometry(Polygon.fromLngLats(listOf(ring))).apply {
          addNumberProperty("height", 85.0 + idx * 45.0)
        }
      }
    }
    return FeatureCollection.fromFeatures(features)
  }

  private fun buildIndiaSubcontinentGridFeatures(): FeatureCollection {
    val lines = mutableListOf<Feature>()
    val latSteps = listOf(8.0, 12.0, 16.0, 20.0, 24.0, 28.0, 32.0, 36.0)
    latSteps.forEach { lat ->
      lines.add(
        Feature.fromGeometry(
          LineString.fromLngLats(listOf(Point.fromLngLat(68.0, lat), Point.fromLngLat(97.0, lat))),
        ),
      )
    }
    val lonSteps = listOf(68.0, 72.0, 76.0, 80.0, 84.0, 88.0, 92.0, 96.0)
    lonSteps.forEach { lon ->
      lines.add(
        Feature.fromGeometry(
          LineString.fromLngLats(listOf(Point.fromLngLat(lon, 7.0), Point.fromLngLat(lon, 36.5))),
        ),
      )
    }
    // Simplified India perimeter coastline polyline for immediate offline orientation
    val indiaCoast = listOf(
      GeoPoint(23.7, 68.7), GeoPoint(21.6, 69.6), GeoPoint(20.7, 70.9), GeoPoint(21.2, 72.8),
      GeoPoint(18.9, 72.8), GeoPoint(15.3, 73.9), GeoPoint(12.9, 74.8), GeoPoint(8.1, 77.5),
      GeoPoint(9.3, 79.3), GeoPoint(13.1, 80.3), GeoPoint(16.5, 81.9), GeoPoint(17.7, 83.3),
      GeoPoint(20.2, 86.5), GeoPoint(21.8, 88.1), GeoPoint(25.2, 89.8), GeoPoint(27.5, 95.3),
      GeoPoint(27.1, 88.3), GeoPoint(28.5, 81.0), GeoPoint(32.5, 76.5), GeoPoint(34.2, 74.8),
      GeoPoint(31.0, 74.5), GeoPoint(27.0, 70.0), GeoPoint(23.7, 68.7),
    ).map { Point.fromLngLat(it.longitude, it.latitude) }
    lines.add(Feature.fromGeometry(LineString.fromLngLats(indiaCoast)))
    return FeatureCollection.fromFeatures(lines)
  }
}
