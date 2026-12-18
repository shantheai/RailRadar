package com.example.feature.radar

import androidx.compose.runtime.Immutable
import com.example.core.designsystem.LightingMode
import com.example.domain.model.CameraMode
import com.example.domain.model.CoachLayout
import com.example.domain.model.DataSourceMode
import com.example.domain.model.GeoPoint
import com.example.domain.model.LiveTrainTelemetry
import com.example.domain.model.RadarFilter
import com.example.domain.model.SearchResultItem
import com.example.domain.model.StationInfo
import com.example.domain.model.TrainDetail
import com.example.map3d.CorridorTrackLine

@Immutable
data class RadarUiState(
  val trains: List<LiveTrainTelemetry> = emptyList(),
  val allTrains: List<LiveTrainTelemetry> = emptyList(),
  val corridors: List<CorridorTrackLine> = emptyList(),
  val trainRoutes: Map<String, List<GeoPoint>> = emptyMap(),
  val stations: List<StationInfo> = emptyList(),
  val selectedFilter: RadarFilter = RadarFilter.ALL,
  val searchQuery: String = "",
  val searchResults: List<SearchResultItem> = emptyList(),
  val selectedTrainNumber: String? = null,
  val selectedTrainDetail: TrainDetail? = null,
  val selectedCoachCode: String? = null,
  val selectedCoachLayout: CoachLayout? = null,
  val cameraMode: CameraMode = CameraMode.FreeExplore,
  val dataSourceMode: DataSourceMode = DataSourceMode.SIMULATOR_ACTIVE,
  val isOnline: Boolean = true,
  val lightingMode: LightingMode = LightingMode.AUTO_IST,
  val batterySaver30Fps: Boolean = false,
  val customApiEndpoint: String = "",
  val customApiKey: String = "",
  val lastSyncMillis: Long = 0L,
  val showSettingsDialog: Boolean = false,
  val statusBannerMessage: String? = null,
) {
  val selectedTrain: LiveTrainTelemetry?
    get() = selectedTrainNumber?.let { no -> allTrains.firstOrNull { it.trainNumber == no } }
}
