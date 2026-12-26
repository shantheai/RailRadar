package com.railradar.android.data.repository

import android.content.Context
import com.railradar.android.core.geo.StationAliases
import com.railradar.android.core.network.NetworkMonitor
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.data.local.PreferencesRepositoryImpl
import com.railradar.android.data.local.RailSearchFtsEntity
import com.railradar.android.data.local.TelemetryObservationEntity
import com.railradar.android.data.local.TrainDao
import com.railradar.android.data.local.TrainHaltEntity
import com.railradar.android.data.remote.TelemetryDataSource
import com.railradar.android.domain.model.CoachClass
import com.railradar.android.domain.model.CoachLayout
import com.railradar.android.domain.model.DataSourceMode
import com.railradar.android.domain.model.ElectrificationType
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.SearchResultItem
import com.railradar.android.domain.model.TrainDetail
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.domain.repository.SyncOutcome
import com.railradar.android.domain.repository.TrainRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

import androidx.room.withTransaction
import com.railradar.android.data.local.RailDatabase

class TrainRepositoryImpl(
  private val appContext: Context,
  private val trainDao: TrainDao,
  private val telemetryDataSource: TelemetryDataSource,
  private val preferencesRepository: PreferencesRepositoryImpl,
  private val networkMonitor: NetworkMonitor,
  private val database: RailDatabase? = null,
) : TrainRepository {

  private val seedMutex = Mutex()
  private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val dataSourceMode = MutableStateFlow(DataSourceMode.SIMULATOR_ACTIVE)
  private val istZone = ZoneId.of("Asia/Kolkata")

  @Volatile
  private var lastObservationRecordedMillis = 0L

  @Volatile
  private var isCatalogSeeded = false

  suspend fun ensureSeeded() {
    if (isCatalogSeeded) return
    seedMutex.withLock {
      if (isCatalogSeeded) return
      withContext(Dispatchers.IO) {
        // Fast-path: skip re-parsing the 11.2 MB bundled dataset when already seeded cleanly.
        val existingTrains = trainDao.countTrains()
        val existingStations = trainDao.countStations()
        val existingHalts = trainDao.countHalts()
        val flagshipPolyLen = trainDao.getTrainByNumber("22436")?.polylineJson?.length ?: 0
        if (
          existingTrains >= 5_000 &&
          existingStations >= 8_000 &&
          existingHalts >= 300_000 &&
          flagshipPolyLen >= 1200
        ) {
          isCatalogSeeded = true
          return@withContext
        }

        val trains = IndiaRailCatalog.buildSeedTrains(appContext)
        val stations = IndiaRailCatalog.stations
        if (
          existingTrains != trains.size ||
          existingStations < stations.size ||
          existingHalts == 0 ||
          flagshipPolyLen < 1200
        ) {
          val seedBlock: suspend () -> Unit = {
            trainDao.clearTrainHalts()
            trainDao.clearTrains()
            trainDao.clearStations()
            trainDao.clearFtsEntries()
            trains.chunked(500).forEach { trainDao.insertTrains(it) }
            stations.chunked(500).forEach { trainDao.insertStations(it) }
            // Stream-decode halts 50 trains at a time so 348k TrainHaltEntity rows are never all held in RAM.
            val haltBatch = ArrayList<TrainHaltEntity>(2048)
            trains.chunked(50).forEach { trainChunk ->
              haltBatch.clear()
              trainChunk.forEach { t ->
                val halts = IndiaRailCatalog.decodeHalts(t.haltsJson, 0f)
                halts.forEachIndexed { idx, h ->
                  haltBatch.add(
                    TrainHaltEntity(
                      trainNumber = t.trainNumber,
                      haltSeq = idx,
                      stationCode = h.stationCode.uppercase(java.util.Locale.US),
                      stationName = h.stationName,
                      regionalName = h.regionalName,
                      distanceKm = h.distanceKm,
                      scheduledArrival = h.scheduledArrival,
                      scheduledDeparture = h.scheduledDeparture,
                      dayOffset = h.dayOffset,
                      platformNumber = h.platformNumber,
                      expectedDelayMinutes = h.expectedDelayMinutes,
                    ),
                  )
                  if (haltBatch.size >= 500) {
                    trainDao.insertTrainHalts(haltBatch)
                    haltBatch.clear()
                  }
                }
              }
              if (haltBatch.isNotEmpty()) {
                trainDao.insertTrainHalts(haltBatch)
                haltBatch.clear()
              }
            }
            val ftsBatch = ArrayList<RailSearchFtsEntity>(500)
            trains.forEach { t ->
              ftsBatch.add(
                RailSearchFtsEntity(
                  codeOrNumber = t.trainNumber,
                  title = "${t.trainNumber} ${t.trainName}",
                  subtitle = "${t.originCode} -> ${t.destinationCode} · ${t.corridorName}",
                  isStation = 0,
                ),
              )
              if (ftsBatch.size >= 500) {
                trainDao.insertFtsEntries(ftsBatch)
                ftsBatch.clear()
              }
            }
            stations.forEach { s ->
              val nameDisplay = if (s.regionalName.isNotBlank()) "${s.code} ${s.name} ${s.regionalName}" else "${s.code} ${s.name}"
              ftsBatch.add(
                RailSearchFtsEntity(
                  codeOrNumber = s.code,
                  title = nameDisplay,
                  subtitle = "${s.zone} · ${s.state} · ${s.platformsCount} PF",
                  isStation = 1,
                ),
              )
              if (ftsBatch.size >= 500) {
                trainDao.insertFtsEntries(ftsBatch)
                ftsBatch.clear()
              }
            }
            if (ftsBatch.isNotEmpty()) {
              trainDao.insertFtsEntries(ftsBatch)
              ftsBatch.clear()
            }
          }
          if (database != null) {
            database.withTransaction { seedBlock() }
          } else {
            seedBlock()
          }
        }
        isCatalogSeeded = true
      }
    }
  }

  private data class TelemetryStreamConfig(
    val apiEndpoint: String,
    val hasApiKey: Boolean,
    val apiKeyVersion: Long,
  )

  private val onlineStateFlow: StateFlow<Boolean> = networkMonitor.isOnline
    .stateIn(
      scope = repoScope,
      started = SharingStarted.Eagerly,
      initialValue = networkMonitor.checkCurrentlyOnline(),
    )

  private val batterySaverStateFlow: StateFlow<Boolean> = preferencesRepository.observePreferences()
    .map { it.batterySaver30Fps }
    .distinctUntilChanged()
    .stateIn(
      scope = repoScope,
      started = SharingStarted.Eagerly,
      initialValue = false,
    )

  private val frameIntervalStateFlow = MutableStateFlow(1_500L)

  private val recordedObservationKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

  @Volatile
  private var recordedDayKey: String = ""

  private fun computeFrameIntervalMs(trainCount: Int, batterySaver: Boolean): Long = when {
    trainCount > 1500 -> if (batterySaver) 2_500L else 1_500L
    trainCount > 300 -> if (batterySaver) 320L else 180L
    batterySaver -> 33L
    else -> 16L
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  private val sharedLiveTrains: StateFlow<List<LiveTrainTelemetry>> =
    preferencesRepository.observePreferences()
      .map { TelemetryStreamConfig(it.customApiEndpoint, it.hasCustomApiKey, it.customApiKeyVersion) }
      .distinctUntilChanged()
      .flatMapLatest { config ->
        ensureSeeded()
        val trains = withContext(Dispatchers.IO) { trainDao.getAllTrains() }
        val apiKey = if (config.hasApiKey) preferencesRepository.getDecryptedApiKey() else ""
        val intervalMs = computeFrameIntervalMs(trains.size, batterySaverStateFlow.value)
        frameIntervalStateFlow.value = intervalMs
        val intervalUpdaterJob = repoScope.launch {
          batterySaverStateFlow.collect { saver ->
            frameIntervalStateFlow.value = computeFrameIntervalMs(trains.size, saver)
          }
        }
        telemetryDataSource.streamTelemetry(
          trains = trains,
          frameIntervalMillis = intervalMs,
          apiEndpoint = config.apiEndpoint,
          apiKey = apiKey,
          isOnline = onlineStateFlow.value,
          isOnlineFlow = onlineStateFlow,
          frameIntervalFlow = frameIntervalStateFlow,
        ).map { (mode, frame) ->
          dataSourceMode.value = mode
          maybeRecordTelemetryObservations(frame)
          frame
        }.also { }.let { flow ->
          kotlinx.coroutines.flow.flow {
            try {
              flow.collect { emit(it) }
            } finally {
              intervalUpdaterJob.cancel()
            }
          }
        }
      }
      .flowOn(Dispatchers.Default)
      .stateIn(
        scope = repoScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
        initialValue = emptyList(),
      )

  private fun maybeRecordTelemetryObservations(frame: List<LiveTrainTelemetry>) {
    val now = System.currentTimeMillis()
    if (frame.isEmpty() || now - lastObservationRecordedMillis < 180_000L) return
    val liveOnly = frame.filter { it.isStrictlyLive && it.nextStationCode.isNotBlank() }
    if (liveOnly.isEmpty()) return
    val todayKey = LocalDate.now(istZone).toString()
    if (recordedDayKey != todayKey) {
      recordedObservationKeys.clear()
      recordedDayKey = todayKey
    }
    val entities = liveOnly.take(300).mapNotNull {
      val dedupKey = "${it.trainNumber}|${it.nextStationCode}|$todayKey"
      if (!recordedObservationKeys.add(dedupKey)) return@mapNotNull null
      TelemetryObservationEntity(
        stationCode = it.nextStationCode,
        trainNumber = it.trainNumber,
        dayKey = todayKey,
        delayMinutes = it.delayMinutes,
        recordedAtMillis = now,
        source = it.source.name,
      )
    }
    if (entities.isEmpty()) return
    repoScope.launch(Dispatchers.IO) {
      runCatching {
        trainDao.insertTelemetryObservations(entities)
        lastObservationRecordedMillis = now
      }.onFailure {
        entities.forEach { e -> recordedObservationKeys.remove("${e.trainNumber}|${e.stationCode}|${e.dayKey}") }
      }
    }
  }

  override fun observeLiveTrains(): StateFlow<List<LiveTrainTelemetry>> = sharedLiveTrains

  override fun observeDataSourceMode(): StateFlow<DataSourceMode> = dataSourceMode

  override fun observeLastTelemetryError(): StateFlow<String?> = telemetryDataSource.lastError

  override suspend fun getTrainDetail(trainNumber: String): TrainDetail? = withContext(Dispatchers.IO) {
    ensureSeeded()
    val entity = trainDao.getTrainByNumber(trainNumber) ?: return@withContext null
    val liveProgress = sharedLiveTrains.value.firstOrNull { it.trainNumber == trainNumber }?.routeProgressRatio
      ?: entity.initialProgressRatio
    val rakeType = runCatching { RakeType.valueOf(entity.rakeType) }.getOrDefault(RakeType.EXPRESS_LHB)
    val elec = runCatching { ElectrificationType.valueOf(entity.electrification) }
      .getOrDefault(ElectrificationType.AC_25KV)
    val excType = runCatching { TrainExceptionType.valueOf(entity.exceptionType) }
      .getOrDefault(TrainExceptionType.NONE)
    TrainDetail(
      trainNumber = entity.trainNumber,
      trainName = entity.trainName,
      rakeType = rakeType,
      corridorName = entity.corridorName,
      electrification = elec,
      averageSpeedKmh = entity.averageSpeedKmh,
      maxSpeedKmh = entity.maxSpeedKmh,
      distanceKm = entity.distanceKm,
      halts = IndiaRailCatalog.decodeHalts(entity.haltsJson, liveProgress),
      coaches = IndiaRailCatalog.decodeCoaches(entity.coachesJson),
      polyline = IndiaRailCatalog.decodePolyline(entity.polylineJson),
      exceptionType = excType,
      exceptionSummary = entity.exceptionSummary,
      reroutePolyline = IndiaRailCatalog.decodePolyline(entity.reroutePolylineJson),
      scenicHighlight = entity.scenicHighlight,
      maxGradientLabel = entity.maxGradientLabel,
      isVerifiedTrack = IndiaRailCatalog.isTrainVerifiedTrack(entity.trainNumber),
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
    val trimmed = query.trim().replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
    if (trimmed.isBlank()) return@withContext emptyList()

    val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
    val escapedFts = tokens.joinToString(" ") { token -> "\"$token\"*" }
    val rows = try {
      trainDao.searchFts(escapedFts)
    } catch (ce: kotlinx.coroutines.CancellationException) {
      throw ce
    } catch (_: Throwable) {
      emptyList()
    }.ifEmpty {
      trainDao.searchLikeFallback("%$trimmed%")
    }

    val baseItems = rows.take(40).map { fts ->
      SearchResultItem(
        id = "${fts.isStation}_${fts.codeOrNumber}",
        title = fts.title,
        subtitle = fts.subtitle,
        codeOrNumber = fts.codeOrNumber,
        isStation = fts.isStation == 1,
      )
    }

    val aliasCodes = StationAliases.expandAliasCodes(trimmed)
    if (aliasCodes.isEmpty() && (baseItems.size >= 10 || trimmed.length < 4)) {
      return@withContext baseItems
    }

    val seenIds = baseItems.mapTo(HashSet()) { it.id }
    val allStations = trainDao.getAllStations()
    val aliasHits = if (aliasCodes.isNotEmpty()) {
      allStations
        .asSequence()
        .filter { it.code.uppercase(java.util.Locale.US) in aliasCodes }
        .sortedByDescending { if (it.isMajorJunction) 1 else 0 }
        .map { st ->
          SearchResultItem(
            id = "1_${st.code}",
            title = st.name,
            subtitle = "${st.zone} · ${st.state}",
            codeOrNumber = st.code,
            isStation = true,
          )
        }
        .filter { seenIds.add(it.id) }
        .toList()
    } else {
      emptyList()
    }

    val combined = (aliasHits + baseItems).toMutableList()
    if (combined.size < 10 && trimmed.length >= 4) {
      val fuzzyAliasCodes = if (aliasCodes.isEmpty()) StationAliases.expandFuzzyAliasCodes(trimmed) else emptySet()
      val fuzzyHits = allStations
        .asSequence()
        .filter {
          val codeUpper = it.code.uppercase(java.util.Locale.US)
          codeUpper in fuzzyAliasCodes || StationAliases.isFuzzyMatch(trimmed, it.name)
        }
        .sortedByDescending {
          val codeUpper = it.code.uppercase(java.util.Locale.US)
          when {
            codeUpper in fuzzyAliasCodes && it.isMajorJunction -> 3
            codeUpper in fuzzyAliasCodes -> 2
            it.isMajorJunction -> 1
            else -> 0
          }
        }
        .map { st ->
          SearchResultItem(
            id = "1_${st.code}",
            title = st.name,
            subtitle = "${st.zone} · ${st.state}",
            codeOrNumber = st.code,
            isStation = true,
          )
        }
        .filter { seenIds.add(it.id) }
        .take(40 - combined.size)
        .toList()
      combined.addAll(fuzzyHits)
    }

    combined.take(40)
  }

  override suspend fun refreshTelemetryCache(): SyncOutcome = withContext(Dispatchers.IO) {
    ensureSeeded()
    if (!networkMonitor.checkCurrentlyOnline()) {
      return@withContext SyncOutcome.Offline("Device is offline; serving bundled offline Indian Railways catalog")
    }
    val currentPrefs = preferencesRepository.observePreferences().first()

    val endpoint = currentPrefs.customApiEndpoint
    val apiKey = if (currentPrefs.hasCustomApiKey) preferencesRepository.getDecryptedApiKey() else ""
    val outcome = telemetryDataSource.fetchSyncSnapshot(endpoint, apiKey)
    if (outcome is SyncOutcome.Success || outcome is SyncOutcome.NotModified) {
      preferencesRepository.updateLastSyncMillis(System.currentTimeMillis())
    }
    outcome
  }
}
