package com.railradar.android.map3d

import com.railradar.android.core.designsystem.MotionTokens
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.LiveTrainTelemetry
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.modes.CameraMode as MapLibreLocationCameraMode
import org.maplibre.android.maps.MapLibreMap

class MapRadarController {

  private var mapLibreMap: MapLibreMap? = null
  private var lastAppliedMode: CameraMode? = null
  private var pendingCommand: ((MapLibreMap) -> Unit)? = null

  fun attach(map: MapLibreMap) {
    mapLibreMap = map
    pendingCommand?.let { cmd ->
      pendingCommand = null
      cmd(map)
    }
  }

  fun detach() {
    mapLibreMap = null
    lastAppliedMode = null
  }

  fun currentZoom(): Double = mapLibreMap?.cameraPosition?.zoom ?: 4.65

  fun applyCameraMode(
    mode: CameraMode,
    trains: List<LiveTrainTelemetry>,
    reducedMotion: Boolean,
  ) {
    val map = mapLibreMap ?: return
    val duration = if (reducedMotion) 0 else MotionTokens.CAB_CAMERA_MS
    when (mode) {
      is CameraMode.FreeExplore -> {
        if (lastAppliedMode != CameraMode.FreeExplore) {
          lastAppliedMode = CameraMode.FreeExplore
          if (map.cameraPosition.tilt > 25.0) {
            val pos = CameraPosition.Builder(map.cameraPosition)
              .tilt(18.0)
              .bearing(0.0)
              .build()
            map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), duration)
          }
        }
      }

      is CameraMode.LockedFollow -> {
        val target = trains.firstOrNull { it.trainNumber == mode.trainNumber } ?: return
        val firstTransition = lastAppliedMode != mode
        lastAppliedMode = mode
        val pos = CameraPosition.Builder()
          .target(LatLng(target.latitude, target.longitude))
          .zoom(if (firstTransition) 10.6 else map.cameraPosition.zoom.coerceAtLeast(9.5))
          .tilt(28.0)
          .bearing(0.0)
          .build()
        if (firstTransition) {
          map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), duration)
        } else {
          map.moveCamera(CameraUpdateFactory.newCameraPosition(pos))
        }
      }

      is CameraMode.ScenicCabRide -> {
        val target = trains.firstOrNull { it.trainNumber == mode.trainNumber } ?: return
        val firstTransition = lastAppliedMode != mode
        lastAppliedMode = mode
        val targetZoom = if (mode.isGoogle3DMap) 16.3 else 14.8
        val targetTilt = if (mode.isGoogle3DMap) 62.0 else 48.0
        val pos = CameraPosition.Builder()
          .target(LatLng(target.latitude, target.longitude))
          .zoom(targetZoom)
          .tilt(targetTilt)
          .bearing(target.bearingDegrees.toDouble())
          .build()
        if (firstTransition) {
          map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), duration)
        } else {
          map.moveCamera(CameraUpdateFactory.newCameraPosition(pos))
        }
      }

      is CameraMode.CityOverview -> {
        if (lastAppliedMode != mode) {
          lastAppliedMode = mode
          val pos = CameraPosition.Builder()
            .target(LatLng(mode.center.latitude, mode.center.longitude))
            .zoom(mode.zoom)
            .tilt(56.0)
            .bearing(mode.bearing.toDouble())
            .build()
          map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), duration)
        }
      }
    }
  }

  fun toggleGoogle3DPerspective(reducedMotion: Boolean) {
    dispatchOrQueue { map ->
      val current = map.cameraPosition
      val enterDeep3D = current.tilt < 42.0 || current.zoom < 14.5
      val nextPos = if (enterDeep3D) {
        CameraPosition.Builder(current)
          .zoom(maxOf(current.zoom, 15.8))
          .tilt(60.0)
          .build()
      } else {
        CameraPosition.Builder(current)
          .zoom(minOf(current.zoom, 12.2))
          .tilt(14.0)
          .bearing(0.0)
          .build()
      }
      map.animateCamera(
        CameraUpdateFactory.newCameraPosition(nextPos),
        if (reducedMotion) 0 else MotionTokens.CAB_CAMERA_MS,
      )
    }
  }

  fun flyToIndiaOverview(reducedMotion: Boolean) {
    dispatchOrQueue { map ->
      lastAppliedMode = CameraMode.FreeExplore
      val pos = CameraPosition.Builder()
        .target(LatLng(21.1458, 79.0882))
        .zoom(4.35)
        .tilt(12.0)
        .bearing(0.0)
        .build()
      map.animateCamera(
        CameraUpdateFactory.newCameraPosition(pos),
        if (reducedMotion) 0 else MotionTokens.CAB_CAMERA_MS,
      )
    }
  }

  fun flyToUserLocation(point: GeoPoint, reducedMotion: Boolean) {
    dispatchOrQueue { map ->
      lastAppliedMode = CameraMode.FreeExplore
      runCatching {
        if (map.locationComponent.isLocationComponentActivated) {
          map.locationComponent.cameraMode = MapLibreLocationCameraMode.TRACKING
        }
      }
      val pos = CameraPosition.Builder()
        .target(LatLng(point.latitude, point.longitude))
        .zoom(15.2)
        .tilt(55.0)
        .bearing(0.0)
        .build()
      map.animateCamera(
        CameraUpdateFactory.newCameraPosition(pos),
        if (reducedMotion) 0 else MotionTokens.CAB_CAMERA_MS,
      )
    }
  }

  fun flyToPoint(
    point: GeoPoint,
    zoom: Double = 15.2,
    tilt: Double = 58.0,
    bearing: Float = 0f,
    reducedMotion: Boolean = false,
  ) {
    dispatchOrQueue { map ->
      val pos = CameraPosition.Builder()
        .target(LatLng(point.latitude, point.longitude))
        .zoom(zoom)
        .tilt(tilt)
        .bearing(bearing.toDouble())
        .build()
      map.animateCamera(
        CameraUpdateFactory.newCameraPosition(pos),
        if (reducedMotion) 0 else MotionTokens.CAB_CAMERA_MS,
      )
    }
  }

  private fun dispatchOrQueue(block: (MapLibreMap) -> Unit) {
    val map = mapLibreMap
    if (map != null) {
      block(map)
    } else {
      pendingCommand = block
    }
  }
}
