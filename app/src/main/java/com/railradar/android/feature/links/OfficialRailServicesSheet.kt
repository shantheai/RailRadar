package com.railradar.android.feature.links

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Museum
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.links.OfficialRailApps

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficialRailServicesSheet(
  prefillTrainNumber: String? = null,
  prefillPnrNumber: String? = null,
  prefillStationCode: String? = null,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val ext = LocalRailRadarColors.current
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
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .verticalScroll(rememberScrollState())
        .testTag("official_rail_services_sheet"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Official Indian Railways Links", style = MaterialTheme.typography.titleLarge)
          Text(
            text = "Direct CRIS, NTES & IRCTC apps and government portals",
            style = MaterialTheme.typography.bodySmall,
            color = ext.onSurfaceMuted,
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Outlined.Close, contentDescription = "Close official links")
        }
      }

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = ext.surfaceElevated,
        border = BorderStroke(1.dp, ext.glassStroke),
      ) {
        Text(
          text = "Independent app notice: RailRadar is not affiliated with Indian Railways, CRIS, or IRCTC. Tapping a link copies any active PNR/train number automatically before opening the official app or portal.",
          style = MaterialTheme.typography.bodySmall,
          color = ext.onSurfaceMuted,
          modifier = Modifier.padding(10.dp),
        )
      }

      ServiceCategoryLabel("Live Status & Official Enquiries")
      ServiceLinkRow(
        title = "NTES — Spot Your Train",
        subtitle = if (OfficialRailApps.isInstalled(context, OfficialRailApps.PKG_NTES)) "Open installed NTES app (cris.icms.ntes)" else "enquiry.indianrail.gov.in/mntes/",
        icon = Icons.Outlined.Train,
        tag = "official_link_ntes",
        onClick = { OfficialRailApps.openNtes(context, prefillTrainNumber, prefillStationCode) },
      )
      ServiceLinkRow(
        title = "IndianRail PNR Enquiry",
        subtitle = "indianrail.gov.in · Official CAPTCHA-verified PNR",
        icon = Icons.Outlined.ConfirmationNumber,
        tag = "official_link_pnr",
        onClick = { OfficialRailApps.openIndianRailPnrWeb(context, prefillPnrNumber) },
      )
      ServiceLinkRow(
        title = "Train Schedule & TBIS",
        subtitle = "Official IndianRail timetable & trains between stations",
        icon = Icons.Outlined.Schedule,
        tag = "official_link_schedule",
        onClick = { OfficialRailApps.openUrl(context, OfficialRailApps.URL_TRAIN_SCHEDULE) },
      )
      ServiceLinkRow(
        title = "Official Fare Enquiry",
        subtitle = "indianrail.gov.in · Exact base, GST & Tatkal fares",
        icon = Icons.Outlined.CurrencyRupee,
        tag = "official_link_fare",
        onClick = { OfficialRailApps.openFareEnquiry(context, prefillTrainNumber) },
      )

      HorizontalDivider(color = ext.glassStroke)
      ServiceCategoryLabel("Ticketing & Reservation Charts")
      ServiceLinkRow(
        title = "IRCTC Rail Connect",
        subtitle = if (OfficialRailApps.isInstalled(context, OfficialRailApps.PKG_IRCTC)) "Open installed IRCTC app (cris.org.in.prs.ima)" else "irctc.co.in · Reserved & Tatkal booking",
        icon = Icons.Outlined.ConfirmationNumber,
        tag = "official_link_irctc",
        onClick = { OfficialRailApps.openIrctcBooking(context, prefillTrainNumber) },
      )
      ServiceLinkRow(
        title = "IRCTC Reservation Charts / Vacancy",
        subtitle = "irctc.co.in/online-charts · Final coach chart",
        icon = Icons.Outlined.TableChart,
        tag = "official_link_charts",
        onClick = { OfficialRailApps.openChartVacancy(context, prefillTrainNumber) },
      )
      ServiceLinkRow(
        title = "RailOne (Unreserved, Platform & Season)",
        subtitle = if (OfficialRailApps.isInstalled(context, OfficialRailApps.PKG_RAILONE)) "Open RailOne (replaces discontinued UTS app)" else "Install CRIS RailOne (replaces UTS, closed Mar 2026)",
        icon = Icons.Outlined.Train,
        tag = "official_link_railone",
        onClick = { OfficialRailApps.openUnreservedTicketing(context, prefillStationCode) },
      )

      HorizontalDivider(color = ext.glassStroke)
      ServiceCategoryLabel("Passenger Support, Food & Travel")
      ServiceLinkRow(
        title = "Dial Helpline 139",
        subtitle = "Unified Indian Railways enquiry & security (incl. 182)",
        icon = Icons.Outlined.Call,
        tag = "official_link_139",
        onClick = { OfficialRailApps.dialHelpline139(context) },
      )
      ServiceLinkRow(
        title = "RailMadad Complaints",
        subtitle = "railmadad.indianrailways.gov.in · Grievance redressal",
        icon = Icons.Outlined.SupportAgent,
        tag = "official_link_railmadad",
        onClick = { OfficialRailApps.openRailMadad(context, prefillPnrNumber ?: prefillTrainNumber) },
      )
      ServiceLinkRow(
        title = "IRCTC eCatering (Food on Track)",
        subtitle = "ecatering.irctc.co.in · Order meals by PNR",
        icon = Icons.Outlined.Restaurant,
        tag = "official_link_ecatering",
        onClick = { OfficialRailApps.openECatering(context, prefillPnrNumber) },
      )
      ServiceLinkRow(
        title = "Retiring Rooms & Tourism",
        subtitle = "rr.irctctourism.com · Station stays & packages",
        icon = Icons.Outlined.Hotel,
        tag = "official_link_retiring",
        onClick = { OfficialRailApps.openRetiringRooms(context, prefillPnrNumber) },
      )
      ServiceLinkRow(
        title = "IRCTC Air & Parcel Tracking",
        subtitle = "Official parcel.indianrail.gov.in cargo status",
        icon = Icons.Outlined.LocalShipping,
        tag = "official_link_parcel",
        onClick = { OfficialRailApps.openUrl(context, OfficialRailApps.URL_PARCEL_TRACKING) },
      )
      ServiceLinkRow(
        title = "Trains Between Important Stations",
        subtitle = "indianrail.gov.in · Official TBIS enquiry",
        icon = Icons.Outlined.Schedule,
        tag = "official_link_tbis",
        onClick = { OfficialRailApps.openUrl(context, OfficialRailApps.URL_TBIS) },
      )
      ServiceLinkRow(
        title = "IRCTC Tourism & Packages",
        subtitle = if (OfficialRailApps.isInstalled(context, OfficialRailApps.PKG_IRCTC_TOURISM)) "Open IRCTC Tourism app" else "irctctourism.com · Tours & rail packages",
        icon = Icons.Outlined.Hotel,
        tag = "official_link_tourism",
        onClick = { OfficialRailApps.openIrctcTourism(context) },
      )
      ServiceLinkRow(
        title = "IRCTC Air",
        subtitle = "air.irctc.co.in · Official IRCTC flight portal",
        icon = Icons.AutoMirrored.Outlined.OpenInNew,
        tag = "official_link_irctc_air",
        onClick = { OfficialRailApps.openIrctcAir(context) },
      )
      ServiceLinkRow(
        title = "Indian Railways Portal",
        subtitle = "indianrailways.gov.in · Ministry notices & zones",
        icon = Icons.Outlined.Train,
        tag = "official_link_ir_portal",
        onClick = { OfficialRailApps.openUrl(context, OfficialRailApps.URL_INDIAN_RAILWAYS_PORTAL) },
      )
      ServiceLinkRow(
        title = "National Rail Museum",
        subtitle = "nrmindia.org · Heritage exhibits & timings",
        icon = Icons.Outlined.Museum,
        tag = "official_link_nrm",
        onClick = { OfficialRailApps.openUrl(context, OfficialRailApps.URL_NRM) },
      )
      Spacer(Modifier.height(10.dp))
    }
  }
}

@Composable
private fun ServiceCategoryLabel(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
    color = MaterialTheme.colorScheme.primary,
  )
}

@Composable
private fun ServiceLinkRow(
  title: String,
  subtitle: String,
  icon: ImageVector,
  tag: String,
  onClick: () -> Unit,
) {
  val ext = LocalRailRadarColors.current
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 52.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .testTag(tag),
    shape = RoundedCornerShape(12.dp),
    color = ext.surfaceElevated,
    border = BorderStroke(1.dp, ext.glassStroke),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = ext.onSurfaceMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
        contentDescription = "Open official link",
        tint = ext.onSurfaceMuted,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}
