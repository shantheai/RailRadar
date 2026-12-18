package com.railradar.android.domain.usecase

import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.domain.model.filteredBy
import com.railradar.android.domain.repository.TrainRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ObserveLiveTrainsUseCase(
  private val trainRepository: TrainRepository,
) {
  operator fun invoke(filter: RadarFilter = RadarFilter.ALL): Flow<List<LiveTrainTelemetry>> {
    return trainRepository.observeLiveTrains().map { trains -> trains.filteredBy(filter) }
  }
}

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
