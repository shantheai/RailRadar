package com.railradar.android.feature.radar

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.IstAtmosphere
import com.railradar.android.core.designsystem.LightingMode
import com.railradar.android.core.designsystem.LiquidGlassSurface
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.LocalReducedMotion
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.CameraMode
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.feature.explore.ExploreSection
import com.railradar.android.feature.train3d.Train3DSceneView
import com.railradar.android.feature.traindetail.TrainDetailSheet
import com.railradar.android.map3d.MapRadarController
import java.util.Locale

private enum class SheetTab(val label: String) {
  EXPLORE("Explore"),
  NEARBY("Nearby"),
  SAVED("Saved"),
}

private data class QuickJumpTarget(
  val code: String,
  val label: String,
  val point: GeoPoint,
  val zoom: Double,
)

private val QuickJumps = listOf(
  QuickJumpTarget("NDLS", "New Delhi", GeoPoint(28.6429, 77.2191), 12.2),
  QuickJumpTarget("CSMT", "Mumbai", GeoPoint(18.9398, 72.8355), 12.2),
  QuickJumpTarget("HWH", "Howrah", GeoPoint(22.5839, 88.3426), 12.2),
  QuickJumpTarget("KONKAN", "Konkan", GeoPoint(16.9939, 73.3460), 9.6),
  QuickJumpTarget("DUDH", "Dudhsagar", GeoPoint(15.3144, 74.3143), 13.0),
  QuickJumpTarget("CHENAB", "Chenab", GeoPoint(33.1506, 74.8831), 13.0),
)

@Composable
fun RadarScreen(
  viewModel: RadarViewModel,
  mapController: MapRadarController,
  onOpenStationBoard: (String) -> Unit,
  onNavigateToExplore: (ExploreSection) -> Unit,
  onOpenPassport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val ext = LocalRailRadarColors.current
  val reducedMotion = LocalReducedMotion.current
  var pendingRecenter by remember { mutableStateOf(false) }
  var selectedSheetTab by remember { mutableIntStateOf(0) }
  var sheetExpanded by remember { mutableStateOf(false) }
  var dragAccumulator by remember { mutableFloatStateOf(0f) }
  var showCreditsDialog by remember { mutableStateOf(false) }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { grants ->
    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    val recenter = pendingRecenter
    pendingRecenter = false
    viewModel.onLocationPermissionUpdated(granted = granted, autoCenter = recenter)
  }

  val gpsResolutionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      viewModel.centerOnMyLocation()
    }
  }

  LaunchedEffect(Unit) {
    viewModel.uiEvents.collect { event ->
      when (event) {
        is RadarUiEvent.FlyToUserLocation -> {
          mapController.flyToUserLocation(event.point, reducedMotion)
        }
        is RadarUiEvent.RequestLocationSettings -> {
          val req = IntentSenderRequest.Builder(event.exception.resolution).build()
          gpsResolutionLauncher.launch(req)
        }
        is RadarUiEvent.OpenExactAlarmSettings -> Unit
      }
    }
  }

  LaunchedEffect(state.statusBannerMessage) {
    if (state.statusBannerMessage != null) {
      kotlinx.coroutines.delay(3200L)
      viewModel.dismissStatusBanner()
    }
  }

  fun requestLocationAndCenter() {
    if (state.hasLocationPermission) {
      viewModel.centerOnMyLocation()
    } else {
      pendingRecenter = true
      locationPermissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        ),
      )
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    if (!state.is3DSceneActive) {
      // Single-row compact Dark Glass Top Bar (Zero Overflow)
      Column(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          LiquidGlassSurface(
            shape = RoundedCornerShape(24.dp),
            onClick = { viewModel.openFilterSheet(true) },
            modifier = Modifier
              .weight(1f, fill = false)
              .padding(end = 8.dp)
              .testTag("railradar_brand_pill"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              RadarBrandEmblem()
              Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                  text = "RailRadar",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(6.dp)
                      .clip(CircleShape)
                      .background(ext.statusOnTime),
                  )
                  Text(
                    text = if (state.selectedFilter == RadarFilter.ALL) {
                      "${state.trains.size} trains"
                    } else {
                      "${state.trains.size} · ${state.selectedFilter.label}"
                    },
                    style = TelemetryNumericStyle.copy(fontSize = 11.sp),
                    color = ext.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = "Filter live trains",
                tint = ext.onSurfaceMuted,
                modifier = Modifier.size(18.dp),
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            LiquidGlassSurface(
              shape = CircleShape,
              onClick = {
                viewModel.setLightingMode(
                  if (ext.isDark) LightingMode.DAYLIGHT_ATLAS else LightingMode.NIGHT_CAB,
                )
              },
              modifier = Modifier
                .height(48.dp)
                .testTag("top_clock_lighting_pill"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Schedule,
                  contentDescription = null,
                  tint = ext.onSurfaceMuted,
                  modifier = Modifier.size(15.dp),
                )
                Text(
                  text = IstAtmosphere.formattedIstShort(),
                  style = TelemetryNumericStyle.copy(fontSize = 12.sp),
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                  imageVector = Icons.Outlined.KeyboardArrowDown,
                  contentDescription = "Switch Day or Night map theme",
                  tint = ext.onSurfaceMuted,
                  modifier = Modifier.size(16.dp),
                )
              }
            }

            LiquidGlassSurface(
              shape = CircleShape,
              modifier = Modifier.testTag("top_filter_button"),
            ) {
              IconButton(onClick = { viewModel.openFilterSheet(true) }) {
                Icon(
                  imageVector = Icons.Outlined.Tune,
                  contentDescription = "Filter train categories",
                  modifier = Modifier.size(19.dp),
                )
              }
            }

            LiquidGlassSurface(
              shape = CircleShape,
              modifier = Modifier.testTag("radar_settings_button"),
            ) {
              IconButton(onClick = { viewModel.openSettings(true) }) {
                Icon(
                  imageVector = Icons.Outlined.Layers,
                  contentDescription = "Map layers and telemetry settings",
                  modifier = Modifier.size(19.dp),
                )
              }
            }
          }
        }

        if (state.hasRequestedInitialLocation == false && !state.hasLocationPermission) {
          LiquidGlassSurface(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("initial_location_rationale"),
            shape = MaterialTheme.shapes.medium,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Locate nearby stations and passing trains",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = viewModel::dismissInitialLocationPrompt) {
                  Text("Not now")
                }
                Button(
                  onClick = { requestLocationAndCenter() },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Allow")
                }
              }
            }
          }
        }

        if (!state.lastTelemetryError.isNullOrBlank()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = ext.statusMinorDelay.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, ext.statusMinorDelay.copy(alpha = 0.4f)),
          ) {
            Text(
              text = state.lastTelemetryError!!,
              style = MaterialTheme.typography.labelSmall,
              color = ext.statusMinorDelay,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }

      // Pinned Middle-Right 3-Button Vertical Frosted Glass Control Rail (Never Clipped)
      LiquidGlassSurface(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .padding(end = 12.dp, bottom = 90.dp)
          .testTag("right_map_controls_rail"),
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
          modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
        ) {
          IconButton(
            onClick = {
              if (state.hasLocationPermission) {
                viewModel.toggleNearMeSheet(true)
              } else {
                requestLocationAndCenter()
              }
            },
            modifier = Modifier.testTag("near_me_rail_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.LocationOn,
              contentDescription = "Nearby stations and passing trains",
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(20.dp),
            )
          }

          HorizontalDivider(
            color = ext.glassStroke,
            modifier = Modifier.width(28.dp),
          )

          IconButton(
            onClick = { requestLocationAndCenter() },
            modifier = Modifier.testTag("center_my_location_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.MyLocation,
              contentDescription = "Center on my location",
              tint = if (state.hasLocationPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(20.dp),
            )
          }

          HorizontalDivider(
            color = ext.glassStroke,
            modifier = Modifier.width(28.dp),
          )

          IconButton(
            onClick = {
              viewModel.dismissTrainInspector()
              mapController.flyToIndiaOverview(reducedMotion)
            },
            modifier = Modifier.testTag("reset_india_overview_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Public,
              contentDescription = "Reset India overview",
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      // Draggable Dark Bottom Sheet Hub + Clickable Attribution Strip cleanly above it
      if (state.selectedTrain == null) {
        Column(
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth(),
          horizontalAlignment = Alignment.End,
        ) {
          Surface(
            onClick = { showCreditsDialog = true },
            shape = RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp),
            color = ext.glassFill,
            modifier = Modifier.padding(end = 12.dp, bottom = 6.dp),
          ) {
            Text(
              text = "© OpenStreetMap · OpenFreeMap · Credits",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = ext.onSurfaceMuted,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }

          Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, ext.glassStroke),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("radar_bottom_hub"),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              // Drag handle
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                      dragAccumulator += delta
                      if (dragAccumulator < -40f) {
                        sheetExpanded = true
                        dragAccumulator = 0f
                      } else if (dragAccumulator > 40f) {
                        sheetExpanded = false
                        dragAccumulator = 0f
                      }
                    },
                  )
                  .clickable { sheetExpanded = !sheetExpanded }
                  .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
              ) {
                Box(
                  modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ext.onSurfaceMuted.copy(alpha = 0.45f)),
                )
              }

              // Search bar + Electric Blue filter square button
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = ext.surfaceElevated,
                  border = BorderStroke(1.dp, ext.glassStroke),
                  modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("radar_search_pill"),
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Search,
                      contentDescription = "Search trains or stations",
                      tint = ext.onSurfaceMuted,
                      modifier = Modifier.size(20.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                      if (state.searchQuery.isEmpty()) {
                        Text(
                          text = "Search train, station, or PNR",
                          style = MaterialTheme.typography.bodyMedium,
                          color = ext.onSurfaceMuted,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      BasicTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                          color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                          .fillMaxWidth()
                          .testTag("radar_search_input"),
                      )
                    }
                    if (state.searchQuery.isNotEmpty()) {
                      IconButton(
                        onClick = viewModel::clearSearch,
                        modifier = Modifier.testTag("clear_search_button"),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.Close,
                          contentDescription = "Clear search",
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    }
                  }
                }

                Surface(
                  onClick = { viewModel.openFilterSheet(true) },
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("search_filter_cta"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = Icons.Outlined.Tune,
                      contentDescription = "Filter map trains",
                      tint = Color.White,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
              }

              if (state.searchResults.isNotEmpty()) {
                Surface(
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_results_dropdown"),
                  shape = RoundedCornerShape(14.dp),
                  color = ext.surfaceElevated,
                  border = BorderStroke(1.dp, ext.glassStroke),
                ) {
                  Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    state.searchResults.take(5).forEachIndexed { idx, result ->
                      Row(
                        modifier = Modifier
                          .fillMaxWidth()
                          .heightIn(min = 48.dp)
                          .clickable {
                            if (result.isStation) {
                              viewModel.jumpToStationByCode(result.codeOrNumber)
                              viewModel.clearSearch()
                            } else {
                              viewModel.selectTrain(result.codeOrNumber, lockFollow = true, enter3D = true)
                              viewModel.clearSearch()
                            }
                          }
                          .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        StationCodeChip(code = result.codeOrNumber, highlighted = !result.isStation)
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = result.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                          Text(
                            text = result.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.onSurfaceMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                      if (idx < state.searchResults.take(5).lastIndex) {
                        HorizontalDivider(color = ext.glassStroke)
                      }
                    }
                  }
                }
              }

              // 3 Underlined Tabs: Explore | Nearby | Saved
              Row(modifier = Modifier.fillMaxWidth()) {
                SheetTab.entries.forEachIndexed { idx, tab ->
                  val active = selectedSheetTab == idx
                  val icon = when (tab) {
                    SheetTab.EXPLORE -> Icons.Outlined.Explore
                    SheetTab.NEARBY -> Icons.Outlined.MyLocation
                    SheetTab.SAVED -> Icons.Outlined.BookmarkBorder
                  }
                  Column(
                    modifier = Modifier
                      .weight(1f)
                      .minimumInteractiveComponentSize()
                      .clickable { selectedSheetTab = idx },
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Row(
                      modifier = Modifier.padding(vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
                        modifier = Modifier.size(16.dp),
                      )
                      Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                          fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (active) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
                      )
                    }
                    Box(
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(if (active) MaterialTheme.colorScheme.primary else ext.glassStroke),
                    )
                  }
                }
              }

              when (SheetTab.entries[selectedSheetTab]) {
                SheetTab.EXPLORE -> {
                  IndiaByRailHeroCard(
                    onExploreClick = { onNavigateToExplore(ExploreSection.LANDMARKS_FASTEST) },
                  )

                  if (sheetExpanded) {
                    Column(
                      modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState()),
                      verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item(key = "act_pnr") {
                          TactileFilterPill(
                            label = "PNR Lookup",
                            selected = false,
                            onClick = { onNavigateToExplore(ExploreSection.PNR) },
                          )
                        }
                        item(key = "act_trip") {
                          TactileFilterPill(
                            label = "Multi-Leg Planner",
                            selected = false,
                            onClick = { onNavigateToExplore(ExploreSection.TRIP_PLANNER) },
                          )
                        }
                        item(key = "act_mystery") {
                          TactileFilterPill(
                            label = "Daily Mystery",
                            selected = false,
                            onClick = { onNavigateToExplore(ExploreSection.MYSTERY) },
                          )
                        }
                        items(QuickJumps, key = { it.code }) { jump ->
                          TactileFilterPill(
                            label = jump.label,
                            selected = (state.cameraMode as? CameraMode.CityOverview)?.code == jump.code,
                            onClick = { viewModel.jumpToCityOrGhat(jump.code, jump.point, jump.zoom) },
                          )
                        }
                      }

                      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.trains.take(10), key = { it.trainNumber }) { train ->
                          TactileFilterPill(
                            label = "${train.trainNumber} · ${train.speedKmh} km/h",
                            selected = false,
                            onClick = { viewModel.selectTrain(train.trainNumber, lockFollow = true, enter3D = true) },
                            leadingContent = {
                              Icon(
                                imageVector = Icons.Outlined.Train,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary,
                              )
                            },
                            modifier = Modifier.testTag("live_train_pill_${train.trainNumber}"),
                          )
                        }
                      }
                    }
                  }
                }

                SheetTab.NEARBY -> {
                  val summary = state.nearMeSummary
                  if (summary == null) {
                    Surface(
                      shape = RoundedCornerShape(14.dp),
                      color = ext.surfaceElevated,
                      border = BorderStroke(1.dp, ext.glassStroke),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Text(
                          text = "Locate nearby railway stations and passing trains",
                          style = MaterialTheme.typography.titleSmall,
                        )
                        Button(
                          onClick = { requestLocationAndCenter() },
                          modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        ) {
                          Text("Scan Near Me (25 km / 50 km)")
                        }
                      }
                    }
                  } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(
                          text = String.format(Locale.US, "%.1f km to rail track · %d passing", summary.distanceToNearestTrackKm, summary.passingTrains.size),
                          style = TelemetryNumericStyle,
                          color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(onClick = { viewModel.toggleNearMeSheet(true) }) {
                          Text("View all")
                        }
                      }
                      summary.passingTrains.take(2).forEach { tr ->
                        Surface(
                          onClick = { viewModel.selectTrain(tr.trainNumber, lockFollow = true, enter3D = true) },
                          shape = RoundedCornerShape(12.dp),
                          color = ext.surfaceElevated,
                          border = BorderStroke(1.dp, ext.glassStroke),
                          modifier = Modifier.fillMaxWidth(),
                        ) {
                          Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                          ) {
                            Column(modifier = Modifier.weight(1f)) {
                              Text("${tr.trainNumber} · ${tr.trainName}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                              Text("${tr.speedKmh} km/h · Next ${tr.nextStationCode}", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
                            }
                            DelaySignalBadge(delayMinutes = tr.delayMinutes)
                          }
                        }
                      }
                    }
                  }
                }

                SheetTab.SAVED -> {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      OutlinedButton(
                        onClick = onOpenPassport,
                        modifier = Modifier
                          .weight(1f)
                          .heightIn(min = 48.dp),
                      ) {
                        Text("Passport & Alarms", maxLines = 1)
                      }
                      OutlinedButton(
                        onClick = viewModel::syncCacheNow,
                        modifier = Modifier
                          .weight(1f)
                          .heightIn(min = 48.dp),
                      ) {
                        Text("Sync offline", maxLines = 1)
                      }
                    }
                    Surface(
                      onClick = { onNavigateToExplore(ExploreSection.PNR) },
                      shape = RoundedCornerShape(12.dp),
                      color = ext.surfaceElevated,
                      border = BorderStroke(1.dp, ext.glassStroke),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text("Open saved PNRs & multi-leg trips", style = MaterialTheme.typography.titleSmall)
                        Text("Open ->", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // Surface 2: Dedicated Offline WebGL2 Three.js 3D Train Scene Engine
    AnimatedVisibility(
      visible = state.is3DSceneActive,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.fillMaxSize(),
    ) {
      val train3D = state.selectedTrain
      if (train3D != null) {
        Train3DSceneView(
          train = train3D,
          detail = state.selectedTrainDetail,
          isNight = ext.isDark,
          onBack = { viewModel.exit3DScene(keepSelectedOnMap = false) },
          onSwitchToMap = { viewModel.exit3DScene(keepSelectedOnMap = true) },
          onOpenAlongTheWay = { viewModel.openAlongTheWay(true) },
          onToggleLighting = viewModel::setLightingMode,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    // Train Inspector / "Along the way" drawer (shown on MapLibre follow OR over 3D Scene when tapped)
    val showDetailSheet = (!state.is3DSceneActive && state.selectedTrain != null) ||
      (state.is3DSceneActive && state.showAlongTheWaySheet && state.selectedTrain != null)

    if (showDetailSheet) {
      TrainDetailSheet(
        train = state.selectedTrain,
        detail = state.selectedTrainDetail,
        cameraMode = state.cameraMode,
        selectedCoachCode = state.selectedCoachCode,
        selectedCoachLayout = state.selectedCoachLayout,
        highlightedPnrCoach = state.highlightedPnrCoach,
        highlightedPnrBerth = state.highlightedPnrBerth,
        crossingAlert = state.crossingAlert,
        showRegionalNames = state.showRegionalNames,
        isLiveJourneyActive = state.selectedTrainNumber != null &&
          state.activeJourneyTrainNumber == state.selectedTrainNumber,
        onDismiss = {
          if (state.is3DSceneActive) {
            viewModel.openAlongTheWay(false)
          } else {
            viewModel.dismissTrainInspector()
          }
        },
        onToggleCabRide = {
          if (state.is3DSceneActive) {
            viewModel.openAlongTheWay(false)
          } else {
            viewModel.toggleCabRide()
          }
        },
        onFollowTrain = {
          viewModel.setLockedFollow()
          viewModel.openAlongTheWay(false)
        },
        onToggleLiveJourney = viewModel::toggleLiveJourneyNotification,
        onCoachClick = viewModel::selectCoach,
        onScheduleAlarm = viewModel::scheduleArrivalAlarm,
        onLogJourney = viewModel::logSelectedTrainToPassport,
        modifier = Modifier.align(Alignment.BottomCenter),
      )
    }

    state.statusBannerMessage?.let { msg ->
      Snackbar(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 72.dp, start = 16.dp, end = 16.dp),
      ) {
        Text(msg)
      }
    }
  }

  if (state.showFilterSheet) {
    RadarFilterBottomSheet(
      selectedFilter = state.selectedFilter,
      allTrains = state.allTrains,
      onSelectFilter = viewModel::onFilterSelected,
      onDismiss = { viewModel.openFilterSheet(false) },
    )
  }

  if (state.showNearMeSheet && state.nearMeSummary != null) {
    NearMeBottomSheet(
      summary = state.nearMeSummary!!,
      showRegionalNames = state.showRegionalNames,
      onRadiusChange = viewModel::setNearMeRadius,
      onSelectTrain = { trainNo ->
        viewModel.selectTrain(trainNo, lockFollow = true, enter3D = true)
      },
      onOpenStation = { code ->
        viewModel.toggleNearMeSheet(false)
        onOpenStationBoard(code)
      },
      onDismiss = { viewModel.toggleNearMeSheet(false) },
    )
  }

  if (state.showSettingsSheet) {
    TelemetrySettingsBottomSheet(
      lightingMode = state.lightingMode,
      batterySaver30Fps = state.batterySaver30Fps,
      showRegionalNames = state.showRegionalNames,
      customApiEndpoint = state.customApiEndpoint,
      customApiKey = state.customApiKey,
      apiConfigError = state.apiConfigError,
      onSelectLighting = viewModel::setLightingMode,
      onToggleBatterySaver = viewModel::setBatterySaver30Fps,
      onToggleRegionalNames = viewModel::setShowRegionalNames,
      onSaveApi = viewModel::saveCustomApi,
      onSyncNow = viewModel::syncCacheNow,
      onDismiss = { viewModel.openSettings(false) },
    )
  }

  if (showCreditsDialog) {
    OsmCreditsDialog(onDismiss = { showCreditsDialog = false })
  }
}
