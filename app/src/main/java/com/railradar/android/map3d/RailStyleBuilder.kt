package com.railradar.android.map3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.railradar.android.core.geo.IndiaRailGeography
import com.railradar.android.core.geo.RailGeoFeatureType
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.StationInfo
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.HillshadeLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterDemSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.android.style.sources.VectorSource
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
  const val SOURCE_INDIA_BORDER = "railradar-india-border-src"
  const val SOURCE_INDIA_CITIES = "railradar-india-cities-src"
  const val SOURCE_CORRIDORS = "railradar-corridors-src"
  const val SOURCE_REROUTES = "railradar-reroutes-src"
  const val SOURCE_STATIONS = "railradar-stations-src"
  const val SOURCE_GEO_CROSSINGS = "railradar-geo-crossings-src"
  const val SOURCE_TRAIN_MARKERS = "railradar-train-markers-src"

  const val LAYER_TERRAIN_HILLSHADE = "railradar-terrain-hillshade"
  const val LAYER_3D_BUILDINGS = "railradar-3d-buildings"
  const val LAYER_INDIA_BORDER_GLOW = "railradar-india-border-glow"
  const val LAYER_INDIA_BORDER_CORE = "railradar-india-border-core"
  const val LAYER_CORRIDOR_CASING = "railradar-corridors-casing"
  const val LAYER_CORRIDOR_CORE = "railradar-corridors-core"
  const val LAYER_REROUTES_LINE = "railradar-reroutes-line"
  const val LAYER_STATIONS_CIRCLE = "railradar-stations-circle"
  const val LAYER_STATIONS_LABEL = "railradar-stations-label"
  const val LAYER_GEO_CROSSINGS_SYMBOL = "railradar-geo-crossings-symbol"
  const val LAYER_GEO_CROSSINGS_LABEL = "railradar-geo-crossings-label"
  const val LAYER_INDIA_CITIES_LABEL = "railradar-india-cities-label"
  const val LAYER_TRAIN_SYMBOLS = "railradar-train-symbols"
  const val LAYER_TRAIN_LABEL = "railradar-train-label"

  const val ICON_VANDE_BHARAT = "train_icon_vande"
  const val ICON_RAJDHANI = "train_icon_rajdhani"
  const val ICON_EXPRESS = "train_icon_express"
  const val ICON_COASTAL = "train_icon_coastal"
  const val ICON_FREIGHT = "train_icon_freight"
  const val ICON_NOT_RUNNING = "train_icon_not_running"
  const val ICON_SELECTED = "train_icon_selected"
  const val ICON_RIVER_BRIDGE = "infra_river_bridge"
  const val ICON_ROAD_OVERBRIDGE = "infra_road_overbridge"
  const val ICON_GHAT_VIADUCT = "infra_ghat_viaduct"

  private data class MajorCitySeed(val name: String, val lat: Double, val lon: Double)

  private val MajorCities = listOf(
    MajorCitySeed("Srinagar", 34.0837, 74.7973),
    MajorCitySeed("New Delhi", 28.6139, 77.2090),
    MajorCitySeed("Jaipur", 26.9124, 75.7873),
    MajorCitySeed("Ahmedabad", 23.0225, 72.5714),
    MajorCitySeed("Mumbai", 19.0760, 72.8777),
    MajorCitySeed("Hyderabad", 17.3850, 78.4867),
    MajorCitySeed("Bengaluru", 12.9716, 77.5946),
    MajorCitySeed("Kochi", 9.9312, 76.2673),
    MajorCitySeed("Kolkata", 22.5726, 88.3639),
    MajorCitySeed("Guwahati", 26.1445, 91.7362),
    MajorCitySeed("Chennai", 13.0827, 80.2707),
    MajorCitySeed("Lucknow", 26.8467, 80.9462),
  )

  fun styleBuilder(isNight: Boolean, isOnline: Boolean): Style.Builder {
    return if (isOnline) {
      val url = if (isNight) OPENFREEMAP_NIGHT_STYLE else OPENFREEMAP_DAY_STYLE
      Style.Builder().fromUri(url)
    } else {
      offlineFallbackStyleBuilder(isNight)
    }
  }

  fun offlineFallbackStyleBuilder(isNight: Boolean): Style.Builder {
    val bg = if (isNight) "#0E2239" else "#E2E8F0"
    val landFill = if (isNight) "#1E3246" else "#F8FAFC"
    val gridColor = if (isNight) "#263B52" else "#CBD5E1"
    val gridFeatures = buildIndiaSubcontinentGridFeatures()
    val indiaPolygon = buildIndiaBorderLineFeatureCollection()
    val json = """
      {
        "version": 8,
        "name": "RailRadar Offline Atmospheric Atlas",
        "sources": {
          "india-grid": {
            "type": "geojson",
            "data": ${gridFeatures.toJson()}
          },
          "india-land": {
            "type": "geojson",
            "data": ${indiaPolygon.toJson()}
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
              "line-width": 0.9,
              "line-opacity": 0.45
            }
          },
          {
            "id": "india-land-fill",
            "type": "line",
            "source": "india-land",
            "paint": {
              "line-color": "$landFill",
              "line-width": 2.4,
              "line-opacity": 0.85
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
    if (isNight) {
      applyDarkAtmosphericBaseTint(style)
    }
    registerTrainBitmaps(style)
    registerInfraBitmaps(style)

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

    val crossingCollection = FeatureCollection.fromFeatures(
      IndiaRailGeography.allFeatures.map { geo ->
        val iconId = when (geo.type) {
          RailGeoFeatureType.RIVER_BRIDGE -> ICON_RIVER_BRIDGE
          RailGeoFeatureType.ROAD_OVERBRIDGE -> ICON_ROAD_OVERBRIDGE
          RailGeoFeatureType.GHAT_VIADUCT -> ICON_GHAT_VIADUCT
        }
        Feature.fromGeometry(Point.fromLngLat(geo.longitude, geo.latitude)).apply {
          addStringProperty("id", geo.id)
          addStringProperty("name", geo.name)
          addStringProperty("subtitle", geo.subtitle)
          addStringProperty("featureType", geo.type.displayTag)
          addStringProperty("iconId", iconId)
        }
      },
    )

    val cityCollection = FeatureCollection.fromFeatures(
      MajorCities.map { city ->
        Feature.fromGeometry(Point.fromLngLat(city.lon, city.lat)).apply {
          addStringProperty("name", city.name)
        }
      },
    )

    if (isOnline && style.getSource(SOURCE_TERRAIN_DEM) == null) {
      runCatching {
        val demTileSet = TileSet("2.2.0", AWS_TERRARIUM_DEM_URL).apply {
          encoding = "terrarium"
          minZoom = 3f
          maxZoom = 14f
        }
        style.addSource(RasterDemSource(SOURCE_TERRAIN_DEM, demTileSet, 256))
      }
    }

    upsertGeoJsonSource(style, SOURCE_INDIA_BORDER, buildIndiaBorderLineFeatureCollection())
    upsertGeoJsonSource(style, SOURCE_INDIA_CITIES, cityCollection)
    upsertGeoJsonSource(style, SOURCE_CORRIDORS, corridorCollection)
    ensureGeoJsonSourceExists(style, SOURCE_REROUTES)
    upsertGeoJsonSource(style, SOURCE_STATIONS, stationCollection)
    upsertGeoJsonSource(style, SOURCE_GEO_CROSSINGS, crossingCollection)
    ensureGeoJsonSourceExists(style, SOURCE_TRAIN_MARKERS)

    if (isOnline && style.getSource(SOURCE_TERRAIN_DEM) != null && style.getLayer(LAYER_TERRAIN_HILLSHADE) == null) {
      style.addLayer(
        HillshadeLayer(LAYER_TERRAIN_HILLSHADE, SOURCE_TERRAIN_DEM).withProperties(
          PropertyFactory.hillshadeExaggeration(if (isNight) 0.58f else 0.42f),
          PropertyFactory.hillshadeShadowColor(arrayOf(if (isNight) "#0B1628" else "#475569")),
          PropertyFactory.hillshadeHighlightColor(arrayOf(if (isNight) "#2C444D" else "#F8FAFC")),
          PropertyFactory.hillshadeAccentColor(if (isNight) "#1E3246" else "#94A3B8"),
        ).apply {
          minZoom = 3.5f
        },
      )
    }

    // Real Google Maps-style 3D extruded buildings from OpenFreeMap vector tiles
    if (isOnline && style.getLayer(LAYER_3D_BUILDINGS) == null) {
      val vectorSourceId = style.sources.firstOrNull { it is VectorSource }?.id ?: "openmaptiles"
      if (style.getSource(vectorSourceId) != null) {
        val buildingLayer = FillExtrusionLayer(LAYER_3D_BUILDINGS, vectorSourceId).apply {
          sourceLayer = "building"
          minZoom = 13.0f
          setProperties(
            PropertyFactory.fillExtrusionColor(if (isNight) "#22344E" else "#D8E2EE"),
            PropertyFactory.fillExtrusionOpacity(if (isNight) 0.88f else 0.86f),
            PropertyFactory.fillExtrusionVerticalGradient(true),
            PropertyFactory.fillExtrusionHeight(
              Expression.interpolate(
                Expression.linear(),
                Expression.zoom(),
                Expression.stop(13.0, 0.0f),
                Expression.stop(13.6, Expression.coalesce(Expression.get("render_height"), Expression.literal(7.5f))),
              ),
            ),
            PropertyFactory.fillExtrusionBase(
              Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0.0f)),
            ),
          )
        }
        val firstSymbolLayerId = style.layers.firstOrNull { it is SymbolLayer }?.id
        if (firstSymbolLayerId != null) {
          style.addLayerBelow(buildingLayer, firstSymbolLayerId)
        } else {
          style.addLayer(buildingLayer)
        }
      }
    }

    // Glowing indigo India border outline (#8B7CF6 outer glow + #A5B4FC crisp line)
    if (style.getLayer(LAYER_INDIA_BORDER_GLOW) == null) {
      style.addLayer(
        LineLayer(LAYER_INDIA_BORDER_GLOW, SOURCE_INDIA_BORDER).withProperties(
          PropertyFactory.lineColor("#8B7CF6"),
          PropertyFactory.lineWidth(7.5f),
          PropertyFactory.lineBlur(4.0f),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
          PropertyFactory.lineOpacity(if (isNight) 0.42f else 0.25f),
        ),
      )
    }

    if (style.getLayer(LAYER_INDIA_BORDER_CORE) == null) {
      style.addLayer(
        LineLayer(LAYER_INDIA_BORDER_CORE, SOURCE_INDIA_BORDER).withProperties(
          PropertyFactory.lineColor(if (isNight) "#A5B4FC" else "#6366F1"),
          PropertyFactory.lineWidth(1.6f),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
          PropertyFactory.lineOpacity(if (isNight) 0.88f else 0.65f),
        ),
      )
    }

    // Subtle railway network corridors beneath isometric train markers
    if (style.getLayer(LAYER_CORRIDOR_CASING) == null) {
      style.addLayer(
        LineLayer(LAYER_CORRIDOR_CASING, SOURCE_CORRIDORS).withProperties(
          PropertyFactory.lineColor(if (isNight) "#0B1526" else "#CBD5E1"),
          PropertyFactory.lineWidth(
            Expression.interpolate(
              Expression.linear(),
              Expression.zoom(),
              Expression.stop(4.0, 1.8f),
              Expression.stop(9.0, 3.2f),
            ),
          ),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
          PropertyFactory.lineOpacity(0.50f),
        ),
      )
    }

    if (style.getLayer(LAYER_CORRIDOR_CORE) == null) {
      style.addLayer(
        LineLayer(LAYER_CORRIDOR_CORE, SOURCE_CORRIDORS).withProperties(
          PropertyFactory.lineColor(
            Expression.match(
              Expression.get("electrification"),
              Expression.literal("AC_25KV"), Expression.color(if (isNight) 0xFF475569.toInt() else 0xFF94A3B8.toInt()),
              Expression.literal("KONKAN_ELECTRIFIED"), Expression.color(0xFF0D9488.toInt()),
              Expression.literal("DIESEL_BG"), Expression.color(0xFF475569.toInt()),
              Expression.literal("NARROW_GAUGE"), Expression.color(0xFF38BDF8.toInt()),
              Expression.color(0xFF475569.toInt()),
            ),
          ),
          PropertyFactory.lineWidth(
            Expression.interpolate(
              Expression.linear(),
              Expression.zoom(),
              Expression.stop(4.0, 1.0f),
              Expression.stop(9.0, 1.8f),
            ),
          ),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
          PropertyFactory.lineOpacity(0.65f),
        ),
      )
    }

    if (style.getLayer(LAYER_REROUTES_LINE) == null) {
      style.addLayer(
        LineLayer(LAYER_REROUTES_LINE, SOURCE_REROUTES).withProperties(
          PropertyFactory.lineColor("#F59E0B"),
          PropertyFactory.lineWidth(2.6f),
          PropertyFactory.lineDasharray(arrayOf(2.4f, 1.8f)),
          PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
          PropertyFactory.lineOpacity(0.92f),
        ),
      )
    }

    if (style.getLayer(LAYER_STATIONS_CIRCLE) == null) {
      style.addLayer(
        CircleLayer(LAYER_STATIONS_CIRCLE, SOURCE_STATIONS).withProperties(
          PropertyFactory.circleColor(if (isNight) "#0F172A" else "#FFFFFF"),
          PropertyFactory.circleStrokeColor(if (isNight) "#38BDF8" else "#334155"),
          PropertyFactory.circleStrokeWidth(1.3f),
          PropertyFactory.circleRadius(
            Expression.switchCase(
              Expression.get("major"), Expression.literal(3.6f),
              Expression.literal(2.4f),
            ),
          ),
          PropertyFactory.circleOpacity(0.90f),
        ).apply {
          minZoom = 4.2f
        },
      )
    }

    if (includeTextLabels && style.getLayer(LAYER_STATIONS_LABEL) == null) {
      style.addLayer(
        SymbolLayer(LAYER_STATIONS_LABEL, SOURCE_STATIONS).withProperties(
          PropertyFactory.textField(Expression.get("label")),
          PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
          PropertyFactory.textSize(10.0f),
          PropertyFactory.textOffset(arrayOf(0f, 1.25f)),
          PropertyFactory.textColor(if (isNight) "#CBD5E1" else "#1E293B"),
          PropertyFactory.textHaloColor(if (isNight) "#0B1324" else "#F8FAFC"),
          PropertyFactory.textHaloWidth(1.5f),
          PropertyFactory.textAllowOverlap(false),
        ).apply {
          minZoom = 5.4f
        },
      )
    }

    if (style.getLayer(LAYER_GEO_CROSSINGS_SYMBOL) == null) {
      style.addLayer(
        SymbolLayer(LAYER_GEO_CROSSINGS_SYMBOL, SOURCE_GEO_CROSSINGS).withProperties(
          PropertyFactory.iconImage(Expression.get("iconId")),
          PropertyFactory.iconAllowOverlap(false),
          PropertyFactory.iconIgnorePlacement(false),
          PropertyFactory.iconSize(
            Expression.interpolate(
              Expression.linear(),
              Expression.zoom(),
              Expression.stop(4.5, 0.36f),
              Expression.stop(7.0, 0.56f),
              Expression.stop(11.0, 0.80f),
            ),
          ),
        ).apply {
          minZoom = 4.8f
        },
      )
    }

    if (includeTextLabels && style.getLayer(LAYER_GEO_CROSSINGS_LABEL) == null) {
      style.addLayer(
        SymbolLayer(LAYER_GEO_CROSSINGS_LABEL, SOURCE_GEO_CROSSINGS).withProperties(
          PropertyFactory.textField(Expression.get("name")),
          PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
          PropertyFactory.textSize(9.5f),
          PropertyFactory.textOffset(arrayOf(0f, 1.45f)),
          PropertyFactory.textColor(if (isNight) "#7DD3FC" else "#0369A1"),
          PropertyFactory.textHaloColor(if (isNight) "#0A0F1A" else "#FFFFFF"),
          PropertyFactory.textHaloWidth(1.5f),
          PropertyFactory.textAllowOverlap(false),
        ).apply {
          minZoom = 6.6f
        },
      )
    }

    if (includeTextLabels && style.getLayer(LAYER_INDIA_CITIES_LABEL) == null) {
      style.addLayer(
        SymbolLayer(LAYER_INDIA_CITIES_LABEL, SOURCE_INDIA_CITIES).withProperties(
          PropertyFactory.textField(Expression.get("name")),
          PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
          PropertyFactory.textSize(11.5f),
          PropertyFactory.textColor(if (isNight) "#F1F5F9" else "#0F172A"),
          PropertyFactory.textHaloColor(if (isNight) "#0B1324" else "#FFFFFF"),
          PropertyFactory.textHaloWidth(1.8f),
          PropertyFactory.textAllowOverlap(false),
          PropertyFactory.textPadding(4f),
        ).apply {
          maxZoom = 8.5f
        },
      )
    }

    // Custom Isometric Mini-Train Bitmap Icons (rotated by bearingDegrees along tracks)
    if (style.getLayer(LAYER_TRAIN_SYMBOLS) == null) {
      style.addLayer(
        SymbolLayer(LAYER_TRAIN_SYMBOLS, SOURCE_TRAIN_MARKERS).withProperties(
          PropertyFactory.iconImage(Expression.get("iconId")),
          PropertyFactory.iconRotate(Expression.get("bearing")),
          PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
          PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
          PropertyFactory.iconAllowOverlap(true),
          PropertyFactory.iconIgnorePlacement(true),
          PropertyFactory.iconSize(
            Expression.interpolate(
              Expression.linear(),
              Expression.zoom(),
              Expression.stop(3.8, 0.22f),
              Expression.stop(5.5, 0.34f),
              Expression.stop(8.0, 0.54f),
              Expression.stop(11.5, 0.84f),
            ),
          ),
        ),
      )
    }

    if (includeTextLabels && style.getLayer(LAYER_TRAIN_LABEL) == null) {
      style.addLayer(
        SymbolLayer(LAYER_TRAIN_LABEL, SOURCE_TRAIN_MARKERS).withProperties(
          PropertyFactory.textField(Expression.get("label")),
          PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
          PropertyFactory.textSize(10.0f),
          PropertyFactory.textOffset(arrayOf(0f, 1.55f)),
          PropertyFactory.textColor(if (isNight) "#F8FAFC" else "#0F172A"),
          PropertyFactory.textHaloColor(if (isNight) "#0B1324" else "#FFFFFF"),
          PropertyFactory.textHaloWidth(1.6f),
          PropertyFactory.textAllowOverlap(false),
        ).apply {
          minZoom = 7.4f
        },
      )
    }
  }

  private fun applyDarkAtmosphericBaseTint(style: Style) {
    style.layers.forEach { layer ->
      val idLower = layer.id.lowercase()
      when {
        layer is BackgroundLayer -> {
          layer.setProperties(PropertyFactory.backgroundColor("#1C2F42"))
        }
        idLower.contains("water") && layer is FillLayer -> {
          layer.setProperties(PropertyFactory.fillColor("#0E2239"))
        }
        (idLower.contains("landcover") || idLower.contains("park") || idLower.contains("landuse")) && layer is FillLayer -> {
          layer.setProperties(
            PropertyFactory.fillColor("#22384C"),
            PropertyFactory.fillOpacity(0.55f),
          )
        }
      }
    }
  }

  private fun registerTrainBitmaps(style: Style) {
    ensureImage(style, ICON_VANDE_BHARAT, buildIsometricTrainBitmap(0xFF3B82F6.toInt(), 0xFFE6EDF6.toInt(), aero = true))
    ensureImage(style, ICON_RAJDHANI, buildIsometricTrainBitmap(0xFF8B5CF6.toInt(), 0xFFE9D5FF.toInt(), aero = false))
    ensureImage(style, ICON_EXPRESS, buildIsometricTrainBitmap(0xFFF59E0B.toInt(), 0xFFFEF3C7.toInt(), aero = false))
    ensureImage(style, ICON_COASTAL, buildIsometricTrainBitmap(0xFF10B981.toInt(), 0xFFD1FAE5.toInt(), aero = false))
    ensureImage(style, ICON_FREIGHT, buildIsometricTrainBitmap(0xFF64748B.toInt(), 0xFFCBD5E1.toInt(), aero = false))
    ensureImage(style, ICON_NOT_RUNNING, buildIsometricTrainBitmap(0xFF475569.toInt(), 0xFFFCA5A5.toInt(), aero = false))
    ensureImage(style, ICON_SELECTED, buildIsometricTrainBitmap(0xFF3B82F6.toInt(), 0xFFFDE68A.toInt(), aero = true, selectedHalo = true))
  }

  private fun registerInfraBitmaps(style: Style) {
    ensureImage(style, ICON_RIVER_BRIDGE, buildCrossingBadgeBitmap(0xFF0284C7.toInt(), 0xFF7DD3FC.toInt(), "BRIDGE"))
    ensureImage(style, ICON_ROAD_OVERBRIDGE, buildCrossingBadgeBitmap(0xFFD97706.toInt(), 0xFFFDE68A.toInt(), "ROB"))
    ensureImage(style, ICON_GHAT_VIADUCT, buildCrossingBadgeBitmap(0xFF059669.toInt(), 0xFF6EE7B7.toInt(), "GHAT"))
  }

  private fun buildCrossingBadgeBitmap(bgColor: Int, strokeColor: Int, tag: String): Bitmap {
    val size = 56
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = bgColor
      style = Paint.Style.FILL
    }
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = strokeColor
      style = Paint.Style.STROKE
      strokeWidth = 3f
    }
    val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      style = Paint.Style.STROKE
      strokeWidth = 3f
      strokeCap = Paint.Cap.ROUND
    }
    canvas.drawCircle(cx, cx, 23f, fill)
    canvas.drawCircle(cx, cx, 23f, ring)

    when (tag) {
      "BRIDGE" -> {
        // Bridge deck + double arch + water wave
        canvas.drawLine(14f, 23f, 42f, 23f, glyph)
        val arch = Path().apply {
          moveTo(16f, 32f)
          quadTo(22f, 24f, 28f, 32f)
          quadTo(34f, 24f, 40f, 32f)
        }
        canvas.drawPath(arch, glyph)
        canvas.drawLine(16f, 37f, 40f, 37f, glyph)
      }
      "ROB" -> {
        // Overpass cross-deck
        canvas.drawLine(15f, 24f, 41f, 24f, glyph)
        canvas.drawLine(20f, 24f, 20f, 38f, glyph)
        canvas.drawLine(36f, 24f, 36f, 38f, glyph)
        canvas.drawLine(14f, 33f, 42f, 33f, glyph)
      }
      else -> {
        // Mountain viaduct peak + arch
        val peak = Path().apply {
          moveTo(14f, 36f)
          lineTo(24f, 18f)
          lineTo(31f, 27f)
          lineTo(36f, 21f)
          lineTo(42f, 36f)
        }
        canvas.drawPath(peak, glyph)
      }
    }
    return bmp
  }

  private fun ensureImage(style: Style, id: String, bitmap: Bitmap) {
    if (style.getImage(id) == null) {
      style.addImage(id, bitmap)
    }
  }

  /**
   * Draws an isometric 3D-styled top-down railway locomotive+coach sprite pointing North (up = 0°).
   */
  private fun buildIsometricTrainBitmap(
    primaryColor: Int,
    roofHighlight: Int,
    aero: Boolean,
    selectedHalo: Boolean = false,
  ): Bitmap {
    val size = 84
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f

    if (selectedHalo) {
      val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(96, 59, 130, 246)
        style = Paint.Style.FILL
      }
      canvas.drawCircle(cx, cx, 36f, haloPaint)
      val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3f
      }
      canvas.drawCircle(cx, cx, 34f, ringPaint)
    }

    // Soft isometric drop shadow slightly offset SE
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(115, 5, 10, 22)
      style = Paint.Style.FILL
    }
    canvas.drawRoundRect(RectF(cx - 10f, 16f, cx + 15f, 74f), 9f, 9f, shadowPaint)

    // Lower chassis side skirt for subtle 3D depth
    val sidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = darkenColor(primaryColor, 0.58f)
      style = Paint.Style.FILL
    }
    canvas.drawRoundRect(RectF(cx - 12f, 13f, cx + 13f, 71f), 8f, 8f, sidePaint)

    // Crisp outer rim stroke so icons read cleanly on any basemap tone
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(230, 15, 23, 42)
      style = Paint.Style.STROKE
      strokeWidth = 2.4f
    }

    // Main locomotive + lead coach body
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = primaryColor
      style = Paint.Style.FILL
    }
    if (aero) {
      val nosePath = Path().apply {
        moveTo(cx, 8f)
        cubicTo(cx + 9f, 10f, cx + 12f, 18f, cx + 12f, 26f)
        lineTo(cx + 12f, 67f)
        arcTo(RectF(cx - 12f, 62f, cx + 12f, 71f), 0f, 180f, false)
        lineTo(cx - 12f, 26f)
        cubicTo(cx - 12f, 18f, cx - 9f, 10f, cx, 8f)
        close()
      }
      canvas.drawPath(nosePath, bodyPaint)
      canvas.drawPath(nosePath, borderPaint)
    } else {
      val rect = RectF(cx - 12f, 11f, cx + 12f, 70f)
      canvas.drawRoundRect(rect, 6f, 6f, bodyPaint)
      canvas.drawRoundRect(rect, 6f, 6f, borderPaint)
    }

    // Light metallic roof spine
    val roofPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = roofHighlight
      style = Paint.Style.FILL
    }
    canvas.drawRoundRect(RectF(cx - 7.5f, 19f, cx + 7.5f, 66f), 4f, 4f, roofPaint)

    // Dark cab windshield visor near nose
    val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(15, 23, 42)
      style = Paint.Style.FILL
    }
    canvas.drawRoundRect(RectF(cx - 8f, 14.5f, cx + 8f, 20.5f), 3f, 3f, glassPaint)

    // Dual warm-white LED headlights at tip
    val ledPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(254, 240, 138)
      style = Paint.Style.FILL
    }
    canvas.drawCircle(cx - 5f, 12.5f, 2.2f, ledPaint)
    canvas.drawCircle(cx + 5f, 12.5f, 2.2f, ledPaint)

    // Roof HVAC pods
    val acPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(148, 163, 184)
      style = Paint.Style.FILL
    }
    canvas.drawRoundRect(RectF(cx - 4.5f, 26f, cx + 4.5f, 34f), 2f, 2f, acPaint)
    canvas.drawRoundRect(RectF(cx - 4.5f, 42f, cx + 4.5f, 50f), 2f, 2f, acPaint)
    canvas.drawRoundRect(RectF(cx - 4.5f, 56f, cx + 4.5f, 62f), 2f, 2f, acPaint)

    return bmp
  }

  private fun darkenColor(color: Int, factor: Float): Int {
    val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
    val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
    val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    return Color.rgb(r, g, b)
  }

  fun iconIdFor(
    rakeType: RakeType,
    isSelected: Boolean,
    isNotRunning: Boolean = false,
  ): String {
    if (isSelected) return ICON_SELECTED
    if (isNotRunning) return ICON_NOT_RUNNING
    return when (rakeType) {
      RakeType.VANDE_BHARAT, RakeType.SHATABDI_LHB -> ICON_VANDE_BHARAT
      RakeType.RAJDHANI_LHB -> ICON_RAJDHANI
      RakeType.EXPRESS_LHB -> ICON_EXPRESS
      RakeType.EXPRESS_ICF -> ICON_COASTAL
      RakeType.FREIGHT -> ICON_FREIGHT
    }
  }

  private fun upsertGeoJsonSource(style: Style, id: String, data: FeatureCollection) {
    val existing = style.getSourceAs<GeoJsonSource>(id)
    if (existing != null) {
      existing.setGeoJson(data)
    } else {
      style.addSource(GeoJsonSource(id, data))
    }
  }

  private fun ensureGeoJsonSourceExists(style: Style, id: String) {
    if (style.getSource(id) == null) {
      style.addSource(GeoJsonSource(id, FeatureCollection.fromFeatures(emptyArray())))
    }
  }

  private fun buildIndiaBorderLineFeatureCollection(): FeatureCollection {
    val border = listOf(
      GeoPoint(23.70, 68.50), GeoPoint(24.75, 70.95), GeoPoint(26.95, 69.50),
      GeoPoint(29.95, 73.15), GeoPoint(31.85, 74.55), GeoPoint(33.40, 74.05),
      GeoPoint(34.65, 73.85), GeoPoint(35.80, 75.50), GeoPoint(35.40, 77.70),
      GeoPoint(33.50, 78.90), GeoPoint(32.10, 78.55), GeoPoint(31.10, 78.95),
      GeoPoint(29.85, 80.35), GeoPoint(28.50, 81.10), GeoPoint(27.55, 83.40),
      GeoPoint(27.20, 88.10), GeoPoint(27.85, 88.90), GeoPoint(27.15, 91.60),
      GeoPoint(28.20, 94.30), GeoPoint(28.95, 96.20), GeoPoint(27.85, 97.25),
      GeoPoint(26.75, 95.30), GeoPoint(24.40, 94.60), GeoPoint(22.10, 93.05),
      GeoPoint(24.05, 92.20), GeoPoint(25.10, 92.10), GeoPoint(25.25, 89.85),
      GeoPoint(26.25, 88.80), GeoPoint(24.20, 88.65), GeoPoint(21.65, 88.80),
      GeoPoint(21.55, 87.10), GeoPoint(19.80, 85.85), GeoPoint(17.65, 83.35),
      GeoPoint(15.85, 80.80), GeoPoint(13.05, 80.30), GeoPoint(10.30, 79.85),
      GeoPoint(9.20, 79.30), GeoPoint(8.08, 77.55), GeoPoint(9.95, 76.22),
      GeoPoint(12.90, 74.82), GeoPoint(15.40, 73.78), GeoPoint(18.95, 72.80),
      GeoPoint(20.95, 72.75), GeoPoint(21.65, 72.10), GeoPoint(20.70, 70.85),
      GeoPoint(22.25, 68.95), GeoPoint(23.70, 68.50),
    ).map { Point.fromLngLat(it.longitude, it.latitude) }
    return FeatureCollection.fromFeatures(
      listOf(Feature.fromGeometry(LineString.fromLngLats(border))),
    )
  }

  private fun buildIndiaSubcontinentGridFeatures(): FeatureCollection {
    val lines = mutableListOf<Feature>()
    val latSteps = listOf(8.0, 12.0, 16.0, 20.0, 24.0, 28.0, 32.0, 36.0)
    latSteps.forEach { lat ->
      lines.add(
        Feature.fromGeometry(
          LineString.fromLngLats(listOf(Point.fromLngLat(68.0, lat), Point.fromLngLat(98.0, lat))),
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
    return FeatureCollection.fromFeatures(lines)
  }
}
