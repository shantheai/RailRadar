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
import com.railradar.android.domain.usecase.ComputeEtaUseCase
import com.railradar.android.domain.usecase.ObserveLiveTrainsUseCase
import org.maplibre.android.MapLibre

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

  val observeLiveTrainsUseCase: ObserveLiveTrainsUseCase by lazy {
    ObserveLiveTrainsUseCase(trainRepository)
  }

  val computeEtaUseCase: ComputeEtaUseCase by lazy { ComputeEtaUseCase() }
  val gpsTracker: OnBoardGpsTracker by lazy { OnBoardGpsTracker(application) }
  val alarmScheduler: DestinationAlarmScheduler by lazy { DestinationAlarmScheduler(application) }

  fun close() {
    telemetryDataSource.close()
  }
}

class RailRadarApp : Application() {
  lateinit var container: RailRadarContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = RailRadarContainer(this)
    container.alarmScheduler.ensureChannel()
    if (android.os.Build.FINGERPRINT != "robolectric") {
      try {
        MapLibre.getInstance(this)
      } catch (_: UnsatisfiedLinkError) {
        // Native MapLibre binaries are unavailable on host JVM test runners.
      }
      RailSyncWorker.schedulePeriodic(this)
    }
  }

  override fun onTerminate() {
    container.close()
    super.onTerminate()
  }
}
