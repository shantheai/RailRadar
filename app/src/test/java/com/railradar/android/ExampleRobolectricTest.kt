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
    assertTrue("Expected >= 150 bundled stations, got ${payload.stations.size}", payload.stations.size >= 150)
    assertTrue("Expected >= 3400 pan-India trains, got ${payload.trains.size}", payload.trains.size >= 3400)
    assertTrue(
      "Expected non-empty NOT_RUNNING trains in pan-India catalog",
      payload.trains.any { it.exceptionType == TrainExceptionType.NOT_RUNNING.name },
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

    val validPnr = stationRepo.lookupPnr("4521890312")
    assertTrue("10-digit PNR must succeed", validPnr.isSuccess)
    assertTrue("Demo fallback must mark isDemoSimulated=true", validPnr.getOrThrow().isDemoSimulated)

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
}
