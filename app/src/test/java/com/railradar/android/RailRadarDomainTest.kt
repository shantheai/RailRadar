package com.railradar.android

import com.railradar.android.core.designsystem.IstAtmosphere
import com.railradar.android.core.geo.BearingCalc
import com.railradar.android.core.geo.Haversine
import com.railradar.android.core.geo.TrackInterpolator
import com.railradar.android.data.local.IndiaRailCatalog
import com.railradar.android.domain.model.CoachClass
import com.railradar.android.domain.model.GeoPoint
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
  fun trackInterpolator_buildsRealProportionCoachesAndSkipsPreStartPileUp() {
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

    // Mid-run builds full rake with 4-layer geometries and real dimensions
    val rake = TrackInterpolator.buildArticulatedRake(
      polyline = polyline,
      cumulativeMeters = cum,
      headProgressRatio = 0.6f,
      coachCount = 6,
      readabilityScale = 1.0,
      aerodynamicNose = true,
    )
    assertEquals(6, rake.size)
    assertTrue(rake.first().isLocomotive)
    assertEquals(6, rake.first().bodyCorners.size)
    assertEquals(5, rake.last().bodyCorners.size)
    assertEquals(5, rake.first().roofAcCorners.size)

    // At route start (0.0001), trailing coaches with coachRatio < 0f are skipped instead of stacking
    val startRake = TrackInterpolator.buildArticulatedRake(
      polyline = polyline,
      cumulativeMeters = cum,
      headProgressRatio = 0.0f,
      coachCount = 6,
    )
    assertEquals(1, startRake.size)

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
}
