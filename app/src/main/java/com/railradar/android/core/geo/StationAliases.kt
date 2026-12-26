package com.railradar.android.core.geo

import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/**
 * Colloquial, regional, and historical Indian city aliases mapped to station-code
 * clusters, plus lightweight bounded Levenshtein fuzzy matching for typo tolerance.
 */
object StationAliases {

  private val aliasToCodes: Map<String, Set<String>> = mapOf(
    "delhi" to setOf("NDLS", "DLI", "NZM", "ANVT", "DEE", "DSJ"),
    "dilli" to setOf("NDLS", "DLI", "NZM", "ANVT", "DEE"),
    "purani dilli" to setOf("DLI"),
    "old delhi" to setOf("DLI"),
    "new delhi" to setOf("NDLS"),
    "nizamuddin" to setOf("NZM"),
    "mumbai" to setOf("CSMT", "MMCT", "LTT", "BDTS", "DR", "BVI", "TNA", "PNVL", "KYN"),
    "bombay" to setOf("CSMT", "MMCT", "LTT", "BDTS", "DR"),
    "bct" to setOf("MMCT"),
    "csmt" to setOf("CSMT"),
    "dadar" to setOf("DR", "DDR"),
    "bangalore" to setOf("SBC", "SMVB", "YPR", "YNK", "BNC", "KJM"),
    "bengaluru" to setOf("SBC", "SMVB", "YPR", "YNK", "BNC", "KJM"),
    "blr" to setOf("SBC", "SMVB", "YPR"),
    "kolkata" to setOf("HWH", "SDAH", "KOAA", "SHM"),
    "calcutta" to setOf("HWH", "SDAH", "KOAA", "SHM"),
    "howrah" to setOf("HWH"),
    "chennai" to setOf("MAS", "MS", "TBM", "PER"),
    "madras" to setOf("MAS", "MS", "TBM", "PER"),
    "hyderabad" to setOf("SC", "HYB", "KCG", "CHZ"),
    "secunderabad" to setOf("SC"),
    "varanasi" to setOf("BSB", "BSBS", "DDU", "BCY"),
    "benaras" to setOf("BSB", "BSBS", "DDU"),
    "banaras" to setOf("BSB", "BSBS", "DDU"),
    "kashi" to setOf("BSB", "BSBS", "KEI"),
    "mughalsarai" to setOf("DDU"),
    "prayagraj" to setOf("PRYJ", "PYGS", "PRRB", "SFG"),
    "allahabad" to setOf("PRYJ", "PYGS", "PRRB", "SFG"),
    "ayodhya" to setOf("AY", "AYC"),
    "faizabad" to setOf("AYC"),
    "pune" to setOf("PUNE", "SVJR", "HDP"),
    "poona" to setOf("PUNE"),
    "ahmedabad" to setOf("ADI", "SBIB", "MAN"),
    "amdavad" to setOf("ADI", "SBIB"),
    "baroda" to setOf("BRC"),
    "vadodara" to setOf("BRC"),
    "gurugram" to setOf("GGN"),
    "gurgaon" to setOf("GGN"),
    "kanpur" to setOf("CNB", "CPA"),
    "cawnpore" to setOf("CNB"),
    "vizag" to setOf("VSKP", "DVD"),
    "visakhapatnam" to setOf("VSKP", "DVD"),
    "trivandrum" to setOf("TVC", "KCVL"),
    "thiruvananthapuram" to setOf("TVC", "KCVL"),
    "cochin" to setOf("ERS", "ERN"),
    "kochi" to setOf("ERS", "ERN"),
    "mysore" to setOf("MYS"),
    "mysuru" to setOf("MYS"),
    "calicut" to setOf("CLT"),
    "kozhikode" to setOf("CLT"),
    "mangalore" to setOf("MAQ", "MAJN"),
    "mangaluru" to setOf("MAQ", "MAJN"),
    "gauhati" to setOf("GHY", "KYQ"),
    "guwahati" to setOf("GHY", "KYQ"),
    "pondicherry" to setOf("PDY"),
    "puducherry" to setOf("PDY"),
    "charbagh" to setOf("LKO", "LJN"),
    "lucknow" to setOf("LKO", "LJN", "ASH"),
    "jaipur" to setOf("JP", "GADJ"),
    "patna" to setOf("PNBE", "RJPB", "PPTA", "DNR"),
  )

  /** Returns matching station codes for an exact or prefix colloquial alias query. */
  fun expandAliasCodes(rawQuery: String): Set<String> {
    val q = rawQuery.trim().lowercase(Locale.US)
    if (q.length < 3) return emptySet()
    aliasToCodes[q]?.let { return it }
    val out = LinkedHashSet<String>()
    aliasToCodes.forEach { (alias, codes) ->
      if (alias.startsWith(q) || q.contains(alias)) {
        out.addAll(codes)
      }
    }
    return out
  }

  /**
   * Returns station codes for colloquial city aliases within bounded Levenshtein
   * edit distance of [rawQuery] (for typos like `"banglore"` -> `"bangalore"` -> `SBC`/`SMVB`).
   */
  fun expandFuzzyAliasCodes(rawQuery: String): Set<String> {
    val q = rawQuery.trim().lowercase(Locale.US)
    if (q.length < 4) return emptySet()
    val maxDist = if (q.length >= 6) 2 else 1
    val out = LinkedHashSet<String>()
    aliasToCodes.forEach { (alias, codes) ->
      if (abs(q.length - alias.length) <= maxDist && boundedLevenshtein(q, alias, maxDist) <= maxDist) {
        out.addAll(codes)
      }
    }
    return out
  }

  /**
   * Returns true if [query] is within edit distance 1 (len 4..5) or 2 (len >= 6) of
   * [candidate] or any space-separated word inside [candidate].
   */
  fun isFuzzyMatch(query: String, candidate: String): Boolean {
    val q = query.trim().lowercase(Locale.US)
    if (q.length < 4) return false
    val maxDist = if (q.length >= 6) 2 else 1
    val c = candidate.trim().lowercase(Locale.US)
    if (c.contains(q)) return true
    if (abs(q.length - c.length) <= maxDist && boundedLevenshtein(q, c, maxDist) <= maxDist) {
      return true
    }
    val words = c.split(' ', '-', '(', ')')
    for (word in words) {
      if (word.length < 3) continue
      if (abs(q.length - word.length) <= maxDist && boundedLevenshtein(q, word, maxDist) <= maxDist) {
        return true
      }
    }
    return false
  }

  private fun boundedLevenshtein(a: String, b: String, maxDist: Int): Int {
    if (a == b) return 0
    val la = a.length
    val lb = b.length
    if (abs(la - lb) > maxDist) return maxDist + 1
    var prev = IntArray(lb + 1) { it }
    var curr = IntArray(lb + 1)
    for (i in 1..la) {
      curr[0] = i
      var rowMin = curr[0]
      val ca = a[i - 1]
      for (j in 1..lb) {
        val cost = if (ca == b[j - 1]) 0 else 1
        val del = prev[j] + 1
        val ins = curr[j - 1] + 1
        val sub = prev[j - 1] + cost
        val best = min(min(del, ins), sub)
        curr[j] = best
        if (best < rowMin) rowMin = best
      }
      if (rowMin > maxDist) return maxDist + 1
      val tmp = prev
      prev = curr
      curr = tmp
    }
    return prev[lb]
  }
}
