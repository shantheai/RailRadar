package com.railradar.android

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.geo.IndiaRailGeography
import com.railradar.android.core.geo.RailGeoFeatureType
import com.railradar.android.core.network.NetworkMonitor
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.data.local.PreferencesRepositoryImpl
import com.railradar.android.data.local.RailDatabase
import com.railradar.android.data.remote.KtorAndSimulatedTelemetryDataSource
import com.railradar.android.data.repository.StationRepositoryImpl
import com.railradar.android.data.repository.TrainRepositoryImpl
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
  fun `read string from context and verify bundled pan-india asset`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())

    val payload = IndiaRailCatalog.loadCatalog(context)
    assertTrue("Expected >= 150 bundled stations, got ${payload.stations.size}", payload.stations.size >= 150)
    assertTrue("Expected >= 3000 pan-India trains, got ${payload.trains.size}", payload.trains.size >= 3000)

    val plainsTerrain = IndiaRailGeography.computeTerrainProfile(26.45, 80.35, 126, "ndls_bsb", "Gangetic Trunk")
    assertEquals(0f, plainsTerrain.hillIntensity, 0.001f)

    val himalayaTerrain = IndiaRailGeography.computeTerrainProfile(33.15, 74.88, 359, "usbrl", "Kashmir Spine")
    assertTrue("Expected steep hills in Himalayan region", himalayaTerrain.hillIntensity >= 0.85f)

    val trunkTrain = payload.trains.first { it.waypoints.size >= 2 && it.originCode == "NDLS" }
    val cum = Haversine.cumulativeDistances(trunkTrain.waypoints)
    val projected = IndiaRailGeography.projectFeaturesOntoRoute(trunkTrain.waypoints, cum)
    assertTrue("Expected georeferenced bridges/ROBs along NDLS trunk", projected.isNotEmpty())
    assertTrue(
      "Expected at least one river bridge along NDLS trunk",
      projected.any { it.feature.type == RailGeoFeatureType.RIVER_BRIDGE },
    )
  }

  @Test
  fun `fts4 search safely handles boolean keywords and enforces pnr and https rules`() = runTest {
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
    dataSource.close()
  }
}
