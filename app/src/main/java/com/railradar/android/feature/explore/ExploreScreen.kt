package com.railradar.android.feature.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.railradar.android.core.designsystem.DelaySignalBadge
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.StationCodeChip
import com.railradar.android.core.designsystem.TactileFilterPill
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.domain.model.RailwayLandmark
import com.railradar.android.domain.model.StationInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
  viewModel: ExploreViewModel,
  onInspectTrainWithPnr: (trainNumber: String, coachCode: String?, berthNumber: Int?) -> Unit,
  onFlyToLandmark: (RailwayLandmark) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val ext = LocalRailRadarColors.current
  var stationPickerTarget by remember { mutableStateOf<String?>(null) }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface)
      .statusBarsPadding()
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
        text = "PNR status, multi-leg transfers, scenic landmarks, Fastest Now & Daily Mystery",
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
        ExploreSection.PNR -> {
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
                Text("10-digit PNR tracker (offline-cached)", style = MaterialTheme.typography.titleSmall)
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
                Button(
                  onClick = viewModel::checkPnr,
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("check_pnr_button"),
                ) {
                  Text("Check PNR status")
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
                  text = "Enter any 10-digit IRCTC PNR above. Results cache locally in Room for zero-signal corridors.",
                  style = MaterialTheme.typography.bodySmall,
                  color = ext.onSurfaceMuted,
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          } else {
            items(state.savedPnrs, key = { it.pnrNumber }) { pnr ->
              Surface(
                onClick = { onInspectTrainWithPnr(pnr.trainNumber, pnr.coachCode, pnr.berthNumber) },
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
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = "PNR ${pnr.pnrNumber}",
                        style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                      )
                      if (pnr.isDemoSimulated) {
                        Text(
                          text = "DEMO",
                          style = MaterialTheme.typography.labelSmall,
                          color = ext.statusMinorDelay,
                          modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(ext.statusMinorDelay.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                    Text(
                      text = pnr.currentStatus,
                      style = TelemetryNumericStyle,
                      color = if (pnr.currentStatus.startsWith("CNF")) ext.statusOnTime else ext.statusMinorDelay,
                    )
                  }
                  Text("${pnr.trainNumber} · ${pnr.trainName}", style = MaterialTheme.typography.titleSmall)
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                      StationCodeChip(code = pnr.fromCode)
                      Text("->", style = TelemetryNumericStyle, color = ext.onSurfaceMuted)
                      StationCodeChip(code = pnr.toCode)
                    }
                    Text(
                      text = "${pnr.boardingClass} · ${pnr.coachCode} / #${pnr.berthNumber} (Tap to locate seat)",
                      style = TelemetryNumericStyle,
                      color = MaterialTheme.colorScheme.primary,
                    )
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

        ExploreSection.LANDMARKS_FASTEST -> {
          item(key = "fastest_header") {
            Text("Fastest Now (Live Indian Railways)", style = MaterialTheme.typography.titleMedium)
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

                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    challenge.options.forEach { option ->
                      OutlinedButton(
                        onClick = { viewModel.submitMysteryGuess(option) },
                        enabled = !challenge.isSolved,
                        modifier = Modifier
                          .fillMaxWidth()
                          .heightIn(min = 48.dp),
                      ) {
                        Text(option)
                      }
                    }
                  }

                  val statusLine = state.lastMysteryFeedback
                    ?: if (challenge.isSolved) {
                      "Solved today: ${challenge.stationCode} · ${challenge.stationName}"
                    } else {
                      null
                    }
                  if (statusLine != null) {
                    Text(
                      text = statusLine,
                      style = MaterialTheme.typography.labelLarge,
                      color = if (challenge.isSolved) ext.statusOnTime else ext.statusMinorDelay,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  stationPickerTarget?.let { target ->
    StationPickerSheet(
      title = if (target == "FROM") "Select Origin Station" else "Select Destination Station",
      stations = state.stations,
      onSelect = { st ->
        if (target == "FROM") {
          viewModel.setTripEndpoints(st.code, state.tripToCode)
        } else {
          viewModel.setTripEndpoints(state.tripFromCode, st.code)
        }
        stationPickerTarget = null
      },
      onDismiss = { stationPickerTarget = null },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationPickerSheet(
  title: String,
  stations: List<StationInfo>,
  onSelect: (StationInfo) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  val ext = LocalRailRadarColors.current
  val filtered = remember(stations, query) {
    if (query.isBlank()) {
      stations
    } else {
      val q = query.trim()
      stations.filter {
        it.code.contains(q, ignoreCase = true) ||
          it.name.contains(q, ignoreCase = true) ||
          it.state.contains(q, ignoreCase = true)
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
        .padding(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleLarge)
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search ${stations.size} stations...") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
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
