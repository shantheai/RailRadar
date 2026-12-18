package com.example.core.location

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RailRadarApp
import com.example.domain.model.DestinationAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DestinationAlarmScheduler(private val context: Context) {

  private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

  fun ensureChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val existing = manager.getNotificationChannel(CHANNEL_ID)
      if (existing == null) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          context.getString(R.string.alarm_channel_name),
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = context.getString(R.string.alarm_channel_desc)
          enableVibration(true)
          vibrationPattern = longArrayOf(0L, 400L, 250L, 400L)
        }
        manager.createNotificationChannel(channel)
      }
    }
  }

  fun schedule(alarm: DestinationAlarm) {
    ensureChannel()
    val pending = buildPendingIntent(
      alarmId = alarm.id,
      trainNumber = alarm.trainNumber,
      stationCode = alarm.targetStationCode,
      stationName = alarm.targetStationName,
      leadMinutes = alarm.leadMinutes,
    )
    val triggerAt = alarm.triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
    } else {
      alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pending)
    }
  }

  fun cancel(alarmId: Long) {
    val intent = Intent(context, DestinationAlarmReceiver::class.java)
    val pending = PendingIntent.getBroadcast(
      context,
      alarmId.toInt(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    alarmManager.cancel(pending)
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
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_TRAIN_NO = "extra_train_no"
    const val EXTRA_STATION_CODE = "extra_station_code"
    const val EXTRA_STATION_NAME = "extra_station_name"
    const val EXTRA_LEAD_MINUTES = "extra_lead_minutes"
  }
}

class DestinationAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val alarmId = intent.getLongExtra(DestinationAlarmScheduler.EXTRA_ALARM_ID, 0L)
    val trainNo = intent.getStringExtra(DestinationAlarmScheduler.EXTRA_TRAIN_NO).orEmpty()
    val stationCode = intent.getStringExtra(DestinationAlarmScheduler.EXTRA_STATION_CODE).orEmpty()
    val stationName = intent.getStringExtra(DestinationAlarmScheduler.EXTRA_STATION_NAME).orEmpty()
    val leadMin = intent.getIntExtra(DestinationAlarmScheduler.EXTRA_LEAD_MINUTES, 15)

    DestinationAlarmScheduler(context).ensureChannel()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    val openAppIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentIntent = PendingIntent.getActivity(
      context,
      alarmId.toInt(),
      openAppIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val notification = NotificationCompat.Builder(context, DestinationAlarmScheduler.CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle("Approaching $stationCode ($stationName)")
      .setContentText("Train $trainNo scheduled in ~$leadMin min. Prepare for disembarkation.")
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_ALARM)
      .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
      .setVibrate(longArrayOf(0L, 450L, 250L, 450L))
      .setAutoCancel(true)
      .setContentIntent(contentIntent)
      .build()

    NotificationManagerCompat.from(context).notify(alarmId.toInt().coerceAtLeast(101), notification)
  }
}

class BootAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
    val app = context.applicationContext as? RailRadarApp ?: return
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val active = app.container.passportRepository.getActiveAlarms()
        val now = System.currentTimeMillis()
        active.filter { it.triggerAtMillis > now }.forEach { alarm ->
          app.container.alarmScheduler.schedule(alarm)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
