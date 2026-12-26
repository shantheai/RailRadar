package com.railradar.android

import android.app.Application
import com.railradar.android.core.location.DestinationAlarmScheduler
import com.railradar.android.core.location.OnBoardGpsTracker
import com.railradar.android.core.network.NetworkMonitor
import com.railradar.android.data.local.PreferencesRepositoryImpl
import com.railradar.android.data.local.RailDatabase
import com.railradar.android.data.remote.KtorAndSimulatedTelemetryDataSource
import com.railradar.android.data.remote.RailSyncWorker
import com.railradar.android.data.repository.PassportRepositoryImpl
import com.railradar.android.data.repository.StationRepositoryImpl
import com.railradar.android.data.repository.TrainRepositoryImpl

class RailRadarContainer(application: Application) {
  val database: RailDatabase by lazy { RailDatabase.create(application) }
  val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(application) }
  val preferencesRepository: PreferencesRepositoryImpl by lazy { PreferencesRepositoryImpl(application) }
  val telemetryDataSource by lazy { KtorAndSimulatedTelemetryDataSource() }

  val trainRepository: TrainRepositoryImpl by lazy {
    TrainRepositoryImpl(
      appContext = application,
      trainDao = database.trainDao(),
      telemetryDataSource = telemetryDataSource,
      preferencesRepository = preferencesRepository,
      networkMonitor = networkMonitor,
      database = database,
    )
  }

  val stationRepository: StationRepositoryImpl by lazy {
    StationRepositoryImpl(
      trainDao = database.trainDao(),
      passportDao = database.passportDao(),
      trainRepository = trainRepository,
      preferencesRepository = preferencesRepository,
      telemetryDataSource = telemetryDataSource,
      networkMonitor = networkMonitor,
    )
  }

  val passportRepository: PassportRepositoryImpl by lazy {
    PassportRepositoryImpl(database.passportDao())
  }

  val gpsTracker: OnBoardGpsTracker by lazy { OnBoardGpsTracker(application) }
  val alarmScheduler: DestinationAlarmScheduler by lazy { DestinationAlarmScheduler(application) }
  val weatherClient: com.railradar.android.data.remote.OpenMeteoWeatherClient by lazy {
    com.railradar.android.data.remote.OpenMeteoWeatherClient()
  }
  val photoClient: com.railradar.android.data.remote.WikimediaPhotoClient by lazy {
    com.railradar.android.data.remote.WikimediaPhotoClient()
  }

  /** Official NTES (CRIS) realtime client + cached repository. */
  val ntesClient: com.railradar.android.data.remote.NtesClient by lazy {
    com.railradar.android.data.remote.NtesClient()
  }
  val ntesRepository: com.railradar.android.data.repository.NtesRepositoryImpl by lazy {
    com.railradar.android.data.repository.NtesRepositoryImpl(ntesClient, networkMonitor)
  }

  fun close() {
    telemetryDataSource.close()
    weatherClient.close()
    photoClient.close()
    ntesClient.close()
  }
}

object CrashLogStore {
  private const val FILE_NAME = "last_crash.txt"
  private const val MAX_CHARS = 12_000

  fun install(app: Application) {
    if (android.os.Build.FINGERPRINT == "robolectric") return
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      runCatching {
        val header = "Time: ${java.time.Instant.now()}\nThread: ${thread.name}\n" +
          "Android: ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})\n" +
          "App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n\n"
        val trace = android.util.Log.getStackTraceString(throwable)
        val content = (header + trace).take(MAX_CHARS)
        java.io.File(app.filesDir, FILE_NAME).writeText(content)
      }
      previous?.uncaughtException(thread, throwable)
    }
  }

  fun read(context: android.content.Context): String? {
    return runCatching {
      val f = java.io.File(context.filesDir, FILE_NAME)
      if (f.exists() && f.length() > 0L) f.readText().take(MAX_CHARS) else null
    }.getOrNull()
  }

  fun clear(context: android.content.Context) {
    runCatching { java.io.File(context.filesDir, FILE_NAME).delete() }
  }
}

class RailRadarApp : Application() {
  lateinit var container: RailRadarContainer
    private set

  override fun onCreate() {
    super.onCreate()
    CrashLogStore.install(this)
    container = RailRadarContainer(this)
    container.alarmScheduler.ensureChannel()
    if (android.os.Build.FINGERPRINT != "robolectric") {
      RailSyncWorker.schedulePeriodic(this)
    }
  }

  override fun onTerminate() {
    container.close()
    super.onTerminate()
  }
}
