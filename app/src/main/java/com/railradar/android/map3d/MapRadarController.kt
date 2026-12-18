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
          .zoom(if (firstTransition) 12.6 else map.cameraPosition.zoom.coerceAtLeast(11.0))
          .tilt(48.0)
          .bearing(target.bearingDegrees.toDouble())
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
        val pos = CameraPosition.Builder()
          .target(LatLng(target.latitude, target.longitude))
          .zoom(14.2)
          .tilt(mode.pitch)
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
            .tilt(52.0)
            .bearing(mode.bearing.toDouble())
            .build()
          map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), duration)
        }
      }
    }
  }

  fun flyToIndiaOverview(reducedMotion: Boolean) {
    dispatchOrQueue { map ->
      lastAppliedMode = CameraMode.FreeExplore
      val pos = CameraPosition.Builder()
        .target(LatLng(21.1458, 79.0882))
        .zoom(4.65)
        .tilt(18.0)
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
        .zoom(12.5)
        .tilt(45.0)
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
    zoom: Double = 13.0,
    tilt: Double = 55.0,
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
