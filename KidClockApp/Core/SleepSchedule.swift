import Foundation

/// What kind of session is running. Night and nap use real time; demo compresses a night into 10 seconds.
enum SessionKind: String, Codable {
    case night
    case nap
    case demo
}

/// A single sleep session: when it started, when the child may get up, and how long
/// the pre-wake warm-up and the moon-to-sun morph last.
///
/// The rule the child learns is "moon means stay in bed, sun means get up", so nothing sun-shaped
/// may appear before `wake`. The warm-up only changes the moon's colour.
struct SleepSchedule: Codable, Equatable {
    var kind: SessionKind
    var start: Date
    var wake: Date
    /// Stage 2 length (spec: 30 minutes before wake for a night).
    var warmup: TimeInterval
    /// Length of the smooth moon-to-sun morph, which starts exactly at wake.
    var morph: TimeInterval

    static let nightWarmup: TimeInterval = 30 * 60
    static let nightMorph: TimeInterval = 20
    /// How long after wake the app holds the screen on. Later than this the phone may lock as usual,
    /// so a forgotten phone doesn't burn its battery all day.
    static let morningScreenOn: TimeInterval = 3 * 3600

    /// A full night that ends at `wake`.
    static func night(from start: Date, until wake: Date) -> SleepSchedule {
        let total = max(1, wake.timeIntervalSince(start))
        // Very short "nights" (parent starting late) keep the same proportions.
        let warm = min(nightWarmup, total * 0.25)
        let morph = min(nightMorph, warm)
        return SleepSchedule(kind: .night, start: start, wake: wake, warmup: warm, morph: morph)
    }

    /// An afternoon nap of `duration` seconds starting at `start`.
    static func nap(from start: Date, duration: TimeInterval) -> SleepSchedule {
        let warm = min(nightWarmup, duration * 0.25)
        let morph = min(nightMorph, warm)
        return SleepSchedule(kind: .nap, start: start, wake: start.addingTimeInterval(duration), warmup: warm, morph: morph)
    }

    /// The 10-second bedtime demo: 6 s of night with stars going out, 2 s of warm-up, 2 s of sunrise.
    static func demo(from start: Date) -> SleepSchedule {
        SleepSchedule(kind: .demo, start: start, wake: start.addingTimeInterval(8), warmup: 2, morph: 2)
    }

    var duration: TimeInterval { wake.timeIntervalSince(start) }
    var warmupStart: Date { wake.addingTimeInterval(-warmup) }
    /// When the sun is fully up.
    var sunUp: Date { wake.addingTimeInterval(morph) }

    func state(at now: Date) -> NightState {
        let stage1Length = max(0.001, warmupStart.timeIntervalSince(start))
        let elapsed = now.timeIntervalSince(start)

        let starsRemaining = clamp01(1 - elapsed / stage1Length)
        let warmth = warmup > 0 ? clamp01(now.timeIntervalSince(warmupStart) / warmup) : (now >= wake ? 1 : 0)
        let morphT = morph > 0 ? clamp01(now.timeIntervalSince(wake) / morph) : (now >= wake ? 1 : 0)

        let stage: NightStage
        if now >= wake {
            stage = .okToWake
        } else if now >= warmupStart {
            stage = .warmup
        } else {
            stage = .deepNight
        }
        return NightState(stage: stage, starsRemaining: starsRemaining, warmth: warmth, morph: morphT)
    }

    /// True while the screen should animate smoothly (the short sunrise after wake), false while
    /// it can sleep between 5-minute updates.
    func needsSmoothAnimation(at now: Date) -> Bool {
        if kind == .demo { return true }
        return now >= wake && now <= sunUp
    }

    /// True through the night and the first hours of the morning.
    func keepsScreenOn(at now: Date) -> Bool {
        now < wake.addingTimeInterval(Self.morningScreenOn)
    }
}

enum NightStage: String, Equatable {
    case deepNight
    case warmup
    case okToWake
}

/// Everything the renderer needs to draw one frame.
struct NightState: Equatable {
    var stage: NightStage
    /// 1 at bedtime, 0 when the warm-up starts.
    var starsRemaining: Double
    /// 0 before the warm-up, 1 at wake: drives the colour shift toward gold.
    var warmth: Double
    /// 0 = sleeping moon, 1 = smiling sun. Always 0 before wake.
    var morph: Double

    /// How many of `total` countdown stars are still lit.
    func litStars(of total: Int) -> Int {
        guard total > 0 else { return 0 }
        if stage != .deepNight { return 0 }
        return min(total, Int((starsRemaining * Double(total)).rounded(.up)))
    }
}

/// Wake-time rules for weekday/weekend presets.
enum WakeCalculator {
    /// The next wake moment after `now`, using `weekdayMinutes` on Mon–Fri mornings and
    /// `weekendMinutes` on Sat/Sun mornings (minutes after midnight).
    /// A wake time less than `minimumLead` away is skipped to the following day.
    static func nextWake(after now: Date,
                         weekdayMinutes: Int,
                         weekendMinutes: Int,
                         calendar: Calendar = .current,
                         minimumLead: TimeInterval = 60) -> Date {
        let today = calendar.startOfDay(for: now)
        for offset in 0...7 {
            guard let day = calendar.date(byAdding: .day, value: offset, to: today) else { continue }
            let minutes = calendar.isDateInWeekend(day) ? weekendMinutes : weekdayMinutes
            guard let candidate = calendar.date(bySettingHour: minutes / 60, minute: minutes % 60, second: 0, of: day) else { continue }
            if candidate.timeIntervalSince(now) >= minimumLead {
                return candidate
            }
        }
        return now.addingTimeInterval(10 * 3600)
    }
}

/// Small pixel offsets that move the artwork every 15 minutes to avoid OLED burn-in.
enum BurnInShift {
    static let period: TimeInterval = 15 * 60
    private static let pattern: [(Double, Double)] = [
        (0, 0), (1.5, 0), (1.5, 1.5), (0, 1.5), (-1.5, 1.5), (-1.5, 0), (-1.5, -1.5), (0, -1.5), (1.5, -1.5)
    ]

    static func offset(at date: Date) -> (x: Double, y: Double) {
        let slot = Int(date.timeIntervalSinceReferenceDate / period)
        let p = pattern[((slot % pattern.count) + pattern.count) % pattern.count]
        return (p.0, p.1)
    }
}

/// Formats durations like "10h 15m".
enum DurationText {
    static func short(_ interval: TimeInterval) -> String {
        let totalMinutes = max(0, Int(interval / 60))
        let h = totalMinutes / 60
        let m = totalMinutes % 60
        if h == 0 { return "\(m)m" }
        return "\(h)h \(m)m"
    }
}

@inline(__always)
func clamp01(_ x: Double) -> Double { min(1, max(0, x)) }
