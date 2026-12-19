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
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.railradar.android.MainActivity
import com.railradar.android.R
import com.railradar.android.RailRadarApp
import com.railradar.android.domain.model.DestinationAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DestinationAlarmScheduler(private val context: Context) {

  private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
  private val geofencingClient = LocationServices.getGeofencingClient(context)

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

  fun hasBackgroundGeofencePermission(): Boolean {
    val fineGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    if (!fineGranted) return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  @SuppressLint("MissingPermission")
  fun schedule(alarm: DestinationAlarm): Boolean {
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
      alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
    } else {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
    }

    return registerStationGeofence(alarm)
  }

  @SuppressLint("MissingPermission")
  private fun registerStationGeofence(alarm: DestinationAlarm): Boolean {
    if (alarm.geofenceLatitude == 0.0 && alarm.geofenceLongitude == 0.0) return false
    if (!hasBackgroundGeofencePermission()) return false

    val radius = alarm.geofenceRadiusMeters.coerceIn(8_000f, 15_000f)
    val geofence = Geofence.Builder()
      .setRequestId(geofenceKey(alarm.id, alarm.targetStationCode))
      .setCircularRegion(alarm.geofenceLatitude, alarm.geofenceLongitude, radius)
      .setExpirationDuration(24 * 60 * 60 * 1000L)
      .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER)
      .build()

    val request = GeofencingRequest.Builder()
      .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
      .addGeofence(geofence)
      .build()

    val geofencePendingIntent = PendingIntent.getBroadcast(
      context,
      ("geo_${alarm.id}").hashCode(),
      Intent(context, GeofenceAlarmReceiver::class.java).apply {
        putExtra(EXTRA_ALARM_ID, alarm.id)
        putExtra(EXTRA_TRAIN_NO, alarm.trainNumber)
        putExtra(EXTRA_STATION_CODE, alarm.targetStationCode)
        putExtra(EXTRA_STATION_NAME, alarm.targetStationName)
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    return runCatching {
      geofencingClient.addGeofences(request, geofencePendingIntent)
    }.isSuccess
  }

  fun cancel(alarmId: Long, stationCode: String = "") {
    val intent = Intent(context, DestinationAlarmReceiver::class.java)
    val pending = PendingIntent.getBroadcast(
      context,
      alarmId.toInt(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    alarmManager.cancel(pending)
    if (stationCode.isNotBlank()) {
      runCatching { geofencingClient.removeGeofences(listOf(geofenceKey(alarmId, stationCode))) }
    }
  }

  private fun geofenceKey(alarmId: Long, stationCode: String): String = "railradar_${alarmId}_$stationCode"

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

  val notifId = alarmId.toInt().coerceAtLeast(101)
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
    notifId + 1000,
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

class GeofenceAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val event = GeofencingEvent.fromIntent(intent) ?: return
    if (event.hasError()) return
    if (event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_ENTER) return
    val alarmId = intent.getLongExtra(DestinationAlarmScheduler.EXTRA_ALARM_ID, 201L)
    val trainNo = intent.getStringExtra(DestinationAlarmScheduler.EXTRA_TRAIN_NO).orEmpty()
    val stationCode = intent.getStringExtra(DestinationAlarmScheduler.EXTRA_STATION_CODE).orEmpty()
    val stationName = intent.getStringExtra(DestinationAlarmScheduler.EXTRA_STATION_NAME).orEmpty()
    postArrivalWakeNotification(
      context = context,
      alarmId = alarmId,
      trainNo = trainNo,
      stationCode = stationCode,
      stationName = stationName,
      subtitle = "Entered 10 km approach zone for $stationCode. Prepare to alight.",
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
    val action = intent.action
    if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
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
