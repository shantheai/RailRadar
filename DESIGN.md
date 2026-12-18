---
version: alpha
name: RailRadar Dark Atlas & 3D Cab
description: Dark atmospheric railway radar and real-time 3D train viewer with selective frosted glass controls.
---

## Overview
RailRadar uses a dark atmospheric relief atlas by default so live isometric train markers, glowing national borders, and 3D rolling stock command full attention without bright map glare. Floating HUD elements use dark translucent frosted glass with crisp 1px specular rims, while data sheets stay solid and legible.

## Colors
- **Primary Action (#3B82F6):** Electric transit blue reserved for play/pause FAB, active camera selection, scrubber fill, and primary CTAs.
- **Signal Amber (#F59E0B):** Live telemetry highlight, active train accent, and electrified trunk emphasis.
- **Status Semantic (WCAG AA >= 4.5:1):** On-Time (#10B981), Minor Delay (#FBBF24), Delayed/Cancelled (#F87171) on dark surfaces (#0B1324 / #131E33).

```yaml
colors:
  primary: "#3B82F6"
  on-primary: "#FFFFFF"
  accent-signal: "#F59E0B"
  dark:
    surface: "#0B1324"
    surface-elevated: "#131E33"
    surface-subtle: "#1C2942"
    on-surface: "#F1F5F9"
    on-surface-muted: "#94A3B8"
    status-ontime: "#10B981"
    status-minor-delay: "#FBBF24"
    status-delayed: "#F87171"
    glass-fill: "rgba(15, 23, 42, 0.78)"
    glass-stroke: "rgba(255, 255, 255, 0.14)"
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
Two font families only: **Plus Jakarta Sans** (600/700) for headings and titles, and **Inter** (400/500/600/700) with tabular numerals (`"tnum" 1`) for body copy, speeds, timestamps, and station codes. Three body sizes below the hero: 16px, 14px, 12px.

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
Strict 8px spatial rhythm with 16px screen margins and minimum 48dp touch targets across all map buttons, camera toggles, and navigation items.

```yaml
spacing:
  xs: 4px
  sm: 8px
  md: 16px
  lg: 24px
  touch-min: 48px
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

## Components
Floating HUD controls sit on translucent dark glass with 1px specular borders, while bottom sheets and lists remain solid high-contrast surfaces.

```yaml
components:
  glass-pill:
    surface: "glass-fill"
    border: "1px solid glass-stroke"
    radius: "full"
    minHeight: "48dp"
  radar-bottom-sheet:
    surface: "surface-elevated"
    border: "1px solid glass-stroke"
    radius: "lg"
  camera-strip:
    surface: "glass-fill"
    activeBackground: "surface-subtle"
    activeTint: "primary"
    minHeight: "48dp"
```
