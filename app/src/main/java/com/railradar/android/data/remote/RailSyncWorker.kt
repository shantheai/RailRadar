package com.railradar.android.data.remote

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.railradar.android.RailRadarApp
import com.railradar.android.domain.repository.SyncOutcome
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

class RailSyncWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? RailRadarApp ?: return Result.failure()
    try {
      val cutoff = System.currentTimeMillis() - (8L * 24L * 60L * 60L * 1000L)
      app.container.database.trainDao().pruneObservations(cutoff)
    } catch (ce: CancellationException) {
      throw ce
    } catch (_: Throwable) {
      // Non-fatal pruning failure
    }
    return when (app.container.trainRepository.refreshTelemetryCache()) {
      SyncOutcome.Success, SyncOutcome.NotModified -> Result.success()
      is SyncOutcome.Offline -> if (runAttemptCount < 3) Result.retry() else Result.failure()
      is SyncOutcome.Error -> if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
  }

  companion object {
    private const val PERIODIC_WORK_NAME = "railradar_periodic_sync"
    private const val IMMEDIATE_WORK_NAME = "railradar_immediate_sync"

    fun schedulePeriodic(context: Context) {
      val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()
      val request = PeriodicWorkRequestBuilder<RailSyncWorker>(6, TimeUnit.HOURS)
        .setConstraints(constraints)
        .build()
      WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        PERIODIC_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
      )
    }

    fun triggerImmediate(context: Context) {
      val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
      val request = OneTimeWorkRequestBuilder<RailSyncWorker>()
        .setConstraints(constraints)
        .build()
      WorkManager.getInstance(context).enqueueUniqueWork(
        IMMEDIATE_WORK_NAME,
        ExistingWorkPolicy.KEEP,
        request,
      )
    }
  }
}
