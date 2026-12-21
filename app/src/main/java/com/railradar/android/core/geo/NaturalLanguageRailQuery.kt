package com.railradar.android.core.geo

import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.StationInfo
import java.util.Locale

data class ParsedRailQuery(
  val filter: RadarFilter? = null,
  val focusPoint: GeoPoint? = null,
  val focusLabel: String? = null,
  val sortByFastest: Boolean = false,
  val matchedTrains: List<LiveTrainTelemetry> = emptyList(),
  val summary: String? = null,
)

/**
 * Lightweight local natural-language query interpreter for queries such as
 * "Fastest train in Assam", "Rajdhani near Patna", "Delayed near NDLS", or "12302".
 */
object NaturalLanguageRailQuery {

  private val stateAliases = mapOf(
    "assam" to listOf("GHY", "DBRG", "KYQ", "SCL", "LMG", "MXN", "RNY"),
    "bihar" to listOf("PNBE", "GAYA", "MFP", "DBG", "BJU", "RJPB", "SHC", "BGP"),
    "kerala" to listOf("TVC", "ERS", "CLT", "KGQ", "TCR", "QLN", "KTYM"),
    "maharashtra" to listOf("CSMT", "MMCT", "PUNE", "NGP", "BSL", "NK", "SUR", "KYN", "DR"),
    "bengal" to listOf("HWH", "SDAH", "KOAA", "NJP", "ASN", "KGP", "MLDT"),
    "tamil" to listOf("MAS", "MS", "MDU", "CBE", "TPJ", "SA", "ED", "TEN"),
    "karnataka" to listOf("SBC", "YPR", "MYS", "UBL", "MAQ", "DWR", "BGM"),
    "gujarat" to listOf("ADI", "ST", "BRC", "RJT", "VAPI", "GIMB", "BHUJ"),
    "rajasthan" to listOf("JP", "JU", "UDZ", "AII", "KOTA", "BKN"),
    "kashmir" to listOf("SVDK", "JAT", "SINA", "UHP", "PTKC"),
    "goa" to listOf("MAO", "KRMI", "THVM"),
    "delhi" to listOf("NDLS", "NZM", "DLI", "ANVT", "DEE"),
  )

  private val riverAliases = mapOf(
    "ganga" to listOf("PNBE", "PRYJ", "BSB", "DDU", "BGP", "BJU", "HWH", "CNB"),
    "ganges" to listOf("PNBE", "PRYJ", "BSB", "DDU", "BGP", "BJU", "HWH", "CNB"),
    "brahmaputra" to listOf("GHY", "KYQ", "DBRG", "NBQ", "RNY", "BPRD"),
    "yamuna" to listOf("NDLS", "AGC", "PRYJ"),
    "godavari" to listOf("BZA", "SC"),
    "hooghly" to listOf("HWH", "SDAH", "NH", "BDC"),
  )

  fun parse(
    rawQuery: String,
    stations: List<StationInfo>,
    trains: List<LiveTrainTelemetry>,
  ): ParsedRailQuery? {
    val q = rawQuery.trim().lowercase(Locale.US)
    if (q.length < 4 || q.all { it.isDigit() }) return null

    // Handle "Where is 12301?" / "Find 22436"
    val embeddedDigits = Regex("\\b\\d{4,5}\\b").find(q)?.value
    if (embeddedDigits != null && (q.contains("where") || q.contains("find") || q.contains("track") || q.contains("status") || q.contains("train"))) {
      val hit = trains.firstOrNull { it.trainNumber == embeddedDigits }
      if (hit != null) {
        return ParsedRailQuery(
          focusPoint = GeoPoint(hit.latitude, hit.longitude),
          focusLabel = "${hit.trainNumber} · ${hit.trainName}",
          matchedTrains = listOf(hit),
          summary = "Located ${hit.trainNumber} (${hit.speedKmh} km/h)",
        )
      }
    }

    val hasIntent = q.contains("fastest") || q.contains("near ") || q.contains(" in ") ||
      q.contains("delayed") || q.contains("late") || q.contains("not running") || q.contains("stopped") ||
      q.contains("rajdhani") || q.contains("vande") || q.contains("shatabdi") ||
      q.contains("cancelled") || q.contains("diverted") || q.contains("exception") ||
      q.contains("freight") || q.contains("express") || q.contains("crossing") ||
      q.contains("longest") || q.contains("busy") || q.contains("local") || q.contains("suburban") ||
      q.contains("special")
    if (!hasIntent) return null

    val filter = when {
      q.contains("not running") || q.contains("stopped") -> RadarFilter.NOT_RUNNING
      q.contains("longest") -> RadarFilter.LONGEST_ROUTES
      q.contains("busy") -> RadarFilter.BUSY_STATIONS
      q.contains("special") -> RadarFilter.SPECIAL_TRAINS
      q.contains("vande") -> RadarFilter.VANDE_BHARAT
      q.contains("rajdhani") || q.contains("shatabdi") -> RadarFilter.RAJDHANI_SHATABDI
      q.contains("cancelled") || q.contains("diverted") || q.contains("exception") -> RadarFilter.EXCEPTIONS
      q.contains("delayed") || q.contains("late") -> RadarFilter.DELAYED
      q.contains("fastest") -> RadarFilter.FASTEST_NOW
      q.contains("express") || q.contains("local") || q.contains("suburban") -> RadarFilter.EXPRESS
      else -> null
    }

    val sortFastest = q.contains("fastest")

    // Detect region, river crossing, or station target
    val anchorText = when {
      q.contains("crossing ") -> q.substringAfter("crossing ")
      q.contains("near ") -> q.substringAfter("near ")
      q.contains(" in ") -> q.substringAfter(" in ")
      q.contains(" at ") -> q.substringAfter(" at ")
      else -> ""
    }.trim().trimEnd('?', '.', '!', ',', ';', ':')

    var focusPoint: GeoPoint? = null
    var focusLabel: String? = null
    var regionCodes: Set<String> = emptySet()

    if (anchorText.isNotBlank()) {
      val riverMatch = riverAliases.entries.firstOrNull { anchorText.contains(it.key) }
      val stateMatch = if (riverMatch == null) stateAliases.entries.firstOrNull { anchorText.contains(it.key) } else null
      if (riverMatch != null) {
        regionCodes = riverMatch.value.toSet()
        focusLabel = "${riverMatch.key.replaceFirstChar { it.uppercaseChar() }} River"
        val stPts = stations.filter { it.code in regionCodes }
        if (stPts.isNotEmpty()) {
          focusPoint = GeoPoint(stPts.map { it.latitude }.average(), stPts.map { it.longitude }.average())
        }
      } else if (stateMatch != null) {
        regionCodes = stateMatch.value.toSet()
        focusLabel = stateMatch.key.replaceFirstChar { it.uppercaseChar() }
        val stPts = stations.filter { it.code in regionCodes || it.state.lowercase(Locale.US).contains(stateMatch.key) }
        if (stPts.isNotEmpty()) {
          focusPoint = GeoPoint(
            latitude = stPts.map { it.latitude }.average(),
            longitude = stPts.map { it.longitude }.average(),
          )
        }
      } else {
        val genericPrefixes = setOf("new", "old", "east", "west", "north", "south", "upper", "lower", "city", "town", "road", "cantt", "junction")
        val st = stations.firstOrNull {
          val firstWord = it.name.substringBefore(" ").lowercase(Locale.US)
          it.code.equals(anchorText, ignoreCase = true) ||
            it.name.lowercase(Locale.US).contains(anchorText) ||
            (firstWord.length >= 4 && firstWord !in genericPrefixes && Regex("\\b${Regex.escape(firstWord)}\\b").containsMatchIn(anchorText))
        }
        if (st != null) {
          focusPoint = GeoPoint(st.latitude, st.longitude)
          focusLabel = "${st.code} · ${st.name}"
        }
      }
    }

    var pool = trains
    when {
      q.contains("rajdhani") -> pool = pool.filter { it.rakeType == RakeType.RAJDHANI_LHB }
      q.contains("shatabdi") -> pool = pool.filter { it.rakeType == RakeType.SHATABDI_LHB }
      q.contains("vande") -> pool = pool.filter { it.rakeType == RakeType.VANDE_BHARAT }
      q.contains("freight") -> pool = pool.filter { it.rakeType == RakeType.FREIGHT }
    }
    when {
      q.contains("not running") || q.contains("stopped") -> pool = pool.filter { it.isNotRunning }
      q.contains("cancelled") || q.contains("diverted") || q.contains("exception") -> {
        pool = pool.filter { it.exceptionType != com.railradar.android.domain.model.TrainExceptionType.NONE }
      }
      q.contains("delayed") || q.contains("late") -> pool = pool.filter { !it.isNotRunning && it.delayMinutes > 4 }
    }

    if (focusPoint != null) {
      val maxKm = if (regionCodes.isNotEmpty()) 480.0 else 220.0
      pool = pool.filter { tr ->
        Haversine.distanceMeters(focusPoint.latitude, focusPoint.longitude, tr.latitude, tr.longitude) / 1000.0 <= maxKm
      }
    }

    val ranked = when {
      sortFastest -> pool.filter { !it.isNotRunning }.sortedByDescending { it.speedKmh }
      filter == RadarFilter.DELAYED -> pool.sortedByDescending { it.delayMinutes }
      focusPoint != null -> pool.sortedBy {
        Haversine.distanceMeters(focusPoint.latitude, focusPoint.longitude, it.latitude, it.longitude)
      }
      else -> pool
    }.take(8)

    val labelParts = buildList {
      if (filter != null) add(filter.label)
      if (focusLabel != null) add("near $focusLabel")
    }
    return ParsedRailQuery(
      filter = filter,
      focusPoint = focusPoint,
      focusLabel = focusLabel,
      sortByFastest = sortFastest,
      matchedTrains = ranked,
      summary = if (labelParts.isNotEmpty()) "${labelParts.joinToString(" ")} (${ranked.size})" else null,
    )
  }
}
