package com.railradar.android.feature.radar

import androidx.compose.runtime.Immutable
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.CoachLayout
import com.railradar.android.domain.model.CrossingAlert
import com.railradar.android.domain.model.DataSourceMode
import com.railradar.android.domain.model.FollowCameraAngle
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.JourneyLogEntry
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.NearMeSummary
import com.railradar.android.domain.model.OnTheMoveHighlight
import com.railradar.android.domain.model.PassingPlaceInfo
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.domain.model.RailPhotoItem
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.RealMapStyle
import com.railradar.android.domain.model.SearchResultItem
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.TracksideSpotterSummary
import com.railradar.android.domain.model.TrainDetail
import com.railradar.android.domain.model.WeatherSnapshot
import com.railradar.android.domain.model.WindowSeatSide
import com.railradar.android.domain.repository.SavedBookmark
import com.railradar.android.map3d.CorridorTrackLine

@Immutable
data class RadarUiState(
  val trains: List<LiveTrainTelemetry> = emptyList(),
  val allTrains: List<LiveTrainTelemetry> = emptyList(),
  val corridors: List<CorridorTrackLine> = emptyList(),
  val trainRoutes: Map<String, List<GeoPoint>> = emptyMap(),
  val stations: List<StationInfo> = emptyList(),
  val stationDelays: Map<String, Int> = emptyMap(),
  val passportJourneys: List<JourneyLogEntry> = emptyList(),
  val onTheMoveHighlights: List<OnTheMoveHighlight> = emptyList(),
  val selectedFilter: RadarFilter = RadarFilter.ALL,
  val searchQuery: String = "",
  val searchResults: List<SearchResultItem> = emptyList(),
  val nlpSearchSummary: String? = null,
  val nlpMatchedTrains: List<LiveTrainTelemetry> = emptyList(),
  val selectedTrainNumber: String? = null,
  val selectedTrainDetail: TrainDetail? = null,
  val selectedCoachCode: String? = null,
  val selectedCoachLayout: CoachLayout? = null,
  val highlightedPnrCoach: String? = null,
  val highlightedPnrBerth: Int? = null,
  val crossingAlert: CrossingAlert? = null,
  val cameraMode: CameraMode = CameraMode.FreeExplore,
  val mapStyle: RealMapStyle = RealMapStyle.STREET_ATLAS,
  val followCameraAngle: FollowCameraAngle = FollowCameraAngle.TAIL,
  val windowSeatSide: WindowSeatSide = WindowSeatSide.LEFT,
  val isSoundMuted: Boolean = false,
  val routeScrubberRatio: Float? = null,
  val liveWeather: WeatherSnapshot = WeatherSnapshot(),
  val followedTrainPhoto: RailPhotoItem? = null,
  val showPhotoModal: Boolean = false,
  val passingPlace: PassingPlaceInfo = PassingPlaceInfo(),
  val activeScenicReplay: RailwayLandmark? = null,
  val tracksideSpotter: TracksideSpotterSummary? = null,
  val scrubbedHour: Float? = null,
  val isMapTimePlaying: Boolean = false,
  val mapTimeSpeedMult: Int = 60,
  val showTimeScrubber: Boolean = false,
  val showPassportOverlay: Boolean = false,
  val showDelayOverlay: Boolean = false,
  val showLayerPopover: Boolean = false,
  val dataSourceMode: DataSourceMode = DataSourceMode.SIMULATOR_ACTIVE,
  val lastTelemetryError: String? = null,
  val isOnline: Boolean = true,
  val lightingMode: LightingMode = LightingMode.AUTO_IST,
  val batterySaver30Fps: Boolean = false,
  val satelliteProvider: String = "ESRI",
  val savedBookmarks: List<SavedBookmark> = emptyList(),
  val minSpeedFilterKmh: Int = 0,
  val movingOnlyFilter: Boolean = false,
  val customApiEndpoint: String = "",
  val customApiKeyHint: String = "",
  val hasCustomApiKey: Boolean = false,
  val apiConfigError: String? = null,
  val lastSyncMillis: Long = 0L,
  val hasRequestedInitialLocation: Boolean? = null,
  val hasLocationPermission: Boolean = false,
  val showRegionalNames: Boolean = true,
  val activeJourneyTrainNumber: String = "",
  val nearMeRadiusKm: Int = 25,
  val nearMeSummary: NearMeSummary? = null,
  val showNearMeSheet: Boolean = false,
  val showSettingsSheet: Boolean = false,
  val showFilterSheet: Boolean = false,
  val showNetworkUpdatesSheet: Boolean = false,
  val showAlongTheWaySheet: Boolean = false,
  val statusBannerMessage: String? = null,
) {
  val selectedTrain: LiveTrainTelemetry?
    get() = selectedTrainNumber?.let { no -> allTrains.firstOrNull { it.trainNumber == no } }

  val is3DSceneActive: Boolean
    get() = (cameraMode is CameraMode.ScenicCabRide && selectedTrain != null) || activeScenicReplay != null

  val totalPassportDistanceKm: Int
    get() = passportJourneys.sumOf { it.distanceKm }
}
