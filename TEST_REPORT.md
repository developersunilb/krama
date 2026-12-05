# KRAMA — Test & build report

Date: 2026-12-05
Branch: `feature/krama-v2-web-design-sync` (based on `origin/krama-v2` @ `9018d3a`)
Scope: native Compose visual redesign + `UiFormat` helpers. Execution engine, Room schema, audio and
manifest permissions were not changed.

## Environment

| Item | Value |
|---|---|
| OS | Windows (`win32`), PowerShell 7 |
| Build JDK | `E:\tools\jdk-17` (Gradle toolchain / bytecode 17) |
| Android SDK | `E:\Android\Sdk` (compileSdk 36, minSdk 26, targetSdk 36) |
| Build tools | 35.0.0 |
| AGP / Kotlin | AGP 8.9.1 / Kotlin 2.0.21 |
| Compose | BOM 2024.10.01, Material 3 |
| Network | not required for build/test (all deps cached) |

> `local.properties` points `sdk.dir` at a non-existent `C:\Users\LENOVO\...` path; Gradle falls back
> to `ANDROID_HOME=E:\Android\Sdk` and only prints a warning. No functional impact.

## Baseline (before changes)

| Check | Result |
|---|---|
| `:core:test` | **33 / 33 passed** |
| `:app:compileDebugKotlin` | passed |
| `:app:testDebugUnitTest` | NO-SOURCE (no app unit tests existed in the repo) |

## Post-change results

| Check | Command | Result |
|---|---|---|
| Core unit tests | `:core:test --rerun-tasks` | **33 / 33 passed**, 0 failed, 0 skipped |
| App unit tests | `:app:testDebugUnitTest` | **7 / 7 passed**, 0 failed |
| Compile | `:app:compileDebugKotlin` | passed |
| Debug APK | `:app:assembleDebug` | passed |
| Android lint | `:app:lintDebug` | **0 errors**; remaining output is warnings only (non-blocking) |

### New app unit tests (`app/src/test/java/com/krama/app/ui/UiFormatTest.kt`)

1. `emptySequenceIsUntimed`
2. `fixedDurationShowsEstimate`
3. `openEndedStepAddsPlus`
4. `neverUsed`
5. `usedJustNow`
6. `usedMinutesAndHoursAgo`
7. `usedDaysAgo`

These cover the pure duration/relative-time wording extracted into `ui/UiFormat.kt` so the home list
logic is tested on the JVM without an emulator.

## Artifacts

| Item | Value |
|---|---|
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` |
| APK size | 13,419,263 bytes (≈ 12.80 MB) |
| APK SHA-256 | `c788a4c477765241f8c0303859156f6e644ab375ab820c56667866c9cc726671` |
| Commit SHA | `0b425f1f12e8fab067f83c046f77af86caa246b4` |

## Not verified (environment limitations — reported honestly)

* **No Android device or emulator is available.** `adb devices` lists nothing, and the Android
  Emulator binary is not installed (an AVD named `Pixel_8` exists but cannot be launched).
  Therefore: the APK was **not installed**, and no on-device screenshots, portrait/landscape pass,
  timer/ring animation check, or drag-and-drop QA was performed.
* **Web reference artifact was not supplied** (no URL or uploaded source), so no pixel-diff against
  the web app was possible. The redesign follows the brief's explicit “creative redesign allowed”
  direction; see `ANDROID_WEB_DESIGN_MAPPING.md` and `web/README.md`.
* Not exercised on hardware: audio playback (Media3), alarm behavior with screen off, notification
  permission flow, and speech/TextToSpeech paths. These were unchanged in this pass and are covered
  by the preserved engine behaviour.

## Reproduce

```powershell
$env:JAVA_HOME='E:\tools\jdk-17'
.\gradlew.bat :core:test --rerun-tasks --console=plain --no-daemon
.\gradlew.bat :app:testDebugUnitTest --console=plain --no-daemon
.\gradlew.bat :app:assembleDebug --console=plain --no-daemon
.\gradlew.bat :app:lintDebug --console=plain --no-daemon
```
