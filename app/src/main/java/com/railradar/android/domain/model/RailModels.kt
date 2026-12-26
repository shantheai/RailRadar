package com.railradar.android.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class GeoPoint(
  val latitude: Double,
  val longitude: Double,
)

enum class RakeType(val displayLabel: String, val locoClass: String) {
  VANDE_BHARAT("Vande Bharat", "EMU Aero Nose"),
  RAJDHANI_LHB("Rajdhani LHB", "WAP-7"),
  SHATABDI_LHB("Shatabdi LHB", "WAP-5"),
  EXPRESS_LHB("Express LHB", "WAP-7 / WDP-4D"),
  EXPRESS_ICF("Express ICF", "WAP-4 / WDM-3A"),
  FREIGHT("Freight", "WAG-12B"),
}

enum class ElectrificationType(val label: String) {
  AC_25KV("25 kV AC Electrified"),
  KONKAN_ELECTRIFIED("Konkan 25 kV AC"),
  DIESEL_BG("Broad Gauge Diesel"),
  NARROW_GAUGE("Heritage Narrow Gauge"),
}

enum class TrainExceptionType(val label: String, val isSevere: Boolean) {
  NONE("Scheduled", false),
  CANCELLED("Cancelled", true),
  PART_CANCELLED("Part-Cancelled", true),
  DIVERTED("Diverted", false),
  RESCHEDULED("Rescheduled", false),
  NOT_RUNNING("Not Running", true),
  TERMINATED("Arrived", false),
  ;

  val stopsTrain: Boolean
    get() = this == CANCELLED || this == NOT_RUNNING
}

enum class TelemetrySource(val label: String) {
  LIVE_API("Live API"),
  CACHE("Cached"),
  ESTIMATED("Estimated"),
  DEMO("Demo"),
  UNKNOWN("Unknown"),
}

enum class TelemetryFreshness(val label: String) {
  LIVE("Live"),
  STALE("Stale"),
  ESTIMATED("Est"),
  DEMO("Demo"),
  UNAVAILABLE("Unavailable"),
}

@Immutable
data class LiveTrainTelemetry(
  val trainNumber: String,
  val trainName: String,
  val rakeType: RakeType,
  val latitude: Double,
  val longitude: Double,
  val bearingDegrees: Float,
  val speedKmh: Int,
  val delayMinutes: Int,
  val nextStationCode: String,
  val nextStationEtaMillis: Long,
  val platformNumber: String?,
  val routeProgressRatio: Float,
  val lastUpdatedMillis: Long,
  val originCode: String = "",
  val destinationCode: String = "",
  val corridorId: String = "",
  val exceptionType: TrainExceptionType = TrainExceptionType.NONE,
  val exceptionSummary: String = "",
  val reroutePolyline: List<GeoPoint> = emptyList(),
  val isLiveApiFeed: Boolean = false,
  val source: TelemetrySource = if (isLiveApiFeed) TelemetrySource.LIVE_API else TelemetrySource.DEMO,
  val freshness: TelemetryFreshness = if (isLiveApiFeed) TelemetryFreshness.LIVE else TelemetryFreshness.DEMO,
  val observedAtMillis: Long = 0L,
  val receivedAtMillis: Long = 0L,
  val providerId: String = "",
  val hasReportedSpeed: Boolean = false,
  val elevationMeters: Int = 0,
  val gradientLabel: String = "",
  val isVerifiedTrack: Boolean = false,
) {
  val isNotRunning: Boolean
    get() = exceptionType.stopsTrain

  val isHalted: Boolean
    get() = !isNotRunning && speedKmh <= 0

  val isStrictlyLive: Boolean
    get() = source == TelemetrySource.LIVE_API && freshness == TelemetryFreshness.LIVE
}

@Immutable
data class StationHalt(
  val stationCode: String,
  val stationName: String,
  val scheduledArrival: String,
  val scheduledDeparture: String,
  val expectedDelayMinutes: Int,
  val platformNumber: String,
  val distanceKm: Int,
  val dayOffset: Int,
  val latitude: Double,
  val longitude: Double,
  val isPassed: Boolean,
  val regionalName: String = "",
  val isReported: Boolean = false,
  val isSkipped: Boolean = false,
)

enum class CoachClass(val code: String, val title: String) {
  LOCO("LOCO", "Locomotive"),
  EC("EC", "Executive Chair Car"),
  CC("CC", "AC Chair Car"),
  H1("1A", "First AC"),
  A1("2A", "AC 2-Tier"),
  B1("3A", "AC 3-Tier"),
  SL("SL", "Sleeper Class"),
  GEN("GS", "General Unreserved"),
  EOG("EOG", "End-on Generation"),
}

@Immutable
data class CoachPosition(
  val positionIndex: Int,
  val coachCode: String,
  val coachClass: CoachClass,
  val berthCount: Int,
  val occupancyLabel: String,
)

@Immutable
data class BerthSlot(
  val number: Int,
  val deck: String,
  val berthType: String,
  val bayIndex: Int,
)

@Immutable
data class CoachLayout(
  val coachCode: String,
  val coachClass: CoachClass,
  val rakeDesign: String,
  val totalBerths: Int,
  val berths: List<BerthSlot>,
)

@Immutable
data class TrainDetail(
  val trainNumber: String,
  val trainName: String,
  val rakeType: RakeType,
  val corridorName: String,
  val electrification: ElectrificationType,
  val averageSpeedKmh: Int,
  val maxSpeedKmh: Int,
  val distanceKm: Int,
  val halts: List<StationHalt>,
  val coaches: List<CoachPosition>,
  val polyline: List<GeoPoint>,
  val exceptionType: TrainExceptionType = TrainExceptionType.NONE,
  val exceptionSummary: String = "",
  val reroutePolyline: List<GeoPoint> = emptyList(),
  val scenicHighlight: String = "",
  val maxGradientLabel: String = "",
  val isVerifiedTrack: Boolean = false,
)

@Immutable
data class StationInfo(
  val code: String,
  val name: String,
  val regionalName: String,
  val zone: String,
  val state: String,
  val latitude: Double,
  val longitude: Double,
  val platformsCount: Int,
  val elevationMeters: Int,
  val isMajorJunction: Boolean,
)

@Immutable
data class StationBoardEntry(
  val trainNumber: String,
  val trainName: String,
  val rakeType: RakeType,
  val originCode: String,
  val destinationCode: String,
  val scheduledTimeLabel: String,
  val etaLabel: String,
  val delayMinutes: Int,
  val platformNumber: String,
  val isArrival: Boolean,
  val coachCount: Int,
  val exceptionType: TrainExceptionType = TrainExceptionType.NONE,
  val source: TelemetrySource = TelemetrySource.ESTIMATED,
  val freshness: TelemetryFreshness = TelemetryFreshness.ESTIMATED,
  val isLiveReported: Boolean = false,
  val timeBasisLabel: String = "Scheduled / Est",
)

@Immutable
data class PunctualityDayStat(
  val dayLabel: String,
  val onTimePercent: Int,
  val averageDelayMinutes: Int,
  val sampleCount: Int,
)

@Immutable
data class JourneyLogEntry(
  val id: Long = 0L,
  val trainNumber: String,
  val trainName: String,
  val fromCode: String,
  val toCode: String,
  val distanceKm: Int,
  val loggedAtMillis: Long,
  val isGpsVerified: Boolean,
  val rakeType: RakeType,
  val cellTowerSummary: String = "",
  val journeyDateLabel: String = "",
  val zoneCode: String = "",
)

@Immutable
data class SpottedStationEntry(
  val stationCode: String,
  val stationName: String,
  val spottedAtMillis: Long,
  val verifiedByGps: Boolean,
)

@Immutable
data class DestinationAlarm(
  val id: Long = 0L,
  val trainNumber: String,
  val trainName: String,
  val targetStationCode: String,
  val targetStationName: String,
  val leadMinutes: Int,
  val triggerAtMillis: Long,
  val isActive: Boolean,
  val geofenceLatitude: Double = 0.0,
  val geofenceLongitude: Double = 0.0,
  val geofenceRadiusMeters: Float = 10_000f,
)

enum class PnrLookupSource(val label: String) {
  LIVE_API("Live API"),
  CACHED("Cached"),
  IMPORTED_SMS("Imported SMS"),
  DEMO("Demo"),
}

@Immutable
@Serializable
data class PnrPassenger(
  val passengerNumber: Int = 1,
  val bookingStatus: String = "",
  val currentStatus: String = "",
  val coachCode: String = "",
  val berthNumber: Int = 0,
  val berthType: String = "",
)

@Immutable
data class PnrRecord(
  val pnrNumber: String,
  val trainNumber: String,
  val trainName: String,
  val journeyDateLabel: String,
  val fromCode: String,
  val toCode: String,
  val boardingClass: String,
  val bookingStatus: String,
  val currentStatus: String,
  val coachCode: String,
  val berthNumber: Int,
  val chartPrepared: Boolean,
  val lastCheckedMillis: Long,
  val isDemoSimulated: Boolean = false,
  val source: PnrLookupSource = if (isDemoSimulated) PnrLookupSource.DEMO else PnrLookupSource.LIVE_API,
  val passengers: List<PnrPassenger> = emptyList(),
  val quota: String = "",
  val boardingPoint: String = "",
  val reservationUpto: String = "",
  val chartStatus: String = "",
)

@Immutable
data class MultiLegItinerary(
  val id: String,
  val fromCode: String,
  val toCode: String,
  val viaCode: String,
  val firstTrainNumber: String,
  val firstTrainName: String,
  val secondTrainNumber: String,
  val secondTrainName: String,
  val layoverMinutes: Int,
  val totalDurationMinutes: Int,
  val totalDistanceKm: Int,
  val transferRiskLabel: String,
)

@Immutable
data class RailwayLandmark(
  val id: String,
  val name: String,
  val region: String,
  val corridorName: String,
  val latitude: Double,
  val longitude: Double,
  val elevationMeters: Int,
  val engineeringFact: String,
  val scenicBearing: Float,
  val replayTrack: List<GeoPoint> = emptyList(),
)

@Immutable
data class MysteryStationChallenge(
  val dateKey: String,
  val stationCode: String,
  val stationName: String,
  val zone: String,
  val cluePrimary: String,
  val clueSecondary: String,
  val clueElevationAndTrack: String,
  val options: List<String>,
  val isSolved: Boolean,
  val attemptsUsed: Int,
  val photoQuery: String = "",
)

@Immutable
data class SearchResultItem(
  val id: String,
  val title: String,
  val subtitle: String,
  val codeOrNumber: String,
  val isStation: Boolean,
)

@Immutable
data class NearbyStationDistance(
  val station: StationInfo,
  val distanceKm: Double,
)

@Immutable
data class CrossingAlert(
  val otherTrainNumber: String,
  val otherTrainName: String,
  val distanceKm: Double,
  val closingSpeedKmh: Int,
)

@Immutable
data class NearMeSummary(
  val userPoint: GeoPoint,
  val radiusKm: Int,
  val nearestStations: List<NearbyStationDistance>,
  val distanceToNearestTrackKm: Double,
  val passingTrains: List<LiveTrainTelemetry>,
)

@Immutable
sealed interface CameraMode {
  data object FreeExplore : CameraMode
  data class LockedFollow(val trainNumber: String) : CameraMode
  data class ScenicCabRide(
    val trainNumber: String,
    val pitch: Double = 62.0,
  ) : CameraMode
  data class CityOverview(val code: String, val center: GeoPoint, val zoom: Double = 12.2, val bearing: Float = 0f) : CameraMode
}

enum class RadarFilter(val label: String) {
  ALL("All"),
  VANDE_BHARAT("Vande Bharat"),
  RAJDHANI_SHATABDI("Rajdhani / Shatabdi"),
  EXPRESS("Express"),
  DELAYED("Delayed"),
  EXCEPTIONS("Exceptions"),
  NOT_RUNNING("Not Running"),
  FASTEST_NOW("Fastest Now"),
  LONGEST_ROUTES("Longest Routes"),
  BUSY_STATIONS("Busy Stations"),
  SPECIAL_TRAINS("VB & Special"),
}

fun List<LiveTrainTelemetry>.filteredBy(filter: RadarFilter): List<LiveTrainTelemetry> {
  return when (filter) {
    RadarFilter.ALL -> this
    RadarFilter.VANDE_BHARAT -> filter { it.rakeType == RakeType.VANDE_BHARAT }
    RadarFilter.RAJDHANI_SHATABDI -> filter {
      it.rakeType == RakeType.RAJDHANI_LHB || it.rakeType == RakeType.SHATABDI_LHB
    }
    RadarFilter.EXPRESS -> filter {
      it.rakeType == RakeType.EXPRESS_LHB || it.rakeType == RakeType.EXPRESS_ICF
    }
    RadarFilter.DELAYED -> filter { !it.isNotRunning && it.delayMinutes > 4 }
      .sortedByDescending { it.delayMinutes }
    RadarFilter.EXCEPTIONS -> filter { it.exceptionType != TrainExceptionType.NONE }
    RadarFilter.NOT_RUNNING -> filter { it.isNotRunning }
    RadarFilter.FASTEST_NOW -> filter { !it.isNotRunning }.sortedByDescending { it.speedKmh }
    RadarFilter.LONGEST_ROUTES -> filter { !it.isNotRunning }
      .sortedByDescending { it.trainName.contains("Vivek", true) || it.trainName.contains("Himsagar", true) || it.trainName.contains("Rajdhani", true) }
    RadarFilter.BUSY_STATIONS -> {
      val running = filter { !it.isNotRunning }
      val freq = running
        .filter { it.nextStationCode.isNotBlank() }
        .groupingBy { it.nextStationCode }
        .eachCount()
      running.sortedWith(
        compareByDescending<LiveTrainTelemetry> { freq[it.nextStationCode] ?: 0 }
          .thenBy { it.nextStationCode }
          .thenBy { it.trainNumber },
      )
    }
    RadarFilter.SPECIAL_TRAINS -> filter {
      it.rakeType == RakeType.VANDE_BHARAT || it.trainName.contains("Special", true) ||
        it.trainName.contains("Tejas", true) || it.trainName.contains("Duronto", true) ||
        it.trainName.contains("Amrit", true)
    }
  }
}

enum class DataSourceMode(val label: String) {
  SIMULATOR_ACTIVE("India Corridor Sim (Demo)"),
  LIVE_API_CONNECTED("Live API Feed"),
  OFFLINE_DEAD_RECKONING("Offline Dead-Reckoning"),
}

enum class RealMapStyle(val jsKey: String, val label: String) {
  SATELLITE_3D("SATELLITE_3D", "Satellite 3D"),
  STREET_ATLAS("STREET_ATLAS", "Street Atlas"),
  TERRAIN_3D("TERRAIN_3D", "Terrain 3D"),
}

enum class FollowCameraAngle(val jsKey: String, val label: String) {
  TAIL("TAIL", "Tail"),
  LOCO("LOCO", "Loco"),
  WINDOW("WINDOW", "Window"),
  TRACKSIDE("TRACKSIDE", "Trackside"),
  ORBIT360("ORBIT360", "360°"),
  DRONE("DRONE", "Drone"),
  MAP("MAP", "Map"),
}

enum class WindowSeatSide(val jsKey: String, val label: String) {
  LEFT("LEFT", "Left Window"),
  RIGHT("RIGHT", "Right Window"),
}

enum class PhotoCategory(val label: String) {
  ALL("All"),
  LOCOMOTIVES("Locomotives"),
  BRIDGES("Bridges"),
  HERITAGE_STATIONS("Heritage Stations"),
  MOUNTAIN_RAIL("Mountain Rail"),
}

@Immutable
data class RailPhotoItem(
  val id: String,
  val title: String,
  val subtitle: String,
  val category: PhotoCategory,
  val wikiTitle: String,
  val thumbnailUrl: String = "",
  val fullUrl: String = "",
  val attribution: String = "Wikimedia Commons · CC-BY-SA",
  val specs: String = "",
)

@Immutable
data class WeatherSnapshot(
  val conditionLabel: String = "Clear",
  val temperatureC: Int? = null,
  val fogDensity: Float = 0f,
  val rainIntensity: Float = 0f,
  val isOfflineFallback: Boolean = true,
) {
  val chipText: String
    get() = when {
      temperatureC != null -> "$conditionLabel · ${temperatureC}°C"
      isOfflineFallback -> "Offline · Clear"
      else -> conditionLabel
    }
}

@Immutable
data class RailwayStory(
  val title: String,
  val summary: String,
  val tag: String,
)

@Immutable
data class PassingPlaceInfo(
  val placeName: String = "",
  val waterName: String = "",
) {
  val hasAny: Boolean get() = placeName.isNotBlank() || waterName.isNotBlank()
}

@Immutable
data class TracksideSpotterSummary(
  val point: GeoPoint,
  val passingNow: List<LiveTrainTelemetry>,
  val justPassed: List<LiveTrainTelemetry>,
  val approachingNext: List<LiveTrainTelemetry>,
)

@Immutable
data class ZoneBadgeStatus(
  val zoneCode: String,
  val zoneName: String,
  val unlocked: Boolean,
  val ridesCount: Int,
)

@Immutable
data class OnTheMoveHighlight(
  val train: LiveTrainTelemetry,
  val regionContext: String,
)

@Immutable
data class OvernightDestination(
  val destinationCode: String,
  val destinationName: String,
  val state: String,
  val trainNumber: String,
  val trainName: String,
  val rakeType: RakeType,
  val departureTime: String,
  val arrivalTime: String,
  val durationMinutes: Int,
  val distanceKm: Int,
  val dayOffsetDelta: Int,
)

