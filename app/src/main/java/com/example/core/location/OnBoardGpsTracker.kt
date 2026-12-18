package com.example.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.Looper
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.TelephonyManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.core.geo.Haversine
import com.example.domain.model.StationInfo
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

@Immutable
data class OnBoardTelemetrySample(
  val hasPermission: Boolean = false,
  val isTracking: Boolean = false,
  val speedKmh: Int = 0,
  val latitude: Double? = null,
  val longitude: Double? = null,
  val accuracyMeters: Float? = null,
  val distanceCoveredKm: Double = 0.0,
  val nearestStationCode: String? = null,
  val nearestStationDistanceKm: Double? = null,
  val sourceLabel: String = "Awaiting GPS",
  val cellTowerSummary: String = "Cell standby",
)

class OnBoardGpsTracker(private val context: Context) {

  private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

  fun hasLocationPermission(): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  @SuppressLint("MissingPermission")
  fun observeLocationTelemetry(stations: List<StationInfo>): Flow<OnBoardTelemetrySample> = callbackFlow {
    if (!hasLocationPermission()) {
      trySend(
        OnBoardTelemetrySample(
          hasPermission = false,
          isTracking = false,
          sourceLabel = "Permission needed",
          cellTowerSummary = readCellTowerFallback(),
        ),
      )
      awaitClose {}
      return@callbackFlow
    }

    var lastLocation: Location? = null
    var accumulatedMeters = 0.0

    trySend(
      OnBoardTelemetrySample(
        hasPermission = true,
        isTracking = true,
        sourceLabel = "Acquiring GPS fix...",
        cellTowerSummary = readCellTowerFallback(),
      ),
    )

    val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
      .setMinUpdateIntervalMillis(800L)
      .build()

    val callback = object : LocationCallback() {
      override fun onLocationResult(result: LocationResult) {
        val loc = result.lastLocation ?: return
        val prev = lastLocation
        var computedSpeedKmh = if (loc.hasSpeed()) (loc.speed * 3.6f).toInt() else 0
        if (prev != null) {
          val deltaMeters = Haversine.distanceMeters(prev.latitude, prev.longitude, loc.latitude, loc.longitude)
          val deltaSec = ((loc.time - prev.time) / 1000.0).coerceAtLeast(0.5)
          if (deltaMeters in 2.0..1500.0) {
            accumulatedMeters += deltaMeters
            if (!loc.hasSpeed()) {
              computedSpeedKmh = ((deltaMeters / deltaSec) * 3.6).toInt()
            }
          }
        }
        lastLocation = loc

        val nearest = stations.minByOrNull { st ->
          Haversine.distanceMeters(loc.latitude, loc.longitude, st.latitude, st.longitude)
        }
        val nearestKm = nearest?.let {
          Haversine.distanceMeters(loc.latitude, loc.longitude, it.latitude, it.longitude) / 1000.0
        }

        val source = if (loc.accuracy <= 35f) "GPS Lock" else "Cell + Coarse GNSS"
        trySend(
          OnBoardTelemetrySample(
            hasPermission = true,
            isTracking = true,
            speedKmh = computedSpeedKmh.coerceIn(0, 220),
            latitude = loc.latitude,
            longitude = loc.longitude,
            accuracyMeters = loc.accuracy,
            distanceCoveredKm = accumulatedMeters / 1000.0,
            nearestStationCode = nearest?.code,
            nearestStationDistanceKm = nearestKm,
            sourceLabel = source,
            cellTowerSummary = readCellTowerFallback(),
          ),
        )
      }
    }

    runCatching {
      fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
    }.onFailure {
      trySend(
        OnBoardTelemetrySample(
          hasPermission = true,
          isTracking = false,
          sourceLabel = "Cell-Tower Fallback",
          cellTowerSummary = readCellTowerFallback(),
        ),
      )
    }

    awaitClose {
      fusedClient.removeLocationUpdates(callback)
    }
  }

  private fun readCellTowerFallback(): String {
    if (!hasLocationPermission()) return "Cell telemetry gated on location permission"
    return runCatching {
      val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        ?: return "No cellular radio"
      @SuppressLint("MissingPermission")
      val cells = tm.allCellInfo ?: emptyList()
      if (cells.isEmpty()) {
        val op = tm.networkOperatorName.takeIf { it.isNotBlank() } ?: "Offline Radio"
        "$op · 0 towers visible"
      } else {
        val strongest = cells.first()
        val label = when {
          Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && strongest is CellInfoNr -> "5G NR"
          strongest is CellInfoLte -> "4G LTE (${strongest.cellSignalStrength.dbm} dBm)"
          strongest is CellInfoWcdma -> "3G WCDMA (${strongest.cellSignalStrength.dbm} dBm)"
          strongest is CellInfoGsm -> "2G GSM (${strongest.cellSignalStrength.dbm} dBm)"
          else -> "Cellular"
        }
        "$label · ${cells.size} towers"
      }
    }.getOrElse { "Cellular standby" }
  }
}
