package com.example.data.local

import com.example.domain.model.BerthSlot
import com.example.domain.model.CoachClass
import com.example.domain.model.CoachLayout
import com.example.domain.model.CoachPosition
import com.example.domain.model.ElectrificationType
import com.example.domain.model.GeoPoint
import com.example.domain.model.RailwayLandmark
import com.example.domain.model.RakeType
import com.example.domain.model.StationHalt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SerializedHalt(
  val stationCode: String,
  val stationName: String,
  val scheduledArrival: String,
  val scheduledDeparture: String,
  val expectedDelayMinutes: Int,
  val platformNumber: String,
  val distanceKm: Int,
  val dayOffset: Int,
  val latitude: Double,
  val longitude: Double,
)

@Serializable
data class SerializedCoach(
  val positionIndex: Int,
  val coachCode: String,
  val coachClass: String,
  val berthCount: Int,
  val occupancyLabel: String,
)

object IndiaRailCatalog {

  val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  val stations: List<StationEntity> = listOf(
    StationEntity("NDLS", "New Delhi", "NR", "Delhi", 28.6429, 77.2191, 16, 216, true),
    StationEntity("CSMT", "Chhatrapati Shivaji Maharaj Terminus", "CR", "Maharashtra", 18.9398, 72.8355, 18, 14, true),
    StationEntity("HWH", "Howrah Junction", "ER", "West Bengal", 22.5839, 88.3426, 23, 12, true),
    StationEntity("SBC", "KSR Bengaluru City", "SWR", "Karnataka", 12.9781, 77.5696, 10, 920, true),
    StationEntity("MAS", "MGR Chennai Central", "SR", "Tamil Nadu", 13.0827, 80.2750, 12, 6, true),
    StationEntity("MMCT", "Mumbai Central", "WR", "Maharashtra", 18.9712, 72.8195, 9, 11, true),
    StationEntity("PUNE", "Pune Junction", "CR", "Maharashtra", 18.5289, 73.8745, 6, 560, true),
    StationEntity("ADI", "Ahmedabad Junction", "WR", "Gujarat", 23.0265, 72.6008, 12, 53, true),
    StationEntity("BRC", "Vadodara Junction", "WR", "Gujarat", 22.3106, 73.1812, 7, 39, true),
    StationEntity("ST", "Surat", "WR", "Gujarat", 21.2051, 72.8407, 4, 13, false),
    StationEntity("KOTA", "Kota Junction", "WCR", "Rajasthan", 25.2233, 75.8811, 6, 271, false),
    StationEntity("AGC", "Agra Cantt", "NCR", "Uttar Pradesh", 27.1578, 77.9901, 6, 169, false),
    StationEntity("JHS", "Virangana Lakshmibai Jhansi", "NCR", "Uttar Pradesh", 25.4448, 78.5540, 8, 285, true),
    StationEntity("BPL", "Bhopal Junction", "WCR", "Madhya Pradesh", 23.2683, 77.4126, 6, 523, true),
    StationEntity("NGP", "Nagpur Junction", "CR", "Maharashtra", 21.1520, 79.0888, 8, 310, true),
    StationEntity("SC", "Secunderabad Junction", "SCR", "Telangana", 17.4344, 78.5013, 10, 542, true),
    StationEntity("BZA", "Vijayawada Junction", "SCR", "Andhra Pradesh", 16.5186, 80.6199, 10, 21, true),
    StationEntity("VSKP", "Visakhapatnam Junction", "ECoR", "Andhra Pradesh", 17.7219, 83.2895, 8, 45, true),
    StationEntity("BBS", "Bhubaneswar", "ECoR", "Odisha", 20.2669, 85.8436, 6, 45, false),
    StationEntity("CNB", "Kanpur Central", "NCR", "Uttar Pradesh", 26.4539, 80.3510, 10, 126, true),
    StationEntity("PRYJ", "Prayagraj Junction", "NCR", "Uttar Pradesh", 25.4455, 81.8300, 10, 98, true),
    StationEntity("BSB", "Varanasi Junction", "NR", "Uttar Pradesh", 25.3268, 82.9866, 9, 81, true),
    StationEntity("DDU", "Pt. DD Upadhyaya Junction", "ECR", "Uttar Pradesh", 25.2784, 83.1200, 8, 84, true),
    StationEntity("PNBE", "Patna Junction", "ECR", "Bihar", 25.6031, 85.1376, 10, 53, true),
    StationEntity("MAO", "Madgaon Junction", "KR", "Goa", 15.2683, 73.9690, 4, 10, false),
    StationEntity("RN", "Ratnagiri", "KR", "Maharashtra", 16.9939, 73.3460, 3, 110, false),
    StationEntity("QLM", "Kulem (Dudhsagar Approach)", "SWR", "Goa", 15.3292, 74.2464, 2, 165, false),
    StationEntity("UBL", "SSS Hubballi Junction", "SWR", "Karnataka", 15.3448, 75.1436, 8, 624, true),
    StationEntity("DWR", "Dharwad", "SWR", "Karnataka", 15.4480, 74.9964, 3, 750, false),
    StationEntity("MTP", "Mettupalayam", "SR", "Tamil Nadu", 11.2995, 76.9378, 2, 326, false),
    StationEntity("UAM", "Udagamandalam (Ooty)", "SR", "Tamil Nadu", 11.4046, 76.6974, 2, 2240, false),
    StationEntity("KLK", "Kalka", "NR", "Haryana", 30.8371, 76.9333, 4, 656, false),
    StationEntity("SML", "Shimla", "NR", "Himachal Pradesh", 31.1045, 77.1592, 2, 2075, false),
    StationEntity("SVDK", "SMVD Katra", "NR", "Jammu & Kashmir", 32.9841, 74.9378, 3, 875, false),
    StationEntity("RMM", "Rameswaram", "SR", "Tamil Nadu", 9.2881, 79.3130, 4, 6, false),
    StationEntity("NJP", "New Jalpaiguri", "NFR", "West Bengal", 26.6836, 88.4437, 8, 99, true),
    StationEntity("DJ", "Darjeeling", "NFR", "West Bengal", 27.0439, 88.2636, 1, 2076, false),
  )

  private val stationLookup = stations.associateBy { it.code }

  val landmarks: List<RailwayLandmark> = listOf(
    RailwayLandmark(
      id = "chenab_bridge",
      name = "Chenab Rail Arch Bridge",
      region = "Reasi, Jammu & Kashmir",
      corridorName = "USBRL Kashmir Valley Corridor",
      latitude = 33.1514,
      longitude = 74.8830,
      elevationMeters = 359,
      engineeringFact = "World's highest railway steel arch bridge standing 359m above the Chenab river gorge.",
      scenicBearing = 32f,
    ),
    RailwayLandmark(
      id = "dudhsagar_viaduct",
      name = "Dudhsagar Falls Viaduct",
      region = "Braganza Ghat, Goa",
      corridorName = "Kulem–Castle Rock Ghat Section",
      latitude = 15.3144,
      longitude = 74.3143,
      elevationMeters = 310,
      engineeringFact = "Four-tiered waterfall cascade framed beneath a curved masonry viaduct on a 1-in-37 ghat climb.",
      scenicBearing = 115f,
    ),
    RailwayLandmark(
      id = "pamban_bridge",
      name = "New Pamban Sea Bridge",
      region = "Mandapam–Rameswaram, Tamil Nadu",
      corridorName = "Palk Strait Marine Span",
      latitude = 9.2827,
      longitude = 79.1886,
      elevationMeters = 12,
      engineeringFact = "2.07 km marine viaduct with a 72.5m vertical-lift navigation span across the Palk Strait.",
      scenicBearing = 88f,
    ),
    RailwayLandmark(
      id = "konkan_panval",
      name = "Panvalnadi Viaduct (Konkan)",
      region = "Ratnagiri, Maharashtra",
      corridorName = "Konkan Coastal Corridor",
      latitude = 17.0185,
      longitude = 73.3842,
      elevationMeters = 64,
      engineeringFact = "64m-tall incremental-launched concrete viaduct crossing the Panval river valley.",
      scenicBearing = 165f,
    ),
    RailwayLandmark(
      id = "nilgiri_rack",
      name = "Nilgiri Rack & Pinion Climb",
      region = "Coonoor–Ooty, Tamil Nadu",
      corridorName = "Nilgiri Mountain Railway",
      latitude = 11.3522,
      longitude = 76.7945,
      elevationMeters = 1850,
      engineeringFact = "UNESCO heritage metre-gauge Abt rack railway climbing steep 1-in-12.5 Western Ghats grades.",
      scenicBearing = 305f,
    ),
    RailwayLandmark(
      id = "batasia_loop",
      name = "Batasia Spiral Loop",
      region = "Darjeeling, West Bengal",
      corridorName = "Darjeeling Himalayan Railway",
      latitude = 27.0169,
      longitude = 88.2449,
      elevationMeters = 2010,
      engineeringFact = "Iconic 360-degree narrow-gauge spiral loop overlooking Kangchenjunga.",
      scenicBearing = 15f,
    ),
  )

  fun buildSeedTrains(): List<TrainEntity> = listOf(
    createTrain(
      number = "22436",
      name = "New Delhi - Varanasi Vande Bharat",
      rakeType = RakeType.VANDE_BHARAT,
      corridorId = "ndls_bsb",
      corridorName = "Gangetic High-Speed Trunk",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 96,
      maxSpeed = 160,
      distanceKm = 759,
      initialRatio = 0.42f,
      delayMin = 0,
      codes = listOf("NDLS", "CNB", "PRYJ", "BSB"),
      depTimes = listOf("06:00", "10:08", "12:08", "14:00"),
      waypoints = listOf(
        GeoPoint(28.6429, 77.2191),
        GeoPoint(27.8974, 78.0880),
        GeoPoint(26.7800, 79.0200),
        GeoPoint(26.4539, 80.3510),
        GeoPoint(25.9200, 80.8000),
        GeoPoint(25.4455, 81.8300),
        GeoPoint(25.3268, 82.9866),
      ),
    ),
    createTrain(
      number = "12952",
      name = "Mumbai Tejas Rajdhani Express",
      rakeType = RakeType.RAJDHANI_LHB,
      corridorId = "ndls_mmct",
      corridorName = "Western Trunk Golden Quadrilateral",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 91,
      maxSpeed = 130,
      distanceKm = 1386,
      initialRatio = 0.58f,
      delayMin = 4,
      codes = listOf("NDLS", "KOTA", "BRC", "ST", "MMCT"),
      depTimes = listOf("16:55", "21:30", "03:40", "05:13", "08:35"),
      waypoints = listOf(
        GeoPoint(28.6429, 77.2191),
        GeoPoint(27.4924, 77.6737),
        GeoPoint(26.0180, 76.3500),
        GeoPoint(25.2233, 75.8811),
        GeoPoint(23.3315, 75.0367),
        GeoPoint(22.3106, 73.1812),
        GeoPoint(21.2051, 72.8407),
        GeoPoint(19.9500, 72.8100),
        GeoPoint(18.9712, 72.8195),
      ),
    ),
    createTrain(
      number = "12302",
      name = "Howrah Rajdhani Express",
      rakeType = RakeType.RAJDHANI_LHB,
      corridorId = "ndls_hwh",
      corridorName = "Grand Chord Electrified Spine",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 86,
      maxSpeed = 130,
      distanceKm = 1451,
      initialRatio = 0.68f,
      delayMin = 12,
      codes = listOf("NDLS", "CNB", "PRYJ", "DDU", "PNBE", "HWH"),
      depTimes = listOf("16:50", "21:37", "23:43", "01:48", "04:15", "09:55"),
      waypoints = listOf(
        GeoPoint(28.6429, 77.2191),
        GeoPoint(26.4539, 80.3510),
        GeoPoint(25.4455, 81.8300),
        GeoPoint(25.2784, 83.1200),
        GeoPoint(24.7914, 84.9994),
        GeoPoint(23.8000, 86.4300),
        GeoPoint(23.2324, 87.8615),
        GeoPoint(22.5839, 88.3426),
      ),
    ),
    createTrain(
      number = "12002",
      name = "Rani Kamalapati - New Delhi Shatabdi",
      rakeType = RakeType.SHATABDI_LHB,
      corridorId = "ndls_bpl",
      corridorName = "Central India High-Speed Corridor",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 89,
      maxSpeed = 150,
      distanceKm = 708,
      initialRatio = 0.34f,
      delayMin = 2,
      codes = listOf("NDLS", "AGC", "JHS", "BPL"),
      depTimes = listOf("06:00", "07:55", "10:40", "14:25"),
      waypoints = listOf(
        GeoPoint(28.6429, 77.2191),
        GeoPoint(27.1578, 77.9901),
        GeoPoint(26.2183, 78.1828),
        GeoPoint(25.4448, 78.5540),
        GeoPoint(24.2000, 78.1500),
        GeoPoint(23.2683, 77.4126),
      ),
    ),
    createTrain(
      number = "22229",
      name = "CSMT - Madgaon Vande Bharat",
      rakeType = RakeType.VANDE_BHARAT,
      corridorId = "konkan_csmt_mao",
      corridorName = "Konkan Scenic Coastal Ghats",
      electrification = ElectrificationType.KONKAN_ELECTRIFIED,
      avgSpeed = 76,
      maxSpeed = 130,
      distanceKm = 586,
      initialRatio = 0.51f,
      delayMin = 0,
      codes = listOf("CSMT", "RN", "MAO"),
      depTimes = listOf("05:25", "10:20", "13:10"),
      waypoints = listOf(
        GeoPoint(18.9398, 72.8355),
        GeoPoint(18.9900, 73.1100),
        GeoPoint(18.2500, 73.3200),
        GeoPoint(17.5200, 73.5100),
        GeoPoint(16.9939, 73.3460),
        GeoPoint(16.1200, 73.6800),
        GeoPoint(15.2683, 73.9690),
      ),
    ),
    createTrain(
      number = "12124",
      name = "Deccan Queen Superfast",
      rakeType = RakeType.EXPRESS_LHB,
      corridorId = "pune_csmt",
      corridorName = "Bhor Ghat Western Corridor",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 62,
      maxSpeed = 110,
      distanceKm = 192,
      initialRatio = 0.63f,
      delayMin = 6,
      codes = listOf("PUNE", "CSMT"),
      depTimes = listOf("07:15", "10:25"),
      waypoints = listOf(
        GeoPoint(18.5289, 73.8745),
        GeoPoint(18.7557, 73.4091),
        GeoPoint(18.9100, 73.3200),
        GeoPoint(19.2183, 73.0867),
        GeoPoint(18.9398, 72.8355),
      ),
    ),
    createTrain(
      number = "20662",
      name = "Dharwad - KSR Bengaluru Vande Bharat",
      rakeType = RakeType.VANDE_BHARAT,
      corridorId = "dwr_sbc",
      corridorName = "Deccan Plateau Express Line",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 79,
      maxSpeed = 130,
      distanceKm = 490,
      initialRatio = 0.38f,
      delayMin = 3,
      codes = listOf("DWR", "UBL", "SBC"),
      depTimes = listOf("13:15", "13:45", "19:45"),
      waypoints = listOf(
        GeoPoint(15.4480, 74.9964),
        GeoPoint(15.3448, 75.1436),
        GeoPoint(14.4644, 75.9218),
        GeoPoint(13.3379, 77.1173),
        GeoPoint(12.9781, 77.5696),
      ),
    ),
    createTrain(
      number = "12627",
      name = "Karnataka Superfast Express",
      rakeType = RakeType.EXPRESS_LHB,
      corridorId = "sbc_ndls",
      corridorName = "North-South Grand Trunk",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 68,
      maxSpeed = 130,
      distanceKm = 2404,
      initialRatio = 0.45f,
      delayMin = 36,
      codes = listOf("SBC", "SC", "NGP", "BPL", "JHS", "AGC", "NDLS"),
      depTimes = listOf("19:20", "06:30", "16:15", "22:30", "02:15", "05:30", "09:00"),
      waypoints = listOf(
        GeoPoint(12.9781, 77.5696),
        GeoPoint(14.6819, 77.6006),
        GeoPoint(17.4344, 78.5013),
        GeoPoint(21.1520, 79.0888),
        GeoPoint(23.2683, 77.4126),
        GeoPoint(25.4448, 78.5540),
        GeoPoint(27.1578, 77.9901),
        GeoPoint(28.6429, 77.2191),
      ),
    ),
    createTrain(
      number = "12840",
      name = "Howrah - Chennai Mail",
      rakeType = RakeType.EXPRESS_LHB,
      corridorId = "hwh_mas",
      corridorName = "East Coast Trunk Corridor",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 65,
      maxSpeed = 120,
      distanceKm = 1662,
      initialRatio = 0.54f,
      delayMin = 18,
      codes = listOf("HWH", "BBS", "VSKP", "BZA", "MAS"),
      depTimes = listOf("23:55", "06:35", "13:10", "19:25", "03:40"),
      waypoints = listOf(
        GeoPoint(22.5839, 88.3426),
        GeoPoint(21.4934, 86.9135),
        GeoPoint(20.2669, 85.8436),
        GeoPoint(19.3150, 84.7941),
        GeoPoint(17.7219, 83.2895),
        GeoPoint(16.5186, 80.6199),
        GeoPoint(14.4426, 79.9865),
        GeoPoint(13.0827, 80.2750),
      ),
    ),
    createTrain(
      number = "20901",
      name = "Mumbai Central - Gandhinagar Vande Bharat",
      rakeType = RakeType.VANDE_BHARAT,
      corridorId = "mmct_adi",
      corridorName = "Gujarat High-Speed Corridor",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 93,
      maxSpeed = 160,
      distanceKm = 522,
      initialRatio = 0.72f,
      delayMin = 0,
      codes = listOf("MMCT", "ST", "BRC", "ADI"),
      depTimes = listOf("06:00", "08:50", "10:12", "11:25"),
      waypoints = listOf(
        GeoPoint(18.9712, 72.8195),
        GeoPoint(20.3893, 72.9106),
        GeoPoint(21.2051, 72.8407),
        GeoPoint(22.3106, 73.1812),
        GeoPoint(23.0265, 72.6008),
      ),
    ),
    createTrain(
      number = "16590",
      name = "Rani Chennamma Express",
      rakeType = RakeType.EXPRESS_ICF,
      corridorId = "dudhsagar_ghat",
      corridorName = "Braganza Dudhsagar Ghat Line",
      electrification = ElectrificationType.DIESEL_BG,
      avgSpeed = 48,
      maxSpeed = 100,
      distanceKm = 610,
      initialRatio = 0.48f,
      delayMin = 15,
      codes = listOf("SBC", "UBL", "QLM", "MAO"),
      depTimes = listOf("21:15", "05:45", "09:10", "10:35"),
      waypoints = listOf(
        GeoPoint(12.9781, 77.5696),
        GeoPoint(15.3448, 75.1436),
        GeoPoint(15.4014, 74.3340),
        GeoPoint(15.3144, 74.3143),
        GeoPoint(15.3292, 74.2464),
        GeoPoint(15.2683, 73.9690),
      ),
    ),
    createTrain(
      number = "56136",
      name = "Nilgiri Mountain Rack Passenger",
      rakeType = RakeType.EXPRESS_ICF,
      corridorId = "nilgiri_ghat",
      corridorName = "Nilgiri Mountain Heritage Ghat",
      electrification = ElectrificationType.NARROW_GAUGE,
      avgSpeed = 19,
      maxSpeed = 30,
      distanceKm = 46,
      initialRatio = 0.55f,
      delayMin = 0,
      codes = listOf("MTP", "UAM"),
      depTimes = listOf("07:10", "12:00"),
      waypoints = listOf(
        GeoPoint(11.2995, 76.9378),
        GeoPoint(11.3340, 76.8480),
        GeoPoint(11.3522, 76.7945),
        GeoPoint(11.3750, 76.7420),
        GeoPoint(11.4046, 76.6974),
      ),
    ),
    createTrain(
      number = "52451",
      name = "Shivalik Deluxe Express",
      rakeType = RakeType.EXPRESS_ICF,
      corridorId = "shimla_kalka",
      corridorName = "Kalka-Shimla Himalayan Gauge",
      electrification = ElectrificationType.NARROW_GAUGE,
      avgSpeed = 24,
      maxSpeed = 35,
      distanceKm = 96,
      initialRatio = 0.41f,
      delayMin = 4,
      codes = listOf("KLK", "SML"),
      depTimes = listOf("05:45", "10:35"),
      waypoints = listOf(
        GeoPoint(30.8371, 76.9333),
        GeoPoint(30.8965, 77.0185),
        GeoPoint(30.9738, 77.0935),
        GeoPoint(31.0522, 77.1292),
        GeoPoint(31.1045, 77.1592),
      ),
    ),
    createTrain(
      number = "89012",
      name = "WAG-12B Dedicated Freight Corridor",
      rakeType = RakeType.FREIGHT,
      corridorId = "edfc_cnb_ddu",
      corridorName = "Eastern Dedicated Freight Spine",
      electrification = ElectrificationType.AC_25KV,
      avgSpeed = 72,
      maxSpeed = 100,
      distanceKm = 402,
      initialRatio = 0.28f,
      delayMin = 42,
      codes = listOf("CNB", "PRYJ", "DDU"),
      depTimes = listOf("01:10", "04:05", "06:40"),
      waypoints = listOf(
        GeoPoint(26.4539, 80.3510),
        GeoPoint(25.9200, 81.1200),
        GeoPoint(25.4455, 81.8300),
        GeoPoint(25.2784, 83.1200),
      ),
    ),
  )

  private fun createTrain(
    number: String,
    name: String,
    rakeType: RakeType,
    corridorId: String,
    corridorName: String,
    electrification: ElectrificationType,
    avgSpeed: Int,
    maxSpeed: Int,
    distanceKm: Int,
    initialRatio: Float,
    delayMin: Int,
    codes: List<String>,
    depTimes: List<String>,
    waypoints: List<GeoPoint>,
  ): TrainEntity {
    val stepKm = if (codes.size > 1) distanceKm / (codes.size - 1) else distanceKm
    val halts = codes.mapIndexed { idx, code ->
      val st = stationLookup[code]
      val time = depTimes.getOrElse(idx) { "12:00" }
      SerializedHalt(
        stationCode = code,
        stationName = st?.name ?: code,
        scheduledArrival = time,
        scheduledDeparture = time,
        expectedDelayMinutes = if (idx == 0) 0 else delayMin,
        platformNumber = ((idx + number.hashCode().ushr(idx)) % (st?.platformsCount ?: 4) + 1).toString(),
        distanceKm = idx * stepKm,
        dayOffset = if (idx > 3 && distanceKm > 1000) 1 else 0,
        latitude = st?.latitude ?: waypoints.first().latitude,
        longitude = st?.longitude ?: waypoints.first().longitude,
      )
    }
    val coaches = buildDefaultCoaches(rakeType)
    return TrainEntity(
      trainNumber = number,
      trainName = name,
      rakeType = rakeType.name,
      corridorId = corridorId,
      corridorName = corridorName,
      electrification = electrification.name,
      originCode = codes.first(),
      destinationCode = codes.last(),
      averageSpeedKmh = avgSpeed,
      maxSpeedKmh = maxSpeed,
      distanceKm = distanceKm,
      initialProgressRatio = initialRatio,
      defaultDelayMinutes = delayMin,
      polylineJson = json.encodeToString(waypoints),
      haltsJson = json.encodeToString(halts),
      coachesJson = json.encodeToString(coaches),
    )
  }

  private fun buildDefaultCoaches(rakeType: RakeType): List<SerializedCoach> {
    return when (rakeType) {
      RakeType.VANDE_BHARAT -> listOf(
        SerializedCoach(0, "DTC-1", CoachClass.LOCO.name, 44, "Cab + 44 Seats"),
        SerializedCoach(1, "C1", CoachClass.CC.name, 78, "84% Booked"),
        SerializedCoach(2, "C2", CoachClass.CC.name, 78, "91% Booked"),
        SerializedCoach(3, "C3", CoachClass.CC.name, 78, "76% Booked"),
        SerializedCoach(4, "E1", CoachClass.EC.name, 52, "Rotating 180°"),
        SerializedCoach(5, "C4", CoachClass.CC.name, 78, "88% Booked"),
        SerializedCoach(6, "C5", CoachClass.CC.name, 78, "72% Booked"),
        SerializedCoach(7, "DTC-2", CoachClass.CC.name, 44, "Rear Driving Cab"),
      )
      RakeType.RAJDHANI_LHB -> listOf(
        SerializedCoach(0, "WAP-7", CoachClass.LOCO.name, 0, "6350 HP Electric"),
        SerializedCoach(1, "EOG-1", CoachClass.EOG.name, 0, "Power Car"),
        SerializedCoach(2, "H1", CoachClass.H1.name, 24, "Full Cabins"),
        SerializedCoach(3, "A1", CoachClass.A1.name, 54, "94% Booked"),
        SerializedCoach(4, "A2", CoachClass.A1.name, 54, "89% Booked"),
        SerializedCoach(5, "B1", CoachClass.B1.name, 72, "96% Booked"),
        SerializedCoach(6, "B2", CoachClass.B1.name, 72, "92% Booked"),
        SerializedCoach(7, "B3", CoachClass.B1.name, 72, "87% Booked"),
        SerializedCoach(8, "EOG-2", CoachClass.EOG.name, 0, "Power Car"),
      )
      RakeType.SHATABDI_LHB -> listOf(
        SerializedCoach(0, "WAP-5", CoachClass.LOCO.name, 0, "High-Speed Aero"),
        SerializedCoach(1, "EOG", CoachClass.EOG.name, 0, "Power Car"),
        SerializedCoach(2, "E1", CoachClass.EC.name, 56, "85% Booked"),
        SerializedCoach(3, "C1", CoachClass.CC.name, 78, "92% Booked"),
        SerializedCoach(4, "C2", CoachClass.CC.name, 78, "88% Booked"),
        SerializedCoach(5, "C3", CoachClass.CC.name, 78, "80% Booked"),
        SerializedCoach(6, "C4", CoachClass.CC.name, 78, "75% Booked"),
      )
      RakeType.EXPRESS_LHB, RakeType.EXPRESS_ICF -> listOf(
        SerializedCoach(0, "LOCO", CoachClass.LOCO.name, 0, rakeType.locoClass),
        SerializedCoach(1, "GEN", CoachClass.GEN.name, 90, "Unreserved"),
        SerializedCoach(2, "S1", CoachClass.SL.name, 72, "98% Booked"),
        SerializedCoach(3, "S2", CoachClass.SL.name, 72, "95% Booked"),
        SerializedCoach(4, "B1", CoachClass.B1.name, 72, "91% Booked"),
        SerializedCoach(5, "B2", CoachClass.B1.name, 72, "89% Booked"),
        SerializedCoach(6, "A1", CoachClass.A1.name, 48, "82% Booked"),
        SerializedCoach(7, "SLR", CoachClass.EOG.name, 0, "Guard Brake"),
      )
      RakeType.FREIGHT -> listOf(
        SerializedCoach(0, "WAG-12B", CoachClass.LOCO.name, 0, "12000 HP Twin"),
        SerializedCoach(1, "BOXN-1", CoachClass.GEN.name, 0, "64T Coal Hopper"),
        SerializedCoach(2, "BOXN-2", CoachClass.GEN.name, 0, "64T Coal Hopper"),
        SerializedCoach(3, "BCN-3", CoachClass.GEN.name, 0, "Container Stack"),
        SerializedCoach(4, "BVZI", CoachClass.EOG.name, 0, "Brake Van"),
      )
    }
  }

  fun generateCoachLayout(coachCode: String, coachClass: CoachClass, isLhb: Boolean): CoachLayout {
    val total = when (coachClass) {
      CoachClass.H1 -> 24
      CoachClass.A1 -> if (isLhb) 54 else 46
      CoachClass.B1 -> if (isLhb) 72 else 64
      CoachClass.SL -> if (isLhb) 80 else 72
      CoachClass.CC -> 78
      CoachClass.EC -> 52
      CoachClass.GEN -> 90
      CoachClass.LOCO, CoachClass.EOG -> 0
    }
    val berths = if (total == 0) {
      emptyList()
    } else {
      (1..total).map { num ->
        when (coachClass) {
          CoachClass.CC, CoachClass.EC -> {
            val pos = (num - 1) % 5
            val seatType = when (pos) {
              0, 4 -> "Window"
              2, 3 -> "Aisle"
              else -> "Middle"
            }
            BerthSlot(num, "Seated", seatType, (num - 1) / 5 + 1)
          }
          CoachClass.A1 -> {
            val mod = (num - 1) % 6
            val type = when (mod) {
              0, 2 -> "Lower"
              1, 3 -> "Upper"
              4 -> "Side Lower"
              else -> "Side Upper"
            }
            BerthSlot(num, if (type.contains("Upper")) "Upper" else "Lower", type, (num - 1) / 6 + 1)
          }
          CoachClass.H1 -> {
            val type = if (num % 2 == 1) "Lower Cabin" else "Upper Cabin"
            BerthSlot(num, if (num % 2 == 0) "Upper" else "Lower", type, (num - 1) / 4 + 1)
          }
          else -> {
            val mod = (num - 1) % 8
            val type = when (mod) {
              0, 3 -> "Lower"
              1, 4 -> "Middle"
              2, 5 -> "Upper"
              6 -> "Side Lower"
              else -> "Side Upper"
            }
            val deck = when {
              type.contains("Upper") -> "Upper"
              type.contains("Middle") -> "Middle"
              else -> "Lower"
            }
            BerthSlot(num, deck, type, (num - 1) / 8 + 1)
          }
        }
      }
    }
    return CoachLayout(
      coachCode = coachCode,
      coachClass = coachClass,
      rakeDesign = if (isLhb) "LHB Anti-Telescopic" else "ICF Integral Shell",
      totalBerths = total,
      berths = berths,
    )
  }

  fun decodePolyline(jsonStr: String): List<GeoPoint> =
    runCatching { json.decodeFromString<List<GeoPoint>>(jsonStr) }.getOrDefault(emptyList())

  fun decodeHalts(jsonStr: String, currentProgress: Float): List<StationHalt> {
    val raw = runCatching { json.decodeFromString<List<SerializedHalt>>(jsonStr) }.getOrDefault(emptyList())
    val maxDist = raw.lastOrNull()?.distanceKm?.coerceAtLeast(1) ?: 1
    return raw.map { item ->
      val ratio = item.distanceKm.toFloat() / maxDist.toFloat()
      StationHalt(
        stationCode = item.stationCode,
        stationName = item.stationName,
        scheduledArrival = item.scheduledArrival,
        scheduledDeparture = item.scheduledDeparture,
        expectedDelayMinutes = item.expectedDelayMinutes,
        platformNumber = item.platformNumber,
        distanceKm = item.distanceKm,
        dayOffset = item.dayOffset,
        latitude = item.latitude,
        longitude = item.longitude,
        isPassed = ratio <= currentProgress,
      )
    }
  }

  fun decodeCoaches(jsonStr: String): List<CoachPosition> {
    val raw = runCatching { json.decodeFromString<List<SerializedCoach>>(jsonStr) }.getOrDefault(emptyList())
    return raw.map {
      val cls = runCatching { CoachClass.valueOf(it.coachClass) }.getOrDefault(CoachClass.SL)
      CoachPosition(
        positionIndex = it.positionIndex,
        coachCode = it.coachCode,
        coachClass = cls,
        berthCount = it.berthCount,
        occupancyLabel = it.occupancyLabel,
      )
    }
  }

  fun samplePnrRecord(pnr: String): PnrRecordEntity {
    val clean = pnr.filter { it.isDigit() }.padEnd(10, '4').take(10)
    val seed = clean.takeLast(3).toIntOrNull() ?: 42
    val trains = buildSeedTrains()
    val picked = trains[seed % trains.size]
    val halts = decodeHalts(picked.haltsJson, 0f)
    val from = halts.firstOrNull()?.stationCode ?: picked.originCode
    val to = halts.lastOrNull()?.stationCode ?: picked.destinationCode
    val confirmed = seed % 4 != 0
    return PnrRecordEntity(
      pnrNumber = clean,
      trainNumber = picked.trainNumber,
      trainName = picked.trainName,
      journeyDateLabel = "Today · IST",
      fromCode = from,
      toCode = to,
      boardingClass = if (picked.rakeType == RakeType.VANDE_BHARAT.name) "CC" else "3A",
      bookingStatus = if (confirmed) "CNF / B${(seed % 4) + 1} / ${(seed % 58) + 1}" else "WL 12",
      currentStatus = if (confirmed) "CNF / Confirmed" else "RAC ${(seed % 18) + 1}",
      coachCode = if (picked.rakeType == RakeType.VANDE_BHARAT.name) "C${(seed % 4) + 1}" else "B${(seed % 3) + 1}",
      berthNumber = (seed % 64) + 1,
      chartPrepared = confirmed,
      lastCheckedMillis = System.currentTimeMillis(),
    )
  }

  val mysteryPool = listOf(
    Triple("QLM", "Braganza Ghat Base", "This Goan station sits at 165m elevation right before trains climb toward Dudhsagar Falls."),
    Triple("UAM", "Queen of Hill Stations", "Terminus of a UNESCO metre-gauge Abt rack railway at 2,240m elevation in the Nilgiris."),
    Triple("HWH", "Eastern Gateway", "India's busiest 23-platform terminus on the western bank of the Hooghly River."),
    Triple("RMM", "Island Pilgrimage Terminus", "Reached across the Palk Strait via the New Pamban vertical-lift sea bridge."),
    Triple("SML", "Himalayan Summer Capital", "Connected from Kalka through 102 tunnels on a 762mm narrow-gauge hill route."),
  )
}
