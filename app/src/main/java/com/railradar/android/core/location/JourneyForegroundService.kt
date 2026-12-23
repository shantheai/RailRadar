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
import com.railradar.android.core.geo.Haversine
import com.railradar.android.widget.RailJourneyWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch

class JourneyForegroundService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var trackingJob: Job? = null
  private var geofenceMonitorJob: Job? = null
  private var stopJob: Job? = null
  private val triggeredAlarmIds = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
  @Volatile private var latestGpsSpeedKmh: Int? = null
  @Volatile private var latestGpsSpeedAtMillis: Long = 0L

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        trackingJob?.cancel()
        geofenceMonitorJob?.cancel()
        stopJob?.cancel()
        val app = applicationContext as? RailRadarApp
        stopJob = serviceScope.launch(Dispatchers.IO) {
          try {
            runCatching { app?.container?.preferencesRepository?.setActiveJourney("", "") }
          } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main.immediate) {
              if (trackingJob?.isActive != true) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
              }
            }
          }
        }
        return START_NOT_STICKY
      }
      ACTION_START -> {
        stopJob?.cancel()
        val trainNumber = intent.getStringExtra(EXTRA_TRAIN_NO).orEmpty()
        val destCode = intent.getStringExtra(EXTRA_DEST_CODE).orEmpty()
        if (trainNumber.isBlank()) {
          stopSelf()
          return START_NOT_STICKY
        }
        startOngoingJourneyTracking(trainNumber, destCode)
      }
      else -> {
        stopJob?.cancel()
        // P0-1.4: Post foreground notification immediately on sticky restart (Android 8+ 5s rule),
        // then recover active journey from cache or DataStore asynchronously if process was cold-killed.
        val app = applicationContext as? RailRadarApp
        val cached = app?.container?.preferencesRepository?.getCachedActiveJourney()
        if (app == null) {
          stopSelf()
          return START_NOT_STICKY
        }
        if (cached != null && cached.first.isNotBlank()) {
          startOngoingJourneyTracking(cached.first, cached.second)
        } else {
          val scheduler = DestinationAlarmScheduler(this)
          scheduler.ensureChannel()
          val placeholder = buildNotification("—", 0, 0, "--", "—")
          try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              startForeground(NOTIFICATION_ID, placeholder, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
              startForeground(NOTIFICATION_ID, placeholder)
            }
          } catch (_: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
          } catch (_: IllegalStateException) {
            stopSelf()
            return START_NOT_STICKY
          }
          serviceScope.launch(Dispatchers.IO) {
            val prefs = runCatching { app.container.preferencesRepository.observePreferences().first() }.getOrNull()
            val trainNo = prefs?.activeJourneyTrainNumber.orEmpty()
            val destCode = prefs?.activeJourneyDestinationCode.orEmpty()
            kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
              if (trainNo.isBlank()) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
              } else {
                startOngoingJourneyTracking(trainNo, destCode)
              }
            }
          }
        }
      }
    }
    return START_STICKY
  }

  @OptIn(FlowPreview::class)
  private fun startOngoingJourneyTracking(trainNumber: String, destCode: String) {
    val scheduler = DestinationAlarmScheduler(this)
    scheduler.ensureChannel()

    val notification = buildNotification(
      trainNo = trainNumber,
      speedKmh = 0,
      delayMin = 0,
      nextStation = destCode.ifBlank { "--" },
      platform = "—",
    )

    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
    } catch (_: SecurityException) {
      stopSelf()
      return
    } catch (_: IllegalStateException) {
      stopSelf()
      return
    }

    val app = applicationContext as? RailRadarApp ?: return
    trackingJob?.cancel()
    trackingJob = serviceScope.launch {
      app.container.trainRepository.observeLiveTrains()
        .sample(5_000L)
        .collectLatest { trains ->
          val match = trains.firstOrNull { it.trainNumber == trainNumber } ?: return@collectLatest
          val nextStation = destCode.ifBlank { match.nextStationCode }
          val gpsFresh = latestGpsSpeedKmh != null &&
            (System.currentTimeMillis() - latestGpsSpeedAtMillis) <= 15_000L
          val displaySpeed = if (gpsFresh) latestGpsSpeedKmh ?: match.speedKmh else match.speedKmh
          if (scheduler.hasNotificationPermission()) {
            val updated = buildNotification(
              trainNo = match.trainNumber,
              speedKmh = displaySpeed,
              delayMin = match.delayMinutes,
              nextStation = nextStation,
              platform = match.platformNumber ?: "—",
              isLivePlatform = match.isLiveApiFeed,
              isGpsSpeed = gpsFresh,
            )
            val nm = ContextCompat.getSystemService(
              this@JourneyForegroundService,
              android.app.NotificationManager::class.java,
            )
            nm?.notify(NOTIFICATION_ID, updated)
          }

          RailJourneyWidgetUpdater.updateSnapshot(
            context = this@JourneyForegroundService,
            trainNumber = match.trainNumber,
            trainName = match.trainName,
            speedKmh = displaySpeed,
            delayMinutes = match.delayMinutes,
            nextStation = match.nextStationCode,
            platformNumber = match.platformNumber ?: "-",
          )
        }
    }

    geofenceMonitorJob?.cancel()
    geofenceMonitorJob = serviceScope.launch(Dispatchers.IO) {
      if (!app.container.gpsTracker.hasLocationPermission()) return@launch
      app.container.gpsTracker.observeLocationTelemetry(emptyList())
        .sample(5_000L)
        .collectLatest { sample ->
          if (sample.isTracking && sample.latitude != null) {
            latestGpsSpeedKmh = sample.speedKmh
            latestGpsSpeedAtMillis = System.currentTimeMillis()
          }
          val lat = sample.latitude ?: return@collectLatest
          val lon = sample.longitude ?: return@collectLatest
          val activeAlarms = app.container.passportRepository.getActiveAlarms()
          val activeIds = activeAlarms.map { it.id }.toSet()
          triggeredAlarmIds.retainAll(activeIds)
          activeAlarms.forEach { alarm ->
            if (alarm.id in triggeredAlarmIds) return@forEach
            if (alarm.geofenceLatitude == 0.0 && alarm.geofenceLongitude == 0.0) return@forEach
            val distMeters = Haversine.distanceMeters(
              lat,
              lon,
              alarm.geofenceLatitude,
              alarm.geofenceLongitude,
            )
            if (distMeters <= alarm.geofenceRadiusMeters.toDouble()) {
              triggeredAlarmIds.add(alarm.id)
              runCatching { app.container.passportRepository.toggleAlarm(alarm.id, active = false) }
              val distKm = distMeters / 1000.0
              postArrivalWakeNotification(
                context = this@JourneyForegroundService,
                alarmId = alarm.id,
                trainNo = alarm.trainNumber,
                stationCode = alarm.targetStationCode,
                stationName = alarm.targetStationName,
                subtitle = String.format(
                  java.util.Locale.US,
                  "Entered %.1f km approach zone for %s. Prepare to alight.",
                  distKm,
                  alarm.targetStationCode,
                ),
              )
            }
          }
        }
    }
  }

  private fun buildNotification(
    trainNo: String,
    speedKmh: Int,
    delayMin: Int,
    nextStation: String,
    platform: String,
    isLivePlatform: Boolean = false,
    isGpsSpeed: Boolean = false,
  ): android.app.Notification {
    val delayText = if (delayMin <= 4) "On time" else "+$delayMin min"
    val pfLabel = when {
      platform.isBlank() || platform == "—" || platform == "-" -> "PF —"
      isLivePlatform -> "PF $platform"
      else -> "PF ~$platform (est)"
    }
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
    val fineGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
      PackageManager.PERMISSION_GRANTED
    val speedSourceSuffix = when {
      isGpsSpeed && fineGranted -> " (GPS)"
      isGpsSpeed -> " (Approx GPS)"
      else -> ""
    }
    val approxSuffix = if (fineGranted || isGpsSpeed) "" else " · Approx GPS"
    return NotificationCompat.Builder(this, DestinationAlarmScheduler.JOURNEY_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle("Train $trainNo · $speedKmh km/h$speedSourceSuffix · $delayText")
      .setContentText("Next: $nextStation · $pfLabel$approxSuffix")
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .addAction(0, "End Journey", stopIntent)
      .build()
  }

  override fun onDestroy() {
    trackingJob?.cancel()
    geofenceMonitorJob?.cancel()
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
      val coarseOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
      if (!fineOk && !coarseOk) return
      val intent = Intent(context, JourneyForegroundService::class.java).apply {
        action = ACTION_START
        putExtra(EXTRA_TRAIN_NO, trainNumber)
        putExtra(EXTRA_DEST_CODE, destCode)
      }
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      runCatching {
        context.stopService(Intent(context, JourneyForegroundService::class.java))
      }
    }
  }
}
