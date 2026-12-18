package com.railradar.android.core.location

import android.Manifest
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.railradar.android.MainActivity
import com.railradar.android.R
import com.railradar.android.RailRadarApp
import com.railradar.android.widget.RailJourneyWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class JourneyForegroundService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var trackingJob: Job? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        trackingJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_START -> {
        val trainNumber = intent.getStringExtra(EXTRA_TRAIN_NO).orEmpty()
        val destCode = intent.getStringExtra(EXTRA_DEST_CODE).orEmpty()
        startOngoingJourneyTracking(trainNumber, destCode)
      }
    }
    return START_STICKY
  }

  private fun startOngoingJourneyTracking(trainNumber: String, destCode: String) {
    val scheduler = DestinationAlarmScheduler(this)
    scheduler.ensureChannel()

    val notification = buildNotification(
      trainNo = trainNumber,
      speedKmh = 0,
      delayMin = 0,
      nextStation = destCode.ifBlank { "--" },
      platform = "1",
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }

    val app = applicationContext as? RailRadarApp ?: return
    trackingJob?.cancel()
    trackingJob = serviceScope.launch {
      app.container.trainRepository.observeLiveTrains().collectLatest { trains ->
        val match = trains.firstOrNull { it.trainNumber == trainNumber } ?: return@collectLatest
        val nextStation = destCode.ifBlank { match.nextStationCode }
        val updated = buildNotification(
          trainNo = match.trainNumber,
          speedKmh = match.speedKmh,
          delayMin = match.delayMinutes,
          nextStation = nextStation,
          platform = match.platformNumber ?: "-",
        )
        val nm = ContextCompat.getSystemService(this@JourneyForegroundService, android.app.NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, updated)

        RailJourneyWidgetUpdater.updateSnapshot(
          context = this@JourneyForegroundService,
          trainNumber = match.trainNumber,
          trainName = match.trainName,
          speedKmh = match.speedKmh,
          delayMinutes = match.delayMinutes,
          nextStation = match.nextStationCode,
          platformNumber = match.platformNumber ?: "-",
        )
      }
    }
  }

  private fun buildNotification(
    trainNo: String,
    speedKmh: Int,
    delayMin: Int,
    nextStation: String,
    platform: String,
  ): android.app.Notification {
    val delayText = if (delayMin <= 4) "On time" else "+$delayMin min"
    val openIntent = PendingIntent.getActivity(
      this,
      NOTIFICATION_ID,
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val stopIntent = PendingIntent.getService(
      this,
      NOTIFICATION_ID + 1,
      Intent(this, JourneyForegroundService::class.java).apply { action = ACTION_STOP },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    return NotificationCompat.Builder(this, DestinationAlarmScheduler.JOURNEY_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle("Train $trainNo · $speedKmh km/h · $delayText")
      .setContentText("Next: $nextStation · PF $platform")
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .addAction(0, "End Journey", stopIntent)
      .build()
  }

  override fun onDestroy() {
    trackingJob?.cancel()
    serviceScope.cancel()
    super.onDestroy()
  }

  companion object {
    const val ACTION_START = "com.railradar.android.action.START_JOURNEY"
    const val ACTION_STOP = "com.railradar.android.action.STOP_JOURNEY"
    const val EXTRA_TRAIN_NO = "extra_train_no"
    const val EXTRA_DEST_CODE = "extra_dest_code"
    private const val NOTIFICATION_ID = 4042

    fun start(context: Context, trainNumber: String, destCode: String) {
      val fineOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
      if (!fineOk) return
      val intent = Intent(context, JourneyForegroundService::class.java).apply {
        action = ACTION_START
        putExtra(EXTRA_TRAIN_NO, trainNumber)
        putExtra(EXTRA_DEST_CODE, destCode)
      }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      context.startService(
        Intent(context, JourneyForegroundService::class.java).apply { action = ACTION_STOP },
      )
    }
  }
}
