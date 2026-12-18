package com.railradar.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DepartureBoard
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DepartureBoard
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.railradar.android.core.designsystem.LocalReducedMotion
import com.railradar.android.core.designsystem.RailRadarTheme
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.repository.UserPreferencesState
import com.railradar.android.feature.explore.ExploreScreen
import com.railradar.android.feature.explore.ExploreViewModel
import com.railradar.android.feature.passport.JourneyLogViewModel
import com.railradar.android.feature.passport.PassportScreen
import com.railradar.android.feature.radar.RadarScreen
import com.railradar.android.feature.radar.RadarViewModel
import com.railradar.android.feature.station.StationBoardScreen
import com.railradar.android.feature.station.StationBoardViewModel
import com.railradar.android.map3d.MapLibreRadarView
import com.railradar.android.map3d.MapRadarController
import kotlinx.serialization.Serializable

@Serializable data object RadarRoute
@Serializable data object StationsRoute
@Serializable data object PassportRoute
@Serializable data object ExploreRoute

private data class TopLevelDestination(
  val route: Any,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val TopDestinations = listOf(
  TopLevelDestination(RadarRoute, "Radar", Icons.Filled.Radar, Icons.Outlined.Radar, "nav_radar"),
  TopLevelDestination(StationsRoute, "Stations", Icons.Filled.DepartureBoard, Icons.Outlined.DepartureBoard, "nav_stations"),
  TopLevelDestination(PassportRoute, "Passport", Icons.Filled.Badge, Icons.Outlined.Badge, "nav_passport"),
  TopLevelDestination(ExploreRoute, "Explore", Icons.Filled.Explore, Icons.Outlined.Explore, "nav_explore"),
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as RailRadarApp).container
    setContent {
      val prefs by container.preferencesRepository.observePreferences()
        .collectAsStateWithLifecycle(initialValue = UserPreferencesState())

      RailRadarTheme(lightingMode = prefs.lightingMode) {
        RailRadarRoot(application = application, container = container)
      }
    }
  }
}

@Composable
private fun RailRadarRoot(
  application: android.app.Application,
  container: RailRadarContainer,
) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination
  val mapController = remember { MapRadarController() }
  val reducedMotion = LocalReducedMotion.current

  val radarViewModel: RadarViewModel = viewModel(factory = RadarViewModel.factory(application, container))
  val stationViewModel: StationBoardViewModel = viewModel(factory = StationBoardViewModel.factory(container))
  val passportViewModel: JourneyLogViewModel = viewModel(factory = JourneyLogViewModel.factory(container))
  val exploreViewModel: ExploreViewModel = viewModel(factory = ExploreViewModel.factory(container))

  val radarState by radarViewModel.uiState.collectAsStateWithLifecycle()
  val mapTrains by radarViewModel.mapTrainsFlow.collectAsStateWithLifecycle()
  val isRadarActive = currentDestination?.hasRoute(RadarRoute::class) ?: true

  fun navigateTab(route: Any) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 720.dp

    Scaffold(
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            windowInsets = WindowInsets.navigationBars,
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            TopDestinations.forEach { dest ->
              val selected = currentDestination?.hasRoute(dest.route::class) == true
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTab(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                    modifier = Modifier.size(22.dp),
                  )
                },
                label = { Text(dest.label, maxLines = 1) },
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            TopDestinations.forEach { dest ->
              val selected = currentDestination?.hasRoute(dest.route::class) == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTab(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                    modifier = Modifier.size(22.dp),
                  )
                },
                label = { Text(dest.label, maxLines = 1) },
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }

        Box(modifier = Modifier.fillMaxSize()) {
          // Retain MapView across top-level tabs so tiles, styles, and camera stay live (S8/S9).
          MapLibreRadarView(
            trains = mapTrains,
            corridors = radarState.corridors,
            trainRoutes = radarState.trainRoutes,
            stations = radarState.stations,
            selectedTrainNumber = radarState.selectedTrainNumber,
            cameraMode = radarState.cameraMode,
            isOnline = radarState.isOnline,
            hasLocationPermission = radarState.hasLocationPermission,
            showRegionalNames = radarState.showRegionalNames,
            batterySaver30Fps = radarState.batterySaver30Fps,
            isActiveSurface = isRadarActive,
            controller = mapController,
            onTrainSelected = { trainNo -> radarViewModel.selectTrain(trainNo, lockFollow = true) },
            onStationSelected = { stationCode ->
              stationViewModel.selectStation(stationCode)
              navigateTab(StationsRoute)
            },
            onUserPanStarted = { radarViewModel.setFreeExplore() },
            modifier = Modifier
              .fillMaxSize()
              .testTag("radar_map_canvas"),
          )

          NavHost(
            navController = navController,
            startDestination = RadarRoute,
          ) {
            composable<RadarRoute> {
              RadarScreen(
                viewModel = radarViewModel,
                mapController = mapController,
                onOpenStationBoard = { stationCode ->
                  stationViewModel.selectStation(stationCode)
                  navigateTab(StationsRoute)
                },
              )
            }
            composable<StationsRoute> {
              StationBoardScreen(
                viewModel = stationViewModel,
                onInspectTrain = { trainNo ->
                  radarViewModel.selectTrain(trainNo, lockFollow = true)
                  navigateTab(RadarRoute)
                },
              )
            }
            composable<PassportRoute> {
              PassportScreen(viewModel = passportViewModel)
            }
            composable<ExploreRoute> {
              ExploreScreen(
                viewModel = exploreViewModel,
                onInspectTrainWithPnr = { trainNo, coachCode, berthNumber ->
                  radarViewModel.selectTrain(
                    trainNumber = trainNo,
                    lockFollow = true,
                    pnrCoachCode = coachCode,
                    pnrBerthNumber = berthNumber,
                  )
                  navigateTab(RadarRoute)
                },
                onFlyToLandmark = { landmark ->
                  radarViewModel.jumpToCityOrGhat(
                    code = landmark.id,
                    center = GeoPoint(landmark.latitude, landmark.longitude),
                    zoom = 13.0,
                    bearing = landmark.scenicBearing,
                  )
                  navigateTab(RadarRoute)
                  mapController.flyToPoint(
                    point = GeoPoint(landmark.latitude, landmark.longitude),
                    zoom = 13.0,
                    tilt = 60.0,
                    bearing = landmark.scenicBearing,
                    reducedMotion = reducedMotion,
                  )
                },
              )
            }
          }
        }
      }
    }
  }
}
