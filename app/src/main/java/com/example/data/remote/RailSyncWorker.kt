package com.example.data.remote

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.RailRadarApp
import java.util.concurrent.TimeUnit

class RailSyncWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? RailRadarApp ?: return Result.failure()
    return runCatching {
      val synced = app.container.trainRepository.refreshTelemetryCache()
      if (synced) Result.success() else Result.retry()
    }.getOrElse { Result.retry() }
  }

  companion object {
    private const val PERIODIC_WORK_NAME = "railradar_periodic_sync"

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
      val request = OneTimeWorkRequestBuilder<RailSyncWorker>().build()
      WorkManager.getInstance(context).enqueue(request)
    }
  }
}
