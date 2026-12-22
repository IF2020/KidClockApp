# MoonRise for Android

Kotlin + Jetpack Compose version of MoonRise, with the same features and look as the iOS app. Minimum Android 8.0 (API 26), targets Android 16 (API 36). No permissions in the manifest (imported sounds come through the system file picker, which needs none).

Sleep sounds play while MoonRise is on screen (as it is in Sleep Mode). If the app is sent to the background, Android may stop the sound after a while, because keeping it alive needs a foreground service with a notification and extra permissions, which the no-permissions design avoids.

## Layout

| Folder | What's in it |
|---|---|
| `app/src/main/java/.../core` | Pure Kotlin, no Android imports: schedule and stages, wake-time rules, redraw timing, burn-in shift, battery receipt, moon/sun geometry, colours, synthesised chimes, MIDI parser + synth, generated noise, sleep timer |
| `app/src/main/java/.../platform` | Settings (SharedPreferences), session + persistence, battery tracking, window brightness/pinning, audio, sleep-sound player and file import |
| `app/src/main/java/.../ui` | Compose screens: parent home, sleep mode, padlock hold + PIN pad, screen pinning tip, sleep sounds section and sound picker |
| `app/src/main/res/raw` | The five lullaby MIDI files (about 15 KB, written by `tools/make_lullabies.py`; sources and licences in [`docs/SOUNDS.md`](../docs/SOUNDS.md)) |
| `app/src/test` | JUnit tests mirroring `LogicTests/main.swift` |

## Getting an APK without Android Studio

Every pull request that touches `android/` runs **Android build** on GitHub Actions. Open the run, scroll to **Artifacts** and download `MoonRise-debug-apk`. Copy the APK to an Android phone or tablet and open it (allow "install unknown apps" for your file manager when asked).

## Building locally

Install Android Studio, open the `android/` folder, and press Run. From a terminal: `./gradlew testDebugUnitTest assembleDebug` (Windows: `gradlew.bat ...`).

## Signing for Google Play

The release build is signed only when these environment variables are set (in CI they come from repository secrets of the same name):

| Secret | Value |
|---|---|
| `MOONRISE_KEYSTORE_BASE64` | Your upload keystore, base64-encoded (CI only) |
| `MOONRISE_KEYSTORE_PASSWORD` | Keystore password |
| `MOONRISE_KEY_ALIAS` | Key alias |
| `MOONRISE_KEY_PASSWORD` | Key password |

Create the upload key once with `keytool -genkeypair -v -keystore upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload`, keep the file safe outside the repo, and enrol in Play App Signing. The workflow then uploads a signed `MoonRise-release-aab` you can drop into Play Console. `versionCode` is the CI run number, so every upload is higher than the last.
