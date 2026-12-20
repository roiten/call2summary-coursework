---
name: "Call2Sum Harmony"
description: "Clean, high-legibility light-mode design system inspired by Huawei EMUI and HarmonyOS Design for on-device call recording, transcription, and AI summarization."
---

## Overview

Call2Sum Harmony translates the **Huawei EMUI / HarmonyOS Design** philosophy into an offline, privacy-first call transcription and AI summary experience. The interface relies on a calm, monochrome **white–gray–black** palette (`#F5F5F7` canvas, `#FFFFFF` surfaces, `#1A1A1A` primary ink and controls), reserving **HarmonyOS Blue** (`#0A59F7`) strictly for active navigation menu icons.

The target audience is Russian-speaking Android users who want effortless, trustworthy access to what was agreed on a phone call—amounts, dates, addresses, and action items—without cloud uploads or visual clutter. Every screen feels native, fast, and calm, echoing the Huawei Phone app's clean call-log hierarchy and EMUI's card-based information architecture.

## Colors

The palette is monochrome **white–gray–black**: pure white `#FFFFFF` surfaces, neutral cool-gray canvas (`#F5F5F7`) and containers (`#E6E8EB`), and crisp charcoal-black (`#1A1A1A`) for primary controls, switches, and emphasis. **HarmonyOS Blue** (`#0A59F7`) is reserved exclusively for active menu icons.

- **Primary (`#1A1A1A`) & Active Menu Accent (`#0A59F7`):** Primary controls, active toggles, and emphasis use crisp charcoal-black (`#1A1A1A`); active navigation menu icons use HarmonyOS Blue (`#0A59F7`).
- **Neutral Surfaces:** Pure white `#FFFFFF` cards sit on a neutral light-gray canvas (`#F5F5F7`) so sections separate naturally without heavy borders or drop shadows.
- **Semantic Status Colors:** Red (`#BA1A1A`) is reserved strictly for failed files and destructive actions. Green (`#237A47`) and Amber (`#B25E09`) provide restrained status accents.

```yaml
colors:
  harmony-blue: "#0A59F7"
  harmony-canvas: "#F5F5F7"
  harmony-green: "#237A47"
  harmony-green-soft: "#E6F4EC"
  harmony-amber: "#B25E09"
  harmony-amber-soft: "#FEF3E6"
  light:
    primary: "#1A1A1A"
    on-primary: "#FFFFFF"
    primary-container: "#EAECEF"
    on-primary-container: "#1A1A1A"
    secondary: "#52555E"
    on-secondary: "#FFFFFF"
    secondary-container: "#F1F2F4"
    on-secondary-container: "#1A1A1A"
    tertiary: "#942B00"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#FFEDE8"
    on-tertiary-container: "#5D1800"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#93000A"
    background: "#F5F5F7"
    on-background: "#141414"
    surface: "#FFFFFF"
    surface-dim: "#DCDFE4"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F7F7F8"
    surface-container: "#F1F2F4"
    surface-container-high: "#E6E8EB"
    surface-container-highest: "#DCDFE4"
    on-surface: "#141414"
    surface-variant: "#E6E8EB"
    on-surface-variant: "#5C5F66"
    outline: "#70737B"
    outline-variant: "#E5E7EB"
    inverse-surface: "#1E1E1E"
    inverse-on-surface: "#F5F5F5"
    inverse-primary: "#D4D4D8"
  dark:
    primary: "#B5C4FF"
    on-primary: "#00287D"
    primary-container: "#0A59F7"
    on-primary-container: "#E4E7FF"
    secondary: "#B5C4FF"
    on-secondary: "#112B70"
    secondary-container: "#2C4287"
    on-secondary-container: "#9DB2FF"
    tertiary: "#FFB59E"
    on-tertiary: "#5D1800"
    tertiary-container: "#BE3900"
    on-tertiary-container: "#FFE2DA"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#93000A"
    on-error-container: "#FFDAD6"
    background: "#11131C"
    on-background: "#E1E1EE"
    surface: "#11131C"
    surface-dim: "#11131C"
    surface-bright: "#373943"
    surface-container-lowest: "#0C0E16"
    surface-container-low: "#191B24"
    surface-container: "#1D1F28"
    surface-container-high: "#272A33"
    surface-container-highest: "#32343E"
    on-surface: "#E1E1EE"
    surface-variant: "#434656"
    on-surface-variant: "#C3C5D8"
    outline: "#8D90A2"
    outline-variant: "#434656"
    inverse-surface: "#E1E1EE"
    inverse-on-surface: "#2E303A"
    inverse-primary: "#0050E3"
```

## Typography

HarmonyOS typography prioritizes effortless scannability at a glance—especially in dense call logs, timestamps, and Russian Cyrillic summaries. **Montserrat** anchors large screen titles and section headers with clean geometric clarity, **Commissioner** serves as the high-legibility Humanist sans-serif for call snippets, AI summaries, and settings rows, and **Source Code Pro** renders tabular timestamps and technical metrics.

```yaml
typography:
  display-lg:
    fontFamily: "Montserrat"
    fontSize: 36px
    fontWeight: 600
    lineHeight: 44px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Montserrat"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 36px
    letterSpacing: -0.3px
  headline-lg:
    fontFamily: "Montserrat"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 36px
    letterSpacing: -0.2px
  headline-md:
    fontFamily: "Montserrat"
    fontSize: 22px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: -0.1px
  title-lg:
    fontFamily: "Commissioner"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Commissioner"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Commissioner"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 22px
    letterSpacing: 0px
  body-md:
    fontFamily: "Commissioner"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Commissioner"
    fontSize: 13px
    fontWeight: 400
    lineHeight: 18px
    letterSpacing: 0.1px
  label-lg:
    fontFamily: "Commissioner"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 20px
    letterSpacing: 0.1px
  label-sm:
    fontFamily: "Commissioner"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.2px
  mono-sm:
    fontFamily: "Source Code Pro"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0px
```

## Layout & Spacing

The mobile interface uses a **Fluid Single-Column Grid** tailored for 390px–412px viewports, built on a strict **4px / 8px** base rhythm. Outer page gutters are `16px`, grouped white cards have `16px` internal padding, and `12px` vertical gaps separate distinct card groups on the `#F1F3F5` canvas.

Top bars remain clean and uncluttered—no gradient banners—with a sticky header containing the large screen title and right-aligned utility icons (`44px` minimum touch targets). Primary navigation lives in a full-width docked bottom tab bar with hairline top border and safe-area bottom spacing.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  section: 32px
  page-margin: 16px
```

## Elevation & Depth

Depth follows HarmonyOS **Tonal Layering**: instead of heavy drop shadows or Material 3 purple tints, hierarchy is created by placing crisp `#FFFFFF` cards (`surface`) onto the cool `#F1F3F5` canvas (`background`). Within cards, rows are separated by subtle `1px` inset hairline dividers (`outline-variant`). Sticky headers and docked bottom bars use a clean `1px` hairline border rather than heavy shadows.

## Shapes

EMUI / HarmonyOS uses crisp, restrained corner geometry rather than heavy Material 3 pill rounding. Grouped cards and containers use `8px` (`md`), buttons and filter chips use `6px` (`DEFAULT`), and inline timestamp badges use `4px` (`sm`), reserving `full` strictly for circular icon buttons and toggle thumbs.

```yaml
rounded:
  sm: 4px
  DEFAULT: 6px
  md: 8px
  lg: 12px
  xl: 16px
  full: 9999px
```

## Motion & Micro-interaction

Motion is crisp, responsive, and physical, reflecting HarmonyOS spring-like deceleration without decorative loops. Interactive taps and toggle switches respond within `120ms`, while collapsible sections like the week strip transition smoothly over `220ms`.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 220ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 160ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Tone of voice:** Calm, transparent, and practical. Copy explains local on-device processing plainly without technical jargon ("Работает без интернета", "Только на вашем телефоне").
- **Capitalisation:** Sentence case across all headings, tabs, buttons, and settings items.
- **Numbers & Dates:** Russian locale formatting (`16:01`, `Вчера`, `9 нояб. 2026`, `25 000 ₽`, `2:14`) with `tabular-nums` on all timestamps, durations, and percentages.
- **Action Labels:** Clear, outcome-focused Russian verbs ("Показать фрагмент", "Выбрать папку", "Приостановить").

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **List** → `@components/list.html` — `list-single`, `list-two-line`, `list-leading-icon`, `list-trailing-action`, `list-interactive`, `list-interactive-2`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`
