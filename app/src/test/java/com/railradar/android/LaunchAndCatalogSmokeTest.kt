package com.railradar.android

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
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

  @Test
  fun homeScreenInteractiveFunctionsAndSheetsOpenWithoutThrowing() {
    val app = ApplicationProvider.getApplicationContext<RailRadarApp>()
    val store = androidx.lifecycle.ViewModelStore()
    val vm = HomeViewModel(app.container)
    store.put("home_clicks", vm)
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
      composeRule.waitForIdle()
      // Station picker FROM / TO
      composeRule.onNodeWithTag("home_from_station").performClick()
      composeRule.waitForIdle()
      vm.dismissStationPicker()
      composeRule.waitForIdle()
      // Swap, View Trains, Live Train Status
      composeRule.onNodeWithTag("home_swap_stations").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("home_view_trains_button").performClick()
      composeRule.waitForIdle()
      vm.dismissTrainsBetweenSheet()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("home_live_train_submit").performClick()
      composeRule.waitForIdle()
      vm.dismissLiveStatusSheet()
      composeRule.waitForIdle()
      // Quick Services (Seats, Fare, Avg Delay)
      composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasAnyDescendant(hasTestTag("home_qs_seats")))
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("home_qs_seats").performClick()
      composeRule.waitForIdle()
      vm.dismissSeatsSheet()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("home_qs_fare").performClick()
      composeRule.waitForIdle()
      vm.dismissFareSheet()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("home_qs_avg_delay").performClick()
      composeRule.waitForIdle()
      vm.dismissAvgDelaySheet()
      composeRule.waitForIdle()
      // Exceptions sheet
      composeRule.onNode(hasScrollToIndexAction()).performScrollToIndex(3)
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("home_exceptions_view_all").performClick()
      composeRule.waitForIdle()
      vm.dismissExceptionsSheet()
      composeRule.waitForIdle()
      // Menu + Official Services sheet
      composeRule.onNodeWithTag("home_menu_button").performClick()
      composeRule.waitForIdle()
      assertTrue(vm.uiState.value.showMenuSheet)
      composeRule.onNodeWithText("All Official Railway Services & 139").performScrollTo().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithText("Official Indian Railways Links").assertExists()
    } finally {
      store.clear()
    }
  }
}
