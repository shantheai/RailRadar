package com.railradar.android.feature.home

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.DepartureBoard
import androidx.compose.material.icons.outlined.EventSeat
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.railradar.android.R
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.RailRadarColors
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.core.links.OfficialRailApps
import com.railradar.android.core.pnr.PnrTextParser
import com.railradar.android.domain.model.NtesExceptionCategory
import com.railradar.android.feature.explore.ExploreSection

internal val TransitCobalt = Color(0xFF3B82F6)
internal val TransitCobaltContainer = Color(0xFF1E3A5F)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  onOpenRadar: () -> Unit,
  onInspectTrainInRadar: (String) -> Unit,
  onOpenLiveStation: (String) -> Unit,
  onNavigateToExplore: (ExploreSection) -> Unit,
  onOpenPassport: () -> Unit,
  onOpenRadarSettings: () -> Unit,
  modifier: Modifier = Modifier,
  onOpenPnrWithCode: (String) -> Unit = { onNavigateToExplore(ExploreSection.PNR) },
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val ext = LocalRailRadarColors.current
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var clipboardPnr by remember { mutableStateOf<String?>(null) }
  var dismissedClipboardPnr by remember { mutableStateOf<String?>(null) }

  DisposableEffect(lifecycleOwner, context) {
    fun scanClipboard() {
      val detected = PnrTextParser.extractPnr(OfficialRailApps.peekClipboardText(context))
      clipboardPnr = if (detected != null && detected != dismissedClipboardPnr) detected else null
    }
    scanClipboard()
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) scanClipboard()
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface)
      .statusBarsPadding()
      .imePadding(),
  ) {
    HomeTopBar(
      isOnline = state.isOnline,
      onOpenMenu = { viewModel.setMenuSheetVisible(true) },
      onPingConnection = viewModel::pingLiveConnection,
    )

    AnimatedVisibility(visible = state.statusBanner != null) {
      state.statusBanner?.let { banner ->
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
          shape = RoundedCornerShape(10.dp),
          color = if (state.isOnline) ext.statusOnTime.copy(alpha = 0.14f) else ext.surfaceElevated,
          border = BorderStroke(1.dp, if (state.isOnline) ext.statusOnTime.copy(alpha = 0.35f) else ext.glassStroke),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = banner,
              style = MaterialTheme.typography.bodySmall,
              color = if (state.isOnline) ext.statusOnTime else ext.onSurfaceMuted,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = viewModel::clearStatusBanner) {
              Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Dismiss status notice",
                modifier = Modifier.size(16.dp),
                tint = ext.onSurfaceMuted,
              )
            }
          }
        }
      }
    }

    AnimatedVisibility(visible = clipboardPnr != null) {
      clipboardPnr?.let { pnr ->
        Surface(
          onClick = { onOpenPnrWithCode(pnr) },
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("home_clipboard_pnr_chip"),
          shape = RoundedCornerShape(12.dp),
          color = TransitCobaltContainer,
          border = BorderStroke(1.dp, TransitCobalt.copy(alpha = 0.55f)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.ConfirmationNumber,
              contentDescription = null,
              tint = Color(0xFF93C5FD),
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Check copied PNR ${PnrTextParser.maskPnr(pnr)}?",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = Color(0xFFE0F2FE),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = {
                dismissedClipboardPnr = pnr
                clipboardPnr = null
              },
            ) {
              Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Dismiss copied PNR chip",
                modifier = Modifier.size(16.dp),
                tint = Color(0xFF93C5FD),
              )
            }
          }
        }
      }
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 640.dp)
        .align(Alignment.CenterHorizontally),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      item(key = "trains_between") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          HomeSectionLabel("TRAINS BETWEEN STATIONS")
          TrainsBetweenCard(
            fromCode = state.fromCode,
            fromName = state.fromName,
            toCode = state.toCode,
            toName = state.toName,
            searchNearby = state.searchNearbyStations,
            onClickFrom = { viewModel.openStationPicker("FROM") },
            onClearFrom = viewModel::clearFromStation,
            onClickTo = { viewModel.openStationPicker("TO") },
            onClearTo = viewModel::clearToStation,
            onSwap = viewModel::swapStations,
            onToggleNearby = viewModel::toggleNearbyStations,
            onViewTrains = viewModel::searchTrainsBetween,
            onPlanTrip = { onNavigateToExplore(ExploreSection.TRIP_PLANNER) },
          )
        }
      }

      item(key = "live_train_status") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          HomeSectionLabel("LIVE TRAIN STATUS")
          LiveTrainSearchCard(
            query = state.liveTrainQuery,
            suggestions = state.liveTrainSuggestions,
            onQueryChanged = viewModel::onLiveTrainQueryChanged,
            onSubmit = { viewModel.submitLiveTrainQuery() },
            onSelectSuggestion = { trainNo -> viewModel.submitLiveTrainQuery(trainNo) },
          )
        }
      }

      item(key = "quick_services") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          HomeSectionLabel("QUICK SERVICES")
          QuickServicesGrid(
            onPnr = { onNavigateToExplore(ExploreSection.PNR) },
            onSeats = viewModel::openSeatsSheet,
            onFare = viewModel::openFareSheet,
            onLiveStation = { onOpenLiveStation(state.fromCode.ifBlank { "NDLS" }) },
            onAvgDelay = { viewModel.openAvgDelaySheet(state.fromCode.ifBlank { "NDLS" }) },
            onTripPlanner = { onNavigateToExplore(ExploreSection.TRIP_PLANNER) },
          )
        }
      }

      item(key = "train_exceptions") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            HomeSectionLabel("TRAIN EXCEPTION INFO")
            Row(
              modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { viewModel.openExceptionsSheet(NtesExceptionCategory.CANCELLED) }
                .padding(horizontal = 8.dp)
                .testTag("home_exceptions_view_all"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "View All",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = TransitCobalt,
              )
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                tint = TransitCobalt,
                modifier = Modifier.size(16.dp),
              )
            }
          }
          ExceptionSummaryCard(
            summary = state.exceptionSummary,
            isLoading = state.exceptionsLoading,
            isOnline = state.isOnline,
            error = state.exceptionsError,
            onSelectCategory = viewModel::openExceptionsSheet,
          )
          val summary = state.exceptionSummary
          val scanMeta = when {
            state.exceptionsLoading && summary == null -> "Scanning live NTES hub boards…"
            summary != null -> {
              "Live NTES scan (${summary.scannedStations.joinToString(", ")}) · Tap any card for details or check any train"
            }
            !state.isOnline -> "Offline · Connect to internet to scan live NTES exceptions"
            state.exceptionsError != null -> "NTES scan unavailable · Tap View All to retry or open official alerts"
            else -> "Source: National Train Enquiry System (CRIS)"
          }
          Text(
            text = scanMeta,
            style = MaterialTheme.typography.labelSmall,
            color = ext.onSurfaceMuted,
          )
        }
      }
    }
  }

  // Station Picker Sheet
  if (state.showStationPickerFor != null) {
    StationPickerSheet(
      targetLabel = if (state.showStationPickerFor == "FROM") "Select Origin Station" else "Select Destination Station",
      query = state.stationPickerQuery,
      stations = state.stationPickerResults,
      onQueryChanged = viewModel::onStationPickerQueryChanged,
      onSelectStation = viewModel::selectStationForPicker,
      onDismiss = viewModel::dismissStationPicker,
    )
  }

  // Trains Between Results Sheet
  if (state.showTrainsBetweenSheet) {
    TrainsBetweenResultsSheet(
      routeLabel = state.trainsBetweenRouteLabel,
      isLoading = state.trainsBetweenLoading,
      results = state.trainsBetweenResults,
      error = state.trainsBetweenError,
      onRetry = viewModel::searchTrainsBetween,
      onSelectTrain = { trainNo ->
        viewModel.dismissTrainsBetweenSheet()
        viewModel.fetchLiveTrainStatus(trainNo)
      },
      onTrackInRadar = { trainNo ->
        viewModel.dismissTrainsBetweenSheet()
        onInspectTrainInRadar(trainNo)
      },
      onDismiss = viewModel::dismissTrainsBetweenSheet,
    )
  }

  // Live NTES Status Sheet
  if (state.showLiveStatusSheet) {
    LiveNtesStatusSheet(
      trainNumber = state.selectedLiveTrainNo,
      isLoading = state.liveStatusLoading,
      status = state.liveStatusResult,
      exceptionInfo = state.liveStatusException,
      error = state.liveStatusError,
      onRefresh = { viewModel.fetchLiveTrainStatus(state.selectedLiveTrainNo) },
      onTrackInRadar = {
        val tNo = state.selectedLiveTrainNo
        viewModel.dismissLiveStatusSheet()
        onInspectTrainInRadar(tNo)
      },
      onDismiss = viewModel::dismissLiveStatusSheet,
    )
  }

  // Exceptions Sheet
  if (state.showExceptionsSheet) {
    TrainExceptionsSheet(
      summary = state.exceptionSummary,
      selectedCategory = state.selectedExceptionCategory,
      isLoading = state.exceptionsLoading,
      error = state.exceptionsError,
      checkTrainNo = state.exceptionCheckTrainNo,
      checkLoading = state.exceptionCheckLoading,
      checkResult = state.exceptionCheckResult,
      checkError = state.exceptionCheckError,
      onSelectCategory = viewModel::selectExceptionCategory,
      onRefreshHubs = { viewModel.refreshExceptions() },
      onCheckTrainChanged = viewModel::onExceptionCheckTrainChanged,
      onCheckTrainSubmit = viewModel::checkSingleTrainException,
      onInspectTrain = { trainNo ->
        viewModel.dismissExceptionsSheet()
        viewModel.fetchLiveTrainStatus(trainNo)
      },
      onOpenOfficialNtes = {
        com.railradar.android.core.links.OfficialRailApps.openNtes(
          context = context,
          trainNumber = state.exceptionCheckTrainNo.ifBlank { null },
        )
      },
      onDismiss = viewModel::dismissExceptionsSheet,
    )
  }

  // Avg Delay Sheet
  if (state.showAvgDelaySheet) {
    AvgDelaySheet(
      stationCode = state.avgDelayStationCode,
      isLoading = state.avgDelayLoading,
      board = state.avgDelayBoard,
      error = state.avgDelayError,
      onRefresh = { viewModel.openAvgDelaySheet(state.avgDelayStationCode) },
      onSelectStation = { viewModel.openAvgDelaySheet(it) },
      onInspectTrain = { trainNo ->
        viewModel.dismissAvgDelaySheet()
        viewModel.fetchLiveTrainStatus(trainNo)
      },
      onDismiss = viewModel::dismissAvgDelaySheet,
    )
  }

  // Seats Sheet
  if (state.showSeatsSheet) {
    SeatsQuickSheet(
      trainNo = state.seatsTrainNo,
      trainName = state.seatsTrainName,
      fromCode = state.fromCode.ifBlank { "NDLS" },
      toCode = state.toCode.ifBlank { "HWH" },
      selectedClass = state.seatsClassCode,
      selectedDayOffset = state.seatsDayOffset,
      coaches = state.seatsCoaches,
      loadingCoaches = state.seatsLoadingCoaches,
      onTrainChanged = viewModel::onSeatsTrainChanged,
      onClassSelected = viewModel::onSeatsClassSelected,
      onDaySelected = viewModel::onSeatsDaySelected,
      onOpenIrctc = {
        com.railradar.android.core.links.OfficialRailApps.openIrctcBooking(
          context = context,
          trainNumber = state.seatsTrainNo.ifBlank { null },
        )
      },
      onOpenIndianRailSeats = {
        com.railradar.android.core.links.OfficialRailApps.openUrl(
          context = context,
          url = com.railradar.android.core.links.OfficialRailApps.URL_SEAT_AVAILABILITY,
        )
      },
      onDismiss = viewModel::dismissSeatsSheet,
    )
  }

  // Fare Sheet
  if (state.showFareSheet) {
    FareEstimatorSheet(
      distanceKm = state.fareDistanceKm,
      routeHint = state.fareRouteHint,
      category = state.fareCategory,
      fareClass = state.fareClass,
      quota = state.fareQuota,
      onDistanceChanged = viewModel::onFareDistanceChanged,
      onCategorySelected = viewModel::onFareCategorySelected,
      onClassSelected = viewModel::onFareClassSelected,
      onQuotaSelected = viewModel::onFareQuotaSelected,
      onOpenOfficialFare = {
        com.railradar.android.core.links.OfficialRailApps.openFareEnquiry(
          context = context,
          trainNumber = state.selectedLiveTrainNo.ifBlank { null },
        )
      },
      onDismiss = viewModel::dismissFareSheet,
    )
  }

  var showOfficialServicesSheet by remember { mutableStateOf(false) }
  if (showOfficialServicesSheet) {
    com.railradar.android.feature.links.OfficialRailServicesSheet(
      prefillTrainNumber = state.selectedLiveTrainNo.ifBlank { null },
      prefillStationCode = state.fromCode.ifBlank { null },
      onDismiss = { showOfficialServicesSheet = false },
    )
  }

  // Menu Sheet
  if (state.showMenuSheet) {
    HomeMenuSheet(
      isOnline = state.isOnline,
      onOpenRadar = {
        viewModel.setMenuSheetVisible(false)
        onOpenRadar()
      },
      onOpenPassport = {
        viewModel.setMenuSheetVisible(false)
        onOpenPassport()
      },
      onOpenExplore = {
        viewModel.setMenuSheetVisible(false)
        onNavigateToExplore(ExploreSection.MYSTERY)
      },
      onOpenSettings = {
        viewModel.setMenuSheetVisible(false)
        onOpenRadarSettings()
      },
      onOpenOfficialServices = {
        viewModel.setMenuSheetVisible(false)
        showOfficialServicesSheet = true
      },
      onOpenAbout = {
        viewModel.setMenuSheetVisible(false)
        viewModel.setAboutDialogVisible(true)
      },
      onDismiss = { viewModel.setMenuSheetVisible(false) },
    )
  }

  if (state.showAboutDialog) {
    AlertDialog(
      onDismissRequest = { viewModel.setAboutDialogVisible(false) },
      title = { Text("About RailRadar") },
      text = {
        Text(
          "RailRadar is an independent railway companion app and is not affiliated with, endorsed by, or operated by Indian Railways, CRIS, NTES, or IRCTC.\n\n" +
            "Live train status, trains between stations, station boards, and hub exception alerts are fetched directly from official NTES (enquiry.indianrail.gov.in) when online. Fare estimates are approximate tariff calculations; always verify final fares, PNR, and seat availability on official IRCTC/Indian Railways portals.",
          style = MaterialTheme.typography.bodySmall,
        )
      },
      confirmButton = {
        TextButton(onClick = { viewModel.setAboutDialogVisible(false) }) {
          Text("Close")
        }
      },
    )
  }
}

@Composable
internal fun RailRadarLogoMark(
  modifier: Modifier = Modifier,
  contentDescription: String? = "RailRadar logo",
) {
  Box(
    modifier = modifier.clip(CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Image(
      painter = painterResource(id = R.drawable.ic_launcher_background),
      contentDescription = null,
      modifier = Modifier.fillMaxSize(),
    )
    Image(
      painter = painterResource(id = R.drawable.ic_launcher_foreground),
      contentDescription = contentDescription,
      modifier = Modifier.fillMaxSize(),
    )
  }
}

@Composable
internal fun HomeTopBar(
  isOnline: Boolean,
  onOpenMenu: () -> Unit,
  onPingConnection: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(
      onClick = onOpenMenu,
      modifier = Modifier.testTag("home_menu_button"),
    ) {
      Icon(
        imageVector = Icons.Outlined.Menu,
        contentDescription = "Open menu",
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(24.dp),
      )
    }

    RailRadarLogoMark(
      modifier = Modifier.size(32.dp),
      contentDescription = "RailRadar logo",
    )

    Spacer(Modifier.width(10.dp))

    Text(
      text = "RailRadar",
      style = MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
      ),
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )

    Surface(
      onClick = onPingConnection,
      shape = RoundedCornerShape(24.dp),
      color = ext.surfaceElevated,
      border = BorderStroke(1.dp, ext.glassStroke),
      modifier = Modifier
        .heightIn(min = 48.dp)
        .testTag("home_ntes_status_pill"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (isOnline) ext.statusOnTime else ext.statusMinorDelay),
        )
        Text(
          text = if (isOnline) "NTES Live" else "Offline",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun HomeSectionLabel(text: String) {
  val ext = LocalRailRadarColors.current
  Text(
    text = text,
    style = MaterialTheme.typography.labelMedium.copy(
      fontWeight = FontWeight.Bold,
      letterSpacing = 1.2.sp,
    ),
    color = ext.onSurfaceMuted,
  )
}

@Composable
private fun TrainsBetweenCard(
  fromCode: String,
  fromName: String,
  toCode: String,
  toName: String,
  searchNearby: Boolean,
  onClickFrom: () -> Unit,
  onClearFrom: () -> Unit,
  onClickTo: () -> Unit,
  onClearTo: () -> Unit,
  onSwap: () -> Unit,
  onToggleNearby: (Boolean) -> Unit,
  onViewTrains: () -> Unit,
  onPlanTrip: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  var swapRotationTarget by remember { mutableFloatStateOf(0f) }
  val swapRotation by animateFloatAsState(
    targetValue = swapRotationTarget,
    animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
    label = "swap_rotation",
  )

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = ext.surfaceElevated,
    border = BorderStroke(1.dp, ext.glassStroke),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
          StationEndpointRow(
            code = fromCode,
            name = fromName,
            placeholder = "Select origin station",
            ringColor = ext.statusOnTime,
            isTop = true,
            onClick = onClickFrom,
            onClear = onClearFrom,
            testTag = "home_from_station",
          )
          HorizontalDivider(
            color = ext.glassStroke,
            modifier = Modifier.padding(start = 48.dp, end = 64.dp),
          )
          StationEndpointRow(
            code = toCode,
            name = toName,
            placeholder = "Select destination station",
            ringColor = TransitCobalt,
            isTop = false,
            onClick = onClickTo,
            onClear = onClearTo,
            testTag = "home_to_station",
          )
        }

        // Vertical green-to-blue connector line with downward arrow
        Canvas(
          modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = 18.dp)
            .width(16.dp)
            .height(52.dp),
        ) {
          val cx = size.width / 2f
          drawLine(
            color = Color(0xFF10B981),
            start = Offset(cx, 6.dp.toPx()),
            end = Offset(cx, size.height * 0.45f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
          )
          drawLine(
            color = TransitCobalt,
            start = Offset(cx, size.height * 0.45f),
            end = Offset(cx, size.height - 9.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
          )
          val arrow = Path().apply {
            moveTo(cx - 4.dp.toPx(), size.height - 13.dp.toPx())
            lineTo(cx, size.height - 7.dp.toPx())
            lineTo(cx + 4.dp.toPx(), size.height - 13.dp.toPx())
          }
          drawPath(arrow, color = TransitCobalt, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }

        // Floating circular Swap button
        Surface(
          onClick = {
            swapRotationTarget += 180f
            onSwap()
          },
          shape = CircleShape,
          color = TransitCobalt,
          shadowElevation = 6.dp,
          modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 52.dp)
            .size(48.dp)
            .testTag("home_swap_stations"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Outlined.SwapVert,
              contentDescription = "Swap origin and destination stations",
              tint = Color.White,
              modifier = Modifier
                .size(22.dp)
                .rotate(swapRotation),
            )
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable { onToggleNearby(!searchNearby) }
          .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Checkbox(
          checked = searchNearby,
          onCheckedChange = onToggleNearby,
          colors = CheckboxDefaults.colors(
            checkedColor = TransitCobalt,
            uncheckedColor = ext.onSurfaceMuted,
          ),
          modifier = Modifier.testTag("home_nearby_checkbox"),
        )
        Text(
          text = "Search nearby stations",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
        )
      }

      Button(
        onClick = onViewTrains,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = TransitCobalt,
          contentColor = Color.White,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp)
          .heightIn(min = 50.dp)
          .testTag("home_view_trains_button"),
      ) {
        Text(
          text = "View Trains",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        )
        Spacer(Modifier.width(8.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      }

      Spacer(Modifier.height(14.dp))
      HorizontalDivider(color = ext.glassStroke)

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .clickable(onClick = onPlanTrip)
          .padding(horizontal = 14.dp)
          .testTag("home_plan_trip_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.AltRoute,
          contentDescription = null,
          tint = ext.onSurfaceMuted,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = "Planning a multi-city trip?",
          style = MaterialTheme.typography.bodyMedium,
          color = ext.onSurfaceMuted,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = "Plan trip",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = TransitCobalt,
        )
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
          contentDescription = null,
          tint = TransitCobalt,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

@Composable
private fun StationEndpointRow(
  code: String,
  name: String,
  placeholder: String,
  ringColor: Color,
  isTop: Boolean,
  onClick: () -> Unit,
  onClear: () -> Unit,
  testTag: String,
) {
  val ext = LocalRailRadarColors.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 66.dp)
      .clickable(onClick = onClick)
      .padding(
        start = 18.dp,
        end = 6.dp,
        top = if (isTop) 6.dp else 2.dp,
        bottom = if (isTop) 2.dp else 6.dp,
      )
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Canvas(modifier = Modifier.size(16.dp)) {
      drawCircle(
        color = ringColor,
        radius = size.minDimension / 2f - 2.dp.toPx(),
        style = Stroke(width = 3.dp.toPx()),
      )
    }
    Spacer(Modifier.width(14.dp))
    if (code.isNotBlank()) {
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = TransitCobaltContainer,
      ) {
        Text(
          text = code,
          style = TelemetryNumericStyle.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
          ),
          color = Color(0xFF93C5FD),
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
      Spacer(Modifier.width(12.dp))
      Text(
        text = name.ifBlank { code },
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      IconButton(onClick = onClear) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = "Clear station",
          tint = ext.onSurfaceMuted,
          modifier = Modifier.size(18.dp),
        )
      }
    } else {
      Text(
        text = placeholder,
        style = MaterialTheme.typography.bodyLarge,
        color = ext.onSurfaceMuted,
        modifier = Modifier
          .weight(1f)
          .padding(vertical = 12.dp),
      )
    }
  }
}

@Composable
private fun LiveTrainSearchCard(
  query: String,
  suggestions: List<com.railradar.android.domain.model.SearchResultItem>,
  onQueryChanged: (String) -> Unit,
  onSubmit: () -> Unit,
  onSelectSuggestion: (String) -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val context = LocalContext.current
  val voiceLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      val spoken = result.data
        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        ?.firstOrNull()
        .orEmpty()
      val normalized = extractVoiceSearchQuery(spoken)
      if (normalized.isNotBlank()) {
        onQueryChanged(normalized)
        if (normalized.length == 5 && normalized.all(Char::isDigit)) {
          onSelectSuggestion(normalized)
        }
      }
    }
  }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      color = ext.surfaceElevated,
      border = BorderStroke(1.dp, ext.glassStroke),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 58.dp)
          .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          if (query.isEmpty()) {
            Text(
              text = "Enter 5-digit train number or name...",
              style = MaterialTheme.typography.bodyLarge,
              color = ext.onSurfaceMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          BasicTextField(
            value = query,
            onValueChange = onQueryChanged,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
              color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(TransitCobalt),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("home_live_train_input"),
          )
        }

        IconButton(
          onClick = {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
              putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
              putExtra(RecognizerIntent.EXTRA_PROMPT, "Say train number or name (e.g. 12951 or Rajdhani)")
            }
            val started = runCatching { voiceLauncher.launch(intent) }.isSuccess
            if (!started) {
              Toast.makeText(context, "Voice search is not available on this device", Toast.LENGTH_SHORT).show()
            }
          },
          modifier = Modifier.testTag("home_voice_search_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Mic,
            contentDescription = "Voice search train",
            tint = ext.onSurfaceMuted,
            modifier = Modifier.size(20.dp),
          )
        }

        Surface(
          onClick = onSubmit,
          shape = RoundedCornerShape(12.dp),
          color = ext.surfaceSubtle,
          modifier = Modifier
            .size(48.dp)
            .testTag("home_live_train_submit"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
              contentDescription = "Check live train status",
              tint = if (query.isNotBlank()) TransitCobalt else ext.onSurfaceMuted,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }

    AnimatedVisibility(visible = suggestions.isNotEmpty()) {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.glassStroke),
      ) {
        Column {
          suggestions.forEachIndexed { idx, item ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable { onSelectSuggestion(item.codeOrNumber) }
                .padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = TransitCobaltContainer,
              ) {
                Text(
                  text = item.codeOrNumber,
                  style = TelemetryNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                  color = Color(0xFF93C5FD),
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.title,
                  style = MaterialTheme.typography.bodyMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                  Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                tint = ext.onSurfaceMuted,
                modifier = Modifier.size(16.dp),
              )
            }
            if (idx < suggestions.lastIndex) {
              HorizontalDivider(color = ext.glassStroke)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QuickServicesGrid(
  onPnr: () -> Unit,
  onSeats: () -> Unit,
  onFare: () -> Unit,
  onLiveStation: () -> Unit,
  onAvgDelay: () -> Unit,
  onTripPlanner: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = ext.surfaceElevated,
    border = BorderStroke(1.dp, ext.glassStroke),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(92.dp),
      ) {
        QuickServiceTile("PNR", Icons.Outlined.ConfirmationNumber, onPnr, "home_qs_pnr", Modifier.weight(1f))
        VerticalDivider(color = ext.glassStroke, modifier = Modifier.fillMaxHeight())
        QuickServiceTile("Seats", Icons.Outlined.EventSeat, onSeats, "home_qs_seats", Modifier.weight(1f))
        VerticalDivider(color = ext.glassStroke, modifier = Modifier.fillMaxHeight())
        QuickServiceTile("Fare", Icons.Outlined.CurrencyRupee, onFare, "home_qs_fare", Modifier.weight(1f))
      }
      HorizontalDivider(color = ext.glassStroke)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(92.dp),
      ) {
        QuickServiceTile("Live Station", Icons.Outlined.DepartureBoard, onLiveStation, "home_qs_live_station", Modifier.weight(1f))
        VerticalDivider(color = ext.glassStroke, modifier = Modifier.fillMaxHeight())
        QuickServiceTile("Avg Delay", Icons.Outlined.Schedule, onAvgDelay, "home_qs_avg_delay", Modifier.weight(1f))
        VerticalDivider(color = ext.glassStroke, modifier = Modifier.fillMaxHeight())
        QuickServiceTile("Trip Planner", Icons.AutoMirrored.Outlined.AltRoute, onTripPlanner, "home_qs_trip_planner", Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun QuickServiceTile(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxHeight()
      .clickable(onClick = onClick)
      .padding(horizontal = 6.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = TransitCobalt,
      modifier = Modifier.size(24.dp),
    )
    Spacer(Modifier.height(10.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun ExceptionSummaryCard(
  summary: com.railradar.android.domain.model.NtesExceptionSummary?,
  isLoading: Boolean,
  isOnline: Boolean,
  error: String?,
  onSelectCategory: (NtesExceptionCategory) -> Unit,
) {
  val ext = LocalRailRadarColors.current
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = ext.surfaceElevated,
    border = BorderStroke(1.dp, ext.glassStroke),
  ) {
    Column {
      if (isLoading && summary == null) {
        LinearProgressIndicator(
          modifier = Modifier
            .fillMaxWidth()
            .height(2.dp),
          color = TransitCobalt,
        )
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(88.dp),
      ) {
        ExceptionStatCell(
          countText = if (!isOnline && summary == null) "—" else summary?.cancelledCount?.toString() ?: "—",
          label = "Cancelled",
          color = ext.statusDelayed,
          onClick = { onSelectCategory(NtesExceptionCategory.CANCELLED) },
          testTag = "home_exc_cancelled",
          modifier = Modifier.weight(1f),
        )
        VerticalDivider(color = ext.glassStroke, modifier = Modifier.fillMaxHeight())
        ExceptionStatCell(
          countText = if (!isOnline && summary == null) "—" else summary?.divertedCount?.toString() ?: "—",
          label = "Diverted",
          color = ext.statusMinorDelay,
          onClick = { onSelectCategory(NtesExceptionCategory.DIVERTED) },
          testTag = "home_exc_diverted",
          modifier = Modifier.weight(1f),
        )
        VerticalDivider(color = ext.glassStroke, modifier = Modifier.fillMaxHeight())
        ExceptionStatCell(
          countText = if (!isOnline && summary == null) "—" else summary?.rescheduledCount?.toString() ?: "—",
          label = "Rescheduled",
          color = RailRadarColors.RakeVandeBharat,
          onClick = { onSelectCategory(NtesExceptionCategory.RESCHEDULED) },
          testTag = "home_exc_rescheduled",
          modifier = Modifier.weight(1f),
        )
        VerticalDivider(color = ext.glassStroke, modifier = Modifier.fillMaxHeight())
        ExceptionStatCell(
          countText = if (!isOnline && summary == null) "—" else summary?.partCancelCount?.toString() ?: "—",
          label = "Part Cancel",
          color = RailRadarColors.ExceptionDivertedAmber,
          onClick = { onSelectCategory(NtesExceptionCategory.PART_CANCEL) },
          testTag = "home_exc_part_cancel",
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun ExceptionStatCell(
  countText: String,
  label: String,
  color: Color,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val ext = LocalRailRadarColors.current
  Column(
    modifier = modifier
      .fillMaxHeight()
      .clickable(onClick = onClick)
      .padding(horizontal = 4.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      text = countText,
      style = TelemetryNumericStyle.copy(
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
      ),
      color = color,
    )
    Spacer(Modifier.height(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
      color = ext.onSurfaceMuted,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationPickerSheet(
  targetLabel: String,
  query: String,
  stations: List<com.railradar.android.domain.model.StationInfo>,
  onQueryChanged: (String) -> Unit,
  onSelectStation: (code: String, name: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val trimmedCode = query.trim().uppercase().filter(Char::isLetterOrDigit)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 540.dp)
        .padding(horizontal = 16.dp)
        .imePadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(targetLabel, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
      OutlinedTextField(
        value = query,
        onValueChange = onQueryChanged,
        placeholder = { Text("Type station name or IR code (e.g. KOJ, KNE, NDLS)") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChanged("") }) {
              Icon(Icons.Outlined.Close, contentDescription = "Clear search")
            }
          }
        },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("home_station_picker_input"),
      )

      if (trimmedCode.length in 2..6 && stations.none { it.code.equals(trimmedCode, ignoreCase = true) }) {
        Surface(
          onClick = { onSelectStation(trimmedCode, trimmedCode) },
          shape = RoundedCornerShape(12.dp),
          color = TransitCobaltContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 52.dp)
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Use station code \"$trimmedCode\" for live NTES lookup",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              color = Color(0xFF93C5FD),
            )
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
              contentDescription = null,
              tint = Color(0xFF93C5FD),
            )
          }
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        items(stations, key = { it.code }) { station ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 56.dp)
              .clickable { onSelectStation(station.code, station.name) }
              .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = TransitCobaltContainer,
            ) {
              Text(
                text = station.code,
                style = TelemetryNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = Color(0xFF93C5FD),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = station.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = listOf(station.state, station.zone).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = ext.onSurfaceMuted,
              )
            }
          }
          HorizontalDivider(color = ext.glassStroke)
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeMenuSheet(
  isOnline: Boolean,
  onOpenRadar: () -> Unit,
  onOpenPassport: () -> Unit,
  onOpenExplore: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenOfficialServices: () -> Unit = {},
  onOpenAbout: () -> Unit,
  onDismiss: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(bottom = 12.dp),
      ) {
        RailRadarLogoMark(
          modifier = Modifier.size(36.dp),
          contentDescription = "RailRadar",
        )
        Column {
          Text("RailRadar", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
          Text(
            text = if (isOnline) "Online · Live queries enabled" else "Offline · Bundled catalog ready",
            style = MaterialTheme.typography.labelSmall,
            color = if (isOnline) ext.statusOnTime else ext.statusMinorDelay,
          )
        }
      }
      MenuActionRow("Open 3D Live Radar", "Follow trains in 3D with weather & soundscape", Icons.Outlined.ViewInAr, onOpenRadar)
      MenuActionRow("My Rail Passport", "Logged journeys, spots & wake-up alarms", Icons.Outlined.Badge, onOpenPassport)
      MenuActionRow("Explore & Daily Mystery", "Photo archive, By Breakfast & trivia", Icons.Outlined.Explore, onOpenExplore)
      MenuActionRow("Map & API Settings", "Lighting, satellite source & API key", Icons.Outlined.Settings, onOpenSettings)
      MenuActionRow(
        "All Official Railway Services & 139",
        "NTES, IRCTC, RailOne, Charts, RailMadad, Food & Parcels",
        Icons.Outlined.OpenInBrowser,
        onOpenOfficialServices,
      )
      MenuActionRow(
        "Official NTES App / Portal",
        "cris.icms.ntes · enquiry.indianrail.gov.in",
        Icons.Outlined.OpenInBrowser,
        {
          onDismiss()
          com.railradar.android.core.links.OfficialRailApps.openNtes(context)
        },
      )
      MenuActionRow(
        "Official IRCTC Rail Connect",
        "cris.org.in.prs.ima · PNR & booking",
        Icons.Outlined.OpenInBrowser,
        {
          onDismiss()
          com.railradar.android.core.links.OfficialRailApps.openIrctcBooking(context)
        },
      )
      MenuActionRow(
        "Official RailOne App (CRIS)",
        "org.cris.aikyam · Replaces discontinued UTS",
        Icons.Outlined.OpenInBrowser,
        {
          onDismiss()
          com.railradar.android.core.links.OfficialRailApps.openRailOne(context)
        },
      )
      MenuActionRow("About & Disclaimer", "Independent app · data sources & privacy", Icons.Outlined.Info, onOpenAbout)
      Spacer(Modifier.height(16.dp))
    }
  }
}

@Composable
private fun MenuActionRow(
  title: String,
  subtitle: String,
  icon: ImageVector,
  onClick: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = TransitCobalt, modifier = Modifier.size(22.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
      Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
    }
    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = ext.onSurfaceMuted, modifier = Modifier.size(16.dp))
  }
}
