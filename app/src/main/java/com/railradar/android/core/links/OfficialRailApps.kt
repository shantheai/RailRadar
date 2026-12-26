package com.railradar.android.core.links

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * Safe handoff helper for official Indian Railways companion apps and web portals.
 *
 * Uses Android's standard package launch intents (declared in `<queries>` inside
 * `AndroidManifest.xml`) with automatic clipboard pre-copy and graceful web
 * fallbacks. Never scrapes, intercepts, or bypasses upstream authentication
 * or CAPTCHA challenges.
 */
object OfficialRailApps {

  const val PKG_NTES = "cris.icms.ntes"
  const val PKG_IRCTC = "cris.org.in.prs.ima"
  const val PKG_RAILONE = "org.cris.aikyam"

  const val URL_NTES_WEB = "https://enquiry.indianrail.gov.in/mntes/"
  const val URL_PNR_WEB = "https://www.indianrail.gov.in/enquiry/PNR/PnrEnquiry.html"
  const val URL_IRCTC_BOOKING = "https://www.irctc.co.in/nget/train-search"
  const val URL_IRCTC_CHARTS = "https://www.irctc.co.in/online-charts/"
  const val URL_SEAT_AVAILABILITY = "https://www.indianrail.gov.in/enquiry/SEAT/SeatAvailability.html"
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

  fun openNtes(
    context: Context,
    trainNumber: String? = null,
    stationCode: String? = null,
  ) {
    val copyValue = trainNumber?.trim().takeIf { !it.isNullOrBlank() }
      ?: stationCode?.trim().takeIf { !it.isNullOrBlank() }
    val copied = copyValue != null && copyToClipboard(context, "RailRadar NTES Query", copyValue)
    val launchedApp = launchPackage(context, PKG_NTES)
    if (launchedApp) {
      if (copied) showToast(context, "Copied $copyValue — paste inside NTES")
    } else {
      if (copied) showToast(context, "Copied $copyValue — opening NTES portal")
      openUrl(context, URL_NTES_WEB)
    }
  }

  fun openIrctcPnr(context: Context, pnrNumber: String? = null) {
    val cleanPnr = pnrNumber?.filter(Char::isDigit)?.takeIf { it.length == 10 }
    val copied = cleanPnr != null && copyToClipboard(context, "IRCTC PNR", cleanPnr)
    val launchedApp = launchPackage(context, PKG_IRCTC)
    if (launchedApp) {
      if (copied) showToast(context, "Copied PNR $cleanPnr — paste in IRCTC Rail Connect")
    } else {
      if (copied) showToast(context, "Copied PNR $cleanPnr — paste on indianrail.gov.in")
      openUrl(context, URL_PNR_WEB)
    }
  }

  fun openIndianRailPnrWeb(context: Context, pnrNumber: String? = null) {
    val cleanPnr = pnrNumber?.filter(Char::isDigit)?.takeIf { it.length == 10 }
    if (cleanPnr != null && copyToClipboard(context, "IRCTC PNR", cleanPnr)) {
      showToast(context, "Copied PNR $cleanPnr — paste on official PNR page")
    }
    openUrl(context, URL_PNR_WEB)
  }

  fun openIrctcBooking(context: Context, trainNumber: String? = null) {
    val cleanTrain = trainNumber?.filter(Char::isDigit)?.takeIf { it.length == 5 }
    val copied = cleanTrain != null && copyToClipboard(context, "Train Number", cleanTrain)
    val launchedApp = launchPackage(context, PKG_IRCTC)
    if (launchedApp) {
      if (copied) showToast(context, "Copied $cleanTrain — paste in IRCTC Rail Connect")
    } else {
      if (copied) showToast(context, "Copied $cleanTrain — opening IRCTC portal")
      openUrl(context, URL_IRCTC_BOOKING)
    }
  }

  fun openRailOne(context: Context, referenceValue: String? = null) {
    val cleanRef = referenceValue?.trim()?.takeIf { it.isNotBlank() }
    val copied = cleanRef != null && copyToClipboard(context, "Indian Railways Ref", cleanRef)
    val launchedApp = launchPackage(context, PKG_RAILONE)
    if (launchedApp) {
      if (copied) showToast(context, "Copied $cleanRef — paste inside RailOne")
    } else {
      if (copied) showToast(context, "Copied $cleanRef — opening RailOne on Play Store")
      openUrl(context, URL_RAILONE_PLAY)
    }
  }

  fun openUrl(context: Context, url: String) {
    runCatching {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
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
