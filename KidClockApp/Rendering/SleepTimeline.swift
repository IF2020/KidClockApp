import SwiftUI

/// The overnight redraw schedule. Between 5-minute ticks SwiftUI does no work at all, so the
/// GPU stays idle; the only smooth (30 fps) stretch is the 20-second sunrise at wake.
struct SleepTimeline: TimelineSchedule {
    let schedule: SleepSchedule
    /// Seconds between overnight redraws: 300 normally, 60 when the corner clock is shown.
    let coarseInterval: TimeInterval

    static let smoothInterval: TimeInterval = 1.0 / 30.0

    func entries(from startDate: Date, mode: TimelineScheduleMode) -> Entries {
        Entries(schedule: schedule, coarse: coarseInterval, nextDate: startDate,
                lowFrequency: mode == .lowFrequency)
    }

    struct Entries: Sequence, IteratorProtocol {
        let schedule: SleepSchedule
        let coarse: TimeInterval
        var nextDate: Date
        let lowFrequency: Bool

        mutating func next() -> Date? {
            let current = nextDate
            nextDate = SleepTimeline.date(after: current, schedule: schedule, coarse: coarse, lowFrequency: lowFrequency)
            return current
        }
    }

    /// Pure function so it can be unit-tested without SwiftUI.
    static func date(after current: Date, schedule: SleepSchedule, coarse: TimeInterval, lowFrequency: Bool = false) -> Date {
        if schedule.needsSmoothAnimation(at: current) && !lowFrequency {
            return current.addingTimeInterval(smoothInterval)
        }
        // Next aligned coarse tick (e.g. on the 5-minute mark), but never skip a stage boundary.
        let t = current.timeIntervalSinceReferenceDate
        var candidate = Date(timeIntervalSinceReferenceDate: (floor(t / coarse) + 1) * coarse)
        for boundary in [schedule.warmupStart, schedule.wake, schedule.sunUp] where boundary > current && boundary < candidate {
            candidate = boundary
        }
        return candidate
    }
}
