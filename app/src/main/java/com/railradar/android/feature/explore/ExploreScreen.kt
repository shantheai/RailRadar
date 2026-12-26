package com.railradar.android.feature.explore

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.core.links.OfficialRailApps
import com.railradar.android.core.pnr.PnrTextParser
import com.railradar.android.core.share.ShareCardExporter
import com.railradar.android.domain.model.PhotoCategory
import com.railradar.android.domain.model.PnrLookupSource
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.feature.radar.PhotoSpecsDialog
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
  viewModel: ExploreViewModel,
  onInspectTrainWithPnr: (trainNumber: String, coachCode: String?, berthNumber: Int?) -> Unit,
  onFlyToLandmark: (RailwayLandmark) -> Unit,
  onOpenApiSettings: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val ext = LocalRailRadarColors.current
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  var stationPickerTarget by remember { mutableStateOf<String?>(null) }
  var showOfficialServicesSheet by remember { mutableStateOf(false) }
  var showOfficialPnrWebSheet by remember { mutableStateOf(false) }
  var showSmsImportDialog by remember { mutableStateOf(false) }
  var smsImportText by remember { mutableStateOf("") }
  var revealedPnrs by remember { mutableStateOf<Set<String>>(emptySet()) }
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

  val apiConfigured = state.customApiEndpoint.isNotBlank()
  val apiHost = remember(state.customApiEndpoint) {
    runCatching { java.net.URI(state.customApiEndpoint.trim()).host.orEmpty() }.getOrDefault("")
  }.ifBlank { state.customApiEndpoint }
  val hasIrctcApp = remember(context) {
    OfficialRailApps.isInstalled(context, OfficialRailApps.PKG_IRCTC)
  }
  val hasRailOneApp = remember(context) {
    OfficialRailApps.isInstalled(context, OfficialRailApps.PKG_RAILONE)
  }

  LaunchedEffect(state.section, state.pnrAutoRefresh, state.customApiEndpoint, state.savedPnrs.size) {
    if (state.section == ExploreSection.PNR &&
      state.pnrAutoRefresh &&
      state.customApiEndpoint.isNotBlank() &&
      state.savedPnrs.isNotEmpty()
    ) {
      while (true) {
        delay(60_000L)
        viewModel.refreshAllPnrs()
      }
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface)
      .statusBarsPadding()
      .imePadding()
      .padding(top = 12.dp),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = "Passenger & Discovery Hub",
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "PNR, By Breakfast, transfers, Photo Archive & Daily Mystery",
        style = MaterialTheme.typography.bodySmall,
        color = ext.onSurfaceMuted,
      )
    }

    Spacer(Modifier.height(10.dp))

    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(ExploreSection.entries, key = { it.name }) { sec ->
        TactileFilterPill(
          label = sec.label,
          selected = state.section == sec,
          onClick = { viewModel.selectSection(sec) },
          modifier = Modifier.testTag("explore_tab_${sec.name.lowercase()}"),
        )
      }
    }

    Spacer(Modifier.height(12.dp))

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      when (state.section) {
        ExploreSection.TRAINS_BETWEEN -> {
          item(key = "trains_between_section") {
            TrainsBetweenSection(
              viewModel = viewModel,
              onInspectTrain = { trainNo -> onInspectTrainWithPnr(trainNo, null, null) },
            )
          }
        }
        ExploreSection.PNR -> {
          item(key = "pnr_connection_banner") {
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("pnr_api_status_card"),
              shape = MaterialTheme.shapes.medium,
              color = if (apiConfigured) ext.statusOnTime.copy(alpha = 0.1f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
              border = BorderStroke(
                1.dp,
                (if (apiConfigured) ext.statusOnTime else MaterialTheme.colorScheme.primary).copy(alpha = 0.4f),
              ),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = if (apiConfigured) "Real-time PNR API Connected" else "Instant Live PNR (No Key Needed)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (apiConfigured) ext.statusOnTime else MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = if (apiConfigured) {
                      "$apiHost${if (state.hasCustomApiKey) " · API key saved" else " · No API key"}"
                    } else {
                      "Opens official Indian Railways PNR right inside RailRadar — just solve the quick captcha. Optional API key in Settings."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.onSurfaceMuted,
                  )
                }
                TextButton(
                  onClick = onOpenApiSettings,
                  modifier = Modifier.testTag("pnr_configure_api_button"),
                ) {
                  Text(if (apiConfigured) "API" else "API Key")
                }
              }
            }
          }

          item(key = "pnr_lookup") {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text("10-digit PNR tracker (real-time + offline cache)", style = MaterialTheme.typography.titleSmall)
                if (clipboardPnr != null && clipboardPnr != state.pnrInput) {
                  val clipPnr = clipboardPnr!!
                  Surface(
                    onClick = { viewModel.onPnrInputChanged(clipPnr) },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("pnr_clipboard_chip"),
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = "Use copied PNR ${PnrTextParser.maskPnr(clipPnr)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                      )
                      IconButton(
                        onClick = {
                          dismissedClipboardPnr = clipPnr
                          clipboardPnr = null
                        },
                      ) {
                        Icon(
                          Icons.Outlined.Close,
                          contentDescription = "Dismiss copied PNR",
                          modifier = Modifier.size(16.dp),
                          tint = MaterialTheme.colorScheme.primary,
                        )
                      }
                    }
                  }
                }
                OutlinedTextField(
                  value = state.pnrInput,
                  onValueChange = viewModel::onPnrInputChanged,
                  label = { Text("Enter 10-digit PNR") },
                  isError = state.pnrError != null,
                  supportingText = state.pnrError?.let { err -> { Text(err) } },
                  textStyle = TelemetryNumericStyle,
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pnr_input"),
                )
                state.pnrNotice?.let { notice ->
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ext.statusOnTime.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, ext.statusOnTime.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = notice,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.statusOnTime,
                        modifier = Modifier.weight(1f),
                      )
                      IconButton(onClick = viewModel::clearPnrNotice) {
                        Icon(Icons.Outlined.Close, contentDescription = "Dismiss notice", modifier = Modifier.size(14.dp), tint = ext.statusOnTime)
                      }
                    }
                  }
                }
                if (state.pnrIsLoading) {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Button(
                  onClick = {
                    if (state.pnrInput.length != 10) {
                      viewModel.checkPnr()
                    } else if (apiConfigured) {
                      viewModel.checkPnr()
                    } else {
                      showOfficialPnrWebSheet = true
                    }
                  },
                  enabled = !state.pnrIsLoading,
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("check_pnr_button"),
                ) {
                  Text(
                    when {
                      state.pnrIsLoading -> "Checking live PNR…"
                      apiConfigured -> "Check live PNR status"
                      else -> "Check Live Official PNR (In-App)"
                    },
                  )
                }
                if (apiConfigured) {
                  OutlinedButton(
                    onClick = {
                      if (state.pnrInput.length != 10) viewModel.checkPnr()
                      else showOfficialPnrWebSheet = true
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 44.dp)
                      .testTag("pnr_open_in_app_official"),
                  ) {
                    Text("Check on Official Portal (In-App)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
                OutlinedButton(
                  onClick = {
                    smsImportText = OfficialRailApps.peekClipboardText(context).orEmpty()
                    showSmsImportDialog = true
                  },
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .testTag("pnr_import_sms_button"),
                ) {
                  Text("Import IRCTC SMS / Ticket Text", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedButton(
                    onClick = { OfficialRailApps.openIrctcPnr(context, state.pnrInput) },
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = 44.dp)
                      .testTag("pnr_open_irctc_app"),
                  ) {
                    Text(if (hasIrctcApp) "IRCTC App" else "IRCTC Web", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                  OutlinedButton(
                    onClick = { OfficialRailApps.openIndianRailPnrWeb(context, state.pnrInput) },
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = 44.dp)
                      .testTag("pnr_open_indianrail_web"),
                  ) {
                    Text("indianrail.gov.in", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
                OutlinedButton(
                  onClick = { OfficialRailApps.openRailOne(context, state.pnrInput) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .testTag("pnr_open_railone_app"),
                ) {
                  Text(
                    text = if (hasRailOneApp) "Open Official RailOne App (copies PNR)" else "Get Official RailOne App (CRIS)",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                OutlinedButton(
                  onClick = { showOfficialServicesSheet = true },
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .testTag("pnr_open_official_services"),
                ) {
                  Text(
                    text = "All Official Railway Services & 139",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          if (state.savedPnrs.isNotEmpty() && apiConfigured) {
            item(key = "pnr_live_controls") {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                TactileFilterPill(
                  label = if (state.pnrAutoRefresh) "Auto-refresh 60s ON" else "Auto-refresh 60s",
                  selected = state.pnrAutoRefresh,
                  onClick = viewModel::togglePnrAutoRefresh,
                  modifier = Modifier.testTag("pnr_auto_refresh_toggle"),
                )
                TextButton(
                  onClick = viewModel::refreshAllPnrs,
                  enabled = !state.pnrIsLoading,
                  modifier = Modifier.testTag("pnr_refresh_all_button"),
                ) {
                  Text("Refresh all (${state.savedPnrs.size})")
                }
              }
            }
          }

          if (state.savedPnrs.isEmpty()) {
            item(key = "pnr_empty") {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.glassStroke),
              ) {
                Text(
                  text = "Enter a 10-digit PNR above. Live results cache locally in Room for zero-signal corridors, and tapping IRCTC App / indianrail.gov.in copies your PNR automatically.",
                  style = MaterialTheme.typography.bodySmall,
                  color = ext.onSurfaceMuted,
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          } else {
            items(state.savedPnrs, key = { it.pnrNumber }) { pnr ->
              val primaryConfirmed = pnr.passengers.firstOrNull {
                it.coachCode.isNotBlank() && it.berthNumber > 0
              } ?: if (pnr.coachCode.isNotBlank() && pnr.berthNumber > 0) {
                com.railradar.android.domain.model.PnrPassenger(
                  passengerNumber = 1,
                  bookingStatus = pnr.bookingStatus,
                  currentStatus = pnr.currentStatus,
                  coachCode = pnr.coachCode,
                  berthNumber = pnr.berthNumber,
                )
              } else {
                null
              }
              val checkedAgoLabel = remember(pnr.lastCheckedMillis) {
                if (pnr.lastCheckedMillis <= 0L) "" else {
                  val sec = ((System.currentTimeMillis() - pnr.lastCheckedMillis) / 1000L).coerceAtLeast(0L)
                  when {
                    sec < 60L -> "Checked ${sec}s ago"
                    sec < 3600L -> "Checked ${sec / 60L}m ago"
                    else -> "Checked ${sec / 3600L}h ago"
                  }
                }
              }
              Surface(
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("pnr_card_${pnr.pnrNumber}"),
                shape = MaterialTheme.shapes.medium,
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.glassStroke),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  val isRevealed = pnr.pnrNumber in revealedPnrs
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.weight(1f),
                    ) {
                      Text(
                        text = if (isRevealed) "PNR ${pnr.pnrNumber}" else "PNR ${PnrTextParser.maskPnr(pnr.pnrNumber)}",
                        style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                      )
                      val pnrBadgeColor = when (pnr.source) {
                        PnrLookupSource.LIVE_API -> ext.statusOnTime
                        PnrLookupSource.CACHED -> MaterialTheme.colorScheme.primary
                        PnrLookupSource.IMPORTED_SMS -> Color(0xFF38BDF8)
                        PnrLookupSource.DEMO -> ext.statusMinorDelay
                      }
                      Text(
                        text = pnr.source.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = pnrBadgeColor,
                        modifier = Modifier
                          .clip(RoundedCornerShape(4.dp))
                          .background(pnrBadgeColor.copy(alpha = 0.14f))
                          .padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                    TextButton(
                      onClick = {
                        revealedPnrs = if (isRevealed) revealedPnrs - pnr.pnrNumber else revealedPnrs + pnr.pnrNumber
                      },
                      modifier = Modifier.testTag("pnr_toggle_mask_${pnr.pnrNumber}"),
                    ) {
                      Text(if (isRevealed) "Hide" else "Show", style = MaterialTheme.typography.labelSmall)
                    }
                  }
                  if (pnr.chartStatus.isNotBlank()) {
                    Text(
                      text = pnr.chartStatus,
                      style = MaterialTheme.typography.labelSmall,
                      color = ext.onSurfaceMuted,
                    )
                  }
                  Text("${pnr.trainNumber} · ${pnr.trainName}", style = MaterialTheme.typography.titleSmall)
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                      StationCodeChip(code = pnr.boardingPoint.ifBlank { pnr.fromCode })
                      Text("→", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
                      StationCodeChip(code = pnr.reservationUpto.ifBlank { pnr.toCode })
                    }
                    Text(
                      text = buildString {
                        append(pnr.boardingClass)
                        if (pnr.quota.isNotBlank()) append(" · ${pnr.quota}")
                        if (pnr.journeyDateLabel.isNotBlank()) append(" · ${pnr.journeyDateLabel}")
                      },
                      style = TelemetryNumericStyle,
                      color = ext.onSurfaceMuted,
                    )
                  }
                  if (checkedAgoLabel.isNotBlank()) {
                    Text(
                      text = checkedAgoLabel,
                      style = MaterialTheme.typography.labelSmall,
                      color = ext.onSurfaceMuted,
                    )
                  }
                  val paxRows = pnr.passengers.ifEmpty {
                    listOf(
                      com.railradar.android.domain.model.PnrPassenger(
                        passengerNumber = 1,
                        bookingStatus = pnr.bookingStatus,
                        currentStatus = pnr.currentStatus,
                        coachCode = pnr.coachCode,
                        berthNumber = pnr.berthNumber,
                      ),
                    )
                  }
                  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    paxRows.forEach { pax ->
                      val isConfirmed = pax.coachCode.isNotBlank() && pax.berthNumber > 0
                      val seatText = if (isConfirmed) {
                        buildString {
                          append("${pax.coachCode} / ${pax.berthNumber}")
                          if (pax.berthType.isNotBlank()) append(" (${pax.berthType})")
                        }
                      } else {
                        pax.currentStatus.ifBlank { pax.bookingStatus }
                      }
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(
                          text = "Pax ${pax.passengerNumber} · ${pax.currentStatus}",
                          style = TelemetryNumericStyle,
                          color = if (pax.currentStatus.startsWith("CNF", ignoreCase = true)) ext.statusOnTime else ext.statusMinorDelay,
                        )
                        Text(
                          text = seatText,
                          style = TelemetryNumericStyle,
                          color = if (isConfirmed) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
                        )
                      }
                    }
                  }
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    if (primaryConfirmed != null) {
                      Button(
                        onClick = {
                          onInspectTrainWithPnr(pnr.trainNumber, primaryConfirmed.coachCode, primaryConfirmed.berthNumber)
                        },
                        modifier = Modifier
                          .weight(1f)
                          .heightIn(min = 48.dp)
                          .testTag("locate_seat_${pnr.pnrNumber}"),
                      ) {
                        Text("Locate Seat", maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }
                    } else {
                      OutlinedButton(
                        onClick = { OfficialRailApps.openIrctcPnr(context, pnr.pnrNumber) },
                        modifier = Modifier
                          .weight(1f)
                          .heightIn(min = 48.dp)
                          .testTag("verify_irctc_${pnr.pnrNumber}"),
                      ) {
                        Text(if (hasIrctcApp) "Verify in IRCTC App" else "Verify on indianrail", maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }
                    }
                    TextButton(
                      onClick = { OfficialRailApps.openIrctcPnr(context, pnr.pnrNumber) },
                      modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("irctc_card_${pnr.pnrNumber}"),
                    ) {
                      Text("IRCTC")
                    }
                    TextButton(
                      onClick = { viewModel.refreshPnr(pnr.pnrNumber) },
                      modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("refresh_pnr_${pnr.pnrNumber}"),
                    ) {
                      Text("Refresh")
                    }
                    TextButton(
                      onClick = { viewModel.deletePnr(pnr.pnrNumber) },
                      modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("delete_pnr_${pnr.pnrNumber}"),
                    ) {
                      Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                  }
                }
              }
            }
          }
        }

        ExploreSection.TRIP_PLANNER -> {
          item(key = "trip_controls") {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text("Multi-leg corridor planner", style = MaterialTheme.typography.titleSmall)
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedButton(
                    onClick = { stationPickerTarget = "FROM" },
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .testTag("trip_pick_origin"),
                  ) {
                    Text("From: ${state.tripFromCode}", style = TelemetryNumericStyle)
                  }
                  OutlinedButton(
                    onClick = { stationPickerTarget = "TO" },
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .testTag("trip_pick_dest"),
                  ) {
                    Text("To: ${state.tripToCode}", style = TelemetryNumericStyle)
                  }
                }
                Button(
                  onClick = viewModel::findConnections,
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("find_connections_button"),
                ) {
                  Text("Find real timetable connections")
                }
              }
            }
          }

          if (state.hasSearchedTrips && state.itineraries.isEmpty()) {
            item(key = "trip_empty") {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.glassStroke),
              ) {
                Text(
                  text = "No valid 2-leg transfer found between ${state.tripFromCode} and ${state.tripToCode} in the offline timetable.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = ext.onSurfaceMuted,
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          } else {
            items(state.itineraries, key = { it.id }) { trip ->
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.glassStroke),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                      StationCodeChip(code = trip.fromCode)
                      Text("->", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
                      StationCodeChip(code = trip.viaCode, highlighted = true)
                      Text("->", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
                      StationCodeChip(code = trip.toCode)
                    }
                    Text(
                      text = trip.transferRiskLabel,
                      style = MaterialTheme.typography.labelMedium,
                      color = if (trip.layoverMinutes >= 60) ext.statusOnTime else ext.statusMinorDelay,
                    )
                  }
                  Text(
                    text = "Leg 1: ${trip.firstTrainNumber} ${trip.firstTrainName}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "Leg 2: ${trip.secondTrainNumber} ${trip.secondTrainName}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "Layover ${trip.layoverMinutes} min · Total ${trip.totalDurationMinutes / 60}h ${trip.totalDurationMinutes % 60}m · ${trip.totalDistanceKm} km",
                    style = TelemetryNumericStyle,
                    color = ext.onSurfaceMuted,
                  )
                }
              }
            }
          }
        }

        ExploreSection.BY_BREAKFAST -> {
          val activePreset = OvernightWindowPresets[state.breakfastPresetIndex.coerceIn(0, OvernightWindowPresets.lastIndex)]
          val majorHubs = listOf("NDLS", "CSMT", "SBC", "HWH", "MAS", "HYB", "ADI", "PNBE")

          item(key = "breakfast_controls") {
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("by_breakfast_card"),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.NightsStay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Column {
                    Text("Where could I wake up tomorrow?", style = MaterialTheme.typography.titleSmall)
                    Text(
                      text = "Scans all real overnight trains running today in IST",
                      style = MaterialTheme.typography.labelSmall,
                      color = ext.onSurfaceMuted,
                    )
                  }
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  OutlinedButton(
                    onClick = { stationPickerTarget = "BREAKFAST_ORIGIN" },
                    modifier = Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .testTag("breakfast_pick_origin"),
                  ) {
                    Text("Departing: ${state.breakfastOriginCode}", style = TelemetryNumericStyle)
                  }
                  if (state.overnightDestinations.isNotEmpty()) {
                    OutlinedButton(
                      onClick = {
                        val lines = state.overnightDestinations.take(10).joinToString("\n") { d ->
                          "• ${d.destinationName} (${d.destinationCode}) — ${d.trainNumber} dep ${d.departureTime} → arr ${d.arrivalTime} (${d.durationMinutes / 60}h ${d.durationMinutes % 60}m)"
                        }
                        val shareText = "By Breakfast from ${state.breakfastOriginCode} (${activePreset.subtitle}):\n$lines\n\nShared via RailRadar"
                        val intent = Intent(Intent.ACTION_SEND).apply {
                          type = "text/plain"
                          putExtra(Intent.EXTRA_SUBJECT, "Overnight trains from ${state.breakfastOriginCode}")
                          putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        runCatching {
                          context.startActivity(Intent.createChooser(intent, "Share Overnight Destinations"))
                        }
                      },
                      modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("breakfast_share_button"),
                    ) {
                      Icon(Icons.Outlined.Share, contentDescription = "Share overnight destinations", modifier = Modifier.size(18.dp))
                    }
                  }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(majorHubs, key = { "hub_$it" }) { hub ->
                    TactileFilterPill(
                      label = hub,
                      selected = state.breakfastOriginCode.equals(hub, ignoreCase = true),
                      onClick = { viewModel.setBreakfastOrigin(hub) },
                      modifier = Modifier.testTag("breakfast_hub_$hub"),
                    )
                  }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(OvernightWindowPresets.indices.toList(), key = { "preset_$it" }) { idx ->
                    val preset = OvernightWindowPresets[idx]
                    TactileFilterPill(
                      label = preset.label,
                      selected = state.breakfastPresetIndex == idx,
                      onClick = { viewModel.setBreakfastPreset(idx) },
                      modifier = Modifier.testTag("breakfast_preset_${preset.id}"),
                    )
                  }
                }
                Text(
                  text = activePreset.subtitle,
                  style = MaterialTheme.typography.labelSmall,
                  color = ext.onSurfaceMuted,
                )
              }
            }
          }

          if (state.isLoadingOvernight) {
            item(key = "breakfast_loading") {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
          } else if (state.hasSearchedOvernight && state.overnightDestinations.isEmpty()) {
            item(key = "breakfast_empty") {
              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.glassStroke),
              ) {
                Text(
                  text = "No overnight departures found from ${state.breakfastOriginCode} for ${activePreset.label} today. Try the Evening or Late Night window, or pick a nearby junction.",
                  style = MaterialTheme.typography.bodySmall,
                  color = ext.onSurfaceMuted,
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          } else if (state.overnightDestinations.isNotEmpty()) {
            item(key = "breakfast_count") {
              Text(
                text = "${state.overnightDestinations.size} cities reachable by morning from ${state.breakfastOriginCode}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            items(state.overnightDestinations, key = { "bf_${it.destinationCode}_${it.trainNumber}" }) { dest ->
              Surface(
                onClick = { onInspectTrainWithPnr(dest.trainNumber, null, null) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("breakfast_dest_${dest.destinationCode}"),
                shape = MaterialTheme.shapes.medium,
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.glassStroke),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      StationCodeChip(code = dest.destinationCode, highlighted = true)
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = dest.destinationName,
                          style = MaterialTheme.typography.titleSmall,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        if (dest.state.isNotBlank()) {
                          Text(
                            text = dest.state,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.onSurfaceMuted,
                            maxLines = 1,
                          )
                        }
                      }
                    }
                    Text(
                      text = "Arr ${dest.arrivalTime}",
                      style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                      color = ext.statusOnTime,
                    )
                  }
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.Train,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                      )
                      Text(
                        text = "${dest.trainNumber} · ${dest.trainName}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                      text = "Track",
                      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Text(
                    text = "Dep ${dest.departureTime} → Arr ${dest.arrivalTime}${if (dest.dayOffsetDelta > 0) " (+${dest.dayOffsetDelta}d)" else ""} · ${dest.durationMinutes / 60}h ${dest.durationMinutes % 60}m · ${dest.distanceKm} km · ${dest.rakeType.displayLabel}",
                    style = TelemetryNumericStyle,
                    color = ext.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }

        ExploreSection.LANDMARKS_FASTEST -> {
          item(key = "delay_compare_card") {
            val selectedDay = state.delayCompareByDay.getOrNull(state.selectedDelayDayIndex)
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("seven_day_delay_compare_card"),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column {
                    Text("7-Day Delay Compare", style = MaterialTheme.typography.titleSmall)
                    Text(
                      text = selectedDay?.let { "${it.first}: avg +${it.second} min across corridors" } ?: "",
                      style = TelemetryNumericStyle,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Text(
                    text = if (state.isDelayCompareLive) "TODAY LIVE · PRIOR EST" else "DEMO · ILLUSTRATIVE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (state.isDelayCompareLive) ext.statusOnTime else ext.statusMinorDelay,
                    modifier = Modifier
                      .clip(RoundedCornerShape(6.dp))
                      .background(
                        (if (state.isDelayCompareLive) ext.statusOnTime else ext.statusMinorDelay).copy(alpha = 0.14f),
                      )
                      .padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  state.delayCompareByDay.forEachIndexed { idx, (dayLabel, avgDelay) ->
                    val selected = idx == state.selectedDelayDayIndex
                    Surface(
                      onClick = { viewModel.selectDelayDay(idx) },
                      shape = RoundedCornerShape(10.dp),
                      color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else ext.surfaceSubtle,
                      border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else ext.glassStroke,
                      ),
                      modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("delay_day_${dayLabel.lowercase()}"),
                    ) {
                      Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 4.dp),
                      ) {
                        Text(
                          text = dayLabel,
                          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                          color = if (selected) MaterialTheme.colorScheme.primary else ext.onSurfaceMuted,
                        )
                        Text(
                          text = "${avgDelay}m",
                          style = TelemetryNumericStyle,
                          color = MaterialTheme.colorScheme.onSurface,
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          item(key = "fastest_header") {
            Text(
              text = if (state.isDelayCompareLive) "Fastest Now (Live Telemetry)" else "Fastest Now (Timetable Estimate)",
              style = MaterialTheme.typography.titleMedium,
            )
          }

          items(state.fastestTrains, key = { "fast_${it.trainNumber}" }) { train ->
            Surface(
              onClick = { onInspectTrainWithPnr(train.trainNumber, null, null) },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("fastest_train_${train.trainNumber}"),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = train.trainNumber,
                      style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                    )
                    DelaySignalBadge(delayMinutes = train.delayMinutes)
                  }
                  Text(
                    text = train.trainName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                  Text(
                    text = "${train.speedKmh} km/h",
                    style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }

          item(key = "landmarks_header") {
            Text("Explore India railway landmarks", style = MaterialTheme.typography.titleMedium)
          }

          items(state.landmarks, key = { it.id }) { landmark ->
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(landmark.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                  Text(
                    text = "${landmark.elevationMeters}m ASL",
                    style = TelemetryNumericStyle,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                Text(
                  text = "${landmark.region} · ${landmark.corridorName}",
                  style = MaterialTheme.typography.labelMedium,
                  color = ext.onSurfaceMuted,
                )
                Text(landmark.engineeringFact, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                  onClick = { onFlyToLandmark(landmark) },
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("fly_landmark_${landmark.id}"),
                ) {
                  Icon(Icons.Outlined.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(6.dp))
                  Text("Fly 3D map")
                }
              }
            }
          }
        }

        ExploreSection.PHOTO_ARCHIVE -> {
          item(key = "archive_live_search") {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "Search Wikimedia Commons (CC-BY-SA online)",
                  style = MaterialTheme.typography.titleSmall,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedTextField(
                    value = state.photoSearchQuery,
                    onValueChange = viewModel::onPhotoSearchQueryChanged,
                    placeholder = { Text("WAP-7, Pamban Bridge, CSMT...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                      if (state.photoSearchQuery.isNotEmpty() || state.liveSearchPhotos.isNotEmpty()) {
                        IconButton(onClick = viewModel::clearPhotoSearch) {
                          Icon(Icons.Outlined.Close, contentDescription = "Clear photo search", modifier = Modifier.size(18.dp))
                        }
                      }
                    },
                    singleLine = true,
                    modifier = Modifier
                      .weight(1f)
                      .testTag("photo_archive_search_input"),
                  )
                  Button(
                    onClick = { viewModel.searchMorePhotos() },
                    enabled = !state.isSearchingPhotos,
                    modifier = Modifier
                      .heightIn(min = 48.dp)
                      .testTag("photo_archive_search_button"),
                  ) {
                    Text("Search")
                  }
                }
                if (state.isSearchingPhotos) {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                state.photoSearchStatus?.let { status ->
                  Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.liveSearchPhotos.isNotEmpty()) ext.statusOnTime else ext.onSurfaceMuted,
                  )
                }
              }
            }
          }

          if (state.liveSearchPhotos.isNotEmpty()) {
            item(key = "live_results_header") {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Live results (${state.liveSearchPhotos.size})",
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                  onClick = viewModel::clearPhotoSearch,
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Show curated")
                }
              }
            }
          }

          if (state.liveSearchPhotos.isEmpty()) {
            item(key = "archive_filters") {
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PhotoCategory.entries, key = { it.name }) { category ->
                  TactileFilterPill(
                    label = category.label,
                    selected = state.selectedPhotoCategory == category,
                    onClick = { viewModel.selectPhotoCategory(category) },
                    modifier = Modifier.testTag("photo_cat_${category.name.lowercase()}"),
                  )
                }
              }
            }
          }

          val visiblePhotos = if (state.liveSearchPhotos.isNotEmpty()) {
            state.liveSearchPhotos
          } else {
            state.photoArchive.filter {
              state.selectedPhotoCategory == PhotoCategory.ALL || it.category == state.selectedPhotoCategory
            }
          }
          items(visiblePhotos, key = { it.id }) { item ->
            Surface(
              onClick = { viewModel.openPhotoModal(item) },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("archive_photo_${item.id}"),
              shape = MaterialTheme.shapes.medium,
              color = ext.surfaceElevated,
              border = BorderStroke(1.dp, ext.glassStroke),
            ) {
              Column {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(ext.surfaceSubtle),
                  contentAlignment = Alignment.Center,
                ) {
                  if (item.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                      model = item.thumbnailUrl,
                      contentDescription = item.title,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                      modifier = Modifier
                        .fillMaxSize()
                        .background(
                          Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                          ),
                        ),
                    )
                    Text(
                      text = item.category.label.uppercase(),
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = Color(0xFFF59E0B),
                      modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    Text(
                      text = item.attribution,
                      style = MaterialTheme.typography.labelSmall,
                      color = Color.White.copy(alpha = 0.85f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                    )
                  } else {
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      verticalArrangement = Arrangement.spacedBy(6.dp),
                      modifier = Modifier.padding(16.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.PhotoCamera,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                      )
                      Text(
                        text = "Wikimedia Commons photo loads online",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.onSurfaceMuted,
                      )
                    }
                  }
                }
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(item.title, style = MaterialTheme.typography.titleSmall)
                  Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = ext.onSurfaceMuted)
                  if (item.specs.isNotBlank()) {
                    Text(
                      text = item.specs,
                      style = TelemetryNumericStyle,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }

        ExploreSection.MYSTERY -> {
          val challenge = state.mysteryChallenge
          if (challenge != null) {
            item(key = "mystery_card") {
              Surface(
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("daily_mystery_card"),
                shape = MaterialTheme.shapes.medium,
                color = ext.surfaceElevated,
                border = BorderStroke(1.dp, ext.glassStroke),
              ) {
                Column(
                  modifier = Modifier.padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text("Daily Mystery Station", style = MaterialTheme.typography.titleMedium)
                    Text(
                      text = "Streak: ${state.mysteryStreak}",
                      style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }

                  // Real Wikimedia Commons station photo banner
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(186.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(ext.surfaceSubtle),
                    contentAlignment = Alignment.Center,
                  ) {
                    val photo = state.mysteryPhoto
                    if (photo != null && photo.thumbnailUrl.isNotBlank()) {
                      AsyncImage(
                        model = photo.thumbnailUrl,
                        contentDescription = "Mystery station photograph",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                          .fillMaxSize()
                          .clickable { viewModel.openPhotoModal(photo) },
                      )
                      Box(
                        modifier = Modifier
                          .fillMaxSize()
                          .background(
                            Brush.verticalGradient(
                              colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                            ),
                          ),
                      )
                      Text(
                        text = photo.attribution,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                          .align(Alignment.BottomStart)
                          .padding(horizontal = 10.dp, vertical = 6.dp),
                      )
                    } else {
                      Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(16.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Outlined.PhotoCamera,
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.primary,
                          modifier = Modifier.size(28.dp),
                        )
                        Text(
                          text = "Station photo loads when online · Use clues below",
                          style = MaterialTheme.typography.labelSmall,
                          color = ext.onSurfaceMuted,
                        )
                      }
                    }
                  }

                  Text(
                    text = challenge.cluePrimary,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text(challenge.clueSecondary, style = MaterialTheme.typography.bodyMedium)
                  Text(
                    text = challenge.clueElevationAndTrack,
                    style = TelemetryNumericStyle,
                    color = ext.onSurfaceMuted,
                  )

                  val mysteryExhausted = challenge.isSolved || challenge.attemptsUsed >= 4
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    challenge.options.forEach { option ->
                      OutlinedButton(
                        onClick = { viewModel.submitMysteryGuess(option) },
                        enabled = !mysteryExhausted,
                        modifier = Modifier
                          .fillMaxWidth()
                          .heightIn(min = 48.dp),
                      ) {
                        Text(option)
                      }
                    }
                  }

                  val statusLine = state.lastMysteryFeedback
                    ?: when {
                      challenge.isSolved -> "Solved today: ${challenge.stationCode} · ${challenge.stationName}"
                      challenge.attemptsUsed >= 4 -> "Out of guesses — today's station was ${challenge.stationCode} · ${challenge.stationName}"
                      else -> null
                    }
                  if (statusLine != null) {
                    Text(
                      text = statusLine,
                      style = MaterialTheme.typography.labelLarge,
                      color = if (challenge.isSolved) ext.statusOnTime else ext.statusMinorDelay,
                    )
                  }

                  OutlinedButton(
                    onClick = {
                      coroutineScope.launch(Dispatchers.IO) {
                        ShareCardExporter.shareMysteryTicket(
                          context = context,
                          dateKey = challenge.dateKey,
                          attemptsUsed = challenge.attemptsUsed,
                          streak = state.mysteryStreak,
                          solved = challenge.isSolved,
                        )
                      }
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("share_mystery_ticket_button"),
                  ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Share spoiler-free ticket")
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  state.activePhotoModal?.let { photo ->
    PhotoSpecsDialog(
      photo = photo,
      onDismiss = { viewModel.openPhotoModal(null) },
    )
  }

  stationPickerTarget?.let { target ->
    val oppositeCode = when (target) {
      "FROM" -> state.tripToCode
      "TO" -> state.tripFromCode
      else -> ""
    }
    val sheetTitle = when (target) {
      "FROM" -> "Select Origin Station"
      "TO" -> "Select Destination Station"
      else -> "Select Departure Station"
    }
    StationPickerSheet(
      title = sheetTitle,
      stations = state.stations,
      excludedCode = oppositeCode,
      onSelect = { st ->
        when (target) {
          "FROM" -> viewModel.setTripEndpoints(st.code, state.tripToCode)
          "TO" -> viewModel.setTripEndpoints(state.tripFromCode, st.code)
          else -> viewModel.setBreakfastOrigin(st.code)
        }
        stationPickerTarget = null
      },
      onDismiss = { stationPickerTarget = null },
    )
  }

  if (showOfficialServicesSheet) {
    com.railradar.android.feature.links.OfficialRailServicesSheet(
      prefillPnrNumber = state.pnrInput.ifBlank { null },
      onDismiss = { showOfficialServicesSheet = false },
    )
  }

  if (showOfficialPnrWebSheet) {
    OfficialPnrWebSheet(
      pnrNumber = state.pnrInput,
      onSaveResultText = { extractedText -> viewModel.importPnrFromText(extractedText) },
      onDismiss = { showOfficialPnrWebSheet = false },
    )
  }

  if (showSmsImportDialog) {
    AlertDialog(
      onDismissRequest = { showSmsImportDialog = false },
      title = { Text("Import IRCTC SMS / Ticket") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Paste an official IRCTC booking SMS or confirmation text. Parsed strictly on-device with zero network or CAPTCHA access.",
            style = MaterialTheme.typography.bodySmall,
            color = ext.onSurfaceMuted,
          )
          OutlinedTextField(
            value = smsImportText,
            onValueChange = { smsImportText = it },
            label = { Text("IRCTC SMS / Ticket Text") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("sms_import_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.importPnrFromText(smsImportText)
            showSmsImportDialog = false
          },
          modifier = Modifier.testTag("sms_import_confirm_button"),
        ) {
          Text("Parse & Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showSmsImportDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationPickerSheet(
  title: String,
  stations: List<StationInfo>,
  excludedCode: String,
  onSelect: (StationInfo) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  val ext = LocalRailRadarColors.current
  val available = remember(stations, excludedCode) {
    stations.filterNot { it.code.equals(excludedCode, ignoreCase = true) }
  }
  val filtered = remember(available, query) {
    if (query.isBlank()) {
      available
    } else {
      val q = query.trim().lowercase(Locale.US)
      available.filter {
        it.code.lowercase(Locale.US).contains(q) ||
          it.name.lowercase(Locale.US).contains(q) ||
          it.state.lowercase(Locale.US).contains(q)
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleLarge)
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search ${available.size} stations...") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      if (filtered.isEmpty()) {
        Text(
          text = "No matching stations found for \"${query.trim()}\".",
          style = MaterialTheme.typography.bodySmall,
          color = ext.onSurfaceMuted,
          modifier = Modifier.padding(vertical = 16.dp),
        )
      } else {
        LazyColumn(
          modifier = Modifier.heightIn(max = 380.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(filtered, key = { it.code }) { station ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { onSelect(station) }
                .padding(horizontal = 10.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              StationCodeChip(code = station.code)
              Column(modifier = Modifier.weight(1f)) {
                Text(station.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${station.zone} · ${station.state}", style = MaterialTheme.typography.labelSmall, color = ext.onSurfaceMuted)
              }
            }
          }
        }
      }
    }
  }
}
