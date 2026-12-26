package com.railradar.android.core.pnr

/**
 * Pure, on-device helpers for detecting, masking (DPDP Act 2023 privacy), and
 * parsing official Indian Railways / IRCTC booking SMS or ticket confirmation text.
 *
 * Zero network calls, zero CAPTCHA interaction, zero third-party API dependency.
 */
object PnrTextParser {

  data class ParsedTicketText(
    val pnrNumber: String,
    val trainNumber: String = "",
    val journeyDateLabel: String = "",
    val fromCode: String = "",
    val toCode: String = "",
    val boardingClass: String = "",
    val coachCode: String = "",
    val berthNumber: Int = 0,
    val currentStatus: String = "",
  )

  private val pnrTokenRegex = Regex("""(?<![+\d])\d{10}(?!\d)""")
  private val pnrLabelRegex = Regex("""(?i)PNR[\s:#-]*(\d{10})(?!\d)""")
  private val trainLabelRegex = Regex("""(?i)(?:TRN|TRAIN|T\.NO\.?)[\s:#.-]*(\d{5})(?!\d)""")
  private val standaloneTrainRegex = Regex("""\b([0-9]{5})\b""")
  private val classRegex = Regex("""(?i)(?:CLS|CLASS)[\s:/-]*(1A|2A|3A|3E|CC|EC|SL|2S)\b|\b(1A|2A|3A|3E|CC|EC|SL|2S)\b""")
  private val routeDashRegex = Regex("""\b([A-Z]{2,5})\s*(?:-|–|->|→|TO)\s*([A-Z]{2,5})\b""")
  private val dateRegex = Regex("""\b(\d{1,2}[-/](?:\d{1,2}|[A-Za-z]{3})[-/]\d{2,4})\b""")
  private val coachBerthRegex = Regex("""(?i)\b([ABHSMCE][A-Z]?\d{1,2})\s*[,/:\s-]+\s*(\d{1,3})\b""")
  private val statusRegex = Regex("""(?i)\b(CNF|CONFIRMED|RAC\s*\d*|WL\s*\d*|RLWL\s*\d*|PQWL\s*\d*|GNWL\s*\d*)\b""")

  private val ignoredRouteWords = setOf("SMS", "PNR", "INR", "GST", "RS", "TOT", "FARE", "AMT", "CNF", "RAC", "FROM", "DATE", "TIME", "DEP", "ARR", "DOJ", "TRN", "CLS", "BKG", "EKT", "FOR", "AND", "NOT", "THE", "YOUR", "SEAT", "BERTH", "AUTO")

  /** Extracts a valid 10-digit PNR from clipboard or SMS text, preferring labeled matches. */
  fun extractPnr(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim()
    if (trimmed.length == 10 && trimmed.all(Char::isDigit)) return trimmed
    pnrLabelRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
    // Avoid matching obvious 10-digit phone numbers unless explicitly labeled as PNR.
    val lower = trimmed.lowercase(java.util.Locale.US)
    val looksLikePhone = lower.contains("call ") || lower.contains("tel:") || lower.contains("+91")
    if (looksLikePhone && !lower.contains("pnr")) return null
    return pnrTokenRegex.find(trimmed)?.value
  }

  /** Masks middle digits for logs/notifications/chips (DPDP Act 2023 privacy): `12****7890`. */
  fun maskPnr(pnr: String): String {
    val digits = pnr.filter(Char::isDigit)
    if (digits.length < 6) return "****"
    return "${digits.take(2)}****${digits.takeLast(4)}"
  }

  /**
   * Parses user-pasted official IRCTC booking SMS or e-ticket text locally.
   * Returns `null` if no valid 10-digit PNR is present.
   */
  fun parseTicketText(raw: String?): ParsedTicketText? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val pnr = extractPnr(text) ?: return null

    val trainNo = trainLabelRegex.find(text)?.groupValues?.getOrNull(1)
      ?: standaloneTrainRegex.findAll(text)
        .map { it.groupValues[1] }
        .firstOrNull { !pnr.contains(it) && (it.startsWith("0") || it.startsWith("1") || it.startsWith("2")) }
      ?: ""

    val classMatch = classRegex.find(text)
    val boardingClass = (classMatch?.groupValues?.getOrNull(1).orEmpty()
      .ifBlank { classMatch?.groupValues?.getOrNull(2).orEmpty() })
      .uppercase(java.util.Locale.US)

    val dateLabel = dateRegex.find(text)?.groupValues?.getOrNull(1).orEmpty()

    var fromCode = ""
    var toCode = ""
    for (m in routeDashRegex.findAll(text.uppercase(java.util.Locale.US))) {
      val a = m.groupValues[1]
      val b = m.groupValues[2]
      if (a !in ignoredRouteWords && b !in ignoredRouteWords && a != b) {
        fromCode = a
        toCode = b
        break
      }
    }

    val coachMatch = coachBerthRegex.find(text)
    val coachCode = coachMatch?.groupValues?.getOrNull(1)?.uppercase(java.util.Locale.US).orEmpty()
    val berthNumber = coachMatch?.groupValues?.getOrNull(2)?.toIntOrNull()?.takeIf { it in 1..120 } ?: 0

    val statusRaw = statusRegex.find(text)?.groupValues?.getOrNull(1)?.uppercase(java.util.Locale.US).orEmpty()
    val normalizedStatus = if (statusRaw == "CONFIRMED") "CNF" else statusRaw.replace(Regex("""\s+"""), "")

    return ParsedTicketText(
      pnrNumber = pnr,
      trainNumber = trainNo,
      journeyDateLabel = dateLabel,
      fromCode = fromCode,
      toCode = toCode,
      boardingClass = boardingClass,
      coachCode = coachCode,
      berthNumber = berthNumber,
      currentStatus = normalizedStatus.ifBlank { "IMPORTED" },
    )
  }
}
