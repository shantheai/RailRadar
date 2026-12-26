package com.railradar.android.feature.explore

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.railradar.android.core.designsystem.LocalRailRadarColors
import com.railradar.android.core.designsystem.TelemetryNumericStyle
import com.railradar.android.core.links.OfficialRailApps
import com.railradar.android.core.pnr.PnrTextParser
import java.util.Locale
import org.json.JSONTokener

/**
 * In-app viewer for the official Indian Railways PNR Enquiry portal
 * (`https://www.indianrail.gov.in/enquiry/PNR/PnrEnquiry.html`).
 *
 * Zero API keys required, zero third-party scraping, and zero CAPTCHA bypass:
 * it pre-fills only the user's own 10-digit PNR input box so they simply solve
 * the official math captcha directly inside the app and view live PRS status.
 * Tapping **Save Result** reads visible status text on demand so the ticket can
 * light up on RailRadar's 3D Coach Map & My Seat Guide.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OfficialPnrWebSheet(
  pnrNumber: String,
  onSaveResultText: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val ext = LocalRailRadarColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val cleanPnr = remember(pnrNumber) { pnrNumber.filter(Char::isDigit).take(10) }
  var progress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var pageError by remember { mutableStateOf<String?>(null) }
  var hintMessage by remember { mutableStateOf<String?>(null) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      webViewRef?.let { wv ->
        wv.stopLoading()
        wv.destroy()
      }
      webViewRef = null
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    dragHandle = null,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(0.92f)
        .navigationBarsPadding()
        .testTag("official_pnr_web_sheet"),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Official Live PNR",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (cleanPnr.length == 10) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
              ) {
                Text(
                  text = PnrTextParser.maskPnr(cleanPnr),
                  style = TelemetryNumericStyle.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
          Text(
            text = "No API key needed · Enter the quick captcha below to see live status",
            style = MaterialTheme.typography.labelSmall,
            color = ext.onSurfaceMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(
          onClick = {
            pageError = null
            hintMessage = null
            webViewRef?.reload()
          },
        ) {
          Icon(Icons.Outlined.Refresh, contentDescription = "Reload official PNR page")
        }
        IconButton(
          onClick = { OfficialRailApps.openIndianRailPnrWeb(context, cleanPnr) },
        ) {
          Icon(Icons.Outlined.OpenInBrowser, contentDescription = "Open in browser")
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Outlined.Close, contentDescription = "Close official PNR sheet")
        }
      }

      if (isLoading && progress in 0..99) {
        LinearProgressIndicator(
          progress = { (progress.coerceIn(5, 100) / 100f) },
          modifier = Modifier.fillMaxWidth(),
        )
      } else {
        HorizontalDivider(color = ext.glassStroke)
      }

      hintMessage?.let { msg ->
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
          shape = RoundedCornerShape(8.dp),
          color = ext.statusMinorDelay.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, ext.statusMinorDelay.copy(alpha = 0.35f)),
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.labelSmall,
            color = ext.statusMinorDelay,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }

      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surface),
      ) {
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { ctx ->
            WebView(ctx).apply {
              layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
              configureHardenedPnrWebView(this)
              webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                  progress = newProgress
                }
              }
              webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                  view: WebView?,
                  request: WebResourceRequest?,
                ): Boolean {
                  val target = request?.url?.toString()
                  return !isAllowedOfficialPnrUrl(target)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                  isLoading = true
                  pageError = null
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                  isLoading = false
                  if (isAllowedOfficialPnrUrl(url)) {
                    buildPnrAutofillScript(cleanPnr)?.let { js ->
                      view?.evaluateJavascript(js, null)
                    }
                  }
                }

                override fun onReceivedError(
                  view: WebView?,
                  request: WebResourceRequest?,
                  error: WebResourceError?,
                ) {
                  if (request?.isForMainFrame == true) {
                    isLoading = false
                    pageError = "Could not load indianrail.gov.in (${error?.description ?: "network error"}). Try Reload or Open in Browser."
                  }
                }

                override fun onReceivedSslError(
                  view: WebView?,
                  handler: SslErrorHandler?,
                  error: SslError?,
                ) {
                  handler?.cancel()
                  isLoading = false
                  pageError = "Secure connection to indianrail.gov.in failed. Open in Browser instead."
                }
              }
              webViewRef = this
              loadUrl(OfficialRailApps.URL_PNR_WEB)
            }
          },
        )

        pageError?.let { err ->
          Surface(
            modifier = Modifier
              .align(Alignment.Center)
              .padding(20.dp),
            shape = RoundedCornerShape(14.dp),
            color = ext.surfaceElevated,
            border = BorderStroke(1.dp, ext.glassStroke),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(err, style = MaterialTheme.typography.bodySmall)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = {
                    pageError = null
                    webViewRef?.loadUrl(OfficialRailApps.URL_PNR_WEB)
                  },
                ) {
                  Text("Retry")
                }
                Button(
                  onClick = { OfficialRailApps.openIndianRailPnrWeb(context, cleanPnr) },
                ) {
                  Text("Open in Browser")
                }
              }
            }
          }
        }
      }

      HorizontalDivider(color = ext.glassStroke)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = {
            if (cleanPnr.length == 10 && OfficialRailApps.copyToClipboard(context, "IRCTC PNR", cleanPnr)) {
              hintMessage = "Copied PNR ${PnrTextParser.maskPnr(cleanPnr)} — paste in the box if needed."
            }
          },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 46.dp),
        ) {
          Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Copy PNR", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(
          onClick = {
            val wv = webViewRef
            if (wv == null) {
              hintMessage = "Wait for the official page to finish loading first."
              return@Button
            }
            wv.evaluateJavascript("(function(){return document.body ? document.body.innerText : '';})()") { rawJson ->
              val bodyText = runCatching {
                JSONTokener(rawJson ?: "\"\"").nextValue()?.toString().orEmpty()
              }.getOrDefault("")
              val extracted = extractOfficialPnrResultText(bodyText, cleanPnr)
              if (extracted != null) {
                onSaveResultText(extracted)
                onDismiss()
              } else {
                hintMessage = "Solve the captcha and view live status first, then tap Save Result."
              }
            }
          },
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 46.dp)
            .testTag("official_pnr_save_result_button"),
        ) {
          Text("Save Result", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
private fun configureHardenedPnrWebView(webView: WebView) {
  webView.settings.apply {
    javaScriptEnabled = true // Required for official indianrail.gov.in form & captcha
    domStorageEnabled = true
    allowFileAccess = false
    allowContentAccess = false
    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    builtInZoomControls = true
    displayZoomControls = false
    loadWithOverviewMode = true
    useWideViewPort = true
    javaScriptCanOpenWindowsAutomatically = false
    setSupportMultipleWindows(false)
  }
}

/** Allows HTTPS navigation exclusively on `indianrail.gov.in` and its subdomains. */
internal fun isAllowedOfficialPnrUrl(rawUrl: String?): Boolean {
  if (rawUrl.isNullOrBlank()) return false
  val parsed = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return false
  val scheme = parsed.scheme?.lowercase(Locale.US) ?: return false
  val host = parsed.host?.lowercase(Locale.US) ?: return false
  if (!parsed.userInfo.isNullOrEmpty()) return false
  return scheme == "https" && (host == "indianrail.gov.in" || host.endsWith(".indianrail.gov.in"))
}

/**
 * Generates a narrow JS snippet that pre-fills ONLY the empty PNR input field
 * with the user's strictly numeric 10-digit PNR. Never reads, solves, clicks, or
 * submits any CAPTCHA element.
 */
internal fun buildPnrAutofillScript(pnr: String): String? {
  val digits = pnr.filter(Char::isDigit)
  if (digits.length != 10) return null
  return """
    (function() {
      var pnr = '$digits';
      var selectors = [
        '#inputPnrNo',
        'input[name="inputPnrNo"]',
        'input[name="lccp_pnrno1"]',
        'input[id*="pnr" i]',
        'input[name*="pnr" i]',
        'input[placeholder*="PNR" i]'
      ];
      for (var i = 0; i < selectors.length; i++) {
        var el = document.querySelector(selectors[i]);
        if (el && el.type !== 'hidden' && !el.disabled && !el.value) {
          el.value = pnr;
          el.dispatchEvent(new Event('input', { bubbles: true }));
          el.dispatchEvent(new Event('change', { bubbles: true }));
          break;
        }
      }
    })();
  """.trimIndent()
}

/**
 * Extracts the official result section between `"You Queried For"` and `"LEGENDS"`
 * (preventing false status matches against the static legend table). Returns `null`
 * if the user has not yet submitted the captcha and loaded a result for [expectedPnr].
 */
internal fun extractOfficialPnrResultText(pageText: String, expectedPnr: String): String? {
  val cleanExpected = expectedPnr.filter(Char::isDigit).takeIf { it.length == 10 } ?: return null
  val lower = pageText.lowercase(Locale.US)
  val markerIdx = lower.indexOf("you queried for")
  if (markerIdx < 0) return null
  val sliceAfter = pageText.substring(markerIdx)
  val legendsIdx = sliceAfter.lowercase(Locale.US).indexOf("legends")
  val focused = if (legendsIdx > 0) sliceAfter.substring(0, legendsIdx) else sliceAfter
  if (!focused.contains(cleanExpected)) return null
  val statusKeywords = listOf("cnf", "rac", "wl", "chart", "confirmed", "waiting", "coach")
  val focusedLower = focused.lowercase(Locale.US)
  if (statusKeywords.none { it in focusedLower }) return null
  return focused.trim().take(2_500)
}
