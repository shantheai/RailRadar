package com.railradar.android.core.geo

import com.railradar.android.domain.model.GeoPoint
import kotlin.math.abs

enum class RailGeoFeatureType(val displayTag: String) {
  RIVER_BRIDGE("River Rail Bridge"),
  ROAD_OVERBRIDGE("Road Overbridge"),
  GHAT_VIADUCT("Ghat Viaduct"),
}

data class RailGeoFeature(
  val id: String,
  val name: String,
  val subtitle: String,
  val type: RailGeoFeatureType,
  val latitude: Double,
  val longitude: Double,
  val minZoom: Float = 5.2f,
)

data class ProjectedGeoFeature(
  val feature: RailGeoFeature,
  val routeMeters: Double,
  val distanceToTrackMeters: Double,
)

data class TerrainProfile(
  val hillIntensity: Float,
  val regionLabel: String,
)

/**
 * Real georeferenced database of major Indian Railways river bridges, highway road
 * overbridges (ROBs), and mountain/ghat viaducts, plus topography rules so both the
 * MapLibre GPS map and the 3D scene match actual Indian geography.
 */
object IndiaRailGeography {

  val allFeatures: List<RailGeoFeature> = listOf(
    // --- Major River Railway Bridges ---
    RailGeoFeature("rb_ganga_kanpur", "Ganga Rail Bridge", "Kanpur · Unnao Crossing", RailGeoFeatureType.RIVER_BRIDGE, 26.4712, 80.3860, 5.0f),
    RailGeoFeature("rb_ganga_pryj", "Curzon Ganga Bridge", "Prayagraj Phaphamau", RailGeoFeatureType.RIVER_BRIDGE, 25.5020, 81.8620, 5.2f),
    RailGeoFeature("rb_ganga_vns", "Malviya (Dufferin) Bridge", "Ganga · Varanasi Kashi", RailGeoFeatureType.RIVER_BRIDGE, 25.3204, 83.0352, 5.0f),
    RailGeoFeature("rb_ganga_patna", "JP Setu Ganga Bridge", "Patna · Sonpur", RailGeoFeatureType.RIVER_BRIDGE, 25.6392, 85.0804, 5.0f),
    RailGeoFeature("rb_ganga_mokama", "Rajendra Setu", "Ganga · Mokama", RailGeoFeatureType.RIVER_BRIDGE, 25.3775, 86.0062, 5.4f),
    RailGeoFeature("rb_ganga_munger", "Sri Krishna Setu", "Ganga · Munger", RailGeoFeatureType.RIVER_BRIDGE, 25.3985, 86.4472, 5.8f),
    RailGeoFeature("rb_farakka", "Farakka Rail Barrage", "Ganga · Farakka", RailGeoFeatureType.RIVER_BRIDGE, 24.8054, 87.9340, 5.0f),
    RailGeoFeature("rb_ganga_garh", "Garhmukteshwar Bridge", "Ganga · Moradabad Line", RailGeoFeatureType.RIVER_BRIDGE, 28.7652, 78.1444, 5.8f),
    RailGeoFeature("rb_ganga_balawali", "Balawali Ganga Bridge", "Ganga · Laksar Line", RailGeoFeatureType.RIVER_BRIDGE, 29.6602, 78.1552, 6.0f),

    RailGeoFeature("rb_yamuna_delhi", "Old Yamuna Iron Bridge", "Delhi Shahdara Approach", RailGeoFeatureType.RIVER_BRIDGE, 28.6624, 77.2484, 5.2f),
    RailGeoFeature("rb_yamuna_nzm", "Nizamuddin Yamuna Bridge", "New Delhi · Ghaziabad", RailGeoFeatureType.RIVER_BRIDGE, 28.5994, 77.2692, 5.6f),
    RailGeoFeature("rb_yamuna_mathura", "Mathura Yamuna Bridge", "Yamuna · Mathura Jn", RailGeoFeatureType.RIVER_BRIDGE, 27.4995, 77.7022, 6.0f),
    RailGeoFeature("rb_yamuna_agra", "Agra Yamuna Rail Bridge", "Agra Fort · Tundla", RailGeoFeatureType.RIVER_BRIDGE, 27.1852, 78.0274, 5.4f),
    RailGeoFeature("rb_yamuna_kalpi", "Kalpi Yamuna Bridge", "Kanpur · Jhansi Line", RailGeoFeatureType.RIVER_BRIDGE, 26.1282, 79.7544, 5.8f),
    RailGeoFeature("rb_yamuna_naini", "Old Naini Bridge", "Yamuna · Prayagraj", RailGeoFeatureType.RIVER_BRIDGE, 25.4244, 81.8664, 5.0f),

    RailGeoFeature("rb_brahmaputra_saraighat", "Saraighat Rail-Cum-Road", "Brahmaputra · Guwahati", RailGeoFeatureType.RIVER_BRIDGE, 26.1742, 91.6762, 4.8f),
    RailGeoFeature("rb_brahmaputra_bogibeel", "Bogibeel Double-Deck Bridge", "Brahmaputra · Dibrugarh", RailGeoFeatureType.RIVER_BRIDGE, 27.4084, 94.6022, 4.8f),
    RailGeoFeature("rb_teesta_njp", "Teesta Rail Bridge", "Jalpaiguri · Alipurduar", RailGeoFeatureType.RIVER_BRIDGE, 26.6884, 88.7612, 5.4f),
    RailGeoFeature("rb_kosi_mahasetu", "Kosi Rail Mahasetu", "Supaul · Nirmali", RailGeoFeatureType.RIVER_BRIDGE, 26.2924, 86.7522, 5.4f),

    RailGeoFeature("rb_hooghly_bally", "Vivekananda Setu", "Hooghly · Dakshineswar", RailGeoFeatureType.RIVER_BRIDGE, 22.6524, 88.3482, 5.0f),
    RailGeoFeature("rb_rupnarayan", "Kolaghat Rail Bridge", "Rupnarayan · Kharagpur Line", RailGeoFeatureType.RIVER_BRIDGE, 22.4264, 87.8782, 5.6f),
    RailGeoFeature("rb_damodar_asn", "Damodar Rail Bridge", "Asansol · Adra", RailGeoFeatureType.RIVER_BRIDGE, 23.6204, 87.0204, 5.8f),
    RailGeoFeature("rb_sone_koilwar", "Abdul Bari (Koilwar) Bridge", "Sone · Ara · Patna", RailGeoFeatureType.RIVER_BRIDGE, 25.5734, 84.7972, 5.2f),
    RailGeoFeature("rb_sone_dehri", "Nehru Setu Sone Bridge", "Dehri On Sone · Grand Chord", RailGeoFeatureType.RIVER_BRIDGE, 24.9104, 84.1982, 5.2f),
    RailGeoFeature("rb_mahanadi_ctc", "Mahanadi Rail Bridge", "Cuttack · Barang", RailGeoFeatureType.RIVER_BRIDGE, 20.4914, 85.8902, 5.0f),
    RailGeoFeature("rb_kathajodi_ctc", "Kathajodi Rail Bridge", "Cuttack · Bhubaneswar", RailGeoFeatureType.RIVER_BRIDGE, 20.4404, 85.8852, 5.8f),

    RailGeoFeature("rb_chambal_dholpur", "Chambal Rail Bridge", "Dholpur · Morena Gorge", RailGeoFeatureType.RIVER_BRIDGE, 26.6524, 77.9052, 5.4f),
    RailGeoFeature("rb_betwa_jhansi", "Betwa Rail Bridge", "Jhansi · Lalitpur", RailGeoFeatureType.RIVER_BRIDGE, 25.4054, 78.6302, 5.8f),
    RailGeoFeature("rb_narmada_bharuch", "Silver Jubilee Narmada Bridge", "Bharuch · Ankleshwar", RailGeoFeatureType.RIVER_BRIDGE, 21.7034, 72.9902, 5.0f),
    RailGeoFeature("rb_narmada_et", "Narmadapuram Bridge", "Narmada · Itarsi · Bhopal", RailGeoFeatureType.RIVER_BRIDGE, 22.7604, 77.7302, 5.6f),
    RailGeoFeature("rb_narmada_jbp", "Bheraghat Narmada Bridge", "Jabalpur · Itarsi", RailGeoFeatureType.RIVER_BRIDGE, 23.0954, 79.8952, 5.8f),
    RailGeoFeature("rb_tapti_surat", "Tapi Rail Bridge", "Surat · Utran", RailGeoFeatureType.RIVER_BRIDGE, 21.2254, 72.8602, 5.4f),
    RailGeoFeature("rb_tapti_bsl", "Tapi Bhusawal Bridge", "Bhusawal · Burhanpur", RailGeoFeatureType.RIVER_BRIDGE, 21.0624, 75.7922, 5.8f),
    RailGeoFeature("rb_mahi_brc", "Vasad Mahi Rail Bridge", "Vadodara · Anand", RailGeoFeatureType.RIVER_BRIDGE, 22.4404, 73.0602, 5.8f),
    RailGeoFeature("rb_sabarmati_adi", "Sabarmati Rail Bridge", "Ahmedabad · Kalupur", RailGeoFeatureType.RIVER_BRIDGE, 23.0584, 72.5832, 5.4f),

    RailGeoFeature("rb_sutlej_phl", "Sutlej Phillaur Bridge", "Ludhiana · Jalandhar", RailGeoFeatureType.RIVER_BRIDGE, 31.0154, 75.7852, 5.4f),
    RailGeoFeature("rb_beas_asr", "Beas Rail Bridge", "Jalandhar · Amritsar", RailGeoFeatureType.RIVER_BRIDGE, 31.5124, 75.2922, 5.8f),
    RailGeoFeature("rb_chenab_arch", "Chenab Rail Arch Bridge", "359 m Arch · Reasi", RailGeoFeatureType.RIVER_BRIDGE, 33.1514, 74.8830, 4.5f),
    RailGeoFeature("rb_anji_khad", "Anji Khad Cable Bridge", "India's 1st Cable-Stayed Rail", RailGeoFeatureType.RIVER_BRIDGE, 33.0812, 74.8722, 4.8f),

    RailGeoFeature("rb_godavari_rjy", "Godavari Arch Bridge", "Rajahmundry · Kovvur (2.7 km)", RailGeoFeatureType.RIVER_BRIDGE, 17.0044, 81.7582, 4.8f),
    RailGeoFeature("rb_krishna_bza", "Prakasam Krishna Rail Bridge", "Vijayawada · Tadepalli", RailGeoFeatureType.RIVER_BRIDGE, 16.4954, 80.6022, 5.0f),
    RailGeoFeature("rb_tungabhadra", "Tungabhadra Rail Bridge", "Mantralayam · Raichur", RailGeoFeatureType.RIVER_BRIDGE, 15.9254, 77.4252, 5.6f),
    RailGeoFeature("rb_bhima_sur", "Bhima River Rail Bridge", "Solapur · Kalaburagi", RailGeoFeatureType.RIVER_BRIDGE, 17.4104, 76.0202, 5.8f),
    RailGeoFeature("rb_pennar_nlr", "Pennar Nellore Bridge", "Nellore · Gudur Trunk", RailGeoFeatureType.RIVER_BRIDGE, 14.4624, 79.9882, 5.8f),
    RailGeoFeature("rb_kaveri_tpj", "Kaveri Trichy Bridge", "Tiruchchirappalli · Srirangam", RailGeoFeatureType.RIVER_BRIDGE, 10.8484, 78.6982, 5.4f),
    RailGeoFeature("rb_mandovi_konkan", "Mandovi Rail Bridge", "Karmali · Thivim (Konkan)", RailGeoFeatureType.RIVER_BRIDGE, 15.5124, 73.9202, 5.4f),
    RailGeoFeature("rb_zuari_konkan", "Zuari Rail Bridge", "Cortalim · Madgaon", RailGeoFeatureType.RIVER_BRIDGE, 15.4054, 73.9082, 5.4f),
    RailGeoFeature("rb_kali_karwar", "Kali River Rail Bridge", "Karwar · Konkan", RailGeoFeatureType.RIVER_BRIDGE, 14.8354, 74.1652, 5.6f),
    RailGeoFeature("rb_sharavathi_honnavar", "Sharavathi Estuary Bridge", "Honnavar · Konkan", RailGeoFeatureType.RIVER_BRIDGE, 14.2724, 74.4552, 5.4f),
    RailGeoFeature("rb_periyar_aluva", "Periyar Aluva Rail Bridge", "Ernakulam · Thrissur", RailGeoFeatureType.RIVER_BRIDGE, 10.1154, 76.3522, 5.8f),
    RailGeoFeature("rb_vembanad_kochi", "Vembanad Rail Bridge", "4.62 km Lagoon Span · Kochi", RailGeoFeatureType.RIVER_BRIDGE, 9.9984, 76.2652, 5.0f),
    RailGeoFeature("rb_pamban_new", "New Pamban Lift Bridge", "Mandapam · Rameswaram Sea", RailGeoFeatureType.RIVER_BRIDGE, 9.2824, 79.1882, 4.5f),

    // --- Major Highway / Expressway Road Overbridges (ROBs) ---
    RailGeoFeature("rob_delhi_ring", "Pragati Ring Rd ROB", "Tilak Bridge · Nizamuddin Corridor", RailGeoFeatureType.ROAD_OVERBRIDGE, 28.6164, 77.2462, 6.8f),
    RailGeoFeature("rob_gzb_nh9", "NH-9 Expressway ROB", "Ghaziabad · Anand Vihar", RailGeoFeatureType.ROAD_OVERBRIDGE, 28.6544, 77.4152, 7.0f),
    RailGeoFeature("rob_agra_yxp", "Yamuna Expressway ROB", "Tundla · Agra Trunk", RailGeoFeatureType.ROAD_OVERBRIDGE, 27.2124, 77.9682, 7.0f),
    RailGeoFeature("rob_cnb_gt", "GT Road Zareeb Chowki ROB", "Kanpur Central West Approach", RailGeoFeatureType.ROAD_OVERBRIDGE, 26.4324, 80.3122, 7.0f),
    RailGeoFeature("rob_lko_shaheed", "Shaheed Path Expwy ROB", "Lucknow · Gomti Nagar", RailGeoFeatureType.ROAD_OVERBRIDGE, 26.8084, 80.9352, 7.0f),
    RailGeoFeature("rob_vns_ring", "Varanasi Ring Road ROB", "Varanasi · DDU Line", RailGeoFeatureType.ROAD_OVERBRIDGE, 25.3524, 82.9522, 7.0f),
    RailGeoFeature("rob_pnbe_atal", "Atal Path Highway ROB", "Patna · Danapur", RailGeoFeatureType.ROAD_OVERBRIDGE, 25.6054, 85.1152, 7.0f),
    RailGeoFeature("rob_hwh_kona", "Kona Expressway ROB", "Santragachi · Howrah", RailGeoFeatureType.ROAD_OVERBRIDGE, 22.5964, 88.2952, 6.8f),
    RailGeoFeature("rob_brc_ne1", "NE-1 Ahmedabad Expy ROB", "Vadodara · Anand", RailGeoFeatureType.ROAD_OVERBRIDGE, 22.3424, 73.1822, 7.0f),
    RailGeoFeature("rob_thane_eeh", "Eastern Express Hwy ROB", "Thane · Mulund Suburban", RailGeoFeatureType.ROAD_OVERBRIDGE, 19.1954, 72.9782, 6.8f),
    RailGeoFeature("rob_lonavala_mpe", "Mumbai-Pune Expy ROB", "Lonavala · Khandala Crest", RailGeoFeatureType.ROAD_OVERBRIDGE, 18.7584, 73.4052, 6.8f),
    RailGeoFeature("rob_hyd_orr", "Hyderabad ORR Rail ROB", "Secunderabad · Kazipet", RailGeoFeatureType.ROAD_OVERBRIDGE, 17.4324, 78.6122, 7.0f),
    RailGeoFeature("rob_blr_orr", "Bengaluru ORR Marathahalli ROB", "KSR Bengaluru · KR Puram", RailGeoFeatureType.ROAD_OVERBRIDGE, 12.9424, 77.5282, 6.8f),
    RailGeoFeature("rob_mas_gst", "Tambaram GST Hwy ROB", "Chennai Beach · Tambaram", RailGeoFeatureType.ROAD_OVERBRIDGE, 12.9284, 80.1222, 7.0f),
    RailGeoFeature("rob_jp_nh48", "Ajmer-Jaipur NH-48 ROB", "Jaipur · Phulera", RailGeoFeatureType.ROAD_OVERBRIDGE, 26.9254, 75.7452, 7.0f),

    // --- Mountain & Ghat Viaducts ---
    RailGeoFeature("gv_bhor_ghat", "Bhor Ghat Viaduct", "Karjat · Lonavala (1:37 Grade)", RailGeoFeatureType.GHAT_VIADUCT, 18.7654, 73.3682, 5.2f),
    RailGeoFeature("gv_thal_ghat", "Thal Ghat Viaduct", "Kasara · Igatpuri Climb", RailGeoFeatureType.GHAT_VIADUCT, 19.6854, 73.5322, 5.4f),
    RailGeoFeature("gv_dudhsagar", "Dudhsagar Falls Viaduct", "Braganza Ghat · Goa/Karnataka", RailGeoFeatureType.GHAT_VIADUCT, 15.3144, 74.3142, 4.8f),
    RailGeoFeature("gv_panvalnadi", "Panvalnadi Tall Viaduct", "Ratnagiri · 64 m Piers (Konkan)", RailGeoFeatureType.GHAT_VIADUCT, 16.9964, 73.3742, 5.0f),
    RailGeoFeature("gv_kalka_barog", "Barog Heritage Viaduct", "Kalka-Shimla Narrow Gauge", RailGeoFeatureType.GHAT_VIADUCT, 30.8884, 77.0822, 5.2f),
    RailGeoFeature("gv_nilgiri_coonoor", "Coonoor Rack Viaduct", "Nilgiri Mountain Railway", RailGeoFeatureType.GHAT_VIADUCT, 11.3454, 76.7982, 5.4f),
    RailGeoFeature("gv_darjeeling_batasia", "Batasia Spiral Loop", "Darjeeling Himalayan Railway", RailGeoFeatureType.GHAT_VIADUCT, 27.0164, 88.2482, 5.2f),
  )

  fun projectFeaturesOntoRoute(
    polyline: List<GeoPoint>,
    cumulativeMeters: DoubleArray,
    maxSnapDistanceMeters: Double = 16_000.0,
  ): List<ProjectedGeoFeature> {
    if (polyline.size < 2 || cumulativeMeters.isEmpty()) return emptyList()
    val totalMeters = cumulativeMeters.last()
    if (totalMeters <= 100.0) return emptyList()

    val projected = allFeatures.mapNotNull { feature ->
      val proj = TrackInterpolator.projectPointOntoPolyline(
        polyline = polyline,
        cumulativeMeters = cumulativeMeters,
        lat = feature.latitude,
        lon = feature.longitude,
      )
      if (proj.distanceToTrackMeters <= maxSnapDistanceMeters) {
        ProjectedGeoFeature(
          feature = feature,
          routeMeters = proj.progressRatio.toDouble() * totalMeters,
          distanceToTrackMeters = proj.distanceToTrackMeters,
        )
      } else {
        null
      }
    }.sortedBy { it.routeMeters }

    // Ensure sequential features along coarse waypoints maintain realistic visual spacing (>= 260m)
    val spaced = ArrayList<ProjectedGeoFeature>(projected.size)
    var lastM = -1000.0
    projected.forEach { item ->
      val adjustedM = if (abs(item.routeMeters - lastM) < 260.0) lastM + 260.0 else item.routeMeters
      lastM = adjustedM
      spaced.add(item.copy(routeMeters = adjustedM.coerceIn(0.0, totalMeters)))
    }
    return spaced
  }

  fun computeTerrainProfile(
    latitude: Double,
    longitude: Double,
    elevationMeters: Int,
    corridorId: String,
    corridorName: String,
  ): TerrainProfile {
    val tag = ("$corridorId $corridorName").lowercase()
    val isHimalayan = latitude >= 31.2 && longitude in 73.8..79.2 ||
      tag.contains("usbrl") || tag.contains("kashmir") || tag.contains("kalka") ||
      tag.contains("shimla") || tag.contains("katra")
    if (isHimalayan) {
      return TerrainProfile(hillIntensity = 1.0f, regionLabel = "Himalayan Foothills")
    }

    val isEasternHills = (latitude >= 26.8 && longitude >= 87.9) ||
      (latitude in 23.0..27.5 && longitude >= 92.2) ||
      tag.contains("darjeeling") || tag.contains("lumding") || tag.contains("agartala")
    if (isEasternHills) {
      return TerrainProfile(hillIntensity = 0.90f, regionLabel = "Eastern Hills & Valleys")
    }

    val isWesternGhats = (latitude in 9.5..20.1 && longitude in 73.1..74.9 && elevationMeters >= 45) ||
      (latitude in 11.1..11.65 && longitude in 76.55..77.15) ||
      tag.contains("konkan") || tag.contains("ghat") || tag.contains("dudhsagar") ||
      tag.contains("braganza") || tag.contains("nilgiri")
    if (isWesternGhats) {
      return TerrainProfile(hillIntensity = 0.86f, regionLabel = "Western Ghats Escarpment")
    }

    val isDeccanOrVindhyaUpland = elevationMeters >= 340 ||
      (latitude in 14.5..24.5 && longitude in 74.8..82.5 && elevationMeters >= 260)
    if (isDeccanOrVindhyaUpland) {
      val scaled = ((elevationMeters - 240f) / 480f).coerceIn(0.28f, 0.62f)
      return TerrainProfile(hillIntensity = scaled, regionLabel = "Plateau Ridges")
    }

    return TerrainProfile(hillIntensity = 0.0f, regionLabel = "Open Alluvial Plains")
  }
}
