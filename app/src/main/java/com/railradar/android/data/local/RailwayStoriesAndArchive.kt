package com.railradar.android.data.local

import com.railradar.android.domain.model.LiveTrainTelemetry
import com.railradar.android.domain.model.OnTheMoveHighlight
import com.railradar.android.domain.model.PhotoCategory
import com.railradar.android.domain.model.RailPhotoItem
import com.railradar.android.domain.model.RailwayStory
import com.railradar.android.domain.model.RakeType
import com.railradar.android.domain.model.StationInfo
import com.railradar.android.domain.model.ZoneBadgeStatus

/**
 * Curated offline storytelling metadata, Wikimedia Commons photo archive catalog,
 * Indian Railways Zone badges, and human-readable "On the Move" region context.
 */
object RailwayStoriesAndArchive {

  val photoArchiveCatalog: List<RailPhotoItem> = listOf(
    RailPhotoItem("p_wap7", "WAP-7 Electric Locomotive", "3-Phase 6,350 HP Flagship Passenger Loco", PhotoCategory.LOCOMOTIVES, "Indian Railways WAP-7 locomotive", specs = "6,350 HP · 140 km/h · 25 kV AC · CLW"),
    RailPhotoItem("p_wap4", "WAP-4 Classic Maroon", "Legendary Red/Maroon Express Workhorse", PhotoCategory.LOCOMOTIVES, "Indian Railways WAP-4 locomotive", specs = "5,350 HP · 130 km/h · 25 kV AC · Co-Co"),
    RailPhotoItem("p_wdp4d", "WDP-4D Dual-Cab Diesel", "EMD 4,500 HP Ghats & Northeast Icon", PhotoCategory.LOCOMOTIVES, "Indian Railways WDP-4D locomotive", specs = "4,500 HP · 135 km/h · Diesel-Electric · DLW"),
    RailPhotoItem("p_vb", "Vande Bharat Express", "Semi-High-Speed Aerodynamic Trainset", PhotoCategory.LOCOMOTIVES, "Vande Bharat Express train India", specs = "160 km/h Design · Regenerative Braking · ICF"),
    RailPhotoItem("p_wag12", "WAG-12B Twin Freight", "12,000 HP DFC Heavy Haul Giant", PhotoCategory.LOCOMOTIVES, "Indian Railways WAG-12 locomotive", specs = "12,000 HP · Twin Bo-Bo · Madhepura"),
    RailPhotoItem("p_chenab", "Chenab Rail Bridge", "World's Highest Arch Rail Bridge (359 m)", PhotoCategory.BRIDGES, "Chenab Rail Bridge Jammu Kashmir", specs = "Span 467 m · Height 359 m · USBRL"),
    RailPhotoItem("p_pamban", "Pamban Sea Bridge", "New Vertical-Lift Sea Bridge to Rameswaram", PhotoCategory.BRIDGES, "Pamban Bridge Rameswaram railway", specs = "Length 2.08 km · Palk Strait · Southern Railway"),
    RailPhotoItem("p_bogibeel", "Bogibeel Rail-Road Bridge", "Longest Double-Deck Bridge over Brahmaputra", PhotoCategory.BRIDGES, "Bogibeel Bridge Assam", specs = "Length 4.94 km · Dibrugarh · NFR"),
    RailPhotoItem("p_dudhsagar", "Dudhsagar Falls Viaduct", "Four-Tiered Waterfall Crossing on Braganza Ghat", PhotoCategory.BRIDGES, "Dudhsagar Falls train bridge Goa", specs = "Height 310 m · Western Ghats · SWR"),
    RailPhotoItem("p_csmt", "Chhatrapati Shivaji Maharaj Terminus", "UNESCO Gothic Revival Railway Cathedral", PhotoCategory.HERITAGE_STATIONS, "Chhatrapati Shivaji Maharaj Terminus Mumbai", specs = "Opened 1888 · Central Railway HQ · UNESCO"),
    RailPhotoItem("p_hwh", "Howrah Junction", "India's Largest Railway Complex by Platforms", PhotoCategory.HERITAGE_STATIONS, "Howrah Junction railway station", specs = "23 Platforms · Built 1854 · ER & SER"),
    RailPhotoItem("p_mas", "MGR Chennai Central", "Iconic Red-Brick Indo-Saracenic Terminus", PhotoCategory.HERITAGE_STATIONS, "Chennai Central railway station building", specs = "Opened 1873 · Southern Railway Gateway"),
    RailPhotoItem("p_lko", "Lucknow Charbagh", "Indo-Saracenic Domes & Minarets Facade", PhotoCategory.HERITAGE_STATIONS, "Lucknow Charbagh railway station", specs = "Built 1923 · Northern Railway Heritage"),
    RailPhotoItem("p_ghy", "Guwahati Junction", "Gateway to Northeast India & Brahmaputra Valley", PhotoCategory.HERITAGE_STATIONS, "Guwahati railway station Assam", specs = "NFR Hub · Kamakhya Corridor"),
    RailPhotoItem("p_ksr", "Kalka–Shimla Mountain Rail", "UNESCO Narrow-Gauge 102 Tunnels", PhotoCategory.MOUNTAIN_RAIL, "Kalka Shimla Railway train", specs = "762 mm Gauge · 96 km · 864 Bridges"),
    RailPhotoItem("p_nmr", "Nilgiri Mountain Railway", "Rack-and-Pinion Steam Climb to Ooty", PhotoCategory.MOUNTAIN_RAIL, "Nilgiri Mountain Railway train Ooty", specs = "1,000 mm Metre Gauge · Abt Rack System"),
    RailPhotoItem("p_dhr", "Darjeeling Himalayan Railway", "Toy Train Loops & Batasia Reverse", PhotoCategory.MOUNTAIN_RAIL, "Darjeeling Himalayan Railway Batasia Loop", specs = "610 mm Gauge · UNESCO Heritage · NFR"),
    RailPhotoItem("p_konkan", "Konkan Coast Viaducts", "Monsoon Tunnels & Sahyadri Sea Cliffs", PhotoCategory.MOUNTAIN_RAIL, "Konkan Railway bridge train", specs = "741 km · 91 Tunnels · 2,000 Bridges"),
  )

  fun storyForTrain(trainNumber: String, trainName: String, rakeType: RakeType): RailwayStory {
    return when {
      trainName.contains("Rajdhani", true) -> RailwayStory(
        title = "The Capital Sprint Tradition",
        summary = "Launched in 1969, Rajdhani Express services introduced high-speed AC travel linking state capitals straight to New Delhi with priority track clearance.",
        tag = "HERITAGE",
      )
      trainName.contains("Vande Bharat", true) -> RailwayStory(
        title = "Semi-High-Speed Indigenous Design",
        summary = "Built at ICF Chennai, Vande Bharat trainsets accelerate from 0 to 100 km/h in 52 seconds using distributed underfloor traction motors and regenerative braking.",
        tag = "MODERN",
      )
      trainName.contains("Vivek", true) -> RailwayStory(
        title = "India's Longest Rail Odyssey",
        summary = "Running between Dibrugarh in Assam and Kanyakumari, this endurance run crosses nine states, major rivers from the Brahmaputra to the Godavari, and 4,189 km.",
        tag = "RECORD",
      )
      trainName.contains("Himsagar", true) -> RailwayStory(
        title = "Himalayas to the Indian Ocean",
        summary = "Connecting Shri Mata Vaishno Devi Katra to Kanyakumari, Himsagar Express spans twelve states across nearly every climate zone in India.",
        tag = "RECORD",
      )
      trainName.contains("Local", true) || trainName.contains("EMU", true) || trainName.contains("Suburban", true) -> RailwayStory(
        title = "Lifeline of the Metropolis",
        summary = "Suburban EMUs run at 3-to-5-minute headways during peak hours, moving millions of daily commuters across India's densest multi-track urban corridors.",
        tag = "SUBURBAN",
      )
      rakeType == RakeType.FREIGHT -> RailwayStory(
        title = "Backbone of Indian Logistics",
        summary = "Twin-section WAG-12B locomotives haul up to 6,000 tonnes of containers and bulk cargo along India's Dedicated Freight Corridors and electrified trunks.",
        tag = "FREIGHT",
      )
      trainName.contains("Shatabdi", true) -> RailwayStory(
        title = "Daytime Intercity Icon",
        summary = "Introduced in 1988 to commemorate Jawaharlal Nehru's birth centenary, Shatabdi trains pioneered fast same-day return business corridors.",
        tag = "HERITAGE",
      )
      trainName.contains("Saraighat", true) || trainName.contains("Brahmaputra", true) || trainName.contains("Northeast", true) -> RailwayStory(
        title = "Crossing the Mighty Brahmaputra",
        summary = "Northeast trunk expresses traverse Assam's floodplains and iconic rail-cum-road bridges, serving as the vital link between the Seven Sisters and mainland India.",
        tag = "CORRIDOR",
      )
      else -> RailwayStory(
        title = "Indian Railways Mainline Service",
        summary = "Operating across India's 68,000+ km broad-gauge network, connecting bustling junctions, rural halts, and historic river crossings day and night.",
        tag = "NETWORK",
      )
    }
  }

  fun storyForStation(code: String, name: String): RailwayStory = when (code.uppercase()) {
    "NDLS" -> RailwayStory("Paharganj & Ajmeri Gate", "One of India's busiest terminals handling over 300 trains daily across 16 platforms and the main Rajdhani/Vande Bharat hub.", "HUB")
    "CSMT" -> RailwayStory("UNESCO Gothic Revival Landmark", "Completed in 1888 as Victoria Terminus, its soaring stone dome and stained glass anchor Mumbai's historic suburban rail system.", "HERITAGE")
    "HWH" -> RailwayStory("23-Platform Colossus", "Beside the Hooghly River since 1854, Howrah Junction is India's largest railway station by platform count and daily train volume.", "RECORD")
    "MAS" -> RailwayStory("Gateway to South India", "Its signature red-brick clock tower stands 41 metres tall, welcoming expresses from across India since 1873.", "HERITAGE")
    "GHY" -> RailwayStory("Gateway to the Northeast", "Headquarters area of Northeast Frontier Railway linking Assam, Arunachal, Meghalaya, and mainland India.", "REGIONAL")
    "PNBE" -> RailwayStory("Ancient Crossroads of Magadh", "Patna Junction anchors the heavily trafficked Howrah–Delhi grand chord and links north Bihar via massive Ganga bridges.", "HUB")
    "DBRG" -> RailwayStory("Eastern Terminus Beyond the River", "Sitting near the Bogibeel Bridge in upper Assam, Dibrugarh launches some of India's longest inter-state rail journeys.", "CORRIDOR")
    "MAO" -> RailwayStory("Konkan Coast Scenic Gateway", "Madgaon sits amid Goa's palm valleys and feeds the dramatic Dudhsagar waterfall and Sahyadri ghat climbs.", "SCENIC")
    "ERS" -> RailwayStory("Backwaters Rail Spine", "Ernakulam links Kochi's harbour islands with coastal expresses curving through coconut groves toward Trivandrum.", "SCENIC")
    else -> RailwayStory("$name ($code)", "Active junction on the Indian Railways network serving intercity, regional, and freight corridors.", "STATION")
  }

  fun photoQueryForTrain(rakeType: RakeType, locoHint: String = ""): String = when {
    locoHint.contains("WDP", true) -> "Indian Railways WDP-4D locomotive"
    rakeType == RakeType.VANDE_BHARAT -> "Vande Bharat Express train India"
    rakeType == RakeType.RAJDHANI_LHB -> "Indian Railways Rajdhani Express WAP-7"
    rakeType == RakeType.SHATABDI_LHB -> "Indian Railways Shatabdi Express WAP-5"
    rakeType == RakeType.EXPRESS_ICF -> "Indian Railways WAP-4 locomotive express"
    rakeType == RakeType.FREIGHT -> "Indian Railways WAG-12 freight train"
    else -> "Indian Railways WAP-7 LHB express train"
  }

  val allZones: List<Pair<String, String>> = listOf(
    "NR" to "Northern Railway",
    "CR" to "Central Railway",
    "WR" to "Western Railway",
    "ER" to "Eastern Railway",
    "SR" to "Southern Railway",
    "NFR" to "Northeast Frontier",
    "ECR" to "East Central",
    "SCR" to "South Central",
    "SER" to "South Eastern",
    "SWR" to "South Western",
    "KR" to "Konkan Railway",
    "NWR" to "North Western",
    "NCR" to "North Central",
    "ECoR" to "East Coast",
    "NER" to "North Eastern",
    "SECR" to "South East Central",
    "WCR" to "West Central",
  )

  fun inferZoneCode(stationCode: String, stations: List<StationInfo>): String {
    val st = stations.firstOrNull { it.code.equals(stationCode, ignoreCase = true) }
    if (st != null && st.zone.isNotBlank()) return st.zone.uppercase(java.util.Locale.US)
    return when (stationCode.uppercase(java.util.Locale.US)) {
      "NDLS", "LKO", "CDG", "ASR", "JAT", "BSB", "UMB" -> "NR"
      "CSMT", "PUNE", "NGP", "KYN", "DR", "TNA" -> "CR"
      "BCT", "MMCT", "CCG", "ADI", "BRC", "ST", "BDTS" -> "WR"
      "HWH", "SDAH", "ASN", "MDP", "BLY" -> "ER"
      "MAS", "TBM", "MS", "CBE", "MDU", "ERS", "TVC", "RMM" -> "SR"
      "GHY", "KYQ", "DBRG", "BPRD", "NJP", "LMG", "SCL", "AGTL" -> "NFR"
      "PNBE", "DNR", "MFP", "GAYA", "BJU", "SPN", "DDU" -> "ECR"
      "SC", "BZA", "HYB", "TPTY" -> "SCR"
      "SBC", "UBL", "MYS", "VSG" -> "SWR"
      "MAO", "RN", "KAWR", "UD" -> "KR"
      "JP", "JU", "AII" -> "NWR"
      "CNB", "PRYJ", "AGC", "GWL", "VGLJ" -> "NCR"
      "BBS", "PURI", "VSKP" -> "ECoR"
      "GKP", "LJN", "CPR", "IZN" -> "NER"
      "BSP", "R", "DURG" -> "SECR"
      "JBP", "KOTA", "BPL", "RKMP" -> "WCR"
      else -> "IR"
    }
  }

  fun computeZoneBadges(loggedZones: List<String>): List<ZoneBadgeStatus> {
    val counts = loggedZones.groupingBy { it.uppercase(java.util.Locale.US) }.eachCount()
    return allZones.map { (code, name) ->
      val c = counts[code.uppercase(java.util.Locale.US)] ?: 0
      ZoneBadgeStatus(zoneCode = code, zoneName = name, unlocked = c > 0, ridesCount = c)
    }
  }

  fun buildOnTheMoveHighlights(
    trains: List<LiveTrainTelemetry>,
    stations: List<StationInfo>,
  ): List<OnTheMoveHighlight> {
    val stMap = stations.associateBy { it.code.uppercase(java.util.Locale.US) }
    return trains
      .filter { !it.isNotRunning && it.speedKmh >= 40 }
      .sortedByDescending {
        (if (it.rakeType == RakeType.VANDE_BHARAT) 200 else 0) +
          (if (it.rakeType == RakeType.RAJDHANI_LHB) 150 else 0) +
          it.speedKmh
      }
      .take(6)
      .map { tr ->
        val next = stMap[tr.nextStationCode.uppercase()]
        val state = next?.state?.takeIf { it.isNotBlank() } ?: "India"
        val city = next?.name ?: tr.nextStationCode
        val riverHint = when {
          tr.corridorId.contains("ghy", true) || tr.corridorId.contains("dbrg", true) -> " · Near Brahmaputra"
          tr.corridorId.contains("pnbe", true) || tr.corridorId.contains("hwh", true) -> " · Ganga Valley"
          tr.corridorId.contains("konkan", true) || tr.corridorId.contains("mao", true) -> " · Konkan Coast"
          else -> ""
        }
        OnTheMoveHighlight(
          train = tr,
          regionContext = "Near $city · $state$riverHint",
        )
      }
  }

  val jumpCityHubs: List<Triple<String, String, Pair<Double, Double>>> = listOf(
    Triple("NDLS", "New Delhi", 28.6429 to 77.2191),
    Triple("CSMT", "Mumbai", 18.9398 to 72.8355),
    Triple("SBC", "Bengaluru", 12.9781 to 77.5696),
    Triple("MAS", "Chennai", 13.0827 to 80.2757),
    Triple("HWH", "Kolkata", 22.5839 to 88.3426),
    Triple("SC", "Hyderabad", 17.4344 to 78.5013),
    Triple("PUNE", "Pune", 18.5289 to 73.8744),
    Triple("MAO", "Goa", 15.2690 to 73.9690),
    Triple("GHY", "Guwahati", 26.1818 to 91.7509),
    Triple("PNBE", "Patna", 25.6022 to 85.1376),
    Triple("JP", "Jaipur", 26.9196 to 75.7878),
    Triple("ERS", "Kochi", 9.9694 to 76.2909),
  )
}
