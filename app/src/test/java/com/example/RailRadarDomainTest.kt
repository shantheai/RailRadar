package com.example

import com.example.core.designsystem.IstAtmosphere
import com.example.core.geo.BearingCalc
import com.example.core.geo.Haversine
import com.example.core.geo.TrackInterpolator
import com.example.data.local.IndiaRailCatalog
import com.example.domain.model.CoachClass
import com.example.domain.model.GeoPoint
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
  fun trackInterpolator_advancesAndBuildsArticulatedCoaches() {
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

    val rake = TrackInterpolator.buildArticulatedRake(
      polyline = polyline,
      cumulativeMeters = cum,
      headProgressRatio = 0.6f,
      coachCount = 6,
      aerodynamicNose = true,
    )
    assertEquals(6, rake.size)
    assertTrue(rake.first().isLocomotive)
    assertEquals(6, rake.first().polygonCorners.size)
    assertEquals(5, rake.last().polygonCorners.size)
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
  fun catalog_generatesSeedTrainsAndBerthMaps() {
    val trains = IndiaRailCatalog.buildSeedTrains()
    assertTrue(trains.size >= 14)
    val lhbLayout = IndiaRailCatalog.generateCoachLayout("B1", CoachClass.B1, isLhb = true)
    assertEquals(72, lhbLayout.totalBerths)
    assertEquals(72, lhbLayout.berths.size)
  }
}
