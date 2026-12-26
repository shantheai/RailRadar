package com.railradar.android

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.railradar.android.core.designsystem.RailRadarTheme
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.data.local.RailDatabase
import com.railradar.android.feature.home.HomeMenuSheet
import com.railradar.android.feature.home.HomeScreen
import com.railradar.android.feature.home.HomeTopBar
import com.railradar.android.feature.home.HomeViewModel
import com.railradar.android.feature.home.RailRadarLogoMark
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LaunchAndCatalogSmokeTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun railRadarLogoMarkAndHomeTopBarComposeWithoutThrowing() {
    composeRule.setContent {
      RailRadarTheme {
        RailRadarLogoMark(modifier = Modifier.size(32.dp), contentDescription = "Brand mark")
        HomeTopBar(
          isOnline = false,
          onOpenMenu = {},
          onPingConnection = {},
        )
      }
    }

    composeRule.onNodeWithContentDescription("Brand mark").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("RailRadar logo").assertIsDisplayed()
    composeRule.onNodeWithText("RailRadar").assertIsDisplayed()
  }

  @Test
  fun homeMenuSheetComposesWithoutThrowing() {
    composeRule.setContent {
      RailRadarTheme {
        HomeMenuSheet(
          isOnline = false,
          onOpenRadar = {},
          onOpenPassport = {},
          onOpenExplore = {},
          onOpenSettings = {},
          onOpenAbout = {},
          onDismiss = {},
        )
      }
    }

    composeRule.onNodeWithText("RailRadar").assertIsDisplayed()
    composeRule.onNodeWithText("Open 3D Live Radar").assertIsDisplayed()
  }

  @Test
  fun homeScreenComposesWithoutThrowingAndShowsRailRadar() {
    val app = ApplicationProvider.getApplicationContext<RailRadarApp>()
    val store = androidx.lifecycle.ViewModelStore()
    val vm = HomeViewModel(app.container)
    store.put("home", vm)
    try {
      composeRule.setContent {
        RailRadarTheme {
          HomeScreen(
            viewModel = vm,
            onOpenRadar = {},
            onInspectTrainInRadar = {},
            onOpenLiveStation = {},
            onNavigateToExplore = {},
            onOpenPassport = {},
            onOpenRadarSettings = {},
          )
        }
      }

      composeRule.waitUntil(timeoutMillis = 5_000) {
        composeRule.onAllNodesWithText("RailRadar").fetchSemanticsNodes().isNotEmpty()
      }
      composeRule.onNodeWithText("RailRadar").assertIsDisplayed()
    } finally {
      store.clear()
    }
  }

  @Test
  fun loadCatalogMergesFullCompactDatasetFromAssets() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val payload = IndiaRailCatalog.loadCatalog(context)

    assertNull("Unexpected compact dataset load error: ${IndiaRailCatalog.lastCompactLoadError}", IndiaRailCatalog.lastCompactLoadError)
    assertTrue("Expected full merged stations (>= 8000), got ${payload.stations.size}", payload.stations.size >= 8_000)
    assertTrue("Expected full merged trains (>= 5000), got ${payload.trains.size}", payload.trains.size >= 5_000)

    val seedTrains = IndiaRailCatalog.buildSeedTrains(context)
    assertEquals(payload.trains.size, seedTrains.size)
    val compactEntity = seedTrains.firstOrNull { it.trainNumber == "04601" }
    assertTrue("Expected compact dataset train 04601 in seed entities", compactEntity != null)
    val compactHalts = IndiaRailCatalog.decodeHalts(compactEntity!!.haltsJson, 0f)
    assertTrue("Expected decoded halts on 04601", compactHalts.size >= 2)
    assertEquals("1", compactHalts.first().platformNumber)
    assertEquals(0, compactHalts.first().expectedDelayMinutes)
  }

  @Test
  fun openMaybeGzippedStreamHandlesPlainGzippedAndEmptyInputs() {
    val sample = """{"s":[["NDLS","New Delhi"]],"m":["NDLS"],"t":[]}"""
    val plainBytes = sample.toByteArray(Charsets.UTF_8)
    val plainDecoded = IndiaRailCatalog.openMaybeGzippedStream(ByteArrayInputStream(plainBytes))
      .bufferedReader(Charsets.UTF_8)
      .use { it.readText() }
    assertEquals(sample, plainDecoded)

    val gzipOut = ByteArrayOutputStream()
    GZIPOutputStream(gzipOut).use { it.write(plainBytes) }
    val gzipDecoded = IndiaRailCatalog.openMaybeGzippedStream(ByteArrayInputStream(gzipOut.toByteArray()))
      .bufferedReader(Charsets.UTF_8)
      .use { it.readText() }
    assertEquals(sample, gzipDecoded)

    val emptyDecoded = IndiaRailCatalog.openMaybeGzippedStream(ByteArrayInputStream(ByteArray(0)))
      .bufferedReader(Charsets.UTF_8)
      .use { it.readText() }
    assertEquals("", emptyDecoded)
  }

  @Test
  fun railDatabaseOpensVersion7SchemaCleanly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = RailDatabase.create(context)
    try {
      val sqlite = db.openHelper.readableDatabase
      assertEquals(7, sqlite.version)
      sqlite.query("SELECT COUNT(*) FROM trains").use { cursor ->
        assertTrue(cursor.moveToFirst())
        assertTrue(cursor.getInt(0) >= 0)
      }
      sqlite.query("SELECT COUNT(*) FROM train_halts").use { cursor ->
        assertTrue(cursor.moveToFirst())
        assertTrue(cursor.getInt(0) >= 0)
      }
    } finally {
      db.close()
    }
  }

  @Test
  fun mainActivityLaunchesCleanlyViaActivityScenario() {
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        assertTrue("Expected MainActivity not finishing on launch", !activity.isFinishing)
      }
    }
  }
}
