package com.railradar.android.map3d

import android.annotation.SuppressLint
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.LocalReducedMotion
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.StationInfo
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode as MapLibreLocationCameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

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
  onGeoFeatureSelected: (String) -> Unit = {},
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
  val density = LocalDensity.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val renderer = remember { Train3DRenderer() }
  var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
  var activeStyle by remember { mutableStateOf<Style?>(null) }
  var activatedStyleRef by remember { mutableStateOf<Style?>(null) }
  var fallbackLoaded by remember { mutableStateOf(false) }
  var loadedStyleKey by remember { mutableStateOf<Pair<Boolean, Boolean>?>(null) }
  var lastFramePushMillis by remember { mutableLongStateOf(0L) }

  val latestTrains by rememberUpdatedState(trains)
  val latestSelected by rememberUpdatedState(selectedTrainNumber)
  val latestCameraMode by rememberUpdatedState(cameraMode)
  val latestOnTrainSelected by rememberUpdatedState(onTrainSelected)
  val latestOnStationSelected by rememberUpdatedState(onStationSelected)
  val latestOnGeoFeatureSelected by rememberUpdatedState(onGeoFeatureSelected)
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
      val bottomClearancePx = with(density) { 270.dp.roundToPx() }
      val sidePaddingPx = with(density) { 12.dp.roundToPx() }
      map.uiSettings.apply {
        isCompassEnabled = false
        isAttributionEnabled = true
        isLogoEnabled = true
        setLogoMargins(sidePaddingPx, 0, 0, bottomClearancePx)
        setAttributionMargins(sidePaddingPx + 180, 0, 0, bottomClearancePx)
        isTiltGesturesEnabled = true
        isRotateGesturesEnabled = true
      }
      map.cameraPosition = CameraPosition.Builder()
        .target(LatLng(21.1458, 79.0882))
        .zoom(4.35)
        .tilt(12.0)
        .build()

      controller.attach(map)

      map.addOnCameraMoveStartedListener { reason ->
        if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE &&
          latestCameraMode !is CameraMode.ScenicCabRide
        ) {
          latestOnUserPanStarted()
        }
      }

      map.addOnMapClickListener { latLng ->
        val screenPt = map.projection.toScreenLocation(latLng)
        val trainHits = map.queryRenderedFeatures(
          screenPt,
          RailStyleBuilder.LAYER_TRAIN_SYMBOLS,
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

        val crossingHits = map.queryRenderedFeatures(
          screenPt,
          RailStyleBuilder.LAYER_GEO_CROSSINGS_SYMBOL,
          RailStyleBuilder.LAYER_GEO_CROSSINGS_LABEL,
        )
        val hitCrossing = crossingHits.firstOrNull()
        val crossingName = hitCrossing?.getStringProperty("name")
        if (!crossingName.isNullOrBlank()) {
          val kind = hitCrossing.getStringProperty("featureType") ?: "Rail Structure"
          val sub = hitCrossing.getStringProperty("subtitle") ?: ""
          val msg = if (sub.isNotBlank()) "$kind · $crossingName ($sub)" else "$kind · $crossingName"
          latestOnGeoFeatureSelected(msg)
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
    }
  }

  @SuppressLint("MissingPermission")
  DisposableEffect(hasLocationPermission, activeStyle, mapInstance, isActiveSurface) {
    val map = mapInstance
    val style = activeStyle
    if (map == null || style == null || !style.isFullyLoaded) {
      return@DisposableEffect onDispose {}
    }

    if (!hasLocationPermission) {
      runCatching {
        if (map.locationComponent.isLocationComponentActivated) {
          map.locationComponent.isLocationComponentEnabled = false
        }
      }
      return@DisposableEffect onDispose {}
    }

    runCatching {
      val locationComponent = map.locationComponent
      // Always re-activate when MapLibre swaps styles; disable MapLibre's legacy LocationManager engine
      // so missing cached fixes never log Mbgl-LocationComponent errors.
      if (activatedStyleRef !== style || !locationComponent.isLocationComponentActivated) {
        locationComponent.activateLocationComponent(
          LocationComponentActivationOptions.builder(context, style)
            .useDefaultLocationEngine(false)
            .build(),
        )
        activatedStyleRef = style
      }
      locationComponent.isLocationComponentEnabled = true
      locationComponent.renderMode = RenderMode.COMPASS
      locationComponent.cameraMode = MapLibreLocationCameraMode.NONE
    }

    if (!isActiveSurface) {
      return@DisposableEffect onDispose {}
    }

    val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    val locationCallback = object : LocationCallback() {
      override fun onLocationResult(result: LocationResult) {
        val loc = result.lastLocation ?: return
        runCatching {
          if (map.locationComponent.isLocationComponentActivated &&
            map.locationComponent.isLocationComponentEnabled
          ) {
            map.locationComponent.forceLocationUpdate(loc)
          }
        }
      }
    }

    runCatching {
      fusedClient.lastLocation.addOnSuccessListener { lastLoc ->
        if (lastLoc != null) {
          runCatching {
            if (map.locationComponent.isLocationComponentActivated &&
              map.locationComponent.isLocationComponentEnabled
            ) {
              map.locationComponent.forceLocationUpdate(lastLoc)
            }
          }
        }
      }
      val req = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 3_000L)
        .setMinUpdateIntervalMillis(1_500L)
        .build()
      fusedClient.requestLocationUpdates(req, locationCallback, Looper.getMainLooper())
    }

    onDispose {
      runCatching { fusedClient.removeLocationUpdates(locationCallback) }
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

  LaunchedEffect(mapInstance, cameraMode) {
    val map = mapInstance ?: return@LaunchedEffect
    val bottomDp = if (cameraMode is CameraMode.ScenicCabRide) 168.dp else 270.dp
    val bottomClearancePx = with(density) { bottomDp.roundToPx() }
    val sidePaddingPx = with(density) { 12.dp.roundToPx() }
    map.uiSettings.apply {
      setLogoMargins(sidePaddingPx, 0, 0, bottomClearancePx)
      setAttributionMargins(sidePaddingPx + 180, 0, 0, bottomClearancePx)
    }
  }

  LaunchedEffect(activeStyle, isActiveSurface, batterySaver30Fps) {
    if (!isActiveSurface) return@LaunchedEffect
    val style = activeStyle ?: return@LaunchedEffect
    snapshotFlow {
      Triple(latestTrains, latestSelected, latestCameraMode)
    }.conflate().collect { (frameTrains, selTrain, camMode) ->
      if (!style.isFullyLoaded) return@collect
      val prepared = renderer.buildFrameGeoJson(
        trains = frameTrains,
        selectedTrainNumber = selTrain,
      )
      renderer.applyPreparedFrame(style, prepared)
      controller.applyCameraMode(camMode, frameTrains, reducedMotion)
      lastFramePushMillis = android.os.SystemClock.elapsedRealtime()
      val minFrameGap = when {
        frameTrains.size > 1500 -> if (batterySaver30Fps) 550L else 320L
        frameTrains.size > 300 -> if (batterySaver30Fps) 320L else 180L
        batterySaver30Fps -> 66L
        else -> 33L
      }
      delay(minFrameGap)
    }
  }

  LaunchedEffect(isActiveSurface, mapView) {
    if (isActiveSurface) {
      mapView.visibility = android.view.View.VISIBLE
      mapView.onResume()
    } else {
      mapView.visibility = android.view.View.INVISIBLE
      mapView.onPause()
    }
  }

  AndroidView(
    factory = { mapView },
    update = { view ->
      val targetVis = if (isActiveSurface) android.view.View.VISIBLE else android.view.View.INVISIBLE
      if (view.visibility != targetVis) {
        view.visibility = targetVis
      }
    },
    modifier = modifier.fillMaxSize(),
  )
}
