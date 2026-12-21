package com.railradar.android.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.railradar.android.MainActivity
import com.railradar.android.R
import com.railradar.android.RailRadarApp
import com.railradar.android.domain.model.DestinationAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DestinationAlarmScheduler(private val context: Context) {

  private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

  fun ensureChannel() {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (manager.getNotificationChannel(CHANNEL_ID) == null) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        context.getString(R.string.alarm_channel_name),
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = context.getString(R.string.alarm_channel_desc)
        enableVibration(true)
        vibrationPattern = longArrayOf(0L, 450L, 250L, 450L, 250L, 500L)
        setSound(
          RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
          android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_ALARM)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build(),
        )
      }
      manager.createNotificationChannel(channel)
    }
    if (manager.getNotificationChannel(JOURNEY_CHANNEL_ID) == null) {
      val ongoingChannel = NotificationChannel(
        JOURNEY_CHANNEL_ID,
        context.getString(R.string.journey_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = context.getString(R.string.journey_channel_desc)
      }
      manager.createNotificationChannel(ongoingChannel)
    }
  }

  fun hasNotificationPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun canScheduleExactAlarms(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      alarmManager.canScheduleExactAlarms()
    } else {
      true
    }
  }

  fun buildExactAlarmSettingsIntent(): Intent? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
        data = Uri.parse("package:${context.packageName}")
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
      }
    } else {
      null
    }
  }

  data class AlarmScheduleResult(
    val scheduled: Boolean,
    val isExact: Boolean,
    val errorMessage: String? = null,
  )

  /**
   * Schedules an exact (when permitted) or inexact wake-up alarm and reports the real outcome.
   * Proximity arrival alerts run inside JourneyForegroundService while active journey tracking is on
   * (no ACCESS_BACKGROUND_LOCATION permission required).
   */
  @SuppressLint("MissingPermission")
  fun scheduleWithStatus(alarm: DestinationAlarm): AlarmScheduleResult {
    return runCatching {
      ensureChannel()
      val pending = buildPendingIntent(
        alarmId = alarm.id,
        trainNumber = alarm.trainNumber,
        stationCode = alarm.targetStationCode,
        stationName = alarm.targetStationName,
        leadMinutes = alarm.leadMinutes,
      )
      val triggerAt = alarm.triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L)
      if (canScheduleExactAlarms()) {
        try {
          alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
          AlarmScheduleResult(scheduled = true, isExact = true)
        } catch (sec: SecurityException) {
          alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
          AlarmScheduleResult(
            scheduled = true,
            isExact = false,
            errorMessage = "Exact alarm permission revoked; fell back to approximate alarm",
          )
        }
      } else {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        AlarmScheduleResult(scheduled = true, isExact = false)
      }
    }.getOrElse { err ->
      AlarmScheduleResult(
        scheduled = false,
        isExact = false,
        errorMessage = err.message ?: "Failed to schedule alarm",
      )
    }
  }

  fun schedule(alarm: DestinationAlarm): Boolean = scheduleWithStatus(alarm).scheduled

  fun cancel(alarmId: Long, stationCode: String = "") {
    val intent = Intent(context, DestinationAlarmReceiver::class.java)
    val pending = PendingIntent.getBroadcast(
      context,
      alarmId.toInt(),
      intent,
      PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    )
    if (pending != null) {
      alarmManager.cancel(pending)
      pending.cancel()
    }
  }

  private fun buildPendingIntent(
    alarmId: Long,
    trainNumber: String,
    stationCode: String,
    stationName: String,
    leadMinutes: Int,
  ): PendingIntent {
    val intent = Intent(context, DestinationAlarmReceiver::class.java).apply {
      putExtra(EXTRA_ALARM_ID, alarmId)
      putExtra(EXTRA_TRAIN_NO, trainNumber)
      putExtra(EXTRA_STATION_CODE, stationCode)
      putExtra(EXTRA_STATION_NAME, stationName)
      putExtra(EXTRA_LEAD_MINUTES, leadMinutes)
    }
    return PendingIntent.getBroadcast(
      context,
      alarmId.toInt(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    const val CHANNEL_ID = "railradar_arrival_alarms"
    const val JOURNEY_CHANNEL_ID = "railradar_ongoing_journey"
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_TRAIN_NO = "extra_train_no"
    const val EXTRA_STATION_CODE = "extra_station_code"
    const val EXTRA_STATION_NAME = "extra_station_name"
    const val EXTRA_LEAD_MINUTES = "extra_lead_minutes"
  }
}

internal fun postArrivalWakeNotification(
  context: Context,
  alarmId: Long,
  trainNo: String,
  stationCode: String,
  stationName: String,
  subtitle: String,
) {
  DestinationAlarmScheduler(context).ensureChannel()
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
      PackageManager.PERMISSION_GRANTED
    if (!granted) return
  }

  val notifId = 101 + (alarmId.toInt() and 0x7FFF)
  val openAppIntent = Intent(context, MainActivity::class.java).apply {
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
  }
  val contentIntent = PendingIntent.getActivity(
    context,
    notifId,
    openAppIntent,
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
  )

  val dismissIntent = PendingIntent.getBroadcast(
    context,
    notifId + 100_000,
    Intent(context, AlarmDismissReceiver::class.java).apply {
      putExtra("notif_id", notifId)
    },
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
  )

  val notification = NotificationCompat.Builder(context, DestinationAlarmScheduler.CHANNEL_ID)
    .setSmallIcon(R.drawable.ic_launcher_foreground)
    .setContentTitle("Approaching $stationCode ($stationName)")
    .setContentText("Train $trainNo · $subtitle")
    .setPriority(NotificationCompat.PRIORITY_MAX)
    .setCategory(NotificationCompat.CATEGORY_ALARM)
    .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
    .setVibrate(longArrayOf(0L, 500L, 250L, 500L))
    .addAction(0, "Dismiss", dismissIntent)
    .setAutoCancel(true)
    .setContentIntent(contentIntent)
    .build()

  NotificationManagerCompat.from(context).notify(notifId, notification)
}

class DestinationAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val alarmId = intent.getLongExtra(DestinationAlarmScheduler.EXTRA_ALARM_ID, 0L)
    val trainNo = intent.getStringExtra(DestinationAlarmScheduler.EXTRA_TRAIN_NO).orEmpty()
    val stationCode = intent.getStringExtra(DestinationAlarmScheduler.EXTRA_STATION_CODE).orEmpty()
    val stationName = intent.getStringExtra(DestinationAlarmScheduler.EXTRA_STATION_NAME).orEmpty()
    val leadMin = intent.getIntExtra(DestinationAlarmScheduler.EXTRA_LEAD_MINUTES, 15)
    postArrivalWakeNotification(
      context = context,
      alarmId = alarmId,
      trainNo = trainNo,
      stationCode = stationCode,
      stationName = stationName,
      subtitle = "Scheduled in ~$leadMin min. Prepare for disembarkation.",
    )
    if (alarmId > 0L) {
      deactivateAlarmAsync(context, alarmId, goAsync())
    }
  }
}

private fun deactivateAlarmAsync(
  context: Context,
  alarmId: Long,
  pendingResult: BroadcastReceiver.PendingResult,
) {
  val app = context.applicationContext as? RailRadarApp
  if (app == null) {
    pendingResult.finish()
    return
  }
  CoroutineScope(Dispatchers.IO).launch {
    try {
      runCatching {
        app.container.passportRepository.toggleAlarm(alarmId, active = false)
      }.onFailure { err ->
        android.util.Log.w("DestinationAlarm", "Failed to deactivate alarm $alarmId", err)
      }
    } finally {
      pendingResult.finish()
    }
  }
}

class AlarmDismissReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val notifId = intent.getIntExtra("notif_id", 101)
    NotificationManagerCompat.from(context).cancel(notifId)
  }
}

class BootAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
    val app = context.applicationContext as? RailRadarApp ?: return
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        runCatching {
          val active = app.container.passportRepository.getActiveAlarms()
          val now = System.currentTimeMillis()
          active.forEach { alarm ->
            if (alarm.triggerAtMillis > now) {
              app.container.alarmScheduler.schedule(alarm)
            } else {
              app.container.passportRepository.toggleAlarm(alarm.id, active = false)
            }
          }
        }.onFailure { err ->
          android.util.Log.e("BootAlarmReceiver", "Failed to reschedule arrival alarms on boot", err)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
