package com.railradar.android.core.links

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri

/**
 * Single source of truth for launching official Indian Railways, CRIS, and IRCTC
 * Android apps and government web portals.
 *
 * Uses standard package launch intents (declared in `<queries>` inside
 * `AndroidManifest.xml`), `ACTION_DIAL` (never `ACTION_CALL`) for RailMadad 139,
 * automatic clipboard pre-copy for PNR / train / station references, and graceful
 * web or Play Store fallbacks.
 *
 * Note: The legacy UTS app (`com.cris.utsmobile`) was discontinued by Indian
 * Railways in March 2026 and removed from Google Play; unreserved, platform, and
 * season tickets are routed exclusively to RailOne (`org.cris.aikyam`).
 */
object OfficialRailApps {

  const val PKG_NTES = "cris.icms.ntes"
  const val PKG_IRCTC = "cris.org.in.prs.ima"
  const val PKG_RAILONE = "org.cris.aikyam"
  const val PKG_RAILMADAD = "cris.railmadad"
  const val PKG_FOOD_ON_TRACK = "com.irctc.fot"
  const val PKG_IRCTC_TOURISM = "com.irctc.tourism_new"

  // Official Indian Railways / CRIS / IRCTC portals
  const val URL_NTES_WEB = "https://enquiry.indianrail.gov.in/mntes/"
  const val URL_INDIANRAIL_HOME = "https://www.indianrail.gov.in/"
  const val URL_PNR_WEB = "https://www.indianrail.gov.in/enquiry/PNR/PnrEnquiry.html"
  const val URL_SEAT_AVAILABILITY = "https://www.indianrail.gov.in/enquiry/SEAT/SeatAvailability.html"
  const val URL_FARE_ENQUIRY = "https://www.indianrail.gov.in/enquiry/FARE/FareEnquiry.html"
  const val URL_TRAIN_SCHEDULE = "https://www.indianrail.gov.in/enquiry/SCHEDULE/TrainSchedule.html"
  const val URL_TBIS = "https://www.indianrail.gov.in/enquiry/TBIS/TrainBetweenImportantStations.html"
  const val URL_IRCTC_BOOKING = "https://www.irctc.co.in/nget/train-search"
  const val URL_IRCTC_CHARTS = "https://www.irctc.co.in/online-charts/"
  const val URL_ECATERING_WEB = "https://www.ecatering.irctc.co.in/"
  const val URL_IRCTC_TOURISM_WEB = "https://www.irctctourism.com/"
  const val URL_RETIRING_ROOMS = "https://www.rr.irctctourism.com/"
  const val URL_IRCTC_AIR = "https://www.air.irctc.co.in/"
  const val URL_RAILMADAD_WEB = "https://railmadad.indianrailways.gov.in/"
  const val URL_INDIAN_RAILWAYS_PORTAL = "https://indianrailways.gov.in/"
  const val URL_PARCEL_TRACKING = "https://parcel.indianrail.gov.in/"
  const val URL_NRM = "https://nrmindia.org/"
  const val URL_RAILONE_PLAY = "https://play.google.com/store/apps/details?id=org.cris.aikyam"
  const val URL_RAILRADAR_API_QUICKSTART = "https://railradar.in/docs/quickstart"

  fun isInstalled(context: Context, packageName: String): Boolean {
    return runCatching {
      context.packageManager.getLaunchIntentForPackage(packageName) != null
    }.getOrDefault(false)
  }

  fun copyToClipboard(context: Context, label: String, text: String): Boolean {
    val clean = text.trim()
    if (clean.isEmpty()) return false
    return runCatching {
      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
      cm.setPrimaryClip(ClipData.newPlainText(label, clean))
      true
    }.getOrDefault(false)
  }

  /**
   * Safely peeks plain text from the primary clipboard while the app is resumed
   * (capped to 1,000 chars). Returns `null` on restricted/empty/non-text clips.
   */
  fun peekClipboardText(context: Context): String? {
    return runCatching {
      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
      val clip = cm.primaryClip ?: return null
      if (clip.itemCount <= 0) return null
      clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.take(1_000)?.takeIf { it.isNotEmpty() }
    }.getOrNull()
  }

  fun openNtes(
    context: Context,
    trainNumber: String? = null,
    stationCode: String? = null,
  ) {
    val copyValue = trainNumber?.trim().takeIf { !it.isNullOrBlank() }
      ?: stationCode?.trim().takeIf { !it.isNullOrBlank() }
    val copied = copyValue != null && copyToClipboard(context, "RailRadar NTES Query", copyValue)
    if (launchPackage(context, PKG_NTES)) {
      if (copied) showToast(context, "Copied $copyValue — paste inside NTES")
    } else {
      if (copied) showToast(context, "Copied $copyValue — opening NTES portal")
      openUrl(context, URL_NTES_WEB)
    }
  }

  fun openIrctcPnr(context: Context, pnrNumber: String? = null) {
    val cleanPnr = pnrNumber?.filter(Char::isDigit)?.takeIf { it.length == 10 }
    val masked = cleanPnr?.let(com.railradar.android.core.pnr.PnrTextParser::maskPnr)
    val copied = cleanPnr != null && copyToClipboard(context, "IRCTC PNR", cleanPnr)
    if (launchPackage(context, PKG_IRCTC)) {
      if (copied) showToast(context, "Copied PNR $masked — paste in IRCTC Rail Connect")
    } else {
      if (copied) showToast(context, "Copied PNR $masked — paste on indianrail.gov.in")
      openUrl(context, URL_PNR_WEB)
    }
  }

  fun openIndianRailPnrWeb(context: Context, pnrNumber: String? = null) {
    val cleanPnr = pnrNumber?.filter(Char::isDigit)?.takeIf { it.length == 10 }
    val masked = cleanPnr?.let(com.railradar.android.core.pnr.PnrTextParser::maskPnr)
    if (cleanPnr != null && copyToClipboard(context, "IRCTC PNR", cleanPnr)) {
      showToast(context, "Copied PNR $masked — paste on official PNR page")
    }
    openUrl(context, URL_PNR_WEB)
  }

  fun openIrctcBooking(context: Context, trainNumber: String? = null) {
    val cleanTrain = trainNumber?.filter(Char::isDigit)?.takeIf { it.length == 5 }
    val copied = cleanTrain != null && copyToClipboard(context, "Train Number", cleanTrain)
    if (launchPackage(context, PKG_IRCTC)) {
      if (copied) showToast(context, "Copied $cleanTrain — paste in IRCTC Rail Connect")
    } else {
      if (copied) showToast(context, "Copied $cleanTrain — opening IRCTC portal")
      openUrl(context, URL_IRCTC_BOOKING)
    }
  }

  fun openChartVacancy(context: Context, trainNumber: String? = null) {
    val cleanTrain = trainNumber?.filter(Char::isDigit)?.takeIf { it.length == 5 }
    if (cleanTrain != null && copyToClipboard(context, "Train Number", cleanTrain)) {
      showToast(context, "Copied $cleanTrain — paste in IRCTC Reservation Charts")
    }
    openUrl(context, URL_IRCTC_CHARTS)
  }

  fun openFareEnquiry(context: Context, trainNumber: String? = null) {
    val cleanTrain = trainNumber?.filter(Char::isDigit)?.takeIf { it.length == 5 }
    if (cleanTrain != null && copyToClipboard(context, "Train Number", cleanTrain)) {
      showToast(context, "Copied $cleanTrain — paste on Fare Enquiry")
    }
    openUrl(context, URL_FARE_ENQUIRY)
  }

  fun openUnreservedTicketing(context: Context, stationCode: String? = null) {
    openRailOne(context, stationCode)
  }

  fun openRailOne(context: Context, referenceValue: String? = null) {
    val cleanRef = referenceValue?.trim()?.takeIf { it.isNotBlank() }
    val copied = cleanRef != null && copyToClipboard(context, "Indian Railways Ref", cleanRef)
    if (launchPackage(context, PKG_RAILONE)) {
      if (copied) showToast(context, "Copied $cleanRef — paste inside RailOne")
    } else {
      if (copied) showToast(context, "Copied $cleanRef — opening RailOne on Play Store")
      openUrl(context, URL_RAILONE_PLAY)
    }
  }

  fun openRailMadad(context: Context, pnrOrTrain: String? = null) {
    val cleanRef = pnrOrTrain?.trim()?.takeIf { it.isNotBlank() }
    val copied = cleanRef != null && copyToClipboard(context, "RailMadad Ref", cleanRef)
    if (launchPackage(context, PKG_RAILMADAD)) {
      if (copied) showToast(context, "Copied $cleanRef — paste inside RailMadad")
    } else {
      if (copied) showToast(context, "Copied $cleanRef — opening RailMadad portal")
      openUrl(context, URL_RAILMADAD_WEB)
    }
  }

  fun openECatering(context: Context, pnrNumber: String? = null) {
    val cleanPnr = pnrNumber?.filter(Char::isDigit)?.takeIf { it.length == 10 }
    val masked = cleanPnr?.let(com.railradar.android.core.pnr.PnrTextParser::maskPnr)
    val copied = cleanPnr != null && copyToClipboard(context, "IRCTC PNR", cleanPnr)
    if (launchPackage(context, PKG_FOOD_ON_TRACK)) {
      if (copied) showToast(context, "Copied PNR $masked — paste in Food on Track")
    } else {
      if (copied) showToast(context, "Copied PNR $masked — opening IRCTC eCatering")
      openUrl(context, URL_ECATERING_WEB)
    }
  }

  fun openIrctcTourism(context: Context) {
    if (!launchPackage(context, PKG_IRCTC_TOURISM)) {
      openUrl(context, URL_IRCTC_TOURISM_WEB)
    }
  }

  fun openRetiringRooms(context: Context, pnrNumber: String? = null) {
    val cleanPnr = pnrNumber?.filter(Char::isDigit)?.takeIf { it.length == 10 }
    if (cleanPnr != null && copyToClipboard(context, "IRCTC PNR", cleanPnr)) {
      showToast(context, "Copied PNR $cleanPnr — paste on Retiring Rooms")
    }
    openUrl(context, URL_RETIRING_ROOMS)
  }

  fun openIrctcAir(context: Context) {
    openUrl(context, URL_IRCTC_AIR)
  }

  /**
   * Opens the system dialer with Indian Railways unified helpline 139
   * (note: security helpline 182 is merged into 139). Always uses ACTION_DIAL.
   */
  fun dialHelpline139(context: Context) {
    runCatching {
      val dial = Intent(Intent.ACTION_DIAL, "tel:139".toUri()).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(dial)
    }.onFailure {
      showToast(context, "Dial 139 for Indian Railways helpline")
    }
  }

  fun openUrl(context: Context, url: String) {
    runCatching {
      val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    }.onFailure {
      showToast(context, "Unable to open browser link")
    }
  }

  private fun launchPackage(context: Context, packageName: String): Boolean {
    return runCatching {
      val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
      launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(launch)
      true
    }.getOrDefault(false)
  }

  private fun showToast(context: Context, message: String) {
    android.os.Handler(android.os.Looper.getMainLooper()).post {
      runCatching { Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show() }
    }
  }
}
