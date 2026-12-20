---
version: alpha
name: RailRadar Signal & Cab Instrument
description: Obsidian Carbon Indian Railways telemetry radar and real-time 3D cab instrument viewer with Signal Amber accents.
---

## Overview
RailRadar pairs an Obsidian Carbon (`#0A0F1A`) railway radar canvas with a live Indian Railways Signal & Cab Instrument HUD. Floating telemetry strips and collapsible vertical camera rails use crisp 1px hairline borders with Signal Amber (`#F59E0B`) and Emerald Clearance (`#10B981`) accents.

## Colors
- **Primary Signal Amber (#F59E0B):** Locomotive cab telemetry highlight, route scrubber fill, active railfan camera indicator, and primary CTAs (`#B45309` on light).
- **Clearance Emerald (#10B981):** On-time aspect, live corridor status dot, and active tracking indicator (`#047857` on light).
- **Obsidian Carbon (#0A0F1A / #111827):** High-contrast railway instrument surfaces eliminating glare on night cab views.

```yaml
colors:
  primary: "#F59E0B"
  on-primary: "#0A0F1A"
  accent-signal: "#10B981"
  dark:
    surface: "#0A0F1A"
    surface-elevated: "#111827"
    surface-subtle: "#1B2538"
    on-surface: "#F1F5F9"
    on-surface-muted: "#94A3B8"
    status-ontime: "#10B981"
    status-minor-delay: "#FBBF24"
    status-delayed: "#F87171"
    glass-fill: "rgba(10, 15, 26, 0.84)"
    glass-stroke: "rgba(255, 255, 255, 0.12)"
  light:
    surface: "#F8FAFC"
    surface-elevated: "#FFFFFF"
    surface-subtle: "#E2E8F0"
    on-surface: "#0F172A"
    on-surface-muted: "#475569"
    status-ontime: "#047857"
    status-minor-delay: "#92400E"
    status-delayed: "#B91C1C"
    glass-fill: "rgba(255, 255, 255, 0.88)"
    glass-stroke: "rgba(15, 23, 42, 0.12)"
```

## Typography
Two font families only: **Plus Jakarta Sans** (600/700) for headings and titles, and **Inter** (400/500/600/700) with tabular numerals (`'tnum' on`) for speeds, timestamps, berth numbers, and station codes.

```yaml
typography:
  hero-speed:
    fontFamily: "Inter"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 1.1
    fontFeature: "'tnum' on"
  headline-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 22px
    fontWeight: 700
    lineHeight: 1.2
    letterSpacing: -0.02em
  title-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 1.3
  body-md:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 1.45
    fontFeature: "'tnum' on"
  label-sm:
    fontFamily: "Inter"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 1.2
    fontFeature: "'tnum' on"
```

## Layout & Spacing
Strict 8px spatial rhythm with 16px screen margins and minimum `48px` interactive targets across all map buttons, camera toggles, and navigation items.

```yaml
spacing:
  xs: 4px
  sm: 8px
  md: 16px
  lg: 24px
  touch-min: 48px
```

## Elevation & Depth
Translucent floating cab overlays use 1px hairline strokes instead of heavy drop shadows, preserving contrast over live maps and satellite imagery.

## Shapes
Consistent rounded geometry tuned for handheld readability over high-detail satellite and vector map surfaces.

```yaml
rounded:
  sm: 10px
  md: 16px
  lg: 22px
  full: 9999px
```

## Motion
Damped 3D camera transitions paired with crisp 120ms interactive state transitions honoring `ANIMATOR_DURATION_SCALE`.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: "cubic-bezier(0.2, 0, 0, 1)"
  surface-enter:
    duration: 240ms
    delay: 0ms
    timingFunction: "cubic-bezier(0.2, 0, 0, 1)"
  camera-transition:
    duration: 420ms
    delay: 0ms
    timingFunction: "cubic-bezier(0.2, 0, 0, 1)"
```

## Voice & Content Strategy
Concise, factual railway telemetry terminology. Always distinguish live API feeds (`✓ Live`) from simulated or estimated readings (`DEMO · ≈ Est`).

## Components
Floating cab instrument strips sit on translucent glass with 1px hairline borders, while timetable sheets and corridor lists use solid high-contrast surfaces.

```yaml
components:
  cab-telemetry-strip:
    backgroundColor: "{colors.dark.glass-fill}"
    textColor: "{colors.dark.on-surface}"
    typography: "{typography.body-md}"
    rounded: "{rounded.md}"
    height: "48px"
  radar-bottom-hub:
    backgroundColor: "{colors.dark.surface-elevated}"
    textColor: "{colors.dark.on-surface}"
    typography: "{typography.title-md}"
    rounded: "{rounded.lg}"
  camera-rail:
    backgroundColor: "{colors.dark.glass-fill}"
    textColor: "{colors.primary}"
    typography: "{typography.label-sm}"
    rounded: "{rounded.md}"
    height: "48px"
```

## Do's and Don'ts
- **Do** use tabular numerals (`tnum`) for speeds, ETAs, delays, and train numbers.
- **Do** preserve a minimum `48px` touch target for every interactive control.
- **Do** surface honest `DEMO` / `≈ Est` labels whenever simulated catalog data is displayed.
- **Don't** suppress map attribution controls required by OpenStreetMap, OpenFreeMap, or imagery providers.
- **Don't** show non-functional playback controls during live train following.
