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
| Live station board w/ delays & platforms | Yes | Yes (busy stations) | Have + **Official (NTES)** | Stations tab; NTES `TrainsAtStationJson` board toggle (patch `0002`) renders LIVE rows through the same `StationBoardEntry` UI |
| Trains between stations | Yes | Via map search | **Official (NTES)** | Explore → "Trains Between" section (`TrainsBetweenSection.kt`), direct `TrainBtwStnJson` search |
| Timetables, halts, coach order | 13,000 trains | Yes | Have (5,177+ synced) | Room catalog + TrainDetailSheet; NTES `GetTrainSchedule` available through the same client |
| Coach position (per-run) | Yes | Yes | Have + **Official (NTES)** | CoachMapView renders vector rake; NTES ships per-stop `departureCoachPosition` for this run |
| Delay & punctuality stats | Yes | Station delays | Have | DelayHeatmap + 7-day punctuality + telemetry_observations history |
| Cancelled / diverted / rescheduled list | Yes (123/88/129) | Partial | **Official (NTES)** | `getTrainExceptions` per train (`TrainExcpInfo`); catalog `TrainExceptionType` badges in Radar & detail |
| PNR status | Yes | No | Have (cached/custom API) | Explore → PNR; genuine IRCTC PNR is captcha-gated upstream — kept honest via custom API contract (roadmap note below) |
| Seat availability / fare enquiry | Yes | No | Roadmap | Requires IRCTC (captcha-gated) or a licensed aggregator; deliberately not faked |
| Trip planner (multi-city) | Yes | No | Have | Explore → Multi-Leg Trip (two-hop itineraries from catalog) |
| Community chat | Yes | No | Roadmap | Needs a backend service; no fake data possible for chat |
| Trains / stations / locomotive directories | Yes | Partial | Have | Explore search (FTS4) + Photo Archive locomotive category |
| "Fastest now" / "Longest routes" | No | Yes | Have | Radar filters (`RadarFilter.FASTEST_NOW`, `LONGEST_ROUTES`) |
| "Busy stations" | No | Yes | Have (improvable) | Radar filter; can later rank by live `nextStationCode` frequency |
| "Surprise me" | No | Yes | Roadmap (small) | One-tap random landmark/city jump using existing `startScenicReplay` |
| Rail Passport / My journeys | No | Yes | Have (deeper) | Passport tab: GPS-verified journey log, spotted stations, zone badges, alarms |
| Photo archive / Daily photo | No | Yes (294) | Have | Explore → Photo Archive (curated + Wikimedia CC hydration) |
| Mystery station game | No | Yes | Have (original twist) | Explore → Daily Mystery with streaks + clue system |
| Search or ask the map | No | Yes | Have | `NaturalLanguageRailQuery` — offline NL query for trains/rivers/places |
| 7-day map replay | No | Yes | Roadmap | Needs historical frame store; telemetry table already records daily observations |
| Developer REST API | Yes (paid tiers) | No | N/A | RailRadar is a client app; its open-data export (FileProvider) covers sharing |
| Native 3D cab ride, satellite 3D, cinema engine | No | No | **RailRadar exclusive** | Three.js cinema ride, ESRI/EOX satellite 3D, terrain DEM |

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
  Between (PR)      toggle (patch)    live strip    │
                    (patch 0002)      (patch 0003)  │
```

- **Respectful polling**: live status 20s, board 45s, trains-between 10min,
  exceptions 5min TTLs; one retry on transport drops; no background polling
  loop — all fetches are user-driven.
- **Honesty contract**: official rows carry `Official NTES` provenance labels;
  demo rows stay `DEMO`/`≈ Est`; network failures say "NTES could not be
  reached" instead of degrading estimates into fake live data.
- **Compliance**: read-only enquiry endpoints, no booking actions, no
  personal data; attribution to NTES/CRIS, Government of India is shown
  wherever official data is displayed.

## 3. Deliberate anti-copy choices

1. **NTES first-party instead of a reseller relay** — competitors proxy
   paid aggregators; RailRadar speaks the government enquiry protocol
   directly and labels provenance on every row.
2. **Original section architecture** — "Trains Between" is implemented as a
   native Explore section reusing the app's TactileFilterPill design system,
   not a web-view clone of either competitor's page.
3. **Passport & gamification depth** — GPS-verified journeys, zone badges,
   spotter geofences and daily mystery streaks go beyond both sites' diary
   features.
4. **No captcha circumvention** — PNR, seat and fare enquiry stay behind the
   honest custom-API contract until an official/licensed channel exists.

## 4. Shipped in this change set

- Official NTES engine: wire crypto (vector-tested), client, parsers,
  cached repository, DI wiring.
- Explore → **Trains Between** section, fully wired end-to-end.
- Patches `0001`/`0002`/`0003` (apply with `git am`): official station-board
  toggle, NTES live strip inside the train inspector sheet.
- README data-honesty updates; `NtesWireTest` regression suite.
