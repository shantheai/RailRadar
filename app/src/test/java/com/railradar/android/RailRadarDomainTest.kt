package com.railradar.android

import com.railradar.android.core.designsystem.IstAtmosphere
import com.railradar.android.core.geo.BearingCalc
import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.geo.TrackInterpolator
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.domain.model.CoachClass
import com.railradar.android.domain.model.GeoPoint
import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.StationHalt
import com.railradar.android.feature.traindetail.computeMidnightCrossings
import com.railradar.android.feature.traindetail.computeSegmentSpeedProfile
import com.railradar.android.feature.traindetail.computeTwinRunEncounters
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RailRadarDomainTest {

  @Test
  fun haversine_ndlsToAgc_isReasonable() {
    val meters = Haversine.distanceMeters(28.6429, 77.2191, 27.1578, 77.9901)
    val km = meters / 1000.0
    assertTrue("Expected ~180km, got $km", km in 160.0..210.0)
  }

  @Test
  fun trackInterpolator_advancesClampsAtDestinationAndProjects() {
    val polyline = listOf(
      GeoPoint(18.9398, 72.8355),
      GeoPoint(18.7557, 73.4091),
      GeoPoint(18.5289, 73.8745),
    )
    val cum = Haversine.cumulativeDistances(polyline)
    val nextProgress = TrackInterpolator.advanceProgress(
      currentProgressRatio = 0.35f,
      speedKmh = 120,
      totalRouteMeters = cum.last(),
      elapsedMillis = 16L,
    )
    assertTrue(nextProgress > 0.35f)

    // B-12: Reaching destination clamps at 1.0 instead of teleporting to 0.0
    val arrived = TrackInterpolator.advanceProgress(
      currentProgressRatio = 0.9999f,
      speedKmh = 160,
      totalRouteMeters = cum.last(),
      elapsedMillis = 60_000L,
    )
    assertEquals(1.0f, arrived, 0.0001f)

    // Projecting near intermediate waypoint returns valid progress ratio
    val proj = TrackInterpolator.projectPointOntoPolyline(polyline, cum, 18.7557, 73.4091)
    assertTrue(proj.distanceToTrackMeters < 50.0)
    assertTrue(proj.progressRatio in 0.45f..0.65f)
  }

  @Test
  fun bearingCalc_normalizesAndInterpolatesShortestArc() {
    assertEquals(350f, BearingCalc.normalizeDegrees(-10f), 0.01f)
    val mid = BearingCalc.interpolateAngle(350f, 10f, 0.5f)
    assertEquals(0f, mid, 0.5f)
  }

  @Test
  fun istAtmosphere_detectsDayAndNightCorrectly() {
    val ist = ZoneId.of("Asia/Kolkata")
    val noon = ZonedDateTime.of(2026, 6, 15, 12, 0, 0, 0, ist)
    val midnight = ZonedDateTime.of(2026, 6, 15, 22, 30, 0, 0, ist)
    assertFalse(IstAtmosphere.isNightInIst(noon))
    assertTrue(IstAtmosphere.isNightInIst(midnight))
  }

  @Test
  fun catalog_generatesAuthenticRoutesAndCoachLayouts() {
    val trains = IndiaRailCatalog.buildSeedTrains()
    val hwhRaj = trains.first { it.trainNumber == "12302" }
    val hwhHalts = IndiaRailCatalog.decodeHalts(hwhRaj.haltsJson, 0f).map { it.stationCode }
    assertTrue("12302 must route via GAYA & DHN", hwhHalts.contains("GAYA") && hwhHalts.contains("DHN"))
    assertFalse("12302 should not list PNBE", hwhHalts.contains("PNBE"))

    val shatabdi = trains.first { it.trainNumber == "12002" }
    assertEquals("NDLS", shatabdi.originCode)
    assertEquals("RKMP", shatabdi.destinationCode)

    val lhbLayout = IndiaRailCatalog.generateCoachLayout("B1", CoachClass.B1, isLhb = true)
    assertEquals(72, lhbLayout.totalBerths)
    assertEquals(72, lhbLayout.berths.size)

    // Executive Chair Car (EC) must use 2+2 seating (only Window & Aisle, never Middle)
    val ecLayout = IndiaRailCatalog.generateCoachLayout("E1", CoachClass.EC, isLhb = true)
    assertEquals(56, ecLayout.totalBerths)
    assertTrue(ecLayout.berths.none { it.berthType == "Middle" })
    assertEquals("Window", ecLayout.berths[0].berthType)
    assertEquals("Aisle", ecLayout.berths[1].berthType)
    assertEquals("Aisle", ecLayout.berths[2].berthType)
    assertEquals("Window", ecLayout.berths[3].berthType)
  }

  @Test
  fun trainDetailAnalytics_computesSpeedProfileMidnightsAndTwins() {
    val halts = listOf(
      StationHalt("NDLS", "New Delhi", "--", "22:00", 0, "1", 0, 0, 28.64, 77.22, true),
      StationHalt("AGC", "Agra Cantt", "00:30", "00:35", 0, "1", 200, 1, 27.15, 77.99, false),
      StationHalt("ET", "Itarsi Jn", "08:35", "08:45", 0, "3", 800, 1, 22.61, 77.76, false),
      StationHalt("SBC", "KSR Bengaluru", "06:45", "--", 0, "1", 2200, 2, 12.97, 77.57, false),
    )

    val speeds = computeSegmentSpeedProfile(halts, maxSpeedCapKmh = 130)
    assertEquals(3, speeds.size)
    assertEquals("NDLS", speeds[0].fromCode)
    assertEquals("AGC", speeds[0].toCode)
    assertEquals(80, speeds[0].speedKmh) // 200 km / 2.5h = 80 km/h
    assertEquals(75, speeds[1].speedKmh) // 600 km / 8.0h = 75 km/h

    val midnights = computeMidnightCrossings(halts)
    assertEquals(2, midnights.size)
    assertEquals(2, midnights[0].dayNumber)
    assertEquals("AGC", midnights[0].afterStationCode)
    assertEquals(3, midnights[1].dayNumber)
    assertEquals("SBC", midnights[1].afterStationCode)

    fun dummyTrain(no: String, orig: String, dest: String) = LiveTrainTelemetry(
      trainNumber = no,
      trainName = "Train $no",
      rakeType = RakeType.RAJDHANI_LHB,
      latitude = 20.0,
      longitude = 77.0,
      bearingDegrees = 180f,
      speedKmh = 100,
      delayMinutes = 0,
      nextStationCode = dest,
      nextStationEtaMillis = 0L,
      platformNumber = "1",
      routeProgressRatio = 0.5f,
      lastUpdatedMillis = 0L,
      originCode = orig,
      destinationCode = dest,
    )

    val self = dummyTrain("22691", "SBC", "NZM")
    val twin = dummyTrain("22692", "NZM", "SBC")
    val unrelated = dummyTrain("22690", "MAS", "CBE")
    val matches = computeTwinRunEncounters(self, listOf(self, twin, unrelated))
    assertEquals(listOf("22692"), matches.map { it.trainNumber })
  }
}
