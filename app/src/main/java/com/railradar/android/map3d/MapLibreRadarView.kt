package com.railradar.android.map3d

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.LocalReducedMotion
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.StationInfo
import kotlin.math.abs
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode as MapLibreLocationCameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

@Composable
fun MapLibreRadarView(
  trains: List<LiveTrainTelemetry>,
  corridors: List<CorridorTrackLine>,
  trainRoutes: Map<String, List<GeoPoint>>,
  stations: List<StationInfo>,
  selectedTrainNumber: String?,
  cameraMode: CameraMode,
  isOnline: Boolean,
  hasLocationPermission: Boolean,
  showRegionalNames: Boolean,
  batterySaver30Fps: Boolean,
  isActiveSurface: Boolean,
  controller: MapRadarController,
  onTrainSelected: (String) -> Unit,
  onStationSelected: (String) -> Unit,
  onUserPanStarted: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  val isNight = ext.isDark
  val reducedMotion = LocalReducedMotion.current
  val isInspection = LocalInspectionMode.current

  if (isInspection) {
    Box(modifier = modifier.fillMaxSize().background(ext.surfaceElevated))
    return
  }

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val renderer = remember { Train3DRenderer() }
  var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
  var activeStyle by remember { mutableStateOf<Style?>(null) }
  var fallbackLoaded by remember { mutableStateOf(false) }
  var loadedStyleKey by remember { mutableStateOf<Pair<Boolean, Boolean>?>(null) }
  var zoomLevel by remember { mutableDoubleStateOf(4.65) }
  var lastFramePushMillis by remember { mutableLongStateOf(0L) }

  val latestTrains by rememberUpdatedState(trains)
  val latestSelected by rememberUpdatedState(selectedTrainNumber)
  val latestCameraMode by rememberUpdatedState(cameraMode)
  val latestOnTrainSelected by rememberUpdatedState(onTrainSelected)
  val latestOnStationSelected by rememberUpdatedState(onStationSelected)
  val latestOnUserPanStarted by rememberUpdatedState(onUserPanStarted)
  val latestShowRegional by rememberUpdatedState(showRegionalNames)
  val latestIsOnline by rememberUpdatedState(isOnline)

  LaunchedEffect(trainRoutes) {
    renderer.registerRoutes(trainRoutes)
  }

  val mapView = remember {
    val options = MapLibreMapOptions.createFromAttributes(context)
      .textureMode(true)
    MapView(context, options).apply {
      onCreate(null)
    }
  }

  DisposableEffect(lifecycleOwner, mapView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> mapView.onStart()
        Lifecycle.Event.ON_RESUME -> mapView.onResume()
        Lifecycle.Event.ON_PAUSE -> mapView.onPause()
        Lifecycle.Event.ON_STOP -> mapView.onStop()
        Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      controller.detach()
      mapView.onPause()
      mapView.onStop()
      mapView.onDestroy()
    }
  }

  LaunchedEffect(mapView) {
    mapView.getMapAsync { map ->
      mapInstance = map
      map.uiSettings.apply {
        isCompassEnabled = true
        isAttributionEnabled = true
        isLogoEnabled = true
        isTiltGesturesEnabled = true
        isRotateGesturesEnabled = true
      }
      map.cameraPosition = CameraPosition.Builder()
        .target(LatLng(21.1458, 79.0882))
        .zoom(4.65)
        .tilt(18.0)
        .build()

      controller.attach(map)

      map.addOnCameraMoveStartedListener { reason ->
        if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
          latestOnUserPanStarted()
        }
      }

      map.addOnCameraMoveListener {
        val nextZoom = map.cameraPosition.zoom
        if (abs(nextZoom - zoomLevel) >= 0.08) {
          zoomLevel = nextZoom
        }
      }

      map.addOnMapClickListener { latLng ->
        val screenPt = map.projection.toScreenLocation(latLng)
        val trainHits = map.queryRenderedFeatures(
          screenPt,
          RailStyleBuilder.LAYER_TRAIN_HIT_CIRCLE,
          RailStyleBuilder.LAYER_NATIONAL_TRAINS,
          RailStyleBuilder.LAYER_NATIONAL_ARROWS,
          RailStyleBuilder.LAYER_TRAINS_CORRIDOR_BODY,
          RailStyleBuilder.LAYER_TRAINS_3D_BODY,
          RailStyleBuilder.LAYER_TRAINS_3D_ROOF,
          RailStyleBuilder.LAYER_TRAIN_LABEL,
        )
        val hitTrainNo = trainHits.firstOrNull()?.getStringProperty("trainNumber")
        if (!hitTrainNo.isNullOrBlank()) {
          latestOnTrainSelected(hitTrainNo)
          return@addOnMapClickListener true
        }

        val stationHits = map.queryRenderedFeatures(
          screenPt,
          RailStyleBuilder.LAYER_STATIONS_CIRCLE,
          RailStyleBuilder.LAYER_STATIONS_LABEL,
        )
        val hitStation = stationHits.firstOrNull()?.getStringProperty("code")
        if (!hitStation.isNullOrBlank()) {
          latestOnStationSelected(hitStation)
          return@addOnMapClickListener true
        }
        false
      }

      mapView.addOnDidFailLoadingMapListener {
        if (!fallbackLoaded) {
          fallbackLoaded = true
          map.setStyle(RailStyleBuilder.offlineFallbackStyleBuilder(isNight)) { style ->
            activeStyle = style
            RailStyleBuilder.attachRailOverlays(
              style = style,
              isNight = isNight,
              corridors = corridors,
              stations = stations,
              showRegionalNames = latestShowRegional,
              includeTextLabels = false,
              isOnline = false,
            )
          }
        }
      }
    }
  }

  LaunchedEffect(isNight, isOnline, mapInstance) {
    val map = mapInstance ?: return@LaunchedEffect
    val nextKey = isNight to isOnline
    if (loadedStyleKey == nextKey) return@LaunchedEffect
    loadedStyleKey = nextKey
    fallbackLoaded = false
    map.setStyle(RailStyleBuilder.styleBuilder(isNight, isOnline)) { style ->
      activeStyle = style
      RailStyleBuilder.attachRailOverlays(
        style = style,
        isNight = isNight,
        corridors = corridors,
        stations = stations,
        showRegionalNames = latestShowRegional,
        includeTextLabels = isOnline,
        isOnline = isOnline,
      )
      RailStyleBuilder.updateAtmosphereLighting(style, isNight)
    }
  }

  @SuppressLint("MissingPermission")
  LaunchedEffect(hasLocationPermission, activeStyle, mapInstance) {
    val map = mapInstance ?: return@LaunchedEffect
    val style = activeStyle ?: return@LaunchedEffect
    if (!style.isFullyLoaded) return@LaunchedEffect
    if (hasLocationPermission) {
      runCatching {
        val locationComponent = map.locationComponent
        if (!locationComponent.isLocationComponentActivated) {
          locationComponent.activateLocationComponent(
            LocationComponentActivationOptions.builder(context, style).build(),
          )
        }
        locationComponent.isLocationComponentEnabled = true
        locationComponent.renderMode = RenderMode.COMPASS
        locationComponent.cameraMode = MapLibreLocationCameraMode.NONE
      }
    } else {
      runCatching {
        if (map.locationComponent.isLocationComponentActivated) {
          map.locationComponent.isLocationComponentEnabled = false
        }
      }
    }
  }

  LaunchedEffect(activeStyle, corridors, stations, showRegionalNames) {
    val style = activeStyle ?: return@LaunchedEffect
    RailStyleBuilder.attachRailOverlays(
      style = style,
      isNight = isNight,
      corridors = corridors,
      stations = stations,
      showRegionalNames = showRegionalNames,
      includeTextLabels = latestIsOnline && !fallbackLoaded,
      isOnline = latestIsOnline && !fallbackLoaded,
    )
  }

  LaunchedEffect(
    trains,
    activeStyle,
    selectedTrainNumber,
    isNight,
    cameraMode,
    zoomLevel,
    isActiveSurface,
    batterySaver30Fps,
  ) {
    if (!isActiveSurface) return@LaunchedEffect
    val style = activeStyle ?: return@LaunchedEffect
    if (!style.isFullyLoaded) return@LaunchedEffect
    val now = android.os.SystemClock.elapsedRealtime()
    val minFrameGap = if (batterySaver30Fps) 66L else 33L
    if (now - lastFramePushMillis < minFrameGap) return@LaunchedEffect

    val prepared = renderer.buildFrameGeoJson(
      trains = latestTrains,
      selectedTrainNumber = latestSelected,
      zoomLevel = zoomLevel,
      isNight = isNight,
    )
    renderer.applyPreparedFrame(style, prepared)
    controller.applyCameraMode(latestCameraMode, latestTrains, reducedMotion)
    lastFramePushMillis = android.os.SystemClock.elapsedRealtime()
  }

  AndroidView(
    factory = { mapView },
    modifier = modifier.fillMaxSize(),
  )
}
