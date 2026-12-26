# RailRadar Feature Parity & Realtime Data Map

Cross-check of RailRadar (this app) against the two leading Indian rail-tracking
websites — **railradar.in** and **trainradar.co.in** — plus the official-data
integration that now backs every realtime surface.

Legend: **Have** = shipped in-app · **Official** = backed by the NTES (CRIS)
Government source · **Roadmap** = designed, needs external dependency.

## 1. Feature matrix

| Feature | railradar.in | trainradar.co.in | RailRadar | Where it lives / how it is original |
| :--- | :---: | :---: | :---: | :--- |
| Live train tracking on map | GPS crowdsourced | 2,413 trains | Have (5,177+ trains) | Radar tab, unified WebGL2 engine; crowd GPS via OnBoardGpsTracker + telemetry feed |
| Official realtime run status | Proprietary API | OSM+board data | **Official (NTES)** | `NtesRepositoryImpl.getActiveRunStatus` → `ShowFullRunJson`; wired into Explore "Trains Between" results |
| Live station board w/ delays & platforms | Yes | Yes (busy stations) | Have + **Official (NTES)** | Stations tab (`2h/4h/6h/8h` windows); NTES `TrainsAtStationJson` board toggle renders LIVE rows through the same `StationBoardEntry` UI |
| Trains between stations | Yes | Via map search | **Official (NTES)** | Explore → "Trains Between" section (`TrainsBetweenSection.kt`), direct `TrainBtwStnJson` search |
| Timetables, halts, coach order | 13,000 trains | Yes | Have (5,177+ synced) | Room v7 catalog (`train_halts` + streaming `JsonReader`) + TrainDetailSheet; NTES `GetTrainSchedule` available through the same client |
| Coach position (per-run) | Yes | Yes | Have + **Official (NTES)** | CoachMapView renders vector rake; NTES ships per-stop `departureCoachPosition` for this run |
| Delay & punctuality stats | Yes | Station delays | Have (no fake history) | DelayHeatmap + `telemetry_observations` history (today-only when live; zero fabricated day offsets) |
| Cancelled / diverted / rescheduled list | Yes (123/88/129) | Partial | **Official (NTES)** | User-driven `getTrainExceptions` per hub (`TrainExcpInfo`); catalog `TrainExceptionType` badges in Radar & detail |
| PNR status | Yes | No | Have (custom/`api.railradar.in/v1` + Clipboard/SMS + Official handoff) | Explore → PNR (`GET /v1/pnr/{pnr}` envelope parser, auto-refresh 60s, ON_RESUME clipboard auto-detect chip, on-device IRCTC SMS/ticket parser, DPDP middle-digit masking `12****7890`, clipboard pre-copy handoff to IRCTC/RailOne/`indianrail.gov.in`) |
| Seat availability / fare enquiry | Yes | No | **Official Gov Handoff + 60-day ARP** | Per-class Tatkal-capped formula estimator (`FORMULA EST ±₹20`, `1A` Tatkal N/A), 60-day ARP calendar with Tatkal IST windows, smart sort (`Default`/`Fastest`/`Earliest`), and 1-tap launch to official `indianrail.gov.in` Fare Enquiry & IRCTC Reservation Charts |
| Official gov services hub & 139 | Partial | No | **Have (RailRadar Hub)** | `OfficialRailServicesSheet`: NTES, IRCTC, RailOne (replaces discontinued UTS), RailMadad, eCatering (plus meal-stop badges on upcoming halts), Tourism, Retiring Rooms, Parcel, Air, NRM & `ACTION_DIAL` 139 |
| Trip planner (multi-city) | Yes | No | Have | Explore → Multi-Leg Trip (two-hop itineraries from catalog) |
| Community chat | Yes | No | Roadmap | Needs a backend service; no fake data possible for chat |
| Trains / stations / locomotive directories | Yes | Partial | Have (Aliases + Fuzzy + Voice) | Explore search (FTS4) + colloquial/legacy Indian city aliases (`StationAliases`), bounded Levenshtein typo fallback, and `RecognizerIntent` voice search |
| "My Seat Guide" coach map | Partial | No | **Have (RailRadar)** | `CoachMapView`: reverse coach flip + berth grid + **My Seat Guide** card (berth name, window/aisle, charging bay socket hint, door/washroom proximity) |
| "Fastest now" / "Longest routes" | No | Yes | Have | Radar filters (`RadarFilter.FASTEST_NOW`, `LONGEST_ROUTES`) |
| "Busy stations" | No | Yes | **Have (frequency-ranked)** | `RadarFilter.BUSY_STATIONS` ranks active trains by `nextStationCode` frequency |
| "Surprise me" | No | Yes | **Have** | Radar top bar (`RadarViewModel.surpriseMeTrain`) picks a random active train/corridor |
| Rail Passport / My journeys | No | Yes | Have (deeper) | Passport tab: GPS-verified journey log, spotted stations, zone badges, alarms |
| Photo archive / Daily photo | No | Yes (294) | Have | Explore → Photo Archive (curated + Wikimedia CC hydration) |
| Mystery station game | No | Yes | Have (original twist) | Explore → Daily Mystery with streaks + clue system |
| Search or ask the map | No | Yes | Have | `NaturalLanguageRailQuery` — offline NL query for trains/rivers/places |
| 7-day map replay | No | Yes | Roadmap | Needs historical frame store; telemetry table already records daily observations |
| Developer REST API | Yes (paid tiers) | No | N/A | RailRadar is a client app; its open-data export (FileProvider) covers sharing |
| Native 3D cab ride, satellite 3D, cinema engine | No | No | **RailRadar exclusive** | Three.js cinema ride, EOX Sentinel-2 default (optional dev Esri) satellite 3D, terrain DEM |

## 2. Official realtime data flow

```
NTES mobile API (CRIS)                        RailRadar
enquiry.indianrail.gov.in
  /crisns/AppServAnd
        ▲   POST {"jsonIn": md5#AES}          NtesClient (Ktor/OkHttp)
        └──────────────────────────────────── NtesWire (AES-128-CBC + MD5 sig)
                                              NtesParsers (pure parsers, fixture-tested)
                                                      │
                        ┌─────────────────────────────┤
                 NtesRepositoryImpl ── TTL cache ── offline guard
                        │                             │
        ┌───────────────┼────────────────┐            │
  Explore: Trains   Stations: board   TrainDetail:  │
  Between           toggle            live strip    │
```

- **Respectful polling**: live status 20s, board 45s, trains-between 10min,
  exceptions 5min TTLs; bounded cache (120 entries); `callTimeout(25s)` with
  jittered retry on transport drops; no automatic cold-start hub burst.
  Bare `https://api.railradar.in/v1` endpoints are never polled every 15s in
  the background (protects the 500 req/mo free tier).
- **Honesty contract**: official rows carry `Official NTES` provenance labels;
  demo rows stay `DEMO`/`≈ Est`; network failures say "NTES could not be
  reached" instead of degrading estimates into fake live data.
- **Compliance**: read-only enquiry endpoints, no booking actions, no
  personal data; attribution to NTES/CRIS, Government of India is shown
  wherever official data is displayed.

## 3. Deliberate anti-copy choices

1. **NTES first-party + Official Gov Apps Hub** — competitors proxy
   paid aggregators; RailRadar queries NTES directly and routes CAPTCHA-gated
   flows (PNR, booking, charts, unreserved/UTS→RailOne, RailMadad, eCatering,
   helpline 139) straight to official CRIS/IRCTC apps & government portals.
2. **Original section architecture** — "Trains Between" is implemented as a
   native Explore section reusing the app's TactileFilterPill design system,
   not a web-view clone of either competitor's page.
3. **Passport & gamification depth** — GPS-verified journeys, zone badges,
   spotter geofences and daily mystery streaks go beyond both sites' diary
   features.
4. **No captcha circumvention** — PNR, seat and fare enquiry stay behind the
   honest custom-API contract or official gov handoff.

## 4. Non-Affiliation Notice

RailRadar is an independent open-source app and is not affiliated with Indian
Railways, CRIS, IRCTC, or Orthar Technologies (`railradar.in` /
`in.railradar.trainrunning`).
