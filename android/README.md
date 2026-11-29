# Wateen for Android

Native Kotlin + Jetpack Compose. Android 13 or newer (tested target: Samsung Galaxy S23/S24/S25).

- `core/`: pure Kotlin port of WateenCore (band protocol first; algorithms and the bake-off next). Tested with `./gradlew :core:test`, and kept in step with the Swift tests.
- `app/`: the Android app. Stage 1 is the **Band test** screen for Whoop 5.0 and Whoop MG.

## Guest safe mode

The band test is built for a band that the official Whoop app also uses:

| Mode | Sends to the band | Close the Whoop app? |
|---|---|---|
| Listen only (default) | Nothing (only turns on notifications) | No |
| Ask for band info | Hello + battery request | Yes |
| Peek at history | Also starts history, reads one chunk, never confirms it | Yes |

History is never acknowledged, so the band keeps every record for the Whoop app. No alarms, haptics or settings are written.

## Build and install

GitHub Actions (`.github/workflows/android.yml`) builds a signed APK on every push that touches `android/` and publishes it on the
[android-latest](../../releases/tag/android-latest) release. On the phone: open that page, tap `Wateen-android.apk`, allow
"Install unknown apps" for the browser once. Newer builds install over the old one (same test key in `signing/`).
