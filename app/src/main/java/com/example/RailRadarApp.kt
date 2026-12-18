package com.example

import android.app.Application
import com.example.core.location.DestinationAlarmScheduler
import com.example.core.location.OnBoardGpsTracker
import com.example.core.network.NetworkMonitor
import com.example.data.local.PreferencesRepositoryImpl
import com.example.data.local.RailDatabase
import com.example.data.remote.KtorAndSimulatedTelemetryDataSource
import com.example.data.remote.RailSyncWorker
import com.example.data.repository.PassportRepositoryImpl
import com.example.data.repository.StationRepositoryImpl
import com.example.data.repository.TrainRepositoryImpl
import com.example.domain.usecase.ComputeEtaUseCase
import com.example.domain.usecase.ObserveLiveTrainsUseCase
import org.maplibre.android.MapLibre

class RailRadarContainer(application: Application) {
  val database: RailDatabase by lazy { RailDatabase.create(application) }
  val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(application) }
  val preferencesRepository: PreferencesRepositoryImpl by lazy { PreferencesRepositoryImpl(application) }
  private val telemetryDataSource by lazy { KtorAndSimulatedTelemetryDataSource() }

  val trainRepository: TrainRepositoryImpl by lazy {
    TrainRepositoryImpl(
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
}
