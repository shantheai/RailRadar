package com.railradar.android.domain.usecase

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ComputeEtaUseCase {
  private val istFormat = SimpleDateFormat("HH:mm", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("Asia/Kolkata")
  }

  fun formatEtaIst(etaMillis: Long): String {
    if (etaMillis <= 0L) return "--:--"
    return synchronized(istFormat) { istFormat.format(Date(etaMillis)) }
  }

  fun minutesRemaining(etaMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
    return ((etaMillis - nowMillis) / 60_000L).toInt().coerceAtLeast(0)
  }
}
