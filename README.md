# MoonRise (KidClockApp)

An offline "OK-to-Wake" toddler sleep trainer for iPhone and iPad, built in Swift + SwiftUI with no third-party dependencies. It turns a spare device into a sleep clock: a dim sleeping moon on a pure black screen overnight, countdown stars that go out one by one, a warm glow 30 minutes before wake time, and a smiling sun when it's OK to get up.

![Moon to sun morph](docs/morph.png)

## Features

| Spec item | Where |
|---|---|
| Moon → full moon → sun vector morph (`Shape` + `animatableData`) on `#000000` | `Rendering/MoonSunShapes.swift`, `Rendering/SkyView.swift` |
| Countdown stars (5–12) that go out proportionally through the night | `Core/SleepSchedule.swift`, `CountdownStars` |
| Stages: deep night → 30-min warm-up (colour shifts to gold) → 20-second sunrise that starts exactly at wake. Nothing sun-shaped shows before then | `SleepSchedule.state(at:)` |
| Redraws only every 5 minutes overnight (every 1 min if corner digits are on), 30 fps only during the 20-second sunrise | `Rendering/SleepTimeline.swift` |
| Livelier screens while charging: glow, clouds, twinkling stars, a brighter morning, at 15 fps and 5% brightness. Goes back to the simple screen if the charger is pulled out. Can be turned off | `Core/Ambient.swift`, `Styles/LivelySky.swift` |
| 1–2 px burn-in shift every 15 minutes | `BurnInShift` |
| Hardware brightness 1% at night, raised slightly once the sun is up, set again whenever the app comes back after a lock. Three hours after wake the phone may lock as usual; software dimming slider 1–100% | `Core/DeviceControls.swift` |
| Weekday / weekend wake times, nap timer (45m, 60m, 90m, 2h) | `Views/ParentHomeView.swift` |
| Toddler vs big-kid display (hide or show small corner digits) | Settings → Display |
| Child-proof lock: all taps ignored, hold padlock 3 s, optional 4-digit PIN | `Views/UnlockControls.swift` |
| Guided Access helper card | `Views/GuidedAccessTipView.swift` |
| 10-second bedtime demo | `SleepSchedule.demo` |
| Morning battery receipt ("Sleep Cycle: 10h 15m • Battery used: 12%") | `Core/BatteryReceipt.swift`, `SessionController` |
| Warning before a night or nap if the battery looks too low to reach wake time, based on this device's own past nights | `BatteryForecast` in `Core/BatteryReceipt.swift` |
| Review prompt after 3 efficient sun mornings (≤3% drain or plugged in) | `SessionController.stop` + `requestReview` |
| Optional wake sounds (soft chime, bird chirps, gentle bells), silent by default | `Audio/ChimePlayer.swift` (synthesised on device, no audio files) |
| Sleep sounds: 5 public-domain classical lullabies (tiny MIDI files played by an on-device synth), white/pink/brown noise, rain, ocean waves, heartbeat | `Core/MidiSynth.swift`, `Core/NoiseSynth.swift`, `Audio/SoundPlayer.swift`, `Views/SleepSoundsView.swift`, sources and licences in [`docs/SOUNDS.md`](docs/SOUNDS.md) |
| Import your own audio (MP3, M4A, WAV, AIFF, MIDI) from Files | `SoundPlayer.importFile` |
| Sleep timer: off, 5, 10, 15, 30 or 60 minutes, fading out over the last 30 s; optional "play when Sleep Mode starts"; sound stops at wake time | `Core/SleepTimer.swift` |
| 100% offline: no network code, no analytics, no permissions requested | — (background audio mode only, so a sleep sound keeps going if the screen locks: `Config/Info.plist`) |

## Running it

Requires a Mac with **Xcode 16 or later** (the project uses Xcode 16's synchronized folders). Minimum iOS: **16.0**.

1. Open `KidClockApp.xcodeproj`.
2. Select the **KidClockApp** target → Signing & Capabilities → choose your Team (and change the bundle id `com.kidclock.moonrise` if needed).
3. Run on a simulator or your device.

No Mac? The GitHub Actions workflow (`.github/workflows/ios.yml`) builds the app on a macOS runner on every push, so you can see that it compiles. Installing on a device still needs Xcode (or a cloud Mac / Xcode Cloud) and an Apple Developer account.

## Logic checks

The scheduling, star countdown, burn-in, battery receipt, MIDI, noise and sleep timer logic is Foundation-only and has a small check suite that runs on macOS or Linux (from the repository root):

```sh
swiftc -O -o /tmp/logic KidClockApp/Core/SleepSchedule.swift KidClockApp/Core/BatteryReceipt.swift \
  KidClockApp/Core/MidiSynth.swift KidClockApp/Core/NoiseSynth.swift KidClockApp/Core/SleepTimer.swift \
  KidClockApp/Core/SoundCatalog.swift KidClockApp/Core/DesignStyle.swift KidClockApp/Core/Ambient.swift LogicTests/main.swift && /tmp/logic
```

## Android

The Android version (Kotlin + Jetpack Compose) lives in [`android/`](android/README.md). GitHub Actions builds a downloadable APK for every pull request.

## Not built yet

- 7-day trial → £3.99 lifetime unlock (needs the product set up in App Store Connect first; StoreKit 2 would slot into the parent screen).
- App Store screenshots and metadata from the marketing plan.
