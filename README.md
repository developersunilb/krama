# KRAMA · क्रम

*Create your rhythm. Organise your moments.*

KRAMA is a private, fully offline Android app for building your own timed routines out of simple controls: bells, countdowns, waits, count-up timers, your own audio files, vibration and repeat groups. It suits meditation, breathing, interval training, Pomodoro, reading sessions or any ordered sequence.

No account. No internet permission. No analytics. Everything stays on the phone.

## Build

Requirements: JDK 17 or newer (21 recommended) and the Android SDK (compileSdk 36). Android Studio provides both.

```bash
./gradlew :core:test                 # execution engine unit tests (pure JVM, no Android needed)
./gradlew :app:assembleDebug         # debug APK
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

The application id defaults to `com.krama.app`. You can override it without editing code:
`./gradlew :app:assembleDebug -Pkrama.applicationId=com.example.krama`

GitHub Actions (`.github/workflows/build.yml`) runs the tests and uploads the debug APK as a build artifact on every push.

## Architecture

```
core/   Pure Kotlin, no dependencies, unit tested
  Models.kt          Step, Sequence, StepType, BellSound, limits, durations
  StepTree.kt        Builder tree operations: insert / move / nest / duplicate / rows
  ExecutionPlan.kt   Expands repeat groups and bell strikes into a flat, deterministic plan
  ExecutionEngine.kt Stateless engine: start / tick / pause / resume / skip / stop / view
  Json.kt            Dependency-free JSON, sequence and state codecs, import validation

app/    Android (Kotlin + Jetpack Compose)
  data/        Room (sequences + the single active execution), DataStore settings
  execution/   ExecutionCoordinator (the one authority), ExecutionService (foreground
               service + notification + wake lock), EffectPlayer (bells, Media3 audio, vibration)
  ui/          Sequences, Builder (drag and drop), Player, Settings, Privacy
```

### How timing works

The engine never counts ticks. While running, the time elapsed in the current step is `itemElapsedMs + (now − anchorMs)`, read from Android's monotonic clock (`SystemClock.elapsedRealtime`, which keeps counting while the phone sleeps).

- **Pause** folds the running time into `itemElapsedMs`.
- **Resume** sets a fresh anchor, so the step carries on from exactly where it paused.
- **A late wake-up** carries its overshoot into the next step, so timing never drifts.
- **After the process is killed,** the engine catches up to the correct position. Bells that were missed by more than 5 seconds are skipped rather than all played at once.

The coordinator's loop only decides *when* to check; the engine decides *what* is true. The UI only displays the coordinator's state and has no timer of its own.

### Execution lifecycle

- **Launch:** the coordinator first checks the single in-memory active execution, which it has already restored from the database. If something is running you can open it, or stop it and start the new one.
- **Every pause, resume, skip and step change** is written to the `active_execution` table.
- **Stop and completion** delete that row, stop audio and vibration, and remove the notification. The foreground service shuts itself down. A stopped sequence can't block the next launch, and it can't come back after a restart.
- **The player returns to Sequences inside the app.** Nothing calls `finish()`.
- **Back from the player** goes to Sequences while the sequence keeps running. A banner there shows it, with Open and Stop.

## Permissions

| Permission | Why |
|---|---|
| `POST_NOTIFICATIONS` | Running-sequence notification with Pause/Stop (optional; asked on first launch of a sequence) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keep bells, timers and audio running with the screen off |
| `WAKE_LOCK` | Accurate boundaries with the screen off; held only while a sequence is *running* |
| `VIBRATE` | Vibrate control and optional completion vibration |

`INTERNET` and `ACCESS_NETWORK_STATE` are explicitly removed from the merged manifest. Android cloud backup is disabled.

## Bell sounds

The five bells (singing bowl, temple bell, tingsha, soft chime, deep gong) were synthesised specifically for KRAMA from sine partials with natural decay. They contain no third-party recordings and are free to distribute with the app.
