package com.railradar.android.map3d

import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.StationInfo
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.HillshadeLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterDemSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

data class CorridorTrackLine(
  val corridorId: String,
  val electrification: String,
  val points: List<GeoPoint>,
)

object RailStyleBuilder {
  const val OPENFREEMAP_DAY_STYLE = "https://tiles.openfreemap.org/styles/liberty"
  const val OPENFREEMAP_NIGHT_STYLE = "https://tiles.openfreemap.org/styles/dark"
  private const val AWS_TERRARIUM_DEM_URL =
    "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"

  const val SOURCE_TERRAIN_DEM = "railradar-terrain-dem-src"
  const val SOURCE_CORRIDORS = "railradar-corridors-src"
  const val SOURCE_REROUTES = "railradar-reroutes-src"
  const val SOURCE_STATIONS = "railradar-stations-src"
  const val SOURCE_HEADLIGHTS = "railradar-headlights-src"
  const val SOURCE_HEADLIGHT_LEDS = "railradar-headlight-leds-src"
  const val SOURCE_TRAINS_SHADOW = "railradar-trains-shadow-src"
  const val SOURCE_TRAINS_UNDERFRAME = "railradar-trains-underframe-src"
  const val SOURCE_TRAINS_BODY = "railradar-trains-body-src"
  const val SOURCE_TRAINS_WINDOW = "railradar-trains-window-src"
  const val SOURCE_TRAINS_ROOF = "railradar-trains-roof-src"
  const val SOURCE_TRAIN_MARKERS = "railradar-train-markers-src"
  const val SOURCE_TRAIN_NATIONAL = "railradar-train-national-src"
  const val SOURCE_NATIONAL_ARROWS = "railradar-national-arrows-src"

  const val LAYER_TERRAIN_HILLSHADE = "railradar-terrain-hillshade"
  const val LAYER_OSM_BUILDINGS_3D = "railradar-osm-buildings-3d"
  const val LAYER_CORRIDOR_CASING = "railradar-corridors-casing"
  const val LAYER_CORRIDOR_CORE = "railradar-corridors-core"
  const val LAYER_REROUTES_LINE = "railradar-reroutes-line"
  const val LAYER_STATIONS_CIRCLE = "railradar-stations-circle"
  const val LAYER_STATIONS_LABEL = "railradar-stations-label"
  const val LAYER_HEADLIGHTS = "railradar-headlights-ground"
  const val LAYER_HEADLIGHT_LEDS = "railradar-headlight-leds"
  const val LAYER_TRAINS_SHADOW = "railradar-trains-shadow"
  const val LAYER_TRAINS_CORRIDOR_BODY = "railradar-trains-corridor-body"
  const val LAYER_TRAINS_CORRIDOR_WINDOW = "railradar-trains-corridor-window"
  const val LAYER_TRAINS_CORRIDOR_ROOF = "railradar-trains-corridor-roof"
  const val LAYER_TRAINS_3D_UNDERFRAME = "railradar-trains-3d-underframe"
  const val LAYER_TRAINS_3D_BODY = "railradar-trains-3d-body"
  const val LAYER_TRAINS_3D_WINDOW = "railradar-trains-3d-window"
  const val LAYER_TRAINS_3D_ROOF = "railradar-trains-3d-roof"
  const val LAYER_TRAIN_HIT_CIRCLE = "railradar-train-hit-circle"
  const val LAYER_TRAIN_LABEL = "railradar-train-label"
  const val LAYER_NATIONAL_CLUSTERS = "railradar-national-clusters"
  const val LAYER_NATIONAL_CLUSTER_COUNT = "railradar-national-cluster-count"
  const val LAYER_NATIONAL_TRAINS = "railradar-national-trains"
  const val LAYER_NATIONAL_ARROWS = "railradar-national-arrows"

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
    showRegionalNames: Boolean = true,
    includeTextLabels: Boolean = true,
    isOnline: Boolean = true,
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
        val labelText = if (showRegionalNames && st.regionalName.isNotBlank()) {
          "${st.code} · ${st.regionalName}"
        } else {
          st.code
        }
        Feature.fromGeometry(Point.fromLngLat(st.longitude, st.latitude)).apply {
          addStringProperty("code", st.code)
          addStringProperty("name", st.name)
          addStringProperty("label", labelText)
          addBooleanProperty("major", st.isMajorJunction)
        }
      },
    )

    if (isOnline && style.getSource(SOURCE_TERRAIN_DEM) == null) {
      runCatching {
        val demTileSet = TileSet("2.2.0", AWS_TERRARIUM_DEM_URL).apply {
          encoding = "terrarium"
          minZoom = 3f
          maxZoom = 15f
        }
        val demSource = RasterDemSource(SOURCE_TERRAIN_DEM, demTileSet, 256)
        style.addSource(demSource)
      }
    }

    upsertGeoJsonSource(style, SOURCE_CORRIDORS, corridorCollection)
    upsertGeoJsonSource(style, SOURCE_REROUTES, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_STATIONS, stationCollection)
    upsertGeoJsonSource(style, SOURCE_HEADLIGHTS, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_HEADLIGHT_LEDS, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_TRAINS_SHADOW, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_TRAINS_UNDERFRAME, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_TRAINS_BODY, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_TRAINS_WINDOW, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_TRAINS_ROOF, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_TRAIN_MARKERS, FeatureCollection.fromFeatures(emptyArray()))
    upsertGeoJsonSource(style, SOURCE_NATIONAL_ARROWS, FeatureCollection.fromFeatures(emptyArray()))

    if (style.getSource(SOURCE_TRAIN_NATIONAL) == null) {
      style.addSource(
        GeoJsonSource(
          SOURCE_TRAIN_NATIONAL,
          FeatureCollection.fromFeatures(emptyArray()),
          GeoJsonOptions()
            .withCluster(true)
            .withClusterRadius(28)
            .withClusterMaxZoom(7),
        ),
      )
    }

    if (isOnline && style.getSource(SOURCE_TERRAIN_DEM) != null && style.getLayer(LAYER_TERRAIN_HILLSHADE) == null) {
      style.addLayer(
        HillshadeLayer(LAYER_TERRAIN_HILLSHADE, SOURCE_TERRAIN_DEM).withProperties(
          PropertyFactory.hillshadeExaggeration(0.55f),
          PropertyFactory.hillshadeShadowColor(arrayOf(if (isNight) "#020617" else "#475569")),
          PropertyFactory.hillshadeHighlightColor(arrayOf(if (isNight) "#334155" else "#F8FAFC")),
          PropertyFactory.hillshadeAccentColor(if (isNight) "#1E293B" else "#94A3B8"),
        ).apply {
          minZoom = 6.5f
        },
      )
    }

    if (isOnline && style.getSource("openmaptiles") != null && style.getLayer(LAYER_OSM_BUILDINGS_3D) == null) {
      style.addLayer(
        FillExtrusionLayer(LAYER_OSM_BUILDINGS_3D, "openmaptiles").apply {
          sourceLayer = "building"
          minZoom = 14.0f
          setProperties(
            PropertyFactory.fillExtrusionColor(if (isNight) "#1E293B" else "#E2E8F0"),
            PropertyFactory.fillExtrusionHeight(
              Expression.coalesce(Expression.get("render_height"), Expression.literal(12.0)),
            ),
            PropertyFactory.fillExtrusionBase(
              Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0.0)),
            ),
            PropertyFactory.fillExtrusionOpacity(0.55f),
          )
        },
      )
    }

    if (style.getLayer(LAYER_CORRIDOR_CASING) == null) {
      style.addLayer(
        LineLayer(LAYER_CORRIDOR_CASING, SOURCE_CORRIDORS).withProperties(
          PropertyFactory.lineColor(if (isNight) "#0F172A" else "#CBD5E1"),
          PropertyFactory.lineWidth(4.8f),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
          PropertyFactory.lineOpacity(0.82f),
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
          PropertyFactory.lineWidth(2.3f),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
          PropertyFactory.lineOpacity(0.92f),
        ),
      )
    }

    if (style.getLayer(LAYER_REROUTES_LINE) == null) {
      style.addLayer(
        LineLayer(LAYER_REROUTES_LINE, SOURCE_REROUTES).withProperties(
          PropertyFactory.lineColor("#D97706"),
          PropertyFactory.lineWidth(3.2f),
          PropertyFactory.lineDasharray(arrayOf(2.5f, 1.8f)),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineOpacity(0.95f),
        ),
      )
    }

    if (style.getLayer(LAYER_STATIONS_CIRCLE) == null) {
      style.addLayer(
        CircleLayer(LAYER_STATIONS_CIRCLE, SOURCE_STATIONS).withProperties(
          PropertyFactory.circleColor(if (isNight) "#0F172A" else "#FFFFFF"),
          PropertyFactory.circleStrokeColor(if (isNight) "#F59E0B" else "#C2410C"),
          PropertyFactory.circleStrokeWidth(1.8f),
          PropertyFactory.circleRadius(
            Expression.switchCase(
              Expression.get("major"), Expression.literal(5.0f),
              Expression.literal(3.4f),
            ),
          ),
        ),
      )
    }

    if (includeTextLabels && style.getLayer(LAYER_STATIONS_LABEL) == null) {
      style.addLayer(
        SymbolLayer(LAYER_STATIONS_LABEL, SOURCE_STATIONS).withProperties(
          PropertyFactory.textField(Expression.get("label")),
          PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
          PropertyFactory.textSize(10.5f),
          PropertyFactory.textOffset(arrayOf(0f, 1.35f)),
          PropertyFactory.textColor(if (isNight) "#F1F5F9" else "#0F172A"),
          PropertyFactory.textHaloColor(if (isNight) "#090E1A" else "#F8FAFC"),
          PropertyFactory.textHaloWidth(1.4f),
          PropertyFactory.textAllowOverlap(false),
        ).apply {
          minZoom = 5.5f
        },
      )
    }

    // Ground-projected night headlight glow + dual LED dots (never extruded 24m)
    if (style.getLayer(LAYER_HEADLIGHTS) == null) {
      style.addLayer(
        FillLayer(LAYER_HEADLIGHTS, SOURCE_HEADLIGHTS).withProperties(
          PropertyFactory.fillColor("#FDE68A"),
          PropertyFactory.fillOpacity(if (isNight) 0.26f else 0.0f),
        ).apply {
          minZoom = 8.0f
        },
      )
    }

    if (style.getLayer(LAYER_HEADLIGHT_LEDS) == null) {
      style.addLayer(
        CircleLayer(LAYER_HEADLIGHT_LEDS, SOURCE_HEADLIGHT_LEDS).withProperties(
          PropertyFactory.circleColor("#FEF08A"),
          PropertyFactory.circleRadius(2.6f),
          PropertyFactory.circleBlur(0.45f),
          PropertyFactory.circleOpacity(if (isNight) 0.92f else 0.0f),
        ).apply {
          minZoom = 12.0f
        },
      )
    }

    // LOD Tier 1 (< 8.0): National Radar directional icons + clustered bubbles
    if (style.getLayer(LAYER_NATIONAL_CLUSTERS) == null) {
      style.addLayer(
        CircleLayer(LAYER_NATIONAL_CLUSTERS, SOURCE_TRAIN_NATIONAL).apply {
          maxZoom = 8.0f
          setFilter(Expression.has("point_count"))
          setProperties(
            PropertyFactory.circleColor(if (isNight) "#F59E0B" else "#C2410C"),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(1.8f),
            PropertyFactory.circleRadius(13.0f),
            PropertyFactory.circleOpacity(0.90f),
          )
        },
      )
    }

    if (includeTextLabels && style.getLayer(LAYER_NATIONAL_CLUSTER_COUNT) == null) {
      style.addLayer(
        SymbolLayer(LAYER_NATIONAL_CLUSTER_COUNT, SOURCE_TRAIN_NATIONAL).apply {
          maxZoom = 8.0f
          setFilter(Expression.has("point_count"))
          setProperties(
            PropertyFactory.textField(Expression.toString(Expression.get("point_count"))),
            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
            PropertyFactory.textSize(11.0f),
            PropertyFactory.textColor("#FFFFFF"),
            PropertyFactory.textAllowOverlap(true),
          )
        },
      )
    }

    if (style.getLayer(LAYER_NATIONAL_TRAINS) == null) {
      style.addLayer(
        CircleLayer(LAYER_NATIONAL_TRAINS, SOURCE_TRAIN_NATIONAL).apply {
          maxZoom = 8.0f
          setFilter(Expression.not(Expression.has("point_count")))
          setProperties(
            PropertyFactory.circleColor(Expression.get("badgeColor")),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(1.6f),
            PropertyFactory.circleRadius(6.0f),
            PropertyFactory.circleOpacity(0.94f),
          )
        },
      )
    }

    if (style.getLayer(LAYER_NATIONAL_ARROWS) == null) {
      style.addLayer(
        FillLayer(LAYER_NATIONAL_ARROWS, SOURCE_NATIONAL_ARROWS).apply {
          maxZoom = 8.0f
          setProperties(
            PropertyFactory.fillColor(Expression.get("badgeColor")),
            PropertyFactory.fillOutlineColor("#FFFFFF"),
            PropertyFactory.fillOpacity(0.94f),
          )
        },
      )
    }

    // Contact shadow beneath coaches for Corridor (8.0-12.4) & 3D Close-up (>= 12.5)
    if (style.getLayer(LAYER_TRAINS_SHADOW) == null) {
      style.addLayer(
        FillLayer(LAYER_TRAINS_SHADOW, SOURCE_TRAINS_SHADOW).apply {
          minZoom = 8.0f
          setProperties(
            PropertyFactory.fillColor("#090E1A"),
            PropertyFactory.fillOpacity(0.38f),
          )
        },
      )
    }

    // LOD Tier 2 (8.0 - 12.4): Top-down articulated vector corridor sprites (flat layered polygons)
    if (style.getLayer(LAYER_TRAINS_CORRIDOR_BODY) == null) {
      style.addLayer(
        FillLayer(LAYER_TRAINS_CORRIDOR_BODY, SOURCE_TRAINS_BODY).apply {
          minZoom = 8.0f
          maxZoom = 12.5f
          setProperties(
            PropertyFactory.fillColor(Expression.get("color")),
            PropertyFactory.fillOutlineColor("#0F172A"),
            PropertyFactory.fillOpacity(0.96f),
          )
        },
      )
    }

    if (style.getLayer(LAYER_TRAINS_CORRIDOR_WINDOW) == null) {
      style.addLayer(
        FillLayer(LAYER_TRAINS_CORRIDOR_WINDOW, SOURCE_TRAINS_WINDOW).apply {
          minZoom = 8.0f
          maxZoom = 12.5f
          setProperties(
            PropertyFactory.fillColor("#0F172A"),
            PropertyFactory.fillOpacity(0.88f),
          )
        },
      )
    }

    if (style.getLayer(LAYER_TRAINS_CORRIDOR_ROOF) == null) {
      style.addLayer(
        FillLayer(LAYER_TRAINS_CORRIDOR_ROOF, SOURCE_TRAINS_ROOF).apply {
          minZoom = 8.0f
          maxZoom = 12.5f
          setProperties(
            PropertyFactory.fillColor(Expression.get("roofColor")),
            PropertyFactory.fillOpacity(0.92f),
          )
        },
      )
    }

    // LOD Tier 3 (>= 12.5): 4-Layer Stacked 3D Rolling Stock Extrusions at real 23.54m x 3.24m x 4.03m scale
    if (style.getLayer(LAYER_TRAINS_3D_UNDERFRAME) == null) {
      style.addLayer(
        FillExtrusionLayer(LAYER_TRAINS_3D_UNDERFRAME, SOURCE_TRAINS_UNDERFRAME).apply {
          minZoom = 12.5f
          setProperties(
            PropertyFactory.fillExtrusionColor("#1E293B"),
            PropertyFactory.fillExtrusionBase(0.05f),
            PropertyFactory.fillExtrusionHeight(Expression.get("underframeTop")),
            PropertyFactory.fillExtrusionOpacity(0.98f),
          )
        },
      )
    }

    if (style.getLayer(LAYER_TRAINS_3D_BODY) == null) {
      style.addLayer(
        FillExtrusionLayer(LAYER_TRAINS_3D_BODY, SOURCE_TRAINS_BODY).apply {
          minZoom = 12.5f
          setProperties(
            PropertyFactory.fillExtrusionColor(Expression.get("color")),
            PropertyFactory.fillExtrusionBase(Expression.get("bodyBase")),
            PropertyFactory.fillExtrusionHeight(Expression.get("bodyTop")),
            PropertyFactory.fillExtrusionOpacity(0.98f),
          )
        },
      )
    }

    if (style.getLayer(LAYER_TRAINS_3D_WINDOW) == null) {
      style.addLayer(
        FillExtrusionLayer(LAYER_TRAINS_3D_WINDOW, SOURCE_TRAINS_WINDOW).apply {
          minZoom = 12.5f
          setProperties(
            PropertyFactory.fillExtrusionColor("#0F172A"),
            PropertyFactory.fillExtrusionBase(Expression.get("windowBase")),
            PropertyFactory.fillExtrusionHeight(Expression.get("windowTop")),
            PropertyFactory.fillExtrusionOpacity(0.96f),
          )
        },
      )
    }

    if (style.getLayer(LAYER_TRAINS_3D_ROOF) == null) {
      style.addLayer(
        FillExtrusionLayer(LAYER_TRAINS_3D_ROOF, SOURCE_TRAINS_ROOF).apply {
          minZoom = 12.5f
          setProperties(
            PropertyFactory.fillExtrusionColor(Expression.get("roofColor")),
            PropertyFactory.fillExtrusionBase(Expression.get("roofBase")),
            PropertyFactory.fillExtrusionHeight(Expression.get("roofTop")),
            PropertyFactory.fillExtrusionOpacity(0.98f),
          )
        },
      )
    }

    if (style.getLayer(LAYER_TRAIN_HIT_CIRCLE) == null) {
      style.addLayer(
        CircleLayer(LAYER_TRAIN_HIT_CIRCLE, SOURCE_TRAIN_MARKERS).apply {
          minZoom = 8.0f
          setProperties(
            PropertyFactory.circleColor(Expression.get("badgeColor")),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(1.5f),
            PropertyFactory.circleRadius(5.5f),
            PropertyFactory.circleOpacity(0.90f),
          )
        },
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
          PropertyFactory.textAllowOverlap(false),
        ).apply {
          minZoom = 6.0f
        },
      )
    }
  }

  fun updateAtmosphereLighting(style: Style, isNight: Boolean) {
    style.getLayerAs<FillLayer>(LAYER_HEADLIGHTS)?.setProperties(
      PropertyFactory.fillOpacity(if (isNight) 0.26f else 0.0f),
    )
    style.getLayerAs<CircleLayer>(LAYER_HEADLIGHT_LEDS)?.setProperties(
      PropertyFactory.circleOpacity(if (isNight) 0.92f else 0.0f),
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
