package com.railradar.android

import com.railradar.android.data.remote.NtesWire
import com.railradar.android.data.remote.parseNtesLiveStatus
import com.railradar.android.data.remote.parseNtesStationBoard
import com.railradar.android.data.remote.toStationBoardEntry
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic cross-language test vectors for the official NTES (CRIS)
 * wire protocol, generated with an independent Python implementation of
 * the same AES-128-CBC + MD5 scheme. If both languages agree byte-for-byte,
 * the wire format is correct against the real enquiry endpoint.
 */
class NtesWireTest {

  @Test
  fun encodesKnownPayloadsToWireFormat() {
    val expected = listOf(
    "service=TrainRunningMob&subService=TrainExcpInfo&trainNo=12951" to "8753C1058F73A99E1E99465299EBEDED#6430384136355152636A2B7345435539465A72522B37364E7358716157656E6F756C52516F4A61695137754645712F4D4B7135643361686C2B336E5A65774375504C733362544E5A4737514D2B676C574961387230673D3D",
    "service=TrainRunningMob&subService=TrainsAtStationJson&jStation=NDLS&nHr=2&jToStation=" to "9C698DCDC11F58CC2F6DAC29FA3EE48C#6430384136355152636A2B7345435539465A72522B37364E7358716157656E6F756C52516F4A6169513774693741544A4A46636F444162306F3038704B4D38377557626C3634303570343978555044685645654E4E415337335A6F6B6A775A73477437327268764C684F34664D627930755452575541754A797A3562674F4B44",
    "service=TrainRunningMob&subService=ShowFullRunJson&trainNo=12951&startDate=24-Dec-2026" to "844286CEC4250BDA82DED0FF08576DD2#6430384136355152636A2B7345435539465A72522B37364E7358716157656E6F756C52516F4A616951377362446243325A4B4A534B5363426837667A4968785676745944387A446F4933544F4946376C4D726D716839344E6C34796B416852444B4661514631764842563049326664516F5A3274444347584278415737583153",
    )
    expected.forEach { (payload, wire) ->
      assertEquals(wire, NtesWire.encode(payload))
    }
  }

  @Test
  fun decodesResponseWithSignaturePrefix() {
    val payload = "service=TrainRunningMob&subService=ShowFullRunJson&trainNo=12951&startDate=24-Dec-2026"
    val wire = NtesWire.encode(payload)
    assertEquals(payload, NtesWire.decode(wire))
  }

  @Test
  fun decodesBareHexBodyWithoutSignature() {
    val payload = "service=TrainRunningMob&subService=TrainExcpInfo&trainNo=12951"
    val wire = NtesWire.encode(payload)
    val bodyOnly = wire.substringAfter('#')
    assertEquals(payload, NtesWire.decode(bodyOnly))
  }

  @Test
  fun parsesLiveStatusFixture() {
    val fixture = buildJsonObject {
      put("TN", "12951")
      put("TNM", "MUMBAI CENTRAL - NEW DELHI RAJDHANI")
      put("SRC", "MMCT")
      put("SRCN", "MUMBAI CENTRAL")
      put("DSTN", "NDLS")
      put("DSTNN", "NEW DELHI")
      put("CPOS", "Departed from VAPI at 07:42, 12 min late")
      put("LUPDFULL", "Departed from VAPI (2026-12-24 07:42) - 12 min late")
      put("LTIME", "07:45 24-Dec")
      put("LDEL", 12)
      put("LDSRC", 155)
      put("TTLDIST", 1384)
      put("LSTN", "BVI")
      put("LSTNN", "BORIVALI")
      put("NSTN", "ST")
      put("NSTNN", "SURAT")
      put("NPSTN", "ST")
      put("NPSTNN", "SURAT")
      put("LEVNT", "DR")
      put("isArrDSTN", "false")
      putJsonArray("STNS") {
        add(
          buildJsonObject {
            put("Sr", 1); put("SC", "MMCT"); put("SN", "MUMBAI CENTRAL")
            put("DIST", 0); put("PF", "1")
            put("STA", "Source"); put("STD", "17:00")
            put("ETA", ""); put("ETD", "17:00")
            put("DARR", ""); put("DDEP", "On Time")
            put("ISA", "true"); put("ISD", "true")
          },
        )
        add(
          buildJsonObject {
            put("Sr", 2); put("SC", "BVI"); put("SN", "BORIVALI")
            put("DIST", 31); put("PF", "6")
            put("STA", "17:55"); put("STD", "17:57")
            put("ETA", "17:58"); put("ETD", "18:01")
            put("DARR", "00:03"); put("DDEP", "00:04")
            put("ISA", "true"); put("ISD", "true")
          },
        )
        add(
          buildJsonObject {
            put("Sr", 3); put("SC", "ST"); put("SN", "SURAT")
            put("DIST", 253); put("PF", "2")
            put("STA", "20:18"); put("STD", "20:23")
            put("ETA", "20:33"); put("ETD", "20:38")
            put("DARR", ""); put("DDEP", "")
            put("ISA", "false"); put("ISD", "false")
          },
        )
      }
    }

    val status = parseNtesLiveStatus(fixture)
    assertEquals("12951", status.trainNumber)
    assertEquals("MUMBAI CENTRAL - NEW DELHI RAJDHANI", status.trainName)
    assertEquals("MMCT", status.originCode)
    assertEquals("NDLS", status.destinationCode)
    assertEquals("Departed from VAPI at 07:42, 12 min late", status.positionSentence)
    assertEquals(12, status.delayMinutes)
    assertEquals(155, status.distanceCoveredKm)
    assertEquals(1384, status.totalDistanceKm)
    assertEquals(3, status.stops.size)
    assertTrue(status.hasStarted)
    assertNull(status.stops[0].scheduledArrivalTime)
    assertEquals(0, status.stops[0].departureDelayMinutes)
    assertEquals(3, status.stops[1].arrivalDelayMinutes)
    assertTrue(status.stops[1].hasDeparted)
    assertTrue(status.stops[2].hasArrived.not())
    assertEquals(1, status.currentStopIndex)
    assertNotNull(status.progressRatio)
    assertEquals("ST", status.nextStopCode)
  }

  @Test
  fun parsesStationBoardFixture() {
    val fixture = buildJsonObject {
      put("Station", "NDLS")
      put("StationName", "NEW DELHI")
      put("NextHr", 2)
      putJsonArray("TrainsAtStation") {
        add(
          buildJsonObject {
            put("TrainNumber", "12951")
            put("TrainName", "MUMBAI CENTRAL - NEW DELHI RAJDHANI")
            put("TrainTypeDesc", "RAJ")
            put("Source", "MMCT"); put("SourceName", "MUMBAI CENTRAL")
            put("Destination", "NDLS"); put("DestinationName", "NEW DELHI")
            put("Platform", "3")
            put("STA", "05:10"); put("STD", "Destination")
            put("ETA", "05:15"); put("ETD", "")
            put("DelayArr", "00:12"); put("DelayDep", "")
            put("ArrFlag", "1"); put("DepFlag", "0")
            put("Cancel", "0"); put("Diverted", "0")
            put("departureCoachPosition", "ENG-LPR-B1-B2-B3")
            put("departureCoachClass", "ENG-LPR-3A-3A-3A")
          },
        )
      }
    }

    val board = parseNtesStationBoard(fixture)
    assertEquals("NDLS", board.stationCode)
    assertEquals("NEW DELHI", board.stationName)
    assertEquals(2, board.windowHours)
    assertEquals(1, board.rows.size)
    val row = board.rows[0]
    assertEquals("12951", row.trainNumber)
    assertEquals(3, row.coachCount)
    assertEquals(12, row.arrivalDelayMinutes)
    assertNull(row.departureDelayMinutes)
    assertTrue(row.hasArrived)
    assertTrue(!row.isCancelled)

    val entry = row.toStationBoardEntry(isArrivalBoard = true)
    assertEquals("05:10", entry.scheduledTimeLabel)
    assertEquals("Official NTES", entry.timeBasisLabel)
    assertEquals(12, entry.delayMinutes)
    assertEquals("3", entry.platformNumber)
  }
}
