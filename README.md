# RailRadar Android

A pan-India live railway radar and 3D corridor viewer built with Kotlin, Jetpack Compose (Material 3), Room, Ktor, and a unified WebGL2 map engine (`MapLibre GL JS` + `Three.js`).

## Architecture

- **Unified 3D Map Engine** (`app/src/main/assets/mapengine/index.html`): Locally bundled MapLibre GL JS (v5.2.0) and Three.js `CustomLayerInterface` rendering Satellite Hybrid 3D, Street Atlas (day & dark-transformed full Liberty night), and Terrain 3D with AWS Terrarium DEM elevation (automatic flat fallback on tile errors), pinned local OpenMapTiles fallback style (`styles/liberty_fallback.json`), and articulated 3D Indian Railways rakes riding curved OSM tracks.
- **Data & Telemetry Layer**: Room offline database v3 (`trains`, `stations`, FTS4 search, `telemetry_observations`, `journey_logs`, `spotted_stations`, `destination_alarms`, `pnr_records`, `mystery_progress`) backed by the authentic bundled catalog (**228 real trains + reversed Up/Down return pairs**, zero synthetic arc inflation). Non-destructive `MIGRATION_2_3` refreshes stale catalog rows while preserving user Passport, alarm, and PNR tables.
- **Official NTES (CRIS) Realtime Layer** (`data/remote/NtesWire.kt`, `NtesClient.kt`, `NtesParsers.kt`, `data/repository/NtesRepositoryImpl.kt`): direct, first-hand integration with the National Train Enquiry System mobile enquiry endpoint (`enquiry.indianrail.gov.in/crisns/AppServAnd`) operated by CRIS for Indian Railways — the same source the official NTES app uses, with no third-party reseller in between. AES-128-CBC wire format verified against cross-language test vectors (`NtesWireTest`). Officially served today: live run status (`ShowFullRunJson`), station boards (`TrainsAtStationJson`), trains between stations (`TrainBtwStnJson`), dated run instances (`GetTrainInstance`), train search (`FindTrainJson`) and cancellation/diversion/reschedule alerts (`TrainExcpInfo`). Short-TTL caching keeps the gov endpoint respected; failures surface honest messages instead of fake live data.
- **Custom API Contract (Optional)**: Configure an HTTPS base URL (and optional Bearer token, AES/GCM-encrypted via Android Keystore) in **Settings**:
  - `GET <base>` returning `List<RemoteTrainTelemetryDto>` (supports `ETag` / `If-None-Match` 304 health checks).
  - `GET <base>/pnr/<10-digit-pnr>` returning `RemotePnrDto`.

## Vendored Map Engine Assets & Upgrade Path

| Asset | Version / Origin | SHA-256 |
| :--- | :--- | :--- |
| `mapengine/maplibre-gl.js` | MapLibre GL JS `v5.2.0` (3-Clause BSD) | `2670be9f8f920ce4d2d7cead9c05e1e7972c97a961eff81022b8f60b342b20b9` |
| `mapengine/maplibre-gl.css` | MapLibre GL JS `v5.2.0` | `792ac997dcf6ae6f643eb4e2dee4630c85e7056526bd8fb85ffe83c67d6c41b4` |
| `mapengine/three.min.js` | Three.js legacy UMD build (r150–r159; MIT) | `170c6789f43217c96b3170f4b42fafe135de7f7cd48497a4218f9757ee1d49fa` |
| `mapengine/styles/liberty_fallback.json` | Pinned OpenMapTiles fallback snapshot | Regenerate intentionally alongside style updates |

To upgrade vendored assets, download the pinned npm releases, update the files under `app/src/main/assets/mapengine/`, refresh the SHA-256 table above, and verify `ALLOWED_ENGINE_ASSETS` in `UnifiedMapEngineView.kt`.

## Simulation, Licensing, Storage & Data Honesty Disclaimer

- **Demo vs Live**: Without any official feed, RailRadar runs the bundled **India Corridor Simulator (Demo)**. Positions, delays, platform numbers (`≈`), punctuality observations, and fallback PNR lookups are clearly badged **`DEMO`** / **`≈ Est`**. When the **official NTES (CRIS)** feed answers (live status, station boards, trains between), badges switch to **`Official NTES`** / **`✓ Live`**; a user-configured HTTPS endpoint also flips the radar to **`✓ Live`**.
- **Attribution & Satellite License Warning**: Map attribution is displayed via the compact bottom-right control (offset above bottom sheets/HUD docks) and **Map Data & Attribution** dialog (`© OpenStreetMap contributors (ODbL)`, `OpenFreeMap`, `Tiles © Esri, Maxar, Earthstar Geographics`, `AWS Terrain Tiles / Terrarium`). **Official realtime data**: National Train Enquiry System (NTES) via the CRIS mobile enquiry API, Government of India — displayed with explicit source labels wherever used. **DEV WARNING**: Anonymous Esri World Imagery is enabled for development testing only — public Play Store distribution of Satellite 3D requires switching to a licensed ArcGIS or imagery provider key.
- **Storage Security Posture**: Custom API keys are AES/GCM-encrypted via Android Keystore and excluded from backups (`allowBackup="false"`). Local Room tables (`pnr_records`, `journey_logs`, `destination_alarms`) are currently stored in app-private unencrypted SQLite on device.
- **Location Privacy**: Arrival proximity alerts operate inside `JourneyForegroundService` while active journey tracking is running (no `ACCESS_BACKGROUND_LOCATION` permission is declared).

## Build & Test

```bash
./gradlew :app:compileDebugKotlin --no-daemon
./gradlew :app:testDebugUnitTest --no-daemon
```
