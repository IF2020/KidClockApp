// Foundation-only checks for the sleep-trainer logic. Runs on macOS or Linux:
//   swiftc -o /tmp/logic KidClockApp/Core/SleepSchedule.swift KidClockApp/Core/BatteryReceipt.swift LogicTests/main.swift && /tmp/logic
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
check(night.warmup == 30 * 60 && night.morph == 5 * 60, "night uses 30 min warm-up and 5 min morph")

var s = night.state(at: start)
check(s.stage == .deepNight && s.litStars(of: 8) == 8 && s.morph == 0 && s.warmth == 0, "bedtime: all stars, moon")

s = night.state(at: start.addingTimeInterval(night.warmupStart.timeIntervalSince(start) / 2))
check(s.litStars(of: 8) == 4, "halfway through stage 1 → 4 of 8 stars, got \(s.litStars(of: 8))")

s = night.state(at: wake.addingTimeInterval(-20 * 60))
check(s.stage == .warmup && s.litStars(of: 8) == 0 && abs(s.warmth - 1.0 / 3.0) < 0.001 && s.morph == 0, "20 min before wake: warming, no stars")

s = night.state(at: wake.addingTimeInterval(-150))
check(abs(s.morph - 0.5) < 0.001, "2.5 min before wake: halfway through morph, got \(s.morph)")
check(night.needsSmoothAnimation(at: wake.addingTimeInterval(-150)), "morph window animates smoothly")
check(!night.needsSmoothAnimation(at: start.addingTimeInterval(3600)), "deep night does not animate")

s = night.state(at: wake)
check(s.stage == .okToWake && s.morph == 1 && s.warmth == 1, "wake time: sun")

// Nap schedule proportions.
let nap = SleepSchedule.nap(from: start, duration: 45 * 60)
check(nap.warmup == 11.25 * 60 && nap.morph == 5 * 60, "45 min nap: warm-up 11.25 min, morph 5 min")

// Demo is exactly 10 seconds.
let demo = SleepSchedule.demo(from: start)
check(demo.duration == 10, "demo lasts 10 s")
check(demo.state(at: start.addingTimeInterval(3)).litStars(of: 6) == 3, "demo halfway through night: half the stars")
check(demo.state(at: start.addingTimeInterval(10)).stage == .okToWake, "demo ends on the sun")

// Burn-in shift stays within 2 px and changes every 15 min.
let o1 = BurnInShift.offset(at: start)
let o2 = BurnInShift.offset(at: start.addingTimeInterval(15 * 60))
check(abs(o1.x) <= 2 && abs(o1.y) <= 2, "shift within 2 px")
check(o1.x != o2.x || o1.y != o2.y, "shift moves every 15 min")

// Battery receipt texts from the spec.
let snap = BatterySnapshot(startLevel: 0.80, startTimestamp: start, wasUnpluggedOnly: true)
let r = BatteryReceipt.make(from: snap, endLevel: 0.78, end: start.addingTimeInterval(10 * 3600 + 15 * 60))
check(r.text == "Sleep Cycle: 10h 15m • Battery used: 2% (Eco-OLED)", "unplugged text, got \(r.text)")
check(r.isEfficient, "2% counts as efficient")

let plugged = BatteryReceipt.make(from: BatterySnapshot(startLevel: 0.5, startTimestamp: start, wasUnpluggedOnly: false),
                                  endLevel: 0.9, end: start.addingTimeInterval(10 * 3600 + 15 * 60))
check(plugged.text == "Sleep Cycle: 10h 15m • Eco-OLED Active (Zero Blue Light)", "plugged text, got \(plugged.text)")

let heavy = BatteryReceipt.make(from: snap, endLevel: 0.70, end: start.addingTimeInterval(3600))
check(heavy.batteryDelta == 10 && !heavy.isEfficient, "10% is not efficient")

let charged = BatteryReceipt.make(from: snap, endLevel: 0.95, end: start.addingTimeInterval(3600))
check(charged.batteryDelta == 0, "delta never negative")

if failures == 0 { print("All logic checks passed") } else { print("\(failures) check(s) failed"); exit(1) }
