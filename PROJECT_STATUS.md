# KRAMA — Project status

Version: 0.2.0-mvp (versionCode 2) · branch `krama-v2`

This is a ground-up rewrite. The previous `main` was a ~190-line scaffold: a placeholder screen, a stub engine with no timing, and a broken Gradle wrapper (the `gradlew` file was 27 bytes and the wrapper jar was missing).

## What is implemented

| Area | Status |
|---|---|
| Execution engine (countdown, wait, count-up, bell strikes, audio, vibration, stop-audio, end, nested repeats) | Done; unit tested |
| Pause / resume / skip / stop, with no drift and catch-up after the process is killed | Done; unit tested |
| ExecutionCoordinator: one app-wide authority, persisted in Room, restored on start | Done |
| Foreground service, notification with Pause/Resume and Stop, wake lock only while running | Done |
| Sequences screen: cards, search, running banner, duplicate, delete with confirmation, empty state | Done |
| Drag-and-drop builder: hold to drag from the library or reorder; drop into or out of repeat groups (up to 3 levels); auto-scroll; undo; per-step editor sheet; Move up/down fallback | Done |
| Player: big timer ring, rounds, up next, overall progress, Pause/Resume, Stop (optional confirm), Next/Done, completion screen | Done |
| Synthesised offline bells (5); Media3 playback of files picked with Android's file picker; persistable URI permissions released when no longer used | Done |
| Settings: theme, default bell and volume, haptics, keep screen on, confirm stop, JSON export/import (validated, never overwrites), about, privacy | Done |

## Verification so far

- **Core unit tests: 33 tests, all passing** (run locally with Kotlin 2.0.21 and JUnit 4.13.2). They include:
  - 10 s countdown shows 10 → 9 → … → 1, then moves on
  - pause holds its value past the original end time
  - resume continues from the paused value
  - stop is final
  - nested repeat order
  - catch-up drops stale bells
  - state survives a JSON round trip
  - import validation and clamping
  - builder move/nest rules
- **App module: not compiled in the development environment.** That workspace could not reach Google's Maven repository. Instead, every app file was reviewed independently against the exact library versions. The review found no compile errors and four runtime issues, all fixed:
  1. A sequence finishing on its own didn't clean up.
  2. Audio interruptions could stall a step.
  3. Restoring in the background had no foreground service.
  4. Each visit to the builder leaked a view model.
- **The first real build will happen on your machine or in GitHub Actions.** Report any compile error and it will be fixed quickly.

## Device test checklist (Samsung Galaxy S25 Ultra)

Install: copy `app-debug.apk` to the phone, open it, and allow "Install unknown apps" for your file manager when asked. If an older KRAMA build is installed with a different signing key, Android will refuse the update; uninstall the old build first. The old build contained no saved data worth keeping.

| # | Test | Expected |
|---|---|---|
| A | Launch "Quick test" (seeded) | Player shows 0:10, counts 0:09 … 0:01, bell rings, completion screen appears |
| B | Launch, wait ~3 s, Pause, wait 10 s, Resume | Time stays at ~0:07 while paused, continues from ~0:07 after resume |
| C | Launch, tap Stop (confirm) | Returns to the Sequences screen inside KRAMA, notification disappears |
| D | Right after C, launch again | Starts normally; no "already running" message |
| E | Open player | Exactly one navigation control (“⌄ Sequences”); Stop returns automatically |
| F | Create and save a sequence, swipe KRAMA away from recents, reopen | Sequence is still there and launches correctly |
| G | Launch "Morning sit", press Back | Sequences screen shows a "Running" banner; tapping Play on another sequence offers Open player or Stop it and start this |
| H | Launch, lock the screen for 1–2 min, unlock | Bells rang on time; player shows the right position |
| I | Builder: hold a library control and drag it into a Repeat group; drag a step out | Insertion line follows the finger; the drop lands where the line was |
| J | Add Play audio, pick an MP3, run it; then during playback receive a call | Audio plays; the sequence pauses during the call and resumes after |
| K | Notification Pause/Resume and Stop buttons | Work, and the player reflects them |
| L | Settings → Export, then Import the same file | Sequences are added as copies; existing ones are unchanged |

## Known limitations

- **Force-stop or reboot ends a running sequence.** That is by design; Android gives no reliable way to continue.
- **Audio interruptions pause the whole sequence.** A transient interruption, such as a call, resumes it automatically. Unplugging headphones or another media app taking over does not.
- **Countdown-only sequences also use the `mediaPlayback` service type.** Google Play review may question this before publishing. A `specialUse` declaration is the alternative.
- **The status bar icon colour follows the system theme**, not KRAMA's own theme setting.
- **Infinite repeat is not supported**, which avoids accidental endless runs. Repeat counts go up to 99, and groups nest 3 levels deep.

## Deferred

- More sound collections, templates, home-screen widget, statistics, Wear OS.

## v2 web-design sync (branch `feature/krama-v2-web-design-sync`)

A full visual redesign pass on the existing Compose UI, aligning the native app with the product
identity described for the web version. No execution-engine, Room schema, audio or permission changes.

- New design system in `ui/theme/Theme.kt`: cream/sage palette with dark variant, serif display type,
  `Space`/`Radii` scales, `TimerTextStyle`, `WordmarkStyle`.
- Custom vector icon set `ui/components/KramaIcons.kt` for every step type (`StepIcon`, `KramaMark`).
- Reworked home (editorial header, cards, cairn empty state), builder (Start/End rail, step cards,
  library tray), player (circular timer ring, up-next, large controls) and settings (bordered cards).
- Pure formatting helpers in `ui/UiFormat.kt` with 7 JVM unit tests.
- Verified: `:core:test` 33/33, `:app:testDebugUnitTest` 7/7, `:app:assembleDebug`, `:app:lintDebug`.
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (SHA-256 in `TEST_REPORT.md`).
- Reference docs: `ANDROID_WEB_DESIGN_MAPPING.md`, `TEST_REPORT.md`, `web/README.md`.

Note: the approved web artifact was not supplied, so the redesign follows the brief's explicit
"creative redesign allowed" direction; `web/` documents its absence rather than fabricating source.

