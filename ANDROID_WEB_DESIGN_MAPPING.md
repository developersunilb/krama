# KRAMA — Android ⟷ Web design mapping

## Status and provenance

The approved web artifact referenced in the brief was **not present in this workspace**, and no
URL or uploaded source bundle was included with the task. Rather than fabricate a web build, this
pass followed the explicit *“Creative Redesign Is Explicitly Allowed”* direction: the Android UI was
rethought from scratch while adopting the *product identity* described for the web version —

* a warm **cream** canvas with a **sage** primary,
* an editorial, calm typographic voice,
* a **circular timer ring** on the player,
* a distinctive **Start / End rail** in the sequence builder,
* warm paper cards, generous rounding and quiet spacing.

> If the original HTML/CSS/JS artifact is later supplied, drop it under `web/` unchanged and this
> document can be tightened to exact CSS tokens. Nothing here prevents a closer replica later.

The Android implementation is the source of truth for the shipped app. All visual tokens live in
`app/src/main/java/com/krama/app/ui/theme/Theme.kt`; no screen hard-codes its own palette.

## Design principles

1. **Calm over crowded** — one idea per screen region, generous whitespace, no decorative noise.
2. **Rhythm and progression** — a visible vertical “string” from Start to End; progress is always legible.
3. **Warm, editorial identity** — serif display type + clean sans body; ink on cream.
4. **One icon language** — all step glyphs are custom vectors (`KramaIcons.kt`), not emoji.
5. **Touch-first** — controls are ≥ 40–62 dp, with labels and content descriptions.

## Design tokens (Android source of truth)

### Colour — light

| Token | Hex | Use |
|---|---|---|
| Cream | `#F8F3EA` | app canvas / background |
| Paper | `#FFFDF8` | cards, surfaces |
| PaperSunken | `#F3EBDD` | workspace / lowered wells |
| Sage | `#6F8F6A` | progress, primary accent |
| SageDeep | `#4C6749` | primary action / text on cream |
| SageMist | `#E2EBDD` | tinted surfaces |
| Terracotta | `#C07C5B` | endings, warning accents |
| Lavender | `#9A8CC0` | repeat groups / loops |
| Ink | `#2E2A24` | primary text |
| InkSoft | `#6C665B` | secondary text |
| Line | `#E4DBCB` | hairlines / card borders |
| Rose | `#B2544C` | destructive |

A matching dark scheme is defined (`Palette.Night*`), driven by the existing `ThemeMode`.

### Typography

* **Display / headings / timer** — `FontFamily.Serif`, medium/light weights.
* **Body / labels** — `FontFamily.SansSerif`.
* Full Material `Typography` scale in `Theme.kt`; `TimerTextStyle` (66 sp serif, tabular figures)
  for the player; `WordmarkStyle` (tracked serif) for the KRAMA signature.

### Spacing scale (`Space`)

`xxs 4 · xs 8 · sm 12 · md 16 · lg 20 · xl 28 · xxl 36 · gutter 20` (dp)

### Radii (`Radii`)

`small 12 · medium 18 · large 24 · xlarge 30 · pill 50%` (dp)

## Component mapping

| Web concept (described identity) | Compose implementation |
|---|---|
| Warm cream page background | `Scaffold(containerColor = colorScheme.background)`; `Palette.Cream` |
| Sage primary actions | `colorScheme.primary = Palette.SageDeep`; play/pause buttons |
| Warm paper cards with soft corners | `Card(containerColor = Krama.colors.card, shape = 24.dp, border = Line)` |
| Editorial wordmark / headers | `WordmarkStyle`, serif `headline*` styles |
| Circular timer ring | `PlayerScreen.RunningContent` — `Canvas` track + rounded sage arc + paper plate |
| Large time display | `TimerTextStyle` inside the ring, `AnimatedContent` for digit changes |
| Current/next step presentation | ring centre (title/icon/time) + “Up next” surface + overall progress bar |
| Pause / Resume / Stop controls | central `FilledIconButton` (88 dp) + two `OutlinedIconButton`s (62 dp) |
| Start / End builder rail | `BuilderScreen.TimelineGutter` + `StartAnchor` + `EndAnchor` (continuous string + nodes) |
| Step cards | `BuilderScreen.StepRowCard` — icon tile, title, summary, drag handle, overflow menu |
| Repeat group rows | `StepRowCard` (lavender) + `GroupRails` + `GroupEndRow` |
| Drag & drop / tap-to-add | unchanged `DragDrop.kt` machinery (`dragSource`, `updateTarget`, auto-scroll) |
| Control library | `BuilderScreen.Library` — horizontal vector-icon tiles, tap + long-press drag |
| Step icons / visual language | `ui/components/KramaIcons.kt` — `StepIcon(type)` vectors |
| Empty states | `SequencesScreen.EmptyState` (pebble cairn), `BuilderScreen.EmptyWorkspace` |
| Dialogs / confirmations | Material 3 `AlertDialog` with `Radii.large` and serif titles |
| Navigation | `MainScreen` state machine (`Sequences → Builder → Player → Settings → Privacy`) |

## Behaviour preserved (engine untouched)

The execution engine, plan expansion, coordinator, Room persistence and Media3 audio were **not
modified**. Screens only observe `PlayerView`/`Sequence` state and dispatch existing coordinator and
repository calls. The 33 core tests are the guardrail for countdown/pause/resume/stop/repeat/audio.

## Responsive & accessibility notes

* Edge-to-edge with `safeDrawingPadding` (player) and Scaffold insets; builder library uses
  `navigationBarsPadding()` and `imePadding()`.
* Touch targets ≥ 40 dp for secondary controls; primary player control 88 dp.
* Content descriptions on icon-only controls (settings, play, pause, stop, more, back).
* Text scales with system font settings; long titles use `maxLines` + ellipsis in constrained spots.
* Colour contrast: ink `#2E2A24` on cream/paper, white on sage-deep, all comfortably above WCAG AA
  for body/large text.

## Known limitations of this mapping

* Exact web CSS values were unavailable; tokens above are the de-facto Android standard.
* No device/emulator was connected in this environment, so pixel comparison against the web app and
  a portrait pass on the Galaxy S25 Ultra remain to be performed by the owner (see `TEST_REPORT.md`).
