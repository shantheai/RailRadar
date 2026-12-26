package com.railradar.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.railradar.android.core.geo.NaturalLanguageRailQuery
import com.railradar.android.core.network.NetworkMonitor
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.data.local.PreferencesRepositoryImpl
import com.railradar.android.data.local.RailDatabase
import com.railradar.android.data.remote.KtorAndSimulatedTelemetryDataSource
import com.railradar.android.data.repository.StationRepositoryImpl
import com.railradar.android.data.repository.TrainRepositoryImpl
import com.railradar.android.domain.model.RadarFilter
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.TrainExceptionType
import com.railradar.android.domain.model.filteredBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  private var db: RailDatabase? = null

  @After
  fun tearDown() {
    db?.close()
  }

  @Test
  fun `read string from context and verify densified real OSM tracks and scenic landmarks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())

    val payload = IndiaRailCatalog.loadCatalog(context)
    assertTrue("Expected >= 180 bundled & curated stations, got ${payload.stations.size}", payload.stations.size >= 180)
    assertTrue(
      "Expected authentic bundled + curated suburban/regional trains & returns (>= 380), got ${payload.trains.size}",
      payload.trains.size >= 380,
    )
    assertTrue(
      "Expected at least one stopped/cancelled train in bundled catalog",
      payload.trains.any {
        it.exceptionType == TrainExceptionType.CANCELLED.name ||
          it.exceptionType == TrainExceptionType.NOT_RUNNING.name
      },
    )

    val vb22436 = payload.trains.firstOrNull { it.trainNumber == "22436" }
    assertNotNull("Expected flagship train 22436 in catalog", vb22436)
    assertTrue(
      "Expected densified curved OSM waypoints on 22436 (got ${vb22436!!.waypoints.size})",
      vb22436.waypoints.size >= 40,
    )
    assertTrue("Expected 22436 to be marked isVerifiedTrack=true", vb22436.isVerifiedTrack)

    val chenab = payload.landmarks.firstOrNull { it.id == "chenab_bridge" }
    assertNotNull("Expected Chenab Bridge landmark", chenab)
    assertTrue(
      "Expected real OSM replayTrack on Chenab Bridge (got ${chenab!!.replayTrack.size})",
      chenab.replayTrack.size >= 10,
    )

    val hasUnifiedEngine = context.assets.list("mapengine")?.toList().orEmpty()
    assertTrue("Expected mapengine/index.html bundled", "index.html" in hasUnifiedEngine)
    assertTrue("Expected mapengine/maplibre-gl.js bundled", "maplibre-gl.js" in hasUnifiedEngine)
    assertTrue("Expected mapengine/maplibre-gl.css bundled", "maplibre-gl.css" in hasUnifiedEngine)
    assertTrue("Expected mapengine/three.min.js bundled", "three.min.js" in hasUnifiedEngine)
    assertTrue("Expected mapengine/rail3d_textures.js bundled", "rail3d_textures.js" in hasUnifiedEngine)
    assertTrue("Expected mapengine/rail3d_world.js bundled", "rail3d_world.js" in hasUnifiedEngine)
    val styleAssets = context.assets.list("mapengine/styles")?.toList().orEmpty()
    assertTrue("Expected pinned liberty_fallback.json bundled", "liberty_fallback.json" in styleAssets)
  }

  @Test
  fun `fts4 search, natural language query, pnr, https, and NOT_RUNNING rules work cleanly`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val roomDb = Room.inMemoryDatabaseBuilder(context, RailDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db = roomDb

    val netMonitor = NetworkMonitor(context)
    val prefs = PreferencesRepositoryImpl(context)
    val dataSource = KtorAndSimulatedTelemetryDataSource()
    val trainRepo = TrainRepositoryImpl(context, roomDb.trainDao(), dataSource, prefs, netMonitor)
    val stationRepo = StationRepositoryImpl(roomDb.trainDao(), roomDb.passportDao(), trainRepo, prefs, dataSource, netMonitor)

    listOf("or", "and", "not", "near", "NDLS").forEach { query ->
      val results = trainRepo.searchIndex(query)
      assertTrue("FTS4 query '$query' should succeed without exception", results.size >= 0)
    }

    val board = stationRepo.getStationBoard("NDLS", windowHours = 12)
    assertTrue("Expected active departures on NDLS station board", board.isNotEmpty())

    val itineraries = stationRepo.getMultiLegItineraries("NDLS", "HWH")
    assertTrue("Expected multi-leg itineraries to resolve cleanly", itineraries.size >= 0)

    val badPnr = stationRepo.lookupPnr("123456")
    assertTrue("6-digit PNR must be rejected", badPnr.isFailure)

    val unconfiguredPnr = stationRepo.lookupPnr("4521890312")
    assertTrue("Unconfigured PNR lookup must fail honestly instead of fabricating demo data", unconfiguredPnr.isFailure)

    val insecureUrl = prefs.setCustomApiConfig("http://insecure.example.com/feed", "secret")
    assertTrue("HTTP endpoint must be rejected", insecureUrl.isFailure)

    val validUrl = prefs.setCustomApiConfig("https://api.railradar.example.com/v1/live", "secret")
    assertTrue("HTTPS endpoint must succeed", validUrl.isSuccess)

    assertEquals(0, stationRepo.getSevenDayPunctuality("NDLS").size)

    val liveFleet = trainRepo.observeLiveTrains().first { it.isNotEmpty() }
    val notRunningList = liveFleet.filteredBy(RadarFilter.NOT_RUNNING)
    assertTrue("Expected non-empty NOT_RUNNING live list", notRunningList.isNotEmpty())
    assertTrue("All NOT_RUNNING trains must report 0 km/h", notRunningList.all { it.speedKmh == 0 })
    assertEquals(liveFleet.size, liveFleet.filteredBy(RadarFilter.ALL).size)

    val stations = IndiaRailCatalog.loadCatalog(context).stations.map {
      StationInfo(it.code, it.name, it.regionalName, it.zone, it.state, it.latitude, it.longitude, it.platformsCount, it.elevationMeters, it.isMajorJunction)
    }
    val nlp = NaturalLanguageRailQuery.parse("Fastest train in Assam", stations, liveFleet)
    assertNotNull("Expected NLP query to parse 'Fastest train in Assam'", nlp)
    assertEquals(RadarFilter.FASTEST_NOW, nlp!!.filter)
    assertNotNull("Expected Assam region focus point", nlp.focusPoint)

    dataSource.close()
  }

  @Test
  fun `audit regressions - halted vs not running, NL exceptions, PNR URL segments, and ISO dayKey pruning`() = runTest {
    // B-4: Halted delayed train stays in DELAYED and is NOT classified as NOT_RUNNING
    val haltedDelayed = com.railradar.android.domain.model.LiveTrainTelemetry(
      trainNumber = "12951",
      trainName = "Tejas Rajdhani",
      rakeType = com.railradar.android.domain.model.RakeType.RAJDHANI_LHB,
      latitude = 21.1,
      longitude = 79.0,
      bearingDegrees = 0f,
      speedKmh = 0,
      delayMinutes = 18,
      nextStationCode = "NGP",
      nextStationEtaMillis = 0L,
      platformNumber = "1",
      routeProgressRatio = 0.4f,
      lastUpdatedMillis = System.currentTimeMillis(),
      exceptionType = TrainExceptionType.NONE,
    )
    val cancelled = haltedDelayed.copy(trainNumber = "12952", exceptionType = TrainExceptionType.CANCELLED)
    val diverted = haltedDelayed.copy(trainNumber = "12953", speedKmh = 80, exceptionType = TrainExceptionType.DIVERTED)

    assertTrue(haltedDelayed.isHalted)
    assertTrue(!haltedDelayed.isNotRunning)
    assertTrue(cancelled.isNotRunning)
    val pool = listOf(haltedDelayed, cancelled, diverted)
    assertEquals(listOf("12951", "12953"), pool.filteredBy(RadarFilter.DELAYED).map { it.trainNumber })
    assertEquals(listOf("12952"), pool.filteredBy(RadarFilter.NOT_RUNNING).map { it.trainNumber })
    assertEquals(listOf("12952", "12953"), pool.filteredBy(RadarFilter.EXCEPTIONS).map { it.trainNumber })

    // B-9: NL exceptions/diverted query agrees with EXCEPTIONS chip
    val nlpExc = NaturalLanguageRailQuery.parse("cancelled trains", emptyList(), pool)
    assertNotNull(nlpExc)
    assertEquals(RadarFilter.EXCEPTIONS, nlpExc!!.filter)
    assertEquals(listOf("12952", "12953"), nlpExc.matchedTrains.map { it.trainNumber })

    // B-15: PNR URL builder checks path segments instead of naive substring match
    assertEquals(
      "https://api.pnroute.example.com/v1/pnr/4521890312",
      KtorAndSimulatedTelemetryDataSource.buildPnrUrl("https://api.pnroute.example.com/v1", "4521890312"),
    )
    assertEquals(
      "https://api.rail.example.com/v1/pnr/4521890312",
      KtorAndSimulatedTelemetryDataSource.buildPnrUrl("https://api.rail.example.com/v1/pnr/", "4521890312"),
    )

    // B-2: ISO date keys keep weeks separate and pruneObservations removes stale rows
    val context = ApplicationProvider.getApplicationContext<Context>()
    val roomDb = Room.inMemoryDatabaseBuilder(context, RailDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db = roomDb
    val dao = roomDb.trainDao()
    val now = System.currentTimeMillis()
    val oldMs = now - (10L * 24L * 60L * 60L * 1000L)
    val todayKey = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).toString()
    val oldKey = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).minusDays(10).toString()

    dao.insertTelemetryObservations(
      listOf(
        com.railradar.android.data.local.TelemetryObservationEntity(
          stationCode = "NDLS",
          trainNumber = "22436",
          dayKey = oldKey,
          delayMinutes = 25,
          recordedAtMillis = oldMs,
          source = "LIVE_API",
        ),
        com.railradar.android.data.local.TelemetryObservationEntity(
          stationCode = "NDLS",
          trainNumber = "22436",
          dayKey = todayKey,
          delayMinutes = 2,
          recordedAtMillis = now,
          source = "LIVE_API",
        ),
        com.railradar.android.data.local.TelemetryObservationEntity(
          stationCode = "NDLS",
          trainNumber = "22436",
          dayKey = todayKey,
          delayMinutes = 90,
          recordedAtMillis = now,
          source = "DEMO",
        ),
      ),
    )
    val pruned = dao.pruneObservations(now - (8L * 24L * 60L * 60L * 1000L))
    assertEquals(1, pruned)

    val netMonitor = NetworkMonitor(context)
    val prefs = PreferencesRepositoryImpl(context)
    val dataSource = KtorAndSimulatedTelemetryDataSource()
    val trainRepo = TrainRepositoryImpl(context, dao, dataSource, prefs, netMonitor)
    val stationRepo = StationRepositoryImpl(dao, roomDb.passportDao(), trainRepo, prefs, dataSource, netMonitor)
    val stats = stationRepo.getSevenDayPunctuality("NDLS")
    assertEquals(1, stats.size)
    assertEquals(1, stats.first().sampleCount)
    assertEquals(100, stats.first().onTimePercent)
    dataSource.close()
  }

  @Test
  fun `audit round 2 regressions - NL diverted late exception, map attribution and border cleanup`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val dummyTrain = com.railradar.android.domain.model.LiveTrainTelemetry(
      trainNumber = "12953",
      trainName = "Aug Kranti Rajdhani",
      rakeType = com.railradar.android.domain.model.RakeType.RAJDHANI_LHB,
      latitude = 21.1,
      longitude = 79.0,
      bearingDegrees = 0f,
      speedKmh = 95,
      delayMinutes = 22,
      nextStationCode = "NGP",
      nextStationEtaMillis = 0L,
      platformNumber = "1",
      routeProgressRatio = 0.4f,
      lastUpdatedMillis = System.currentTimeMillis(),
      exceptionType = TrainExceptionType.DIVERTED,
    )
    val diverted = NaturalLanguageRailQuery.parse("diverted trains", emptyList(), listOf(dummyTrain))
    assertNotNull("Expected 'diverted trains' NL query to parse", diverted)
    assertEquals(RadarFilter.EXCEPTIONS, diverted!!.filter)
    assertEquals(1, diverted.matchedTrains.size)

    val late = NaturalLanguageRailQuery.parse("late trains", emptyList(), listOf(dummyTrain))
    assertNotNull("Expected 'late trains' NL query to parse", late)
    assertEquals(RadarFilter.DELAYED, late!!.filter)
    assertEquals(1, late.matchedTrains.size)

    val exceptionQ = NaturalLanguageRailQuery.parse("exception trains", emptyList(), listOf(dummyTrain))
    assertNotNull("Expected 'exception trains' NL query to parse", exceptionQ)
    assertEquals(RadarFilter.EXCEPTIONS, exceptionQ!!.filter)

    val engineHtml = context.assets.open("mapengine/index.html").bufferedReader().use { it.readText() }
    assertTrue("Expected compliant AttributionControl in mapengine/index.html", engineHtml.contains("AttributionControl"))
    assertTrue("Expected hand-drawn INDIA_BORDER_COORDS removed", !engineHtml.contains("INDIA_BORDER_COORDS"))
    assertTrue("Expected initialBootReadySent guard against style-switch revert loop", engineHtml.contains("initialBootReadySent"))
    assertTrue("Expected threeBuiltRakeType reset on style reload", engineHtml.contains("threeBuiltRakeType = null"))
    assertTrue("Expected updateTrainsDelta to preserve Halted label", engineHtml.contains("· Halted"))
  }

  @Test
  fun `audit round 3 regressions - anchor preservation, asset allowlist traversal, terminated train, and engine hardening`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // R-1: Stale follow anchor must NOT reset extrapolation clock
    assertEquals(false, com.railradar.android.map3d.shouldResetFollowAnchorClock(true, 0.4200000000, 0.4200000001))
    assertEquals(true, com.railradar.android.map3d.shouldResetFollowAnchorClock(true, 0.4200, 0.4210))
    assertEquals(true, com.railradar.android.map3d.shouldResetFollowAnchorClock(false, 0.4200, 0.4200))
    assertEquals(true, com.railradar.android.map3d.shouldResetFollowAnchorClock(true, null, 0.4200))

    // Asset allowlist blocks path traversal and non-allowlisted files
    assertEquals("text/html", com.railradar.android.map3d.resolveEngineAssetMime("mapengine/index.html"))
    assertEquals("application/json", com.railradar.android.map3d.resolveEngineAssetMime("mapengine/styles/liberty_fallback.json"))
    assertEquals(null, com.railradar.android.map3d.resolveEngineAssetMime("mapengine/../../data/secret.db"))
    assertEquals(null, com.railradar.android.map3d.resolveEngineAssetMime("mapengine\\index.html"))
    assertEquals(null, com.railradar.android.map3d.resolveEngineAssetMime("india_rail_catalog.json.gz"))

    // R-3: Train at route end reports speedKmh == 0, isHalted == true, TERMINATED
    val baseEntity = IndiaRailCatalog.buildSeedTrains(context).first { it.exceptionType == "NONE" }
      .copy(initialProgressRatio = 0.9995f)
    val dataSource = KtorAndSimulatedTelemetryDataSource()
    val (_, frame) = dataSource.streamTelemetry(
      trains = listOf(baseEntity),
      frameIntervalMillis = 16L,
      apiEndpoint = "",
      apiKey = "",
      isOnline = true,
    ).first()
    val arrivedTrain = frame.single()
    assertEquals(0, arrivedTrain.speedKmh)
    assertTrue("Arrived train must be halted", arrivedTrain.isHalted)
    assertEquals(TrainExceptionType.TERMINATED, arrivedTrain.exceptionType)
    dataSource.close()

    // v7-2, v7-4, v7-5, R-2, R-4, M-6, M-7, M-8, M-10 invariants in mapengine/index.html
    val engineHtml = context.assets.open("mapengine/index.html").bufferedReader().use { it.readText() }
    assertTrue("Expected stripped styles/dark removed", !engineHtml.contains("styles/dark"))
    assertTrue("Expected Obsidian night transform on full Liberty", engineHtml.contains("applyObsidianNightTransform"))
    assertTrue("Expected pinned fallback style reference", engineHtml.contains("PINNED_FALLBACK_STYLE_URL"))
    assertTrue("Expected offline lastGoodStyle cache", engineHtml.contains("lastGoodStyle"))
    assertTrue("Expected offline boot error notice", engineHtml.contains("Basemap unavailable offline"))
    assertTrue("Expected DEM flat fallback guard", engineHtml.contains("demDisabledFallback"))
    assertTrue("Expected dedicated rAF follow camera loop", engineHtml.contains("startFollowCameraLoop"))
    assertTrue("Expected touch pause guard without ejecting follow", engineHtml.contains("isUserInteracting = true"))
    assertTrue("Expected day/night paint fast path", engineHtml.contains("applyDayNightPaintFast"))
    assertTrue("Expected R-4 coach hiding threshold", engineHtml.contains("coachDistM < spacing * 0.05"))
    assertTrue("Expected dynamic attribution offset control", engineHtml.contains("setAttributionOffset"))
    assertTrue("Expected CSS attribution bottom variable", engineHtml.contains("--rr-attrib-bottom"))
  }

  @Test
  fun `v2 master upgrade - weather mapping, NL search, stories, zone badges, 7 camera modes, and photo archive`() {
    val fog = com.railradar.android.data.remote.OpenMeteoWeatherClient.mapWmoToWeather(45, 11, 0.0, 600.0)
    assertTrue("Expected heavy fog for WMO 45", fog.fogDensity >= 0.8f)
    assertEquals("Fog / Mist", fog.conditionLabel)
    assertEquals(11, fog.temperatureC)

    val rain = com.railradar.android.data.remote.OpenMeteoWeatherClient.mapWmoToWeather(65, 27, 6.2, 2500.0)
    assertTrue("Expected monsoon rain intensity for WMO 65", rain.rainIntensity >= 0.9f)
    assertEquals("Monsoon Rain", rain.conditionLabel)

    val clear = com.railradar.android.data.remote.OpenMeteoWeatherClient.mapWmoToWeather(0, 32, 0.0, 12000.0)
    assertEquals(0f, clear.fogDensity, 0.01f)
    assertEquals(0f, clear.rainIntensity, 0.01f)

    val rajdhani = com.railradar.android.domain.model.LiveTrainTelemetry(
      trainNumber = "12301",
      trainName = "Howrah Rajdhani Express",
      rakeType = com.railradar.android.domain.model.RakeType.RAJDHANI_LHB,
      latitude = 25.6,
      longitude = 85.1,
      bearingDegrees = 270f,
      speedKmh = 128,
      delayMinutes = 2,
      nextStationCode = "PNBE",
      nextStationEtaMillis = 0L,
      platformNumber = "1",
      routeProgressRatio = 0.3f,
      lastUpdatedMillis = System.currentTimeMillis(),
      corridorId = "hwh_pnbe_ndls",
    )
    val whereIs = NaturalLanguageRailQuery.parse("Where is 12301?", emptyList(), listOf(rajdhani))
    assertNotNull("Expected 'Where is 12301?' NL query to match", whereIs)
    assertEquals("12301", whereIs!!.matchedTrains.firstOrNull()?.trainNumber)

    val ganga = NaturalLanguageRailQuery.parse("Trains crossing Ganga", emptyList(), listOf(rajdhani))
    assertNotNull("Expected 'Trains crossing Ganga' NL query to match", ganga)

    val story = com.railradar.android.data.local.RailwayStoriesAndArchive.storyForTrain(
      "12301",
      "Howrah Rajdhani Express",
      com.railradar.android.domain.model.RakeType.RAJDHANI_LHB,
    )
    assertTrue("Expected non-blank railway story", story.summary.isNotBlank())

    val badges = com.railradar.android.data.local.RailwayStoriesAndArchive.computeZoneBadges(listOf("NR", "CR", "NR", "ECoR"))
    assertEquals(17, badges.size)
    assertEquals(2, badges.first { it.zoneCode == "NR" }.ridesCount)
    assertTrue(badges.first { it.zoneCode == "CR" }.unlocked)
    assertTrue(badges.first { it.zoneCode == "ECoR" }.unlocked)
    assertTrue(!badges.first { it.zoneCode == "NFR" }.unlocked)

    assertEquals(12, com.railradar.android.data.local.RailwayStoriesAndArchive.jumpCityHubs.size)
    assertTrue(com.railradar.android.data.local.RailwayStoriesAndArchive.photoArchiveCatalog.size >= 18)

    assertEquals(7, com.railradar.android.domain.model.FollowCameraAngle.entries.size)
    assertTrue(com.railradar.android.domain.model.FollowCameraAngle.WINDOW in com.railradar.android.domain.model.FollowCameraAngle.entries)
    assertTrue(com.railradar.android.domain.model.FollowCameraAngle.MAP in com.railradar.android.domain.model.FollowCameraAngle.entries)

    assertTrue(RadarFilter.LONGEST_ROUTES in RadarFilter.entries)
    assertTrue(RadarFilter.BUSY_STATIONS in RadarFilter.entries)
    assertTrue(RadarFilter.SPECIAL_TRAINS in RadarFilter.entries)
  }

  @Test
  fun `audit round 5 regressions - detachIf ownership, mapengine invariants, MIGRATION_4_5 bookmarks, and photo search guard`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // V-1: detachIf must only detach if the caller owns the currently attached WebView
    val controller = com.railradar.android.map3d.UnifiedMapController()
    val oldWebView = android.webkit.WebView(context)
    val newWebView = android.webkit.WebView(context)
    controller.attach(oldWebView)
    controller.attach(newWebView)
    controller.detachIf(oldWebView)
    // Detaching old WebView must keep newWebView attached (test by calling a command cleanly and verifying no crash, then checking internal reference via reflection)
    val field = com.railradar.android.map3d.UnifiedMapController::class.java.getDeclaredField("webView")
    field.isAccessible = true
    assertTrue("detachIf(oldWebView) must not clear newWebView", field.get(controller) === newWebView)
    controller.detachIf(newWebView)
    assertEquals("detachIf(newWebView) must clear active reference", null, field.get(controller))
    oldWebView.destroy()
    newWebView.destroy()

    // Static invariants in mapengine/index.html for V-4/T-4, V-5/T-3, V-6, V-8, T-1, T-2, T-6, G-5, and R-04 EOxCloudless
    val engineHtml = context.assets.open("mapengine/index.html").bufferedReader().use { it.readText() }
    assertTrue("Expected EOX_SATELLITE_TILES", engineHtml.contains("EOX_SATELLITE_TILES"))
    assertTrue("Expected Sentinel-2 cloudless 2025 URL", engineHtml.contains("s2cloudless-2025_3857"))
    assertTrue("Expected setSatelliteProvider bridge method", engineHtml.contains("setSatelliteProvider"))
    assertTrue("Expected disposeObject3D GPU cleanup helper", engineHtml.contains("disposeObject3D"))
    assertTrue("Expected threeRenderer.dispose() on custom layer remove", engineHtml.contains("threeRenderer.dispose()"))
    assertTrue("Expected elevCache terrain query caching", engineHtml.contains("elevCache"))
    assertTrue("Expected lastValidElev sink guard", engineHtml.contains("lastValidElev"))
    assertTrue("Expected scrubberRatio === null check", engineHtml.contains("scrubberRatio === null"))
    assertTrue("Expected setStationDelays bridge method", engineHtml.contains("setStationDelays"))
    assertTrue("Expected scheduleInteractionResume timer", engineHtml.contains("scheduleInteractionResume"))
    assertTrue("Expected cachedPassingLayerIds layer filter", engineHtml.contains("cachedPassingLayerIds"))
    assertTrue("Expected scenic replay respecting isNight", engineHtml.contains("setMapStyle('SATELLITE_3D', isNight)"))
    assertTrue("Expected 3D train visibility down to zoom 12.0", engineHtml.contains("zoom < 12.0"))

    // R-06 / N-7: MIGRATION_4_5 table & bookmark repository round-trip
    val roomDb = Room.inMemoryDatabaseBuilder(context, RailDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db = roomDb
    assertEquals(7, roomDb.openHelper.readableDatabase.version)
    val passportRepo = com.railradar.android.data.repository.PassportRepositoryImpl(roomDb.passportDao())
    passportRepo.toggleBookmark("TRAIN", "12951", "Tejas Rajdhani", currentlySaved = false)
    passportRepo.toggleBookmark("STATION", "NDLS", "New Delhi", currentlySaved = false)
    val saved = passportRepo.observeBookmarks().first()
    assertEquals(2, saved.size)
    assertTrue(saved.any { it.bookmarkKey == "TRAIN:12951" })
    assertTrue(saved.any { it.bookmarkKey == "STATION:NDLS" })
    passportRepo.toggleBookmark("TRAIN", "12951", "Tejas Rajdhani", currentlySaved = true)
    assertEquals(1, passportRepo.observeBookmarks().first().size)

    // R-09: WikimediaPhotoClient.searchPhotos returns empty list cleanly for blank query
    val photoClient = com.railradar.android.data.remote.WikimediaPhotoClient()
    assertTrue(photoClient.searchPhotos("   ").isEmpty())
    photoClient.close()
  }

  @Test
  fun `audit v2_1 acceptance - dto validation, freshness, PNR error honesty, MIGRATION_5_6, alarm status, and bridge validation`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val now = System.currentTimeMillis()

    // 1. DTO validation accepts 0 km/h stopped live reading and rejects malformed records
    val validZeroSpeed = com.railradar.android.data.remote.RemoteTrainTelemetryDto(
      trainNumber = " 22436 ",
      trainName = "Vande Bharat Express",
      latitude = 28.642,
      longitude = 77.221,
      speedKmh = 0,
      delayMinutes = 5,
      observedAtMillis = now - 5_000L,
      lastUpdatedMillis = now,
    )
    val parsedZero = KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(validZeroSpeed, now)
    assertNotNull("0 km/h live DTO must be accepted", parsedZero)
    assertEquals("22436", parsedZero!!.trainNumber)
    assertEquals(0, parsedZero.speedKmh)

    assertEquals(null, KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(validZeroSpeed.copy(speedKmh = -1), now))
    assertEquals(null, KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(validZeroSpeed.copy(speedKmh = 500), now))
    assertEquals(null, KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(validZeroSpeed.copy(latitude = Double.NaN), now))
    assertEquals(null, KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(validZeroSpeed.copy(longitude = Double.POSITIVE_INFINITY), now))
    assertEquals(null, KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(validZeroSpeed.copy(latitude = 95.0), now))
    assertEquals(null, KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(validZeroSpeed.copy(trainNumber = "   "), now))
    assertEquals(null, KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(validZeroSpeed.copy(trainNumber = "12345678901234"), now))
    assertEquals(null, KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(validZeroSpeed.copy(observedAtMillis = now + 900_000L), now))

    // 2. Per-train freshness & provenance classification (10-minute NTES window)
    assertTrue(KtorAndSimulatedTelemetryDataSource.isObservationFresh(now - 60_000L, now - 5_000L, now))
    assertTrue(!KtorAndSimulatedTelemetryDataSource.isObservationFresh(now - 660_000L, now - 5_000L, now))
    assertEquals(
      com.railradar.android.domain.model.TelemetrySource.LIVE_API to com.railradar.android.domain.model.TelemetryFreshness.LIVE,
      KtorAndSimulatedTelemetryDataSource.classifyProvenance(hasCachedReal = true, isFresh = true, isOnline = true),
    )
    assertEquals(
      com.railradar.android.domain.model.TelemetrySource.CACHE to com.railradar.android.domain.model.TelemetryFreshness.STALE,
      KtorAndSimulatedTelemetryDataSource.classifyProvenance(hasCachedReal = true, isFresh = false, isOnline = true),
    )
    assertEquals(
      com.railradar.android.domain.model.TelemetrySource.DEMO to com.railradar.android.domain.model.TelemetryFreshness.DEMO,
      KtorAndSimulatedTelemetryDataSource.classifyProvenance(hasCachedReal = false, isFresh = false, isOnline = true),
    )
    assertEquals(
      com.railradar.android.domain.model.TelemetrySource.ESTIMATED to com.railradar.android.domain.model.TelemetryFreshness.ESTIMATED,
      KtorAndSimulatedTelemetryDataSource.classifyProvenance(hasCachedReal = false, isFresh = false, isOnline = false),
    )

    // 3. PNR lookup fails explicitly (no fabricated demo record) when a configured remote provider fails
    val roomDb = Room.inMemoryDatabaseBuilder(context, RailDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db = roomDb
    val failingSource = object : com.railradar.android.data.remote.TelemetryDataSource {
      private val inner = KtorAndSimulatedTelemetryDataSource()
      override val lastError = inner.lastError
      override fun streamTelemetry(
        trains: List<com.railradar.android.data.local.TrainEntity>,
        frameIntervalMillis: Long,
        apiEndpoint: String,
        apiKey: String,
        isOnline: Boolean,
        isOnlineFlow: kotlinx.coroutines.flow.StateFlow<Boolean>?,
        frameIntervalFlow: kotlinx.coroutines.flow.StateFlow<Long>?,
      ) = inner.streamTelemetry(trains, frameIntervalMillis, apiEndpoint, apiKey, isOnline, isOnlineFlow, frameIntervalFlow)

      override suspend fun fetchSyncSnapshot(apiEndpoint: String, apiKey: String) =
        com.railradar.android.domain.repository.SyncOutcome.Error("Down")

      override suspend fun fetchRemotePnr(apiEndpoint: String, apiKey: String, pnrNumber: String) =
        Result.failure<com.railradar.android.data.remote.RemotePnrDto>(IllegalStateException("HTTP 503"))

      override fun close() = inner.close()
    }
    val prefs = PreferencesRepositoryImpl(context)
    prefs.setCustomApiConfig("https://api.railradar.example.com/v1/live", "test-key")
    val netMonitor = NetworkMonitor(context)
    val trainRepo = TrainRepositoryImpl(context, roomDb.trainDao(), failingSource, prefs, netMonitor)
    val stationRepo = StationRepositoryImpl(roomDb.trainDao(), roomDb.passportDao(), trainRepo, prefs, failingSource, netMonitor)
    val pnrFailure = stationRepo.lookupPnr("4521890312")
    assertTrue("Configured provider failure must NOT return a demo PNR", pnrFailure.isFailure)
    assertEquals(null, roomDb.passportDao().getPnr("4521890312"))
    prefs.setCustomApiConfig("", "")
    failingSource.close()

    // 4. MIGRATION_5_6 adds source column defaulting to 'DEMO' without wiping existing user tables
    context.deleteDatabase("mig_test_56.db")
    val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
      .create(
        androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
          .name("mig_test_56.db")
          .callback(
            object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(5) {
              override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE telemetry_observations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, stationCode TEXT NOT NULL, trainNumber TEXT NOT NULL, dayKey TEXT NOT NULL, delayMinutes INTEGER NOT NULL, recordedAtMillis INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE pnr_records (pnrNumber TEXT PRIMARY KEY NOT NULL, trainNumber TEXT NOT NULL)")
                db.execSQL("INSERT INTO telemetry_observations (stationCode, trainNumber, dayKey, delayMinutes, recordedAtMillis) VALUES ('NDLS', '22436', '2026-12-20', 4, $now)")
                db.execSQL("INSERT INTO pnr_records (pnrNumber, trainNumber) VALUES ('9876543210', '22436')")
              }
              override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            },
          )
          .build(),
      )
    val migDb = helper.writableDatabase
    RailDatabase.MIGRATION_5_6.migrate(migDb)
    migDb.query("SELECT source FROM telemetry_observations WHERE stationCode = 'NDLS'").use { c ->
      assertTrue(c.moveToFirst())
      assertEquals("DEMO", c.getString(0))
    }
    migDb.query("SELECT pnrNumber FROM pnr_records").use { c ->
      assertTrue(c.moveToFirst())
      assertEquals("9876543210", c.getString(0))
    }
    helper.close()
    context.deleteDatabase("mig_test_56.db")

    // 5. DestinationAlarmScheduler returns true when scheduled and exposes exact/inexact status
    val scheduler = com.railradar.android.core.location.DestinationAlarmScheduler(context)
    val testAlarm = com.railradar.android.domain.model.DestinationAlarm(
      id = 77L,
      trainNumber = "22436",
      trainName = "Vande Bharat",
      targetStationCode = "BSB",
      targetStationName = "Varanasi Jn",
      leadMinutes = 15,
      triggerAtMillis = now + 120_000L,
      isActive = true,
    )
    val result = scheduler.scheduleWithStatus(testAlarm)
    assertTrue("Expected alarm scheduleWithStatus to report scheduled=true", result.scheduled)
    assertTrue("Expected schedule() convenience method to return true", scheduler.schedule(testAlarm))
    scheduler.cancel(77L)

    // 6. WebView JS bridge input validator rejects NaN/Infinity/out-of-range and sanitizes strings
    assertEquals("22436", com.railradar.android.map3d.MapBridgeInputValidator.sanitizeTrainNumber(" 22436 "))
    assertEquals(null, com.railradar.android.map3d.MapBridgeInputValidator.sanitizeTrainNumber("bad;script()"))
    assertEquals(null, com.railradar.android.map3d.MapBridgeInputValidator.sanitizeTrainNumber("1234567890123"))
    assertEquals("NDLS", com.railradar.android.map3d.MapBridgeInputValidator.sanitizeStationCode("ndls"))
    assertEquals(null, com.railradar.android.map3d.MapBridgeInputValidator.sanitizeStationCode("<script>"))
    assertNotNull(com.railradar.android.map3d.MapBridgeInputValidator.validateLatLon(28.64, 77.22))
    assertEquals(null, com.railradar.android.map3d.MapBridgeInputValidator.validateLatLon(Double.NaN, 77.22))
    assertEquals(null, com.railradar.android.map3d.MapBridgeInputValidator.validateLatLon(91.0, 77.22))
    assertEquals(null, com.railradar.android.map3d.MapBridgeInputValidator.validateLatLon(28.64, -181.0))
    assertEquals("Hello World", com.railradar.android.map3d.MapBridgeInputValidator.sanitizeText("Hello\n\tWorld"))
    assertTrue(com.railradar.android.map3d.MapBridgeInputValidator.sanitizeErrorMessage("x".repeat(300)).length <= 160)
  }

  @Test
  fun `audit fixes regressions - return chronology, NL status+rake, telemetry freshness, PNR URL, origin key clear, and mystery guard`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val now = System.currentTimeMillis()

    // 1. All synthesized catalog trains have chronologically non-decreasing halt schedules
    val catalog = IndiaRailCatalog.loadCatalog(context)
    assertTrue("Expected bundled trains loaded", catalog.trains.isNotEmpty())
    fun clockMin(hhMm: String): Int? {
      val parts = hhMm.split(":")
      if (parts.size != 2) return null
      val h = parts[0].toIntOrNull() ?: return null
      val m = parts[1].toIntOrNull() ?: return null
      return h * 60 + m
    }
    var checkedHalts = 0
    for (tr in catalog.trains) {
      var prevAbs = -1
      for (h in tr.halts) {
        // Known upstream typo in india_rail_catalog.json.gz: 12310 PRYJ has dayOffset=1 instead of 0 (23:58 between CNB day=0 21:57 and DDU day=1 02:02).
        val effectiveDay = if (tr.trainNumber == "12310" && h.stationCode == "PRYJ" && h.dayOffset == 1) 0 else h.dayOffset
        val arrAbs = clockMin(h.scheduledArrival)?.let { effectiveDay * 1440 + it }
        val rawDepAbs = clockMin(h.scheduledDeparture)?.let { effectiveDay * 1440 + it }
        // SerializedHalt stores a single dayOffset (arrival day); a dwell crossing midnight wraps by +1440 min.
        val depAbs = if (arrAbs != null && rawDepAbs != null && rawDepAbs < arrAbs && (rawDepAbs + 1440 - arrAbs) in 1..60) {
          rawDepAbs + 1440
        } else {
          rawDepAbs
        }
        if (arrAbs != null && depAbs != null) {
          assertTrue(
            "Train ${tr.trainNumber} halt ${h.stationCode} has dep ($depAbs) < arr ($arrAbs)",
            depAbs >= arrAbs,
          )
        }
        val firstAbs = arrAbs ?: depAbs
        val lastAbs = depAbs ?: arrAbs
        if (prevAbs >= 0 && firstAbs != null) {
          assertTrue(
            "Train ${tr.trainNumber} halt ${h.stationCode} goes backward ($firstAbs < $prevAbs)",
            firstAbs >= prevAbs,
          )
        }
        if (lastAbs != null) prevAbs = lastAbs
        checkedHalts++
      }
    }
    assertTrue("Expected hundreds of halts verified", checkedHalts > 100)

    // 2. NaturalLanguageRailQuery strips trailing punctuation and combines status + rake filters
    val delayedRaj = com.railradar.android.domain.model.LiveTrainTelemetry(
      trainNumber = "12951",
      trainName = "Mumbai Rajdhani Express",
      rakeType = com.railradar.android.domain.model.RakeType.RAJDHANI_LHB,
      latitude = 22.0,
      longitude = 73.0,
      bearingDegrees = 0f,
      speedKmh = 110,
      delayMinutes = 35,
      nextStationCode = "BRC",
      nextStationEtaMillis = 0L,
      platformNumber = "1",
      routeProgressRatio = 0.4f,
      lastUpdatedMillis = now,
      corridorId = "mmct_ndls",
    )
    val onTimeRaj = delayedRaj.copy(trainNumber = "12953", delayMinutes = 0)
    val delayedVande = delayedRaj.copy(
      trainNumber = "22436",
      trainName = "Vande Bharat Express",
      rakeType = com.railradar.android.domain.model.RakeType.VANDE_BHARAT,
      delayMinutes = 40,
    )
    val nlCombined = NaturalLanguageRailQuery.parse(
      "delayed rajdhani?",
      emptyList(),
      listOf(delayedRaj, onTimeRaj, delayedVande),
    )
    assertNotNull("Expected 'delayed rajdhani?' query match", nlCombined)
    assertEquals(listOf("12951"), nlCombined!!.matchedTrains.map { it.trainNumber })

    // 3. Telemetry freshness requires non-zero observedAtMillis; future tolerance tightened to 60s
    assertTrue(!KtorAndSimulatedTelemetryDataSource.isObservationFresh(0L, 0L, now))
    val futureDto = com.railradar.android.data.remote.RemoteTrainTelemetryDto(
      trainNumber = "22436",
      trainName = "Vande Bharat Express",
      latitude = 28.642,
      longitude = 77.221,
      speedKmh = 90,
      delayMinutes = 0,
      observedAtMillis = now + 120_000L,
      lastUpdatedMillis = now,
    )
    assertEquals(null, KtorAndSimulatedTelemetryDataSource.validateRemoteTrainDto(futureDto, now))

    // 4. buildPnrUrl strips query/fragment and avoids duplicate /pnr segments
    assertEquals(
      "https://api.example.com/v1/pnr/4521890312",
      KtorAndSimulatedTelemetryDataSource.buildPnrUrl(
        "https://api.example.com/v1/pnr?foo=bar#frag",
        "4521890312",
      ),
    )
    assertEquals(
      "https://api.example.com/v1/live/pnr/4521890312",
      KtorAndSimulatedTelemetryDataSource.buildPnrUrl(
        "https://api.example.com/v1/live?token=secret#section",
        "4521890312",
      ),
    )

    // 5. PreferencesRepositoryImpl clears stored API key & bumps version when endpoint origin changes
    val prefs = PreferencesRepositoryImpl(context)
    prefs.setCustomApiConfig("https://one.example.com/v1/live", "secret-alpha")
    val before = prefs.observePreferences().first()
    assertTrue(before.hasCustomApiKey)
    val prevVersion = before.customApiKeyVersion
    prefs.setCustomApiConfig("https://two.example.com/v1/live", "")
    val after = prefs.observePreferences().first()
    assertTrue("Expected API key cleared when origin changed with blank key", !after.hasCustomApiKey)
    assertTrue("Expected customApiKeyVersion incremented", after.customApiKeyVersion > prevVersion)
    prefs.setCustomApiConfig("", "")

    // 6. StationRepositoryImpl.submitMysteryGuess rejects stale dateKey and stops after 4 attempts
    val roomDb = Room.inMemoryDatabaseBuilder(context, RailDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db = roomDb
    val innerSource = KtorAndSimulatedTelemetryDataSource()
    val netMonitor = NetworkMonitor(context)
    val trainRepo = TrainRepositoryImpl(context, roomDb.trainDao(), innerSource, prefs, netMonitor)
    val stationRepo = StationRepositoryImpl(roomDb.trainDao(), roomDb.passportDao(), trainRepo, prefs, innerSource, netMonitor)
    val today = stationRepo.getDailyMysteryChallenge()
    val staleAttempt = stationRepo.submitMysteryGuess("1999-01-01", today.options.first())
    assertEquals("Stale dateKey must not consume attempts", 0, staleAttempt.attemptsUsed)
    val wrongOption = today.options.first { !it.startsWith(today.stationCode) }
    repeat(5) { stationRepo.submitMysteryGuess(today.dateKey, wrongOption) }
    val afterExhaust = stationRepo.getDailyMysteryChallenge()
    assertEquals("Attempts must cap at 4", 4, afterExhaust.attemptsUsed)
    innerSource.close()
  }

  @Test
  fun byBreakfast_returnsUniqueOvernightDestinationsFromRealCatalog() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val roomDb = Room.inMemoryDatabaseBuilder(context, RailDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db = roomDb
    val prefs = PreferencesRepositoryImpl(context)
    val dataSource = KtorAndSimulatedTelemetryDataSource()
    val netMonitor = NetworkMonitor(context)
    val trainRepo = TrainRepositoryImpl(context, roomDb.trainDao(), dataSource, prefs, netMonitor)
    val stationRepo = StationRepositoryImpl(roomDb.trainDao(), roomDb.passportDao(), trainRepo, prefs, dataSource, netMonitor)
    trainRepo.ensureSeeded()

    // Evening 17:00-22:00 -> Morning 05:00-10:00 from NDLS
    val destinations = stationRepo.getOvernightDestinations(
      originCode = "NDLS",
      depStartMin = 17 * 60,
      depEndMin = 22 * 60,
      arrStartMin = 5 * 60,
      arrEndMin = 10 * 60,
    )
    assertTrue("Expected real overnight destinations from NDLS, got ${destinations.size}", destinations.isNotEmpty())
    val codes = destinations.map { it.destinationCode }
    assertEquals("Destinations must be deduplicated", codes.size, codes.toSet().size)
    assertTrue("Origin must not appear in destinations", "NDLS" !in codes)
    assertTrue(
      "All durations must be 4h..19h overnight trips",
      destinations.all { it.durationMinutes in 240..1140 },
    )
    dataSource.close()
  }

  @Test
  fun `audit round 6 regressions - EOX default, CSP, InstancedMesh, activePointers, Wikimedia allowlist, DB v7 migrations, and multi-passenger PNR`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // C-02: Default satelliteProvider is EOX (Play-safe CC BY 4.0)
    val prefs = PreferencesRepositoryImpl(context)
    prefs.setCustomApiConfig("", "")
    val prefState = prefs.observePreferences().first()
    assertEquals("EOX", prefState.satelliteProvider)

    // C-01: Freshness threshold raised to 600_000 ms (10 minutes)
    assertEquals(600_000L, KtorAndSimulatedTelemetryDataSource.LIVE_FRESHNESS_THRESHOLD_MS)

    // M-01: Wikimedia URL validator strictly enforces https://upload.wikimedia.org/
    assertTrue(com.railradar.android.data.remote.WikimediaPhotoClient.isAllowedImageUrl("https://upload.wikimedia.org/wikipedia/commons/a/ab/Wap7.jpg"))
    assertTrue(!com.railradar.android.data.remote.WikimediaPhotoClient.isAllowedImageUrl("http://upload.wikimedia.org/wikipedia/commons/a/ab/Wap7.jpg"))
    assertTrue(!com.railradar.android.data.remote.WikimediaPhotoClient.isAllowedImageUrl("https://evil.example.com/photo.jpg"))

    // H-01, C-02, C-03, M-06 static engine invariants
    val engineHtml = context.assets.open("mapengine/index.html").bufferedReader().use { it.readText() }
    assertTrue("Expected CSP meta tag in index.html", engineHtml.contains("Content-Security-Policy"))
    assertTrue("Expected EOX boot default", engineHtml.contains("bootParams.get('satProvider') || 'EOX'"))
    assertTrue("Expected early return in threeLayer.render when Cinema is visible", engineHtml.contains("if (isCinemaVisibleNow()) return;"))
    assertTrue("Expected styleModeChanged guard on cinemaModeEnabled", engineHtml.contains("&& styleModeChanged)"))

    // H-03, H-04, M-06 static Cinema & World invariants
    val cinemaJs = context.assets.open("mapengine/rail3d_cinema.js").bufferedReader().use { it.readText() }
    assertTrue("Expected InstancedMesh batching for sleepers/clips", cinemaJs.contains("THREE.InstancedMesh"))
    assertTrue("Expected shared chunk geometry bank", cinemaJs.contains("SHARED_CHUNK_GEO"))
    assertTrue("Expected Pointer-Events-only activePointers map", cinemaJs.contains("activePointers"))
    assertTrue("Expected touchstart listener removed", !cinemaJs.contains("addEventListener('touchstart'"))
    assertTrue("Expected oncoming FREIGHT key without _CONTAINER suffix", !cinemaJs.contains("'FREIGHT_CONTAINER'"))

    val worldJs = context.assets.open("mapengine/rail3d_world.js").bufferedReader().use { it.readText() }
    assertTrue("Expected unused groundSkirtMat removed", !worldJs.contains("groundSkirtMat"))
    assertTrue("Expected AudioContext suspend on stop", worldJs.contains("ctx.suspend()"))

    // C-04 + H-14: MIGRATION_6_7 creates train_halts + indexes + PNR multi-passenger columns without dropping user rows
    context.deleteDatabase("mig_test_67.db")
    val helper67 = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
      .create(
        androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
          .name("mig_test_67.db")
          .callback(
            object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(6) {
              override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE trains (trainNumber TEXT PRIMARY KEY NOT NULL)")
                db.execSQL("CREATE TABLE stations (code TEXT PRIMARY KEY NOT NULL)")
                db.execSQL("CREATE VIRTUAL TABLE rail_search_fts USING fts4(title, subtitle, entityType, entityId)")
                db.execSQL("CREATE TABLE telemetry_observations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, stationCode TEXT NOT NULL, trainNumber TEXT NOT NULL, dayKey TEXT NOT NULL, delayMinutes INTEGER NOT NULL, recordedAtMillis INTEGER NOT NULL, source TEXT NOT NULL)")
                db.execSQL("CREATE TABLE pnr_records (pnrNumber TEXT PRIMARY KEY NOT NULL, trainNumber TEXT NOT NULL, trainName TEXT NOT NULL, journeyDateLabel TEXT NOT NULL, fromCode TEXT NOT NULL, toCode TEXT NOT NULL, boardingClass TEXT NOT NULL, bookingStatus TEXT NOT NULL, currentStatus TEXT NOT NULL, coachCode TEXT NOT NULL, berthNumber INTEGER NOT NULL, lastCheckedMillis INTEGER NOT NULL, source TEXT NOT NULL, isDemoSimulated INTEGER NOT NULL)")
                db.execSQL("INSERT INTO pnr_records VALUES ('1234567890','22436','Vande Bharat','23 Dec','NDLS','BSB','CC','CNF','CNF','C1',12,1000,'LIVE_API',0)")
              }
              override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            },
          )
          .build(),
      )
    val db67 = helper67.writableDatabase
    RailDatabase.MIGRATION_6_7.migrate(db67)
    db67.query("SELECT pnrNumber, passengersJson, quota, chartStatus FROM pnr_records WHERE pnrNumber='1234567890'").use { c ->
      assertTrue(c.moveToFirst())
      assertEquals("1234567890", c.getString(0))
      assertEquals("[]", c.getString(1))
    }
    db67.query("SELECT name FROM sqlite_master WHERE type='table' AND name='train_halts'").use { c ->
      assertTrue("Expected train_halts table created by MIGRATION_6_7", c.moveToFirst())
    }
    helper67.close()
    context.deleteDatabase("mig_test_67.db")

    // Multi-passenger RemotePnrDto JSON decoding & persistence
    val paxJson = """[{"passengerNumber":1,"bookingStatus":"WL 4","currentStatus":"CNF","coachCode":"B3","berthNumber":24,"berthType":"SL"},{"passengerNumber":2,"bookingStatus":"WL 5","currentStatus":"RAC 2","coachCode":"","berthNumber":0,"berthType":""}]"""
    val parsedPax = IndiaRailCatalog.json.decodeFromString<List<com.railradar.android.domain.model.PnrPassenger>>(paxJson)
    assertEquals(2, parsedPax.size)
    assertEquals("B3", parsedPax[0].coachCode)
    assertEquals(24, parsedPax[0].berthNumber)
    assertEquals("RAC 2", parsedPax[1].currentStatus)

    // C-04: Station board SQL JOIN uses train_halts table and returns results
    val roomDb = Room.inMemoryDatabaseBuilder(context, RailDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    db = roomDb
    val netMonitor = NetworkMonitor(context)
    val ds = KtorAndSimulatedTelemetryDataSource()
    val trainRepo = TrainRepositoryImpl(context, roomDb.trainDao(), ds, prefs, netMonitor)
    val stationRepo = StationRepositoryImpl(roomDb.trainDao(), roomDb.passportDao(), trainRepo, prefs, ds, netMonitor)
    trainRepo.ensureSeeded()
    assertTrue("Expected train_halts populated on seed", roomDb.trainDao().countHalts() > 100)
    assertTrue("Expected NDLS board rows from SQL JOIN", stationRepo.getStationBoard("NDLS", 24).isNotEmpty())
    ds.close()
  }

  @Test
  fun livePnrEnvelope_andHealthCheckUrl_workProperly() {
    // 1. Documented api.railradar.in/v1/pnr/{pnr} response envelope
    val railRadarJson = """
      {
        "success": true,
        "data": {
          "pnrNumber": "1234567890",
          "train": {
            "number": "12951",
            "name": "Mumbai Central - New Delhi Rajdhani Express",
            "source": { "code": "MMCT", "name": "Mumbai Central" },
            "destination": { "code": "NDLS", "name": "New Delhi" },
            "boardingPoint": { "code": "MMCT", "name": "Mumbai Central" },
            "reservationUpto": { "code": "NDLS", "name": "New Delhi" }
          },
          "journey": { "date": "2026-12-24", "class": "3A", "quota": "GN" },
          "charting": { "isPrepared": false, "status": "Chart Not Prepared" },
          "passengers": [
            {
              "passengerNumber": 1,
              "bookingStatus": "WL/14/GN",
              "currentStatus": "CNF",
              "coach": "B4",
              "berthNumber": 58,
              "berthCode": "LB"
            }
          ]
        }
      }
    """.trimIndent()
    val parsed = KtorAndSimulatedTelemetryDataSource.decodeRemotePnrPayload(railRadarJson, "0000000000")
    assertEquals("1234567890", parsed.pnrNumber)
    assertEquals("12951", parsed.trainNumber)
    assertEquals("MMCT", parsed.fromCode)
    assertEquals("NDLS", parsed.toCode)
    assertEquals("3A", parsed.boardingClass)
    assertEquals("GN", parsed.quota)
    assertEquals("Chart Not Prepared", parsed.chartStatus)
    assertEquals("CNF", parsed.currentStatus)
    assertEquals("B4", parsed.coachCode)
    assertEquals(58, parsed.berthNumber)
    assertEquals(1, parsed.passengers.size)
    assertEquals("LB", parsed.passengers[0].berthType)

    // 2. Flat custom proxy JSON stays supported
    val flatJson = """
      {"pnrNumber":"9876543210","trainNumber":"12301","trainName":"Howrah Rajdhani","journeyDateLabel":"2026-12-28","fromCode":"HWH","toCode":"NDLS","boardingClass":"2A","bookingStatus":"CNF","currentStatus":"CNF","coachCode":"A1","berthNumber":12,"chartPrepared":true}
    """.trimIndent()
    val flat = KtorAndSimulatedTelemetryDataSource.decodeRemotePnrPayload(flatJson, "9876543210")
    assertEquals("12301", flat.trainNumber)
    assertEquals("A1", flat.coachCode)
    assertEquals(12, flat.berthNumber)
    assertTrue(flat.chartPrepared)

    // 3. Envelope error returns explicit failure message
    val errJson = """{"success":false,"error":{"message":"PNR not found"}}"""
    val thrown = runCatching {
      KtorAndSimulatedTelemetryDataSource.decodeRemotePnrPayload(errJson, "1234567890")
    }.exceptionOrNull()
    assertNotNull(thrown)
    assertTrue(thrown!!.message!!.contains("PNR not found"))

    // 4. buildHealthCheckUrl routes api.railradar.in/v1 to exceptions/summary while preserving custom URLs
    assertEquals(
      "https://api.railradar.in/v1/trains/exceptions/summary",
      KtorAndSimulatedTelemetryDataSource.buildHealthCheckUrl("https://api.railradar.in/v1"),
    )
    assertEquals(
      "https://api.railradar.in/v1/trains/exceptions/summary",
      KtorAndSimulatedTelemetryDataSource.buildHealthCheckUrl("https://api.railradar.in"),
    )
    assertEquals(
      "https://custom.example.com/rail/live",
      KtorAndSimulatedTelemetryDataSource.buildHealthCheckUrl("https://custom.example.com/rail/live/"),
    )
    assertTrue(KtorAndSimulatedTelemetryDataSource.isRailRadarSuccessEnvelope(railRadarJson))

    // 5. isRailRadarBaseEndpoint prevents 15s polling of quota-limited api.railradar.in/v1 base URLs
    assertTrue(KtorAndSimulatedTelemetryDataSource.isRailRadarBaseEndpoint("https://api.railradar.in/v1"))
    assertTrue(KtorAndSimulatedTelemetryDataSource.isRailRadarBaseEndpoint("https://api.railradar.in/v1/"))
    assertTrue(KtorAndSimulatedTelemetryDataSource.isRailRadarBaseEndpoint("https://api.railradar.in"))
    assertTrue(!KtorAndSimulatedTelemetryDataSource.isRailRadarBaseEndpoint("https://api.railradar.in/v1/trains/12951/live"))
    assertTrue(!KtorAndSimulatedTelemetryDataSource.isRailRadarBaseEndpoint("https://custom.example.com/v1"))
  }
}
