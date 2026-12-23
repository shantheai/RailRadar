package com.railradar.android.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.HandlerThread
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.TelephonyManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.geo.TrackInterpolator
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.StationInfo
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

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
  val distanceToNearestTrackKm: Double? = null,
  val sourceLabel: String = "Awaiting GPS",
  val cellTowerSummary: String = "Cell standby",
  val mccMncLacCid: String = "",
)

sealed interface LocationFixResult {
  data class Success(
    val point: GeoPoint,
    val accuracyMeters: Float,
    val nearestStation: StationInfo?,
    val nearestStationDistanceKm: Double?,
  ) : LocationFixResult

  data object PermissionDenied : LocationFixResult
  data class ResolutionRequired(val exception: ResolvableApiException) : LocationFixResult
  data class Unavailable(val reason: String) : LocationFixResult
}

class OnBoardGpsTracker(private val context: Context) {

  private val fusedClient = LocationServices.getFusedLocationProviderClient(context)
  private val settingsClient = LocationServices.getSettingsClient(context)
  private val cellScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile
  private var cachedCellDetails: Pair<String, String> = "Cell standby" to ""

  @Volatile
  private var lastCellRefreshMillis: Long = 0L

  @Volatile
  private var cellRefreshInFlight: Boolean = false

  private fun getCachedCellTowerDetails(): Pair<String, String> {
    val now = System.currentTimeMillis()
    if (!cellRefreshInFlight && now - lastCellRefreshMillis >= 10_000L) {
      cellRefreshInFlight = true
      cellScope.launch {
        try {
          cachedCellDetails = readCellTowerDetails()
          lastCellRefreshMillis = System.currentTimeMillis()
        } finally {
          cellRefreshInFlight = false
        }
      }
    }
    return cachedCellDetails
  }

  fun hasLocationPermission(): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  @SuppressLint("MissingPermission")
  suspend fun fetchCurrentLocationFix(stations: List<StationInfo>): LocationFixResult {
    if (!hasLocationPermission()) {
      return LocationFixResult.PermissionDenied
    }

    val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).build()
    val settingsReq = LocationSettingsRequest.Builder()
      .addLocationRequest(req)
      .setAlwaysShow(true)
      .build()

    val settingsResolution = suspendCancellableCoroutine<ResolvableApiException?> { cont ->
      settingsClient.checkLocationSettings(settingsReq)
        .addOnSuccessListener { if (cont.isActive) cont.resume(null) }
        .addOnFailureListener { ex ->
          if (cont.isActive) cont.resume(ex as? ResolvableApiException)
        }
    }
    if (settingsResolution != null) {
      return LocationFixResult.ResolutionRequired(settingsResolution)
    }

    val tokenSource = CancellationTokenSource()
    val current = suspendCancellableCoroutine<Location?> { cont ->
      cont.invokeOnCancellation { tokenSource.cancel() }
      fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
        .addOnSuccessListener { loc ->
          if (loc != null) {
            if (cont.isActive) cont.resume(loc)
          } else {
            fusedClient.lastLocation
              .addOnSuccessListener { last -> if (cont.isActive) cont.resume(last) }
              .addOnFailureListener { if (cont.isActive) cont.resume(null) }
          }
        }
        .addOnFailureListener {
          fusedClient.lastLocation
            .addOnSuccessListener { last -> if (cont.isActive) cont.resume(last) }
            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        }
    } ?: return LocationFixResult.Unavailable("No GPS or network location fix available yet")

    val nearest = findNearestStation(stations, current.latitude, current.longitude)
    val nearestKm = nearest?.let {
      Haversine.distanceMeters(current.latitude, current.longitude, it.latitude, it.longitude) / 1000.0
    }
    return LocationFixResult.Success(
      point = GeoPoint(current.latitude, current.longitude),
      accuracyMeters = current.accuracy,
      nearestStation = nearest,
      nearestStationDistanceKm = nearestKm,
    )
  }

  @SuppressLint("MissingPermission")
  fun observeLocationTelemetry(
    stations: List<StationInfo>,
    activeCorridorPolyline: List<GeoPoint> = emptyList(),
  ): Flow<OnBoardTelemetrySample> = callbackFlow {
    if (!hasLocationPermission()) {
      val initialCell = getCachedCellTowerDetails()
      trySend(
        OnBoardTelemetrySample(
          hasPermission = false,
          isTracking = false,
          sourceLabel = "Permission needed",
          cellTowerSummary = initialCell.first,
          mccMncLacCid = initialCell.second,
        ),
      )
      awaitClose {}
      return@callbackFlow
    }

    var lastLocation: Location? = null
    var accumulatedMeters = 0.0
    val corridorCum = Haversine.cumulativeDistances(activeCorridorPolyline)

    val initialCell = getCachedCellTowerDetails()
    trySend(
      OnBoardTelemetrySample(
        hasPermission = true,
        isTracking = true,
        sourceLabel = "Acquiring GPS fix...",
        cellTowerSummary = initialCell.first,
        mccMncLacCid = initialCell.second,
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
        if (prev != null && loc.time > prev.time) {
          val deltaMeters = Haversine.distanceMeters(prev.latitude, prev.longitude, loc.latitude, loc.longitude)
          val deltaSec = ((loc.time - prev.time) / 1000.0).coerceAtLeast(0.5)
          val accurate = (!loc.hasAccuracy() || loc.accuracy <= 150f) && (!prev.hasAccuracy() || prev.accuracy <= 150f)
          if (accurate && deltaMeters in 2.0..1500.0) {
            accumulatedMeters += deltaMeters
            if (!loc.hasSpeed()) {
              computedSpeedKmh = ((deltaMeters / deltaSec) * 3.6).toInt()
            }
          }
        }
        lastLocation = loc

        val nearest = findNearestStation(stations, loc.latitude, loc.longitude)
        val nearestKm = nearest?.let {
          Haversine.distanceMeters(loc.latitude, loc.longitude, it.latitude, it.longitude) / 1000.0
        }
        val trackDistKm = if (activeCorridorPolyline.size >= 2) {
          TrackInterpolator.projectPointOntoPolyline(
            polyline = activeCorridorPolyline,
            cumulativeMeters = corridorCum,
            lat = loc.latitude,
            lon = loc.longitude,
          ).distanceToTrackMeters / 1000.0
        } else {
          null
        }

        val cell = getCachedCellTowerDetails()
        val source = if (loc.accuracy <= 50f) "GPS Lock" else "Cell + Coarse GNSS"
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
            distanceToNearestTrackKm = trackDistKm,
            sourceLabel = source,
            cellTowerSummary = cell.first,
            mccMncLacCid = cell.second,
          ),
        )
      }
    }

    val gpsThread = HandlerThread("RailRadarGps").apply { start() }
    runCatching {
      fusedClient.requestLocationUpdates(request, callback, gpsThread.looper)
    }.onFailure {
      val cell = getCachedCellTowerDetails()
      trySend(
        OnBoardTelemetrySample(
          hasPermission = true,
          isTracking = false,
          sourceLabel = "Cell-Tower Fallback",
          cellTowerSummary = cell.first,
          mccMncLacCid = cell.second,
        ),
      )
    }

    awaitClose {
      fusedClient.removeLocationUpdates(callback)
      gpsThread.quitSafely()
    }
  }

  private fun findNearestStation(stations: List<StationInfo>, lat: Double, lon: Double): StationInfo? {
    if (stations.isEmpty()) return null
    val candidates = stations.filter { st ->
      kotlin.math.abs(st.latitude - lat) <= 0.6 && kotlin.math.abs(st.longitude - lon) <= 0.6
    }.ifEmpty { stations }
    return candidates.minByOrNull { st ->
      Haversine.distanceMeters(lat, lon, st.latitude, st.longitude)
    }
  }

  private fun readCellTowerDetails(): Pair<String, String> {
    if (!hasLocationPermission()) {
      return "Cell telemetry gated on location permission" to ""
    }
    return runCatching {
      val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        ?: return "No cellular radio" to ""
      @SuppressLint("MissingPermission")
      val cells = tm.allCellInfo ?: emptyList()
      if (cells.isEmpty()) {
        val op = tm.networkOperatorName.takeIf { it.isNotBlank() } ?: "Offline Radio"
        "$op · 0 towers visible" to ""
      } else {
        val strongest = cells.maxByOrNull { cellDbm(it) } ?: cells.first()
        when (strongest) {
          is CellInfoNr -> {
            val id = strongest.cellIdentity as? android.telephony.CellIdentityNr
            val dbm = strongest.cellSignalStrength.dbm
            val mccMnc = "${id?.mccString ?: "---"}/${id?.mncString ?: "--"}"
            val tac = id?.tac ?: -1
            val nci = id?.nci ?: -1L
            "5G NR ($dbm dBm) · ${cells.size} towers" to
              String.format(Locale.US, "MCC/MNC %s · TAC %d · NCI %d", mccMnc, tac, nci)
          }
          is CellInfoLte -> {
            val id = strongest.cellIdentity
            val dbm = strongest.cellSignalStrength.dbm
            val mccMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
              "${id.mccString ?: "---"}/${id.mncString ?: "--"}"
            } else {
              "---/--"
            }
            "4G LTE ($dbm dBm) · ${cells.size} towers" to
              String.format(Locale.US, "MCC/MNC %s · TAC %d · CID %d", mccMnc, id.tac, id.ci)
          }
          is CellInfoWcdma -> {
            val id = strongest.cellIdentity
            val dbm = strongest.cellSignalStrength.dbm
            val mccMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
              "${id.mccString ?: "---"}/${id.mncString ?: "--"}"
            } else {
              "---/--"
            }
            "3G WCDMA ($dbm dBm) · ${cells.size} towers" to
              String.format(Locale.US, "MCC/MNC %s · LAC %d · CID %d", mccMnc, id.lac, id.cid)
          }
          is CellInfoGsm -> {
            val id = strongest.cellIdentity
            val dbm = strongest.cellSignalStrength.dbm
            val mccMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
              "${id.mccString ?: "---"}/${id.mncString ?: "--"}"
            } else {
              "---/--"
            }
            "2G GSM ($dbm dBm) · ${cells.size} towers" to
              String.format(Locale.US, "MCC/MNC %s · LAC %d · CID %d", mccMnc, id.lac, id.cid)
          }
          else -> "Cellular · ${cells.size} towers" to ""
        }
      }
    }.getOrElse { "Cellular standby" to "" }
  }

  private fun cellDbm(info: CellInfo): Int {
    val raw = when (info) {
      is CellInfoNr -> info.cellSignalStrength.dbm
      is CellInfoLte -> info.cellSignalStrength.dbm
      is CellInfoWcdma -> info.cellSignalStrength.dbm
      is CellInfoGsm -> info.cellSignalStrength.dbm
      else -> Int.MIN_VALUE
    }
    return if (raw in -150..0) raw else Int.MIN_VALUE
  }
}
