---
version: alpha
name: RailRadar Tactile Instrument
description: High-contrast railway telemetry UI with selective translucent map overlays.
---
## Colors
- Primary: #C2410C (light) / #F59E0B (dark)
- Light Surfaces: #F8FAFC (canvas), #FFFFFF (elevated), #0F172A (ink), #475569 (muted)
- Dark Surfaces: #090E1A (canvas), #11192B (elevated), #F1F5F9 (ink), #94A3B8 (muted)
- Status (WCAG AA >= 4.5:1): On-Time #047857 / #10B981 | Minor Delay #92400E / #FBBF24 | Delayed #B91C1C / #F87171
## Typography
- Headings: Plus Jakarta Sans (700/600, real multi-weight or variable TTF)
- Body & Telemetry: Inter with tabular numerals ("tnum" 1) — 28px hero, 16px title, 14px body, 12px label
## Layout, Elevation & Motion
- 16px screen margins, 8px spacing rhythm, 48dp minimum touch targets.
- Solid tonal surfaces for sheets/lists; selective translucent glass only on floating map overlays.
- Motion: 120ms state change, 240ms surface enter, 420ms cab camera transition.
