# RailRadar Android

A pan-India live railway radar and 3D corridor viewer built with Kotlin, Jetpack Compose (Material 3), Room, Ktor, and a unified WebGL2 map engine (`MapLibre GL JS` + `Three.js`).

## Architecture

- **Unified 3D Map Engine** (`app/src/main/assets/mapengine/index.html`): Locally bundled MapLibre GL JS (v5.2.0) and Three.js `CustomLayerInterface` rendering Satellite Hybrid 3D, Street Atlas, and Terrain 3D with AWS Terrarium DEM elevation and articulated 3D Indian Railways rakes riding curved OSM tracks.
- **Data & Telemetry Layer**: Room offline database (`trains`, `stations`, FTS4 search, `telemetry_observations`, `journey_logs`, `spotted_stations`, `destination_alarms`, `pnr_records`, `mystery_progress`) backed by a bundled gzipped catalog expanded across Indian trunk and regional corridors.
- **Custom API Contract (Optional)**: Configure an HTTPS base URL (and optional Bearer token, AES/GCM-encrypted via Android Keystore) in **Settings**:
  - `GET <base>` returning `List<RemoteTrainTelemetryDto>` (supports `ETag` / `If-None-Match` 304 health checks).
  - `GET <base>/pnr/<10-digit-pnr>` returning `RemotePnrDto`.

## Simulation & Data Honesty Disclaimer

Without a custom HTTPS telemetry endpoint configured, RailRadar runs the bundled **India Corridor Simulator (Demo)**. Positions, delays, platform numbers (`≈`), punctuality observations, and fallback PNR lookups are clearly badged **`DEMO`** / **`≈ Est`**. Background station geofencing requires `ACCESS_BACKGROUND_LOCATION`; when unavailable, proximity arrival alerts operate only while active journey tracking is running.

## Build & Test

```bash
./gradlew :app:compileDebugKotlin --no-daemon
./gradlew :app:testDebugUnitTest --no-daemon
```
