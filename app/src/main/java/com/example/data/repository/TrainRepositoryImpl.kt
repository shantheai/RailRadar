package com.example.data.repository

import com.example.core.network.NetworkMonitor
import com.example.data.local.IndiaRailCatalog
import com.example.data.local.PreferencesRepositoryImpl
import com.example.data.local.RailSearchFtsEntity
import com.example.data.local.TrainDao
import com.example.data.remote.TelemetryDataSource
import com.example.domain.model.CoachClass
import com.example.domain.model.CoachLayout
import com.example.domain.model.DataSourceMode
import com.example.domain.model.ElectrificationType
import com.example.domain.model.LiveTrainTelemetry
import com.example.domain.model.RakeType
import com.example.domain.model.SearchResultItem
import com.example.domain.model.TrainDetail
import com.example.domain.repository.TrainRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class TrainRepositoryImpl(
  private val trainDao: TrainDao,
  private val telemetryDataSource: TelemetryDataSource,
  private val preferencesRepository: PreferencesRepositoryImpl,
  private val networkMonitor: NetworkMonitor,
) : TrainRepository {

  private val seedMutex = Mutex()
  private val dataSourceMode = MutableStateFlow(DataSourceMode.SIMULATOR_ACTIVE)

  suspend fun ensureSeeded() {
    seedMutex.withLock {
      withContext(Dispatchers.IO) {
        if (trainDao.countTrains() == 0) {
          val trains = IndiaRailCatalog.buildSeedTrains()
          val stations = IndiaRailCatalog.stations
          trainDao.insertTrains(trains)
          trainDao.insertStations(stations)
          trainDao.clearFtsEntries()
          val ftsEntries = buildList {
            trains.forEach { t ->
              add(
                RailSearchFtsEntity(
                  codeOrNumber = t.trainNumber,
                  title = "${t.trainNumber} ${t.trainName}",
                  subtitle = "${t.originCode} -> ${t.destinationCode} · ${t.corridorName}",
                  isStation = 0,
                ),
              )
            }
            stations.forEach { s ->
              add(
                RailSearchFtsEntity(
                  codeOrNumber = s.code,
                  title = "${s.code} ${s.name}",
                  subtitle = "${s.zone} · ${s.state} · ${s.platformsCount} PF",
                  isStation = 1,
                ),
              )
            }
          }
          trainDao.insertFtsEntries(ftsEntries)
        }
      }
    }
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  override fun observeLiveTrains(): Flow<List<LiveTrainTelemetry>> {
    return combine(
      preferencesRepository.observePreferences(),
      networkMonitor.isOnline,
    ) { prefs, online -> prefs to online }
      .flatMapLatest { (prefs, online) ->
        ensureSeeded()
        val trains = withContext(Dispatchers.IO) { trainDao.getAllTrains() }
        val intervalMs = if (prefs.batterySaver30Fps) 33L else 16L
        telemetryDataSource.streamTelemetry(
          trains = trains,
          frameIntervalMillis = intervalMs,
          apiEndpoint = prefs.customApiEndpoint,
          apiKey = prefs.customApiKey,
          isOnline = online,
        ).map { (mode, frame) ->
          dataSourceMode.value = mode
          frame
        }
      }
      .flowOn(Dispatchers.Default)
  }

  override fun observeDataSourceMode(): Flow<DataSourceMode> = dataSourceMode

  override suspend fun getTrainDetail(trainNumber: String): TrainDetail? = withContext(Dispatchers.IO) {
    ensureSeeded()
    val entity = trainDao.getTrainByNumber(trainNumber) ?: return@withContext null
    val rakeType = runCatching { RakeType.valueOf(entity.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB)
    val elec = runCatching { ElectrificationType.valueOf(entity.electrification) }
      .getOrDefault(ElectrificationType.AC_25KV)
    TrainDetail(
      trainNumber = entity.trainNumber,
      trainName = entity.trainName,
      rakeType = rakeType,
      corridorName = entity.corridorName,
      electrification = elec,
      averageSpeedKmh = entity.averageSpeedKmh,
      maxSpeedKmh = entity.maxSpeedKmh,
      distanceKm = entity.distanceKm,
      halts = IndiaRailCatalog.decodeHalts(entity.haltsJson, entity.initialProgressRatio),
      coaches = IndiaRailCatalog.decodeCoaches(entity.coachesJson),
      polyline = IndiaRailCatalog.decodePolyline(entity.polylineJson),
    )
  }

  override suspend fun getCoachLayout(
    coachCode: String,
    coachClass: CoachClass,
    rakeIsLhb: Boolean,
  ): CoachLayout = withContext(Dispatchers.Default) {
    IndiaRailCatalog.generateCoachLayout(coachCode, coachClass, rakeIsLhb)
  }

  override suspend fun searchIndex(query: String): List<SearchResultItem> = withContext(Dispatchers.IO) {
    ensureSeeded()
    val trimmed = query.trim().replace(Regex("[^A-Za-z0-9 ]"), "")
    if (trimmed.isBlank()) return@withContext emptyList()
    val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
    val ftsQuery = tokens.joinToString(" ") { "$it*" }
    trainDao.searchFts(ftsQuery).map { fts ->
      SearchResultItem(
        id = "${fts.isStation}_${fts.codeOrNumber}",
        title = fts.title,
        subtitle = fts.subtitle,
        codeOrNumber = fts.codeOrNumber,
        isStation = fts.isStation == 1,
      )
    }
  }

  override suspend fun refreshTelemetryCache(): Boolean = withContext(Dispatchers.IO) {
    ensureSeeded()
    preferencesRepository.updateLastSyncMillis(System.currentTimeMillis())
    true
  }
}
