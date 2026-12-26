# RailRadar Android

A pan-India live railway radar and 3D corridor viewer built with Kotlin, Jetpack Compose (Material 3), Room, Ktor, and a unified WebGL2 map engine (`MapLibre GL JS` + `Three.js`).

## Architecture

- **Unified 3D Map Engine** (`app/src/main/assets/mapengine/index.html`): Locally bundled MapLibre GL JS (v5.2.0) and Three.js `CustomLayerInterface` rendering Satellite Hybrid 3D (**EOX Sentinel-2 Cloudless** default, CC BY 4.0; optional dev-only Esri toggle), Street Atlas (day & dark-transformed full Liberty night), and Terrain 3D with AWS Terrarium DEM elevation (automatic flat fallback on tile errors), pinned local OpenMapTiles fallback style (`styles/liberty_fallback.json`), and articulated 3D Indian Railways rakes riding curved OSM tracks.
- **Data & Telemetry Layer**: Room offline database **v7** (`trains`, `train_halts`, `stations`, FTS4 search, `telemetry_observations`, `journey_logs`, `spotted_stations`, `destination_alarms`, multi-passenger `pnr_records`, `mystery_progress`) backed by the authentic streaming-loaded bundled catalog (`ir_network_compact.json` — **4,949+ compact real trains / 5,177+ total with curated & return pairs, 8,512+ stations, 348,008 halts**, zero synthetic arc inflation). Non-destructive migrations (`MIGRATION_6_7` and prior steps) preserve user Passport, alarm, and PNR tables.
- **Official NTES (CRIS) Realtime Layer** (`data/remote/NtesWire.kt`, `NtesClient.kt`, `NtesParsers.kt`, `data/repository/NtesRepositoryImpl.kt`): direct enquiry integration with the National Train Enquiry System mobile endpoint (`enquiry.indianrail.gov.in/crisns/AppServAnd`) operated by CRIS for Indian Railways. Supports live run status (`ShowFullRunJson`), station boards (`TrainsAtStationJson`), trains between stations (`TrainBtwStnJson`), dated run instances (`GetTrainInstance`), train search (`FindTrainJson`), and cancellation/diversion/reschedule alerts (`TrainExcpInfo`). Short-TTL bounded caching, `callTimeout(25s)`, no automatic cold-start burst, and jittered retry keep the upstream endpoint respected; failures surface honest messages instead of fabricated live data.
- **Official Gov Railway Apps & Portals Hub** (`core/links/OfficialRailApps.kt`, `feature/links/OfficialRailServicesSheet.kt`): One-tap launcher with automatic clipboard pre-copy for **NTES** (`cris.icms.ntes`), **IRCTC Rail Connect** (`cris.org.in.prs.ima`), **RailOne** (`org.cris.aikyam` — replacing the discontinued `com.cris.utsmobile` UTS app for unreserved/platform/season tickets), **RailMadad** (`cris.railmadad`), **Food on Track / eCatering** (`com.irctc.fot`), **IRCTC Tourism** (`com.irctc.tourism_new`), Reservation Charts, Fare Enquiry, TBIS, Train Schedule, Retiring Rooms, IRCTC Air, Parcel Tracking, National Rail Museum, and unified helpline **139** (`ACTION_DIAL`, never `ACTION_CALL`).
- **Custom / Third-Party Live API Contract (Optional)**: Configure an HTTPS base URL (and optional Bearer token, AES/GCM-encrypted via Android Keystore) in **Settings**:
  - **Custom feed**: `GET <base>` returning `List<RemoteTrainTelemetryDto>` (supports `ETag` / `If-None-Match` 304 checks) and `GET <base>/pnr/<10-digit-pnr>` returning `RemotePnrDto`.
  - **Third-party `api.railradar.in/v1` preset** (independent API, 500 req/mo free tier, `rg_...` Bearer key): supports `GET /v1/pnr/{pnr}` `{success, data, meta}` envelope decoding and health check via `/v1/trains/exceptions/summary`. Bare `api.railradar.in/v1` base URLs are **never** polled every 15s in the background to protect monthly quotas.

## Vendored Map Engine Assets & Upgrade Path

| Asset | Version / Origin | SHA-256 |
| :--- | :--- | :--- |
| `mapengine/maplibre-gl.js` | MapLibre GL JS `v5.2.0` (3-Clause BSD) | `2670be9f8f920ce4d2d7cead9c05e1e7972c97a961eff81022b8f60b342b20b9` |
| `mapengine/maplibre-gl.css` | MapLibre GL JS `v5.2.0` | `792ac997dcf6ae6f643eb4e2dee4630c85e7056526bd8fb85ffe83c67d6c41b4` |
| `mapengine/three.min.js` | Three.js legacy UMD build (r150–r159; MIT) | `170c6789f43217c96b3170f4b42fafe135de7f7cd48497a4218f9757ee1d49fa` |
| `mapengine/styles/liberty_fallback.json` | Pinned OpenMapTiles fallback snapshot | Regenerate intentionally alongside style updates |

To upgrade vendored assets, download the pinned npm releases, update the files under `app/src/main/assets/mapengine/`, refresh the SHA-256 table above, and verify `ALLOWED_ENGINE_ASSETS` in `UnifiedMapEngineView.kt`.

## Disclaimer, Licensing, Storage & Data Honesty

- **Non-Affiliation & Trademark Notice**: This repository is an **independent, open-source hobby project** and is **NOT affiliated with, endorsed by, or connected to Indian Railways, CRIS, IRCTC, or Orthar Technologies (`railradar.in` / Play Store app `in.railradar.trainrunning`)**. All government names, app identifiers, and portals belong to their respective owners.
- **Demo vs Live**: Without an active live feed, RailRadar runs the bundled **India Corridor Simulator (Demo)**. Positions, delays, platform numbers (`≈`), and estimates are clearly badged **`DEMO`** / **`≈ Est`**. Official NTES responses carry **`Official NTES`** / **`✓ Live`**, and configured HTTPS API responses carry **`✓ Live`**. Historical charts never fabricate synthetic past-day offsets.
- **Attribution & Satellite License**: Default Satellite 3D imagery uses **EOX Sentinel-2 Cloudless** (`© EOX IT Services GmbH, CC BY 4.0`). Map attribution is surfaced in the bottom-right control and **Map Data & Attribution** dialog (`© OpenStreetMap contributors (ODbL)`, `OpenFreeMap`, `AWS Terrain Tiles / Terrarium`, and optional Esri notice). **DEV WARNING**: Switching to Esri World Imagery is for development testing only — public distribution requires a licensed ArcGIS or imagery provider key.
- **Storage Security Posture**: Custom API keys are AES/GCM-encrypted via Android Keystore and excluded from backups (`allowBackup="false"`). PNRs are masked (`12****7890`) in chips, toasts, error strings, and saved cards by default (tap **Show** to reveal). Local Room tables (`pnr_records`, `journey_logs`, `destination_alarms`) are stored in app-private unencrypted SQLite on device.
- **Location Privacy**: Arrival proximity alerts operate inside `JourneyForegroundService` while active journey tracking is running (no `ACCESS_BACKGROUND_LOCATION` permission is declared).
- **CI Signing Note**: GitHub Actions signs release APKs with `KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` when configured; otherwise it falls back to an ephemeral key (which prevents in-place upgrades across builds until persistent secrets are configured).

## Build & Test

```bash
./gradlew :app:compileDebugKotlin --no-daemon
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:lintDebug --no-daemon
```
