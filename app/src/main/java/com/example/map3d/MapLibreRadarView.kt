package com.example.map3d

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.core.designsystem.LocalRailRadarColors
import com.example.core.designsystem.LocalReducedMotion
import com.example.domain.model.CameraMode
import com.example.domain.model.GeoPoint
import com.example.domain.model.LiveTrainTelemetry
import com.example.domain.model.StationInfo
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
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

  val latestTrains by rememberUpdatedState(trains)
  val latestSelected by rememberUpdatedState(selectedTrainNumber)
  val latestCameraMode by rememberUpdatedState(cameraMode)
  val latestOnTrainSelected by rememberUpdatedState(onTrainSelected)
  val latestOnStationSelected by rememberUpdatedState(onStationSelected)
  val latestOnUserPanStarted by rememberUpdatedState(onUserPanStarted)

  LaunchedEffect(trainRoutes) {
    renderer.registerRoutes(trainRoutes)
  }

  val mapView = remember {
    MapView(context).apply {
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
      controller.attach(map)
      map.uiSettings.apply {
        isCompassEnabled = false
        isAttributionEnabled = false
        isLogoEnabled = false
        isTiltGesturesEnabled = true
        isRotateGesturesEnabled = true
      }
      map.cameraPosition = CameraPosition.Builder()
        .target(LatLng(21.1458, 79.0882))
        .zoom(4.65)
        .tilt(18.0)
        .build()

      map.addOnCameraMoveStartedListener { reason ->
        if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
          latestOnUserPanStarted()
        }
      }

      map.addOnMapClickListener { latLng ->
        val screenPt = map.projection.toScreenLocation(latLng)
        val trainHits = map.queryRenderedFeatures(
          screenPt,
          RailStyleBuilder.LAYER_TRAIN_HIT_CIRCLE,
          RailStyleBuilder.LAYER_TRAINS_3D,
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
            RailStyleBuilder.attachRailOverlays(style, isNight, corridors, stations, includeTextLabels = false)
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
      RailStyleBuilder.attachRailOverlays(style, isNight, corridors, stations, includeTextLabels = isOnline)
      RailStyleBuilder.updateAtmosphereLighting(style, isNight)
    }
  }

  LaunchedEffect(activeStyle, corridors, stations) {
    val style = activeStyle ?: return@LaunchedEffect
    RailStyleBuilder.attachRailOverlays(
      style = style,
      isNight = isNight,
      corridors = corridors,
      stations = stations,
      includeTextLabels = isOnline && !fallbackLoaded,
    )
  }

  LaunchedEffect(trains, activeStyle, selectedTrainNumber, isNight, cameraMode) {
    val style = activeStyle ?: return@LaunchedEffect
    if (!style.isFullyLoaded) return@LaunchedEffect
    renderer.renderFrame(
      style = style,
      trains = latestTrains,
      selectedTrainNumber = latestSelected,
      zoomLevel = controller.currentZoom(),
      isNight = isNight,
    )
    controller.applyCameraMode(latestCameraMode, latestTrains, reducedMotion)
  }

  AndroidView(
    factory = { mapView },
    modifier = modifier.fillMaxSize(),
  )
}
