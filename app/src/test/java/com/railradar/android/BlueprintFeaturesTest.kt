package com.railradar.android

import com.railradar.android.core.geo.StationAliases
import com.railradar.android.core.pnr.PnrTextParser
import com.railradar.android.domain.model.BerthSlot
import com.railradar.android.domain.model.CoachClass
import com.railradar.android.domain.model.NtesBetweenRow
import com.railradar.android.feature.home.BetweenSortMode
import com.railradar.android.feature.home.FareClass
import com.railradar.android.feature.home.FareQuota
import com.railradar.android.feature.home.FareTrainCategory
import com.railradar.android.feature.home.HomeBetweenResult
import com.railradar.android.feature.home.computeEstimatedIrFare
import com.railradar.android.feature.home.extractVoiceSearchQuery
import com.railradar.android.feature.home.parseClockMinutes
import com.railradar.android.feature.home.parseDurationMinutes
import com.railradar.android.feature.home.sortBetweenResults
import com.railradar.android.feature.traindetail.buildMySeatGuide
import com.railradar.android.feature.traindetail.mealWindowForTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlueprintFeaturesTest {

  @Test
  fun `pnr parser extracts labeled and standalone PNRs and ignores phone numbers`() {
    assertEquals("1234567890", PnrTextParser.extractPnr("1234567890"))
    assertEquals(
      "2468135790",
      PnrTextParser.extractPnr("IRCTC PNR:2468135790 TRN:12951 DOJ:28-12-2026 SL B3 42"),
    )
    assertNull(PnrTextParser.extractPnr("Call +91 9876543210 for cab"))
    assertNull(PnrTextParser.extractPnr("Tel:9876543210"))
    assertNull(PnrTextParser.extractPnr("no digits here"))
    assertEquals("2468135790", PnrTextParser.extractPnr("Call 9999999999, PNR 2468135790"))
  }

  @Test
  fun `pnr masking hides middle digits per DPDP guidelines`() {
    assertEquals("12****7890", PnrTextParser.maskPnr("1234567890"))
    assertEquals("24****5790", PnrTextParser.maskPnr("2468-135-790"))
    assertEquals("****", PnrTextParser.maskPnr("1234"))
  }

  @Test
  fun `parseTicketText extracts full IRCTC SMS fields`() {
    val sms = "PNR:4512367890 TRN:12951 DOJ:15-01-2027 3A MMCT-NDLS B4 27 CNF"
    val parsed = PnrTextParser.parseTicketText(sms)
    assertNotNull(parsed)
    parsed!!
    assertEquals("4512367890", parsed.pnrNumber)
    assertEquals("12951", parsed.trainNumber)
    assertEquals("15-01-2027", parsed.journeyDateLabel)
    assertEquals("3A", parsed.boardingClass)
    assertEquals("MMCT", parsed.fromCode)
    assertEquals("NDLS", parsed.toCode)
    assertEquals("B4", parsed.coachCode)
    assertEquals(27, parsed.berthNumber)
    assertEquals("CNF", parsed.currentStatus)
  }

  @Test
  fun `station aliases resolve colloquial and legacy city names`() {
    assertTrue("DLI" in StationAliases.expandAliasCodes("Purani Dilli"))
    assertTrue("CSMT" in StationAliases.expandAliasCodes("Bombay"))
    assertTrue("MMCT" in StationAliases.expandAliasCodes("Bombay"))
    assertTrue("SBC" in StationAliases.expandAliasCodes("Bangalore"))
    assertTrue("SMVB" in StationAliases.expandAliasCodes("Bangalore"))
    assertTrue("BSB" in StationAliases.expandAliasCodes("Benaras"))
    assertTrue("DDU" in StationAliases.expandAliasCodes("Mughalsarai"))
    assertTrue("PRYJ" in StationAliases.expandAliasCodes("Allahabad"))
    assertTrue(StationAliases.expandAliasCodes("nd").isEmpty())
  }

  @Test
  fun `fuzzy match tolerates common Indian station typos`() {
    assertTrue("SBC" in StationAliases.expandFuzzyAliasCodes("banglore"))
    assertTrue("SMVB" in StationAliases.expandFuzzyAliasCodes("banglore"))
    assertTrue(StationAliases.isFuzzyMatch("bengluru", "Bengaluru City Junction"))
    assertTrue(StationAliases.isFuzzyMatch("howra", "Howrah Junction"))
    assertTrue(StationAliases.isFuzzyMatch("lucknw", "Lucknow Charbagh"))
    assertFalse(StationAliases.isFuzzyMatch("xyzq", "New Delhi"))
    assertFalse(StationAliases.isFuzzyMatch("abc", "Ahmedabad"))
    assertTrue(StationAliases.expandFuzzyAliasCodes("xyzq").isEmpty())
  }

  @Test
  fun `tatkal fare caps match Indian Railways per-class ceilings and 1A is zero`() {
    val s2 = computeEstimatedIrFare(1500, FareTrainCategory.SUPERFAST, FareClass.SECOND_S, FareQuota.TATKAL)
    assertTrue("2S Tatkal should be in 10..15, got ${s2.tatkalExtra}", s2.tatkalExtra in 10..15)

    val slShort = computeEstimatedIrFare(100, FareTrainCategory.MAIL_EXPRESS, FareClass.SL, FareQuota.TATKAL)
    val slLong = computeEstimatedIrFare(2000, FareTrainCategory.MAIL_EXPRESS, FareClass.SL, FareQuota.TATKAL)
    assertTrue("SL Tatkal short should clamp to 100..200, got ${slShort.tatkalExtra}", slShort.tatkalExtra in 100..200)
    assertEquals(200, slLong.tatkalExtra)

    val ac3Long = computeEstimatedIrFare(2500, FareTrainCategory.SUPERFAST, FareClass.AC_3A, FareQuota.TATKAL)
    val ac3eShort = computeEstimatedIrFare(100, FareTrainCategory.MAIL_EXPRESS, FareClass.AC_3E, FareQuota.TATKAL)
    val ccLong = computeEstimatedIrFare(2000, FareTrainCategory.VANDE_BHARAT, FareClass.CC, FareQuota.TATKAL)
    assertEquals(400, ac3Long.tatkalExtra)
    assertEquals(300, ac3eShort.tatkalExtra)
    assertEquals(400, ccLong.tatkalExtra)

    val ac2Short = computeEstimatedIrFare(100, FareTrainCategory.MAIL_EXPRESS, FareClass.AC_2A, FareQuota.TATKAL)
    val ac2Long = computeEstimatedIrFare(2500, FareTrainCategory.SUPERFAST, FareClass.AC_2A, FareQuota.TATKAL)
    val ecLong = computeEstimatedIrFare(2000, FareTrainCategory.VANDE_BHARAT, FareClass.EC, FareQuota.TATKAL)
    assertEquals(400, ac2Short.tatkalExtra)
    assertEquals(500, ac2Long.tatkalExtra)
    assertEquals(500, ecLong.tatkalExtra)

    val ac1 = computeEstimatedIrFare(1400, FareTrainCategory.RAJDHANI_SHATABDI, FareClass.AC_1A, FareQuota.TATKAL)
    assertEquals("1A Tatkal must be 0", 0, ac1.tatkalExtra)
  }

  @Test
  fun `smart sort and voice normalizer parse durations and spoken train numbers`() {
    assertEquals(1040, parseDurationMinutes("17h 20m"))
    assertEquals(1685, parseDurationMinutes("1d 4h 5m"))
    assertEquals(45, parseDurationMinutes("45m"))
    assertEquals(390, parseClockMinutes("06:30"))
    assertEquals(Int.MAX_VALUE, parseClockMinutes("25:99"))

    val slowEarly = HomeBetweenResult(
      NtesBetweenRow("12304", "Poorva", "SF", "NDLS", "New Delhi", "HWH", "Howrah", "05:30", "04:00", "22h 30m", "Daily"),
    )
    val fastLate = HomeBetweenResult(
      NtesBetweenRow("12302", "Rajdhani", "RAJ", "NDLS", "New Delhi", "HWH", "Howrah", "16:50", "09:55", "17h 05m", "Daily"),
    )
    val rows = listOf(slowEarly, fastLate)
    assertEquals("12302", sortBetweenResults(rows, BetweenSortMode.FASTEST).first().row.trainNumber)
    assertEquals("12304", sortBetweenResults(rows, BetweenSortMode.EARLIEST).first().row.trainNumber)
    assertEquals("12304", sortBetweenResults(rows, BetweenSortMode.DEFAULT).first().row.trainNumber)

    assertEquals("12951", extractVoiceSearchQuery("12 95 1"))
    assertEquals("12951", extractVoiceSearchQuery("12951"))
    assertEquals("Rajdhani Express", extractVoiceSearchQuery("Rajdhani Express"))
  }

  @Test
  fun `my seat guide and meal window helpers compute accurate hints`() {
    val nearDoorSl = buildMySeatGuide(BerthSlot(number = 7, deck = "Side", berthType = "SL", bayIndex = 1), 72, CoachClass.B1)
    assertEquals("Side Lower Berth", nearDoorSl.berthFullName)
    assertTrue(nearDoorSl.positionLabel.contains("window", ignoreCase = true))
    assertTrue(nearDoorSl.doorProximity.contains("door", ignoreCase = true))

    val midCoachLb = buildMySeatGuide(BerthSlot(number = 33, deck = "Main", berthType = "LB", bayIndex = 5), 72, CoachClass.SL)
    assertEquals("Lower Berth", midCoachLb.berthFullName)
    assertTrue(midCoachLb.doorProximity.contains("Mid-coach", ignoreCase = true))

    assertEquals("Breakfast", mealWindowForTime("07:30"))
    assertEquals("Lunch", mealWindowForTime("13:15"))
    assertEquals("Dinner", mealWindowForTime("20:00"))
    assertNull(mealWindowForTime("10:45"))
    assertNull(mealWindowForTime("23:30"))
    assertNull(mealWindowForTime("--"))
  }

  @Test
  fun `official pnr webview allowlist enforces https indianrail domain`() {
    assertTrue(
      com.railradar.android.feature.explore.isAllowedOfficialPnrUrl(
        "https://www.indianrail.gov.in/enquiry/PNR/PnrEnquiry.html",
      ),
    )
    assertTrue(
      com.railradar.android.feature.explore.isAllowedOfficialPnrUrl(
        "https://indianrail.gov.in/enquiry/PNR/PnrEnquiry.html",
      ),
    )
    assertFalse(
      com.railradar.android.feature.explore.isAllowedOfficialPnrUrl(
        "http://www.indianrail.gov.in/enquiry/PNR/PnrEnquiry.html",
      ),
    )
    assertFalse(
      com.railradar.android.feature.explore.isAllowedOfficialPnrUrl(
        "https://indianrail.gov.in.evil.example/pnr",
      ),
    )
    assertFalse(
      com.railradar.android.feature.explore.isAllowedOfficialPnrUrl(
        "https://indianrail.gov.in@evil.example/pnr",
      ),
    )
    assertFalse(com.railradar.android.feature.explore.isAllowedOfficialPnrUrl("javascript:alert(1)"))
  }

  @Test
  fun `official pnr autofill script only accepts 10 digits and never touches captcha`() {
    assertNull(com.railradar.android.feature.explore.buildPnrAutofillScript("12345"))
    val script = com.railradar.android.feature.explore.buildPnrAutofillScript("4512367890")
    assertNotNull(script)
    assertTrue(script!!.contains("4512367890"))
    assertFalse(script.lowercase().contains("captcha"))
    assertFalse(script.lowercase().contains(".submit("))
  }

  @Test
  fun `official pnr result extractor isolates queried block and ignores legends`() {
    val preSubmit = "Enter PNR No. LEGENDS CNF Confirmed RAC Reservation Against Cancellation"
    assertNull(com.railradar.android.feature.explore.extractOfficialPnrResultText(preSubmit, "4512367890"))

    val loadedPage = """
      Enter PNR No.
      You Queried For : PNR Number: 4512367890
      12951 MUMBAI RAJDHANI 28-12-2026 MMCT NDLS 3A
      Passenger 1  RLWL/12  CNF/B4/27
      Chart Prepared
      LEGENDS
      RAC Reservation Against Cancellation
    """.trimIndent()
    val extracted = com.railradar.android.feature.explore.extractOfficialPnrResultText(loadedPage, "4512367890")
    assertNotNull(extracted)
    assertTrue(extracted!!.contains("4512367890"))
    assertFalse(extracted.contains("Reservation Against Cancellation"))
    val parsed = PnrTextParser.parseTicketText(extracted)
    assertNotNull(parsed)
    assertEquals("4512367890", parsed!!.pnrNumber)
    assertEquals("12951", parsed.trainNumber)
    assertEquals("B4", parsed.coachCode)
    assertEquals(27, parsed.berthNumber)
  }
}
