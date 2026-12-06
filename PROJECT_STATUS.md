# KRAMA — Project status

Version: 0.3.0 (playlist, audio lengths, wake-up alarm) · branch `krama-v2`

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
| **Audio length in totals** — picking a file reads its length (MediaMetadataRetriever); the End pill, home chips and player progress include it (× repeats, capped by the playback limit). Unknown lengths show a “+” | Done; core unit tested; backfills older sequences on launch |
| **Playlist control** — several files from the file picker, reorder/remove, shuffle (deterministic per run), play the list N×, gap between tracks, volume | Done; plan expansion unit tested |
| **Wake-up alarm** — per-sequence time + weekdays (none = once), `AlarmManager.setAlarmClock`, rescheduled after boot, app update, time/zone change and every save/delete/import; skipped with a notification if something is already running | Done; **not yet run on a device** |
| Settings: theme, default bell and volume, haptics, keep screen on, confirm stop, JSON export/import (validated, never overwrites), about, privacy | Done |

## Verification so far

- **Core unit tests: 43 tests, all passing** (33 original + 10 for playlist, audio length, schedule and JSON) (run locally with Kotlin 2.0.21 and JUnit 4.13.2). They include:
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

(Database migrated 1→2 with an explicit migration; existing sequences are kept.)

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
| M | Add a Playlist with 3 files, run it | Tracks play in order; player shows track names, “track 2 of 3”, and a countdown from the real length; Next skips a track |
| N | Same playlist with Shuffle on, run it twice; kill the app mid-run and reopen | Order differs from the list; after reopening it continues at the same track |
| O | Set an alarm 2 minutes ahead, swipe KRAMA away from recents, lock the phone | At the time the sequence starts by itself, audio plays, notification appears |
| P | Set an alarm, reboot the phone, wait for the time | Alarm still fires (the app is not opened first) |
| Q | Start another sequence, let an alarm time pass | “Alarm skipped” notification; the running sequence is untouched. One-off alarms switch themselves off after firing |

## Known limitations

- **Force-stop or reboot ends a running sequence.** That is by design; Android gives no reliable way to continue.
- **Audio interruptions pause the whole sequence.** A transient interruption, such as a call, resumes it automatically. Unplugging headphones or another media app taking over does not.
- **Countdown-only sequences also use the `mediaPlayback` service type.** Google Play review may question this before publishing. A `specialUse` declaration is the alternative.
- **The status bar icon colour follows the system theme**, not KRAMA's own theme setting.
- **Alarms are not delivered to a force-stopped app** (Settings → Force stop, or some vendor “battery cleaners”). Android cancels its alarms; opening KRAMA once restores them.
- **Aggressive battery restrictions** (some Samsung / Xiaomi “sleeping apps” lists) can stop background launches. Set KRAMA to “Unrestricted” battery use if an alarm does not ring. `setAlarmClock` itself is exempt from Doze.
- **A phone that is switched off at alarm time misses it**; nothing fires afterwards.
- **Audio lengths** that Android cannot read show as unknown and the total is marked “+”.
- **Infinite repeat is not supported**, which avoids accidental endless runs. Repeat counts go up to 99, and groups nest 3 levels deep.

## Deferred

- More sound collections, templates, home-screen widget, statistics, Wear OS.
