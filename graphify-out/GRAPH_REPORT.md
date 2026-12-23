# Graph Report - kidclockapp  (2026-12-23)

## Corpus Check
- 71 files · ~43,624 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 28 file(s) not represented in the graph (top: .mid 10, .xml 7, (none) 2)

## Summary
- 1209 nodes · 2486 edges · 89 communities (45 shown, 44 thin omitted)
- Extraction: 94% EXTRACTED · 6% INFERRED · 0% AMBIGUOUS · INFERRED: 138 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `b0bd2c28`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- View
- SoundPlayer.kt
- SleepModeScreen
- StyleScenes.kt
- SleepSchedule.kt
- ParentHomeView
- make_lullabies.py
- AppSettings
- TonightCards.kt
- MoonSunBody
- ParentHomeScreen.kt
- SoundPlayer
- AppSettings
- MainActivity.kt
- SleepModeScreen.kt
- UnlockControls.kt
- SleepSounds.kt
- DesignStyle
- WakeSound
- SoundChoice
- .body
- DesignStyle
- ScreenshotScene
- SleepTimer
- Equatable
- SessionController
- .samples
- steps
- Entries
- SleepSchedule
- screenshots.yml
- SleepSoundsSection
- steps
- .render
- Foundation
- steps
- .play
- BatteryReceipt
- BatteryTracker
- PadlockHoldButton
- MoonRise (KidClockApp)
- with
- .nextWake
- NoiseKind
- String
- android.yml
- ScreenControl
- on
- WakeSound
- NightColor
- env
- check
- on
- NightStage
- android.sh

## God Nodes (most connected - your core abstractions)
1. `SoundPlayer` - 41 edges
2. `AppSettings` - 33 edges
3. `SoundPlayer` - 30 edges
4. `AppSettings` - 29 edges
5. `ParentHomeScreen()` - 28 edges
6. `DesignStyle` - 25 edges
7. `SleepModeScreen()` - 23 edges
8. `SessionController` - 22 edges
9. `SceneInput` - 21 edges
10. `SessionController` - 19 edges

## Surprising Connections (you probably didn't know these)
- `Features` --references--> `CountdownStars`  [INFERRED]
  if2020/kidclockapp/README.md → if2020/kidclockapp/KidClockApp/Rendering/MoonSunShapes.swift
- `.previewInput` --calls--> `NightState`  [INFERRED]
  if2020/kidclockapp/KidClockApp/Views/ParentHomeView.swift → if2020/kidclockapp/KidClockApp/Core/SleepSchedule.swift
- `.accent` --calls--> `hexColor()`  [INFERRED]
  if2020/kidclockapp/KidClockApp/Styles/TonightCards.swift → if2020/kidclockapp/KidClockApp/Styles/StyleScenes.swift
- `.background` --calls--> `hexColor()`  [INFERRED]
  if2020/kidclockapp/KidClockApp/Styles/TonightCards.swift → if2020/kidclockapp/KidClockApp/Styles/StyleScenes.swift
- `.body` --calls--> `SleepModeView`  [INFERRED]
  if2020/kidclockapp/KidClockApp/App/KidClockApp.swift → if2020/kidclockapp/KidClockApp/Views/SleepModeView.swift

## Import Cycles
- None detected.

## Communities (89 total, 44 thin omitted)

### Community 0 - "View"
Cohesion: 0.05
Nodes (58): ClockMath, RGB, .color, SkyView, .accessibilityText, .opacity, SkyView_Previews, .previews (+50 more)

### Community 1 - "SoundPlayer.kt"
Cohesion: 0.05
Nodes (13): MidiNote, MidiSynth, NotMidiException, SleepTimer, Lullaby, SoundCatalog, SoundChoice, File (+5 more)

### Community 2 - "SleepModeScreen"
Cohesion: 0.06
Nodes (10): BatterySnapshot, BurnInShift, SleepSchedule, SleepTimeline, BatteryTracker, BroadcastReceiver, ScreenControl, SessionController (+2 more)

### Community 3 - "StyleScenes.kt"
Cohesion: 0.09
Nodes (33): lerp(), MoonSunGeometry, Curve, Sample, NightColor, AMBER, BLUE, SkyPalette (+25 more)

### Community 4 - "SleepSchedule.kt"
Cohesion: 0.06
Nodes (13): BatteryReceipt, progress(), NoiseKind, BROWN, HEARTBEAT, OCEAN, PINK, RAIN (+5 more)

### Community 5 - "ParentHomeView"
Cohesion: 0.06
Nodes (14): KidClockApp, .body, RootView, .body, ChimePlayer, GuidedAccessTipView, .body, ParentHomeView (+6 more)

### Community 6 - "make_lullabies.py"
Cohesion: 0.07
Nodes (23): Building locally, Getting an APK without Android Studio, Layout, MoonRise for Android, Signing for Google Play, Lullabies (bundled MIDI files), Size, Sleep sounds: sources and licences (+15 more)

### Community 7 - "AppSettings"
Cohesion: 0.11
Nodes (16): ClockMath, nextWakeIsWeekend(), MoonRiseApp, AppSettings, ReadWriteProperty, nextWakeText(), BuddyCard(), Caption() (+8 more)

### Community 8 - "TonightCards.kt"
Cohesion: 0.08
Nodes (6): Heading(), ScreenPinningTip(), Step(), DialTile(), eveningKey(), nowMinutes()

### Community 9 - "MoonSunBody"
Cohesion: 0.14
Nodes (12): CountdownStars, Frame, lerp(), MoonSunBody, .animatableData, Sample, MoonSunFace, .animatableData (+4 more)

### Community 10 - "ParentHomeScreen.kt"
Cohesion: 0.12
Nodes (9): ParentHomeScreen(), RadioRow(), ReceiptBanner(), Section(), SwitchRow(), timeText(), ValueRow(), WakeTimeDialog() (+1 more)

### Community 11 - "SoundPlayer"
Cohesion: 0.11
Nodes (4): SoundPlayer, .importFolder, .isPlaying, Features

### Community 12 - "AppSettings"
Cohesion: 0.07
Nodes (22): AppSettings, .designStyle, .efficientMornings, Keys, .nightColor, .pin, .pinEnabled, .reviewRequested (+14 more)

### Community 13 - "MainActivity.kt"
Cohesion: 0.10
Nodes (3): colorsFor(), MainActivity, typographyFor()

### Community 14 - "SleepModeScreen.kt"
Cohesion: 0.08
Nodes (4): SessionKind, DEMO, NAP, NIGHT

### Community 17 - "DesignStyle"
Cohesion: 0.11
Nodes (16): DesignStyle, BUDDY, CLASSIC, CLOCK, DIAL, SKY, STORYBOOK, ScreenshotScene (+8 more)

### Community 18 - "WakeSound"
Cohesion: 0.15
Nodes (7): ChimeSynth, WakeSound, BELLS, BIRDS, CHIME, SILENT, ChimePlayer

### Community 19 - "SoundChoice"
Cohesion: 0.17
Nodes (8): Lullaby, SoundCatalog, SoundChoice, file, .id, lullaby, noise, .title

### Community 20 - ".body"
Cohesion: 0.15
Nodes (7): CornerClock, .body, DemoCaption, .body, .text, SleepModeView, .body

### Community 21 - "DesignStyle"
Cohesion: 0.12
Nodes (15): DesignStyle, .blurb, buddy, classic, clock, dial, .id, .label (+7 more)

### Community 22 - "ScreenshotScene"
Cohesion: 0.13
Nodes (11): ScreenshotScene, .current, display, home, morph, night, picker, sounds (+3 more)

### Community 23 - "SleepTimer"
Cohesion: 0.23
Nodes (3): .currentVolume, SleepTimer, .end

### Community 24 - "Equatable"
Cohesion: 0.20
Nodes (8): BurnInShift, clamp01(), DurationText, NightStage, deepNight, okToWake, warmup, NightState

### Community 26 - ".samples"
Cohesion: 0.22
Nodes (4): MidiError, notMidi, MidiNote, MidiSynth

### Community 27 - "steps"
Cohesion: 0.15
Nodes (12): runs-on, steps, jobs, build, name, on, pull_request, push (+4 more)

### Community 29 - "SleepSchedule"
Cohesion: 0.23
Nodes (4): SleepSchedule, .duration, .morphStart, .warmupStart

### Community 30 - "screenshots.yml"
Cohesion: 0.18
Nodes (9): concurrency, cancel-in-progress, group, name, permissions, contents, commit.sh script, ios.sh script (+1 more)

### Community 31 - "SleepSoundsSection"
Cohesion: 0.27
Nodes (6): SleepSoundsSection, .choice, .statusText, SoundPickerView, .body, UniformTypeIdentifiers

### Community 32 - "steps"
Cohesion: 0.24
Nodes (11): runs-on, steps, runs-on, steps, jobs, android, ios, name (+3 more)

### Community 34 - "Foundation"
Cohesion: 0.22
Nodes (3): AVFoundation, Combine, Foundation

### Community 35 - "steps"
Cohesion: 0.20
Nodes (10): steps, if, name, run, uses, with, distribution, java-version (+2 more)

### Community 37 - "BatteryReceipt"
Cohesion: 0.27
Nodes (3): BatteryReceipt, .isEfficient, BatterySnapshot

### Community 39 - "PadlockHoldButton"
Cohesion: 0.27
Nodes (4): PadlockHoldButton, .body, PINPadView, .body

### Community 40 - "MoonRise (KidClockApp)"
Cohesion: 0.22
Nodes (8): CI, Commands, MoonRise (KidClockApp), Next steps, Rules and traps, Status (22 Dec 2026), Trial and unlock notes, Waiting on the owner

### Community 41 - "with"
Cohesion: 0.22
Nodes (9): with, api-level, arch, disable-animations, distribution, java-version, profile, script (+1 more)

### Community 42 - ".nextWake"
Cohesion: 0.25
Nodes (3): .tonightIsWeekend, WakeCalculator, .nextWakeText

### Community 43 - "NoiseKind"
Cohesion: 0.22
Nodes (9): NoiseKind, brown, heartbeat, .id, .label, ocean, pink, rain (+1 more)

### Community 44 - "String"
Cohesion: 0.25
Nodes (5): .text, SessionKind, demo, nap, night

### Community 45 - "android.yml"
Cohesion: 0.25
Nodes (7): defaults, runs-on, run, jobs, build, name, working-directory

### Community 47 - "on"
Cohesion: 0.29
Nodes (7): on, pull_request, push, workflow_dispatch, paths, branches, paths

### Community 48 - "WakeSound"
Cohesion: 0.29
Nodes (7): WakeSound, bells, birds, chime, .id, .label, silent

### Community 49 - "NightColor"
Cohesion: 0.33
Nodes (5): NightColor, amber, blue, .id, .label

### Community 50 - "env"
Cohesion: 0.33
Nodes (6): KEYSTORE_BASE64, MOONRISE_KEY_ALIAS, MOONRISE_KEY_PASSWORD, MOONRISE_KEYSTORE_PASSWORD, MOONRISE_VERSION_CODE, env

### Community 53 - "on"
Cohesion: 0.40
Nodes (5): on, push, workflow_dispatch, branches, paths-ignore

### Community 54 - "NightStage"
Cohesion: 0.50
Nodes (4): NightStage, DEEP_NIGHT, OK_TO_WAKE, WARMUP

## Knowledge Gaps
- **132 isolated node(s):** `home`, `sounds`, `picker`, `display`, `night` (+127 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 419 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **44 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `DesignStyle` connect `DesignStyle` to `View`, `SoundChoice`, `ScreenshotScene`, `.nextWake`, `String`, `NightColor`?**
  _High betweenness centrality (0.041) - this node is a cross-community bridge._
- **What connects `home`, `sounds`, `picker` to the rest of the system?**
  _132 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `View` be split into smaller, more focused modules?**
  _Cohesion score 0.05181787291879035 - nodes in this community are weakly interconnected._
- **Why does `AppSettings` connect `AppSettings` to `SoundPlayer`, `Foundation`, `.nextWake`, `String`, `WakeSound`, `NightColor`?**
  _High betweenness centrality (0.041) - this node is a cross-community bridge._
- **Should `SoundPlayer.kt` be split into smaller, more focused modules?**
  _Cohesion score 0.05194805194805195 - nodes in this community are weakly interconnected._
- **Why does `SoundPlayer` connect `SoundPlayer` to `ParentHomeView`, `SleepTimer`, `.samples`, `SleepSoundsSection`, `Foundation`, `.play`?**
  _High betweenness centrality (0.038) - this node is a cross-community bridge._
- **Should `SleepModeScreen` be split into smaller, more focused modules?**
  _Cohesion score 0.06247086247086247 - nodes in this community are weakly interconnected._