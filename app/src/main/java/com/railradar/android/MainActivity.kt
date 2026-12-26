package com.railradar.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DepartureBoard
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DepartureBoard
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.LocalReducedMotion
import com.railradar.android.core.designsystem.RailRadarTheme
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.repository.UserPreferencesState
import com.railradar.android.feature.explore.ExploreScreen
import com.railradar.android.feature.explore.ExploreSection
import com.railradar.android.feature.explore.ExploreViewModel
import com.railradar.android.feature.home.HomeScreen
import com.railradar.android.feature.home.HomeViewModel
import com.railradar.android.feature.passport.JourneyLogViewModel
import com.railradar.android.feature.passport.PassportScreen
import com.railradar.android.feature.radar.RadarScreen
import com.railradar.android.feature.radar.RadarViewModel
import com.railradar.android.feature.station.StationBoardScreen
import com.railradar.android.feature.station.StationBoardViewModel
import com.railradar.android.map3d.UnifiedMapController
import com.railradar.android.map3d.UnifiedMapEngineView
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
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
  val badgeLabel: String? = null,
)

private val TopDestinations = listOf(
  TopLevelDestination(HomeRoute, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
  TopLevelDestination(RadarRoute, "Radar", Icons.Filled.DirectionsTransit, Icons.Outlined.DirectionsTransit, "nav_radar", badgeLabel = "3D"),
  TopLevelDestination(StationsRoute, "Stations", Icons.Filled.DepartureBoard, Icons.Outlined.DepartureBoard, "nav_stations"),
  TopLevelDestination(ExploreRoute, "Explore", Icons.Filled.Explore, Icons.Outlined.Explore, "nav_explore"),
  TopLevelDestination(PassportRoute, "Passport", Icons.Filled.Badge, Icons.Outlined.Badge, "nav_passport"),
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    val container = (application as RailRadarApp).container
    setContent {
      val prefs by container.preferencesRepository.observePreferences()
        .collectAsStateWithLifecycle(initialValue = UserPreferencesState())

      RailRadarTheme(lightingMode = prefs.lightingMode) {
        val isNight = LocalRailRadarColors.current.isDark
        DisposableEffect(isNight) {
          enableEdgeToEdge(
            statusBarStyle = if (isNight) {
              SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
              SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
            navigationBarStyle = if (isNight) {
              SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
              SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
          )
          onDispose {}
        }

        var pendingCrashLog by remember {
          mutableStateOf(CrashLogStore.read(this@MainActivity))
        }
        RailRadarRoot(application = application, container = container)
        pendingCrashLog?.let { crashText ->
          AlertDialog(
            onDismissRequest = {
              CrashLogStore.clear(this@MainActivity)
              pendingCrashLog = null
            },
            title = { Text("Previous Crash Log") },
            text = {
              androidx.compose.foundation.layout.Column(
                modifier = Modifier.padding(top = 4.dp),
              ) {
                Text(
                  text = "RailRadar stopped unexpectedly on the last run. Copy this log to help fix the exact error.",
                  style = MaterialTheme.typography.bodySmall,
                )
                Box(
                  modifier = Modifier
                    .padding(top = 8.dp)
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                ) {
                  Text(
                    text = crashText,
                    style = MaterialTheme.typography.labelSmall,
                  )
                }
              }
            },
            confirmButton = {
              TextButton(
                onClick = {
                  com.railradar.android.core.links.OfficialRailApps.copyToClipboard(
                    this@MainActivity,
                    "RailRadar Crash Log",
                    crashText,
                  )
                  CrashLogStore.clear(this@MainActivity)
                  pendingCrashLog = null
                },
              ) {
                Text("Copy & Dismiss")
              }
            },
            dismissButton = {
              TextButton(
                onClick = {
                  CrashLogStore.clear(this@MainActivity)
                  pendingCrashLog = null
                },
              ) {
                Text("Dismiss")
              }
            },
          )
        }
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
  val mapController = remember { UnifiedMapController() }
  val reducedMotion = LocalReducedMotion.current
  val ext = LocalRailRadarColors.current

  val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(container))
  val radarViewModel: RadarViewModel = viewModel(factory = RadarViewModel.factory(application, container))
  val stationViewModel: StationBoardViewModel = viewModel(factory = StationBoardViewModel.factory(container))
  val passportViewModel: JourneyLogViewModel = viewModel(factory = JourneyLogViewModel.factory(container))
  val exploreViewModel: ExploreViewModel = viewModel(factory = ExploreViewModel.factory(container))

  val radarState by radarViewModel.uiState.collectAsStateWithLifecycle()
  val isRadarActive = currentDestination?.hasRoute(RadarRoute::class) == true
  val hideNavChrome = isRadarActive && radarState.is3DSceneActive

  fun navigateTab(route: Any) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  val navItemColors = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
    unselectedIconColor = ext.onSurfaceMuted,
    unselectedTextColor = ext.onSurfaceMuted,
  )

  val railItemColors = NavigationRailItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
    unselectedIconColor = ext.onSurfaceMuted,
    unselectedTextColor = ext.onSurfaceMuted,
  )

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 720.dp

    Scaffold(
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (!useRail && !hideNavChrome) {
          NavigationBar(
            windowInsets = WindowInsets.navigationBars,
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
          ) {
            TopDestinations.forEach { dest ->
              val selected = currentDestination?.hasRoute(dest.route::class) == true
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTab(dest.route) },
                colors = navItemColors,
                icon = {
                  NavDestinationIcon(
                    dest = dest,
                    selected = selected,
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
        if (useRail && !hideNavChrome) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            TopDestinations.forEach { dest ->
              val selected = currentDestination?.hasRoute(dest.route::class) == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTab(dest.route) },
                colors = railItemColors,
                icon = {
                  NavDestinationIcon(
                    dest = dest,
                    selected = selected,
                  )
                },
                label = { Text(dest.label, maxLines = 1) },
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }

        Box(modifier = Modifier.fillMaxSize()) {
          val liveIstMinuteBucket by produceState(
            initialValue = currentIstHourFloat(),
          ) {
            while (true) {
              kotlinx.coroutines.delay(60_000L)
              value = currentIstHourFloat()
            }
          }
          val ambientHour = radarState.scrubbedHour ?: liveIstMinuteBucket
          RadarMapHost(
            radarViewModel = radarViewModel,
            radarState = radarState,
            isNight = ext.isDark,
            ambientHour = ambientHour,
            isRadarActive = isRadarActive,
            mapController = mapController,
            onStationSelected = { stationCode ->
              stationViewModel.selectStation(stationCode)
              navigateTab(StationsRoute)
            },
          )

          NavHost(
            navController = navController,
            startDestination = HomeRoute,
          ) {
            composable<HomeRoute> {
              HomeScreen(
                viewModel = homeViewModel,
                onOpenRadar = { navigateTab(RadarRoute) },
                onInspectTrainInRadar = { trainNo ->
                  radarViewModel.selectTrain(trainNo, lockFollow = true, enter3D = true)
                  navigateTab(RadarRoute)
                },
                onOpenLiveStation = { stationCode ->
                  stationViewModel.selectStation(stationCode)
                  navigateTab(StationsRoute)
                },
                onNavigateToExplore = { section ->
                  exploreViewModel.selectSection(section)
                  navigateTab(ExploreRoute)
                },
                onOpenPassport = { navigateTab(PassportRoute) },
                onOpenRadarSettings = {
                  navigateTab(RadarRoute)
                  radarViewModel.openSettings(true)
                },
                onOpenPnrWithCode = { pnr ->
                  exploreViewModel.onPnrInputChanged(pnr)
                  exploreViewModel.selectSection(ExploreSection.PNR)
                  navigateTab(ExploreRoute)
                },
              )
            }
            composable<RadarRoute> {
              RadarScreen(
                viewModel = radarViewModel,
                mapController = mapController,
                onOpenStationBoard = { stationCode ->
                  stationViewModel.selectStation(stationCode)
                  navigateTab(StationsRoute)
                },
                onNavigateToExplore = { section ->
                  exploreViewModel.selectSection(section)
                  navigateTab(ExploreRoute)
                },
                onOpenPassport = { navigateTab(PassportRoute) },
              )
            }
            composable<StationsRoute> {
              StationBoardScreen(
                viewModel = stationViewModel,
                onInspectTrain = { trainNo ->
                  radarViewModel.selectTrain(trainNo, lockFollow = true, enter3D = true)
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
                    enter3D = coachCode == null,
                    pnrCoachCode = coachCode,
                    pnrBerthNumber = berthNumber,
                  )
                  navigateTab(RadarRoute)
                },
                onOpenApiSettings = {
                  navigateTab(RadarRoute)
                  radarViewModel.openSettings(true)
                },
                onFlyToLandmark = { landmark ->
                  navigateTab(RadarRoute)
                  if (landmark.replayTrack.size >= 2) {
                    radarViewModel.startScenicReplay(landmark)
                    mapController.startScenicReplay(
                      track = landmark.replayTrack,
                      rakeType = if (landmark.id.contains("nilgiri") || landmark.id.contains("batasia")) "EXPRESS_ICF" else "VANDE_BHARAT",
                      title = landmark.name,
                    )
                  } else {
                    radarViewModel.jumpToCityOrGhat(
                      code = landmark.id,
                      center = GeoPoint(landmark.latitude, landmark.longitude),
                      zoom = 14.5,
                      bearing = landmark.scenicBearing,
                    )
                  }
                },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RadarMapHost(
  radarViewModel: RadarViewModel,
  radarState: com.railradar.android.feature.radar.RadarUiState,
  isNight: Boolean,
  ambientHour: Float,
  isRadarActive: Boolean,
  mapController: UnifiedMapController,
  onStationSelected: (String) -> Unit,
) {
  val mapTrains = if (isRadarActive) {
    radarViewModel.mapTrainsFlow.collectAsStateWithLifecycle().value
  } else {
    emptyList()
  }
  val attribBottomPx = with(androidx.compose.ui.platform.LocalDensity.current) {
    (if (radarState.is3DSceneActive) 108.dp else 132.dp).roundToPx()
  }
  UnifiedMapEngineView(
    trains = mapTrains,
    corridors = radarState.corridors,
    trainRoutes = radarState.trainRoutes,
    stations = radarState.stations,
    stationDelays = radarState.stationDelays,
    passportJourneys = radarState.passportJourneys,
    selectedTrainNumber = radarState.selectedTrainNumber,
    mapStyle = radarState.mapStyle,
    isNight = isNight,
    ambientHour = ambientHour,
    isOnline = radarState.isOnline,
    showRegionalNames = radarState.showRegionalNames,
    showPassportOverlay = radarState.showPassportOverlay,
    showDelayOverlay = radarState.showDelayOverlay,
    isActiveSurface = isRadarActive,
    isCinemaActive = radarState.is3DSceneActive && radarState.mapStyle == com.railradar.android.domain.model.RealMapStyle.TERRAIN_3D,
    controller = mapController,
    onTrainSelected = { trainNo ->
      radarViewModel.selectTrain(trainNo, lockFollow = true, enter3D = true)
    },
    onStationSelected = onStationSelected,
    onMapLongPress = { point ->
      radarViewModel.onMapLongPressed(point)
    },
    onPassingPlace = { info ->
      radarViewModel.updatePassingPlace(info)
    },
    onUserPanStarted = {
      radarViewModel.setFreeExplore()
    },
    onEngineError = { err ->
      radarViewModel.showStatusBanner(err)
    },
    attributionBottomOffsetPx = attribBottomPx,
    satelliteProvider = radarState.satelliteProvider,
    batterySaver30Fps = radarState.batterySaver30Fps,
    modifier = Modifier
      .fillMaxSize()
      .testTag("radar_map_canvas"),
  )
}

@Composable
private fun NavDestinationIcon(
  dest: TopLevelDestination,
  selected: Boolean,
) {
  Box(contentAlignment = Alignment.Center) {
    Icon(
      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
      contentDescription = dest.label,
      modifier = Modifier.size(22.dp),
    )
    dest.badgeLabel?.let { badge ->
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = 12.dp, y = (-6).dp)
          .background(
            color = androidx.compose.ui.graphics.Color(0xFF3B82F6),
            shape = RoundedCornerShape(5.dp),
          )
          .padding(horizontal = 3.dp, vertical = 1.dp),
      ) {
        Text(
          text = badge,
          fontSize = 8.sp,
          lineHeight = 9.sp,
          fontWeight = FontWeight.Bold,
          color = androidx.compose.ui.graphics.Color.White,
        )
      }
    }
  }
}

private fun currentIstHourFloat(): Float {
  val now = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Kolkata"))
  return now.hour + now.minute / 60f
}

