// Foundation-only checks for the sleep-trainer logic. Runs on macOS or Linux:
//   swiftc -O -o /tmp/logic KidClockApp/Core/SleepSchedule.swift KidClockApp/Core/BatteryReceipt.swift \
//     KidClockApp/Core/MidiSynth.swift KidClockApp/Core/NoiseSynth.swift KidClockApp/Core/SleepTimer.swift \
//     KidClockApp/Core/SoundCatalog.swift KidClockApp/Core/DesignStyle.swift KidClockApp/Core/Ambient.swift LogicTests/main.swift && /tmp/logic   (run from the repository root)
import Foundation

var failures = 0
func check(_ cond: Bool, _ msg: String, line: Int = #line) {
    if !cond { failures += 1; print("FAIL line \(line): \(msg)") }
}

var cal = Calendar(identifier: .gregorian)
cal.timeZone = TimeZone(identifier: "Europe/London")!
func date(_ y: Int, _ m: Int, _ d: Int, _ h: Int, _ min: Int) -> Date {
    cal.date(from: DateComponents(year: y, month: m, day: d, hour: h, minute: min))!
}

// Wake calculation: Friday 19:30 → Saturday uses weekend time.
let fri = date(2026, 12, 11, 19, 30)
let wakeSat = WakeCalculator.nextWake(after: fri, weekdayMinutes: 6 * 60 + 45, weekendMinutes: 7 * 60 + 15, calendar: cal)
check(wakeSat == date(2026, 12, 12, 7, 15), "Fri night should wake Sat 07:15, got \(wakeSat)")

// Sunday 19:30 → Monday weekday time.
let sun = date(2026, 12, 13, 19, 30)
let wakeMon = WakeCalculator.nextWake(after: sun, weekdayMinutes: 6 * 60 + 45, weekendMinutes: 7 * 60 + 15, calendar: cal)
check(wakeMon == date(2026, 12, 14, 6, 45), "Sun night should wake Mon 06:45, got \(wakeMon)")

// Early-morning nap of the clock (02:00 Tuesday) wakes the same morning.
let tueEarly = date(2026, 12, 15, 2, 0)
let wakeTue = WakeCalculator.nextWake(after: tueEarly, weekdayMinutes: 6 * 60 + 45, weekendMinutes: 7 * 60 + 15, calendar: cal)
check(wakeTue == date(2026, 12, 15, 6, 45), "02:00 Tue should wake 06:45 same day, got \(wakeTue)")

// Night stages.
let start = date(2026, 12, 14, 19, 0)
let wake = date(2026, 12, 15, 6, 45)
let night = SleepSchedule.night(from: start, until: wake)
check(night.warmup == 30 * 60 && night.morph == 20, "night uses 30 min warm-up and a 20 s sunrise")

var s = night.state(at: start)
check(s.stage == .deepNight && s.litStars(of: 8) == 8 && s.morph == 0 && s.warmth == 0, "bedtime: all stars, moon")

s = night.state(at: start.addingTimeInterval(night.warmupStart.timeIntervalSince(start) / 2))
check(s.litStars(of: 8) == 4, "halfway through stage 1 → 4 of 8 stars, got \(s.litStars(of: 8))")

s = night.state(at: wake.addingTimeInterval(-20 * 60))
check(s.stage == .warmup && s.litStars(of: 8) == 0 && abs(s.warmth - 1.0 / 3.0) < 0.001 && s.morph == 0, "20 min before wake: warming, no stars")

// The rule for the child: never any sun before wake time, not even a hint of one.
for minutesBefore in stride(from: 0.01, through: 705, by: 0.5) {
    let early = night.state(at: wake.addingTimeInterval(-minutesBefore * 60))
    check(early.morph == 0 && early.stage != .okToWake, "still a moon \(minutesBefore) min before wake")
}
s = night.state(at: wake.addingTimeInterval(10))
check(abs(s.morph - 0.5) < 0.001, "10 s after wake: sun half up, got \(s.morph)")
check(night.needsSmoothAnimation(at: wake) && night.needsSmoothAnimation(at: wake.addingTimeInterval(19)), "sunrise animates smoothly")
check(!night.needsSmoothAnimation(at: wake.addingTimeInterval(-1)), "no animation before wake")
check(!night.needsSmoothAnimation(at: wake.addingTimeInterval(21)), "animation stops once the sun is up")
check(night.keepsScreenOn(at: wake.addingTimeInterval(2 * 3600)), "screen held on two hours after wake")
check(!night.keepsScreenOn(at: wake.addingTimeInterval(3 * 3600)), "screen may lock three hours after wake")
check(!night.needsSmoothAnimation(at: start.addingTimeInterval(3600)), "deep night does not animate")

s = night.state(at: wake)
check(s.stage == .okToWake && s.morph == 0 && s.warmth == 1, "wake time: sunrise begins")
check(night.state(at: night.sunUp).morph == 1, "sun fully up 20 s after wake")

// Nap schedule proportions.
let nap = SleepSchedule.nap(from: start, duration: 45 * 60)
check(nap.warmup == 11.25 * 60 && nap.morph == 20, "45 min nap: warm-up 11.25 min, sunrise 20 s")

// Demo is exactly 10 seconds.
let demo = SleepSchedule.demo(from: start)
check(demo.sunUp == start.addingTimeInterval(10), "demo lasts 10 s")
check(demo.state(at: start.addingTimeInterval(3)).litStars(of: 6) == 3, "demo halfway through night: half the stars")
check(demo.state(at: start.addingTimeInterval(10)).morph == 1, "demo ends on the sun")

// Starting a few minutes before wake time still wakes the same morning.
check(WakeCalculator.nextWake(after: date(2026, 12, 15, 6, 40), weekdayMinutes: 405, weekendMinutes: 435, calendar: cal)
      == date(2026, 12, 15, 6, 45), "06:40 Tue wakes at 06:45 the same day")

// Burn-in shift stays within 2 px and changes every 15 min.
let o1 = BurnInShift.offset(at: start)
let o2 = BurnInShift.offset(at: start.addingTimeInterval(15 * 60))
check(abs(o1.x) <= 2 && abs(o1.y) <= 2, "shift within 2 px")
check(o1.x != o2.x || o1.y != o2.y, "shift moves every 15 min")

// Battery receipt texts from the spec.
let snap = BatterySnapshot(startLevel: 0.80, startTimestamp: start, wasUnpluggedOnly: true)
let r = BatteryReceipt.make(from: snap, endLevel: 0.78, end: start.addingTimeInterval(10 * 3600 + 15 * 60))
check(r.text == "Sleep Cycle: 10h 15m • Battery used: 2%", "unplugged text, got \(r.text)")
check(r.isEfficient, "2% counts as efficient")

let plugged = BatteryReceipt.make(from: BatterySnapshot(startLevel: 0.5, startTimestamp: start, wasUnpluggedOnly: false),
                                  endLevel: 0.9, end: start.addingTimeInterval(10 * 3600 + 15 * 60))
check(plugged.text == "Sleep Cycle: 10h 15m • Plugged in", "plugged text, got \(plugged.text)")

let heavy = BatteryReceipt.make(from: snap, endLevel: 0.70, end: start.addingTimeInterval(3600))
check(heavy.batteryDelta == 10 && !heavy.isEfficient, "10% is not efficient")

let charged = BatteryReceipt.make(from: snap, endLevel: 0.95, end: start.addingTimeInterval(3600))
check(charged.batteryDelta == 0, "delta never negative")

// Will the battery last? 11 h at the assumed 2.5% an hour plus 5 in reserve is 33%.
let elevenHours: TimeInterval = 11 * 3600
check(BatteryForecast.needed(for: elevenHours, measuredDrain: 0) == 33, "first-night estimate")
check(BatteryForecast.needed(for: elevenHours, measuredDrain: 1) == 16, "estimate from this device's own nights")
check(BatteryForecast.needed(for: elevenHours, measuredDrain: 20) == 100, "never asks for more than a full battery")
check(BatteryForecast.warning(level: 0.20, pluggedIn: false, duration: elevenHours, measuredDrain: 0)?.contains("20%") == true, "20% unplugged warns")
check(BatteryForecast.warning(level: 0.20, pluggedIn: true, duration: elevenHours, measuredDrain: 0) == nil, "no warning when charging")
check(BatteryForecast.warning(level: 0.33, pluggedIn: false, duration: elevenHours, measuredDrain: 0) == nil, "no warning with enough charge")
check(BatteryForecast.warning(level: nil, pluggedIn: false, duration: elevenHours, measuredDrain: 0) == nil, "no warning when the level is unknown")
func used(_ percent: Int, hours: Double, unplugged: Bool = true) -> BatteryReceipt {
    BatteryReceipt(elapsed: hours * 3600, batteryDelta: percent, wasUnpluggedOnly: unplugged)
}
check(BatteryForecast.learn(from: used(20, hours: 10), previous: 0) == 2, "learns 2% an hour")
check(BatteryForecast.learn(from: used(40, hours: 10), previous: 2) == 4, "a worse night counts at once")
check(BatteryForecast.learn(from: used(20, hours: 10), previous: 4) == 3, "a better night counts by half")
check(BatteryForecast.learn(from: used(20, hours: 10, unplugged: false), previous: 0) == nil, "charging nights teach nothing")
check(BatteryForecast.learn(from: used(5, hours: 1), previous: 0) == nil, "short sessions teach nothing")


// MARK: Sleep sounds

// Every bundled lullaby parses, has the expected notes and length, and renders cleanly.
let expectedLullabies: [String: (notes: Int, seconds: Double)] = [
    "brahms_lullaby": (262, 88.2), "mozart_twinkle": (279, 78.9), "bach_prelude": (549, 142.0),
    "pachelbel_canon": (380, 77.8), "greensleeves": (230, 69.3),
]
check(Set(SoundCatalog.lullabies.map(\.id)) == Set(expectedLullabies.keys), "catalog lists every bundled MIDI file")
for (name, expected) in expectedLullabies {
    guard let data = FileManager.default.contents(atPath: "KidClockApp/Sounds/\(name).mid"),
          let notes = try? MidiSynth.parse(data) else {
        check(false, "\(name).mid missing or unreadable")
        continue
    }
    check(notes.count == expected.notes, "\(name): \(notes.count) notes, expected \(expected.notes)")
    let end = notes.map(\.end).max() ?? 0
    check(abs(end - expected.seconds) < 0.6, "\(name): lasts \(end) s, expected about \(expected.seconds)")
    check(notes.allSatisfy { $0.end > $0.start && (21...108).contains($0.key) }, "\(name): sane notes")
}

if let data = FileManager.default.contents(atPath: "KidClockApp/Sounds/brahms_lullaby.mid"),
   let notes = try? MidiSynth.parse(data) {
    let pcm = MidiSynth.render(notes)
    let peak = pcm.reduce(Float(0)) { max($0, abs($1)) }
    check(abs(pcm.count - Int(((notes.map(\.end).max() ?? 0) + 2.5) * MidiSynth.sampleRate)) <= 1, "render length = piece + 2.5 s tail")
    check(abs(peak - 0.7) < 0.001 && pcm.allSatisfy { $0.isFinite }, "rendered lullaby normalised to 0.7, no NaNs")
    check(pcm.suffix(Int(MidiSynth.sampleRate)).allSatisfy { abs($0) < 0.001 }, "silent tail before the loop restarts")
}

// Hand-made MIDI: format 0, running status, note-on velocity 0 as note-off, tempo change, drums ignored.
let tinyMidi = Data([
    0x4D, 0x54, 0x68, 0x64, 0, 0, 0, 6, 0, 0, 0, 1, 0x00, 0x60, // MThd, format 0, 1 track, 96 ppq
    0x4D, 0x54, 0x72, 0x6B, 0, 0, 0, 0x21,
    0x00, 0xFF, 0x51, 0x03, 0x0F, 0x42, 0x40, // tempo 1,000,000 us per quarter (60 bpm)
    0x00, 0x90, 60, 100,                       // C4 on
    0x60, 62, 90,                              // running status: D4 on after 1 beat
    0x00, 60, 0,                               // running status: C4 off (velocity 0)
    0x60, 0x80, 62, 0,                         // D4 off after another beat
    0x00, 0x99, 36, 100, 0x10, 0x89, 36, 0,    // drum on channel 10, ignored
    0x00, 0xFF, 0x2F, 0x00,
])
if let tiny = try? MidiSynth.parse(tinyMidi) {
    check(tiny == [MidiNote(start: 0, end: 1, key: 60, velocity: 100), MidiNote(start: 1, end: 2, key: 62, velocity: 90)],
          "tiny MIDI parsed as C4 0-1 s and D4 1-2 s, got \(tiny)")
} else {
    check(false, "tiny MIDI should parse")
}
check((try? MidiSynth.parse(Data("ID3 not midi".utf8))) == nil, "MP3 bytes are not taken for MIDI")

for kind in NoiseKind.allCases {
    let loop = NoiseSynth.render(kind)
    check(loop.count == Int(NoiseSynth.loopSeconds * NoiseSynth.sampleRate), "\(kind): 30 s loop")
    check(loop.allSatisfy { $0.isFinite && abs($0) <= 0.95 }, "\(kind): within -0.95...0.95")
    let rms = sqrt(loop.reduce(0.0) { $0 + Double($1) * Double($1) } / Double(loop.count))
    check(rms > 0.08 && rms < 0.2, "\(kind): steady loudness, rms \(rms)")
}
check(NoiseSynth.render(.pink, seconds: 2) == NoiseSynth.render(.pink, seconds: 2), "noise is deterministic")

// Sleep timer: full volume, then a 30-second fade, then off.
let timerStart = date(2026, 12, 14, 19, 0)
let fifteen = SleepTimer(start: timerStart, minutes: 15)
check(fifteen.volumeFactor(at: timerStart) == 1, "timer starts at full volume")
check(fifteen.volumeFactor(at: timerStart.addingTimeInterval(14 * 60)) == 1, "full volume a minute before the end")
check(abs(fifteen.volumeFactor(at: timerStart.addingTimeInterval(15 * 60 - 15)) - 0.5) < 1e-9, "half volume 15 s before the end")
check(fifteen.volumeFactor(at: fifteen.end) == 0 && fifteen.isFinished(at: fifteen.end), "silent and finished at the end")
check(!fifteen.isFinished(at: fifteen.end.addingTimeInterval(-1)), "not finished a second early")
check(SleepTimer.options == [0, 5, 10, 15, 30, 60], "timer choices: off, 5, 10, 15, 30, 60 min")
check(SleepTimer.countdown(fifteen.remaining(at: timerStart.addingTimeInterval(30))) == "14:30", "countdown text")
check(SleepTimer.label(60) == "1 h" && SleepTimer.label(0) == "Off", "timer labels")

// Sound ids round-trip, imported names never clash.
for c in [SoundChoice.lullaby("bach_prelude"), .noise(.ocean), .file("My song: v2.mp3")] {
    check(SoundChoice(id: c.id) == c, "sound id round trip \(c.id)")
}
check(SoundChoice(id: "noise:nope") == nil && SoundChoice(id: "junk") == nil, "bad ids rejected")
check(SoundCatalog.uniqueName(for: "Song.mp3", existing: ["Song.mp3", "Song 2.mp3"]) == "Song 3.mp3", "unique import names")
check(SoundCatalog.isMidi("a.MID") && !SoundCatalog.isMidi("a.mp3"), "MIDI detected by extension")

// Design styles: dial and clock angles round-trip to wake times.
check(ClockMath.dial24Angle(minutes: 6 * 60) == 90, "06:00 is a quarter of the 24 h dial")
check(ClockMath.minutes(dial24Angle: 101.25) == 6 * 60 + 45, "dial angle back to 06:45")
check(ClockMath.minutes(dial24Angle: -90) == 18 * 60, "negative dial angles wrap")
check(ClockMath.clock12Angle(minutes: 7 * 60) == 210, "7 o'clock is 210 degrees")
check(ClockMath.morningMinutes(clock12Angle: 210) == 7 * 60, "clock angle back to 07:00")
check(ClockMath.morningMinutes(clock12Angle: 359.9) == 0, "near 12 wraps to midnight")
check(abs(ClockMath.angle(dx: 1, dy: 0) - 90) < 1e-9 && abs(ClockMath.angle(dx: 0, dy: 1) - 180) < 1e-9, "angle from top, clockwise")
check(ClockMath.clampMorning(2 * 60) == 4 * 60 && ClockMath.clampMorning(12 * 60) == 11 * 60, "wake kept in the morning")
check(abs(night.progress(at: start.addingTimeInterval(night.duration / 4)) - 0.25) < 1e-9, "night progress")
check(WakeCalculator.nextWakeIsWeekend(after: fri, weekdayMinutes: 405, weekendMinutes: 435, calendar: cal), "Friday night edits the weekend time")
check(!WakeCalculator.nextWakeIsWeekend(after: sun, weekdayMinutes: 405, weekendMinutes: 435, calendar: cal), "Sunday night edits the weekday time")
check(DesignStyle(rawValue: "dial") == .dial && DesignStyle.allCases.count == 6, "six looks")
check(DesignStyle.allCases.filter { !$0.brightMorning } == [.classic, .dial], "only Classic and The Dial keep a black morning")

// Lively screens: stars and movement match Android (same numbers in LogicTest.kt).
check(Ambient.stars.count == 60 && Ambient.stars.allSatisfy { (0..<1).contains($0.x) && (0..<0.7).contains($0.y) }, "60 stars in the upper sky")
check(abs(Ambient.stars[0].x - 0.5226057) < 1e-6 && abs(Ambient.stars[59].y - 0.3814979) < 1e-6, "same stars on both platforms")
check(Ambient.loop(130, period: 260, offset: 0.75) == 0.25 && abs(Ambient.breath(at: 1.5) - 1) < 1e-9, "loops and breathing")
check(Ambient.shootingStar(at: 1.25) == 0.5 && Ambient.shootingStar(at: 20) == nil && Ambient.shootingStar(at: 151.25) != nil, "a shooting star every 150 s")

if failures == 0 { print("All logic checks passed") } else { print("\(failures) check(s) failed"); exit(1) }
