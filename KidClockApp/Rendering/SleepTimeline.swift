import SwiftUI

/// The overnight redraw schedule. Between 5-minute ticks SwiftUI does no work at all, so the
/// GPU stays idle; the only smooth (30 fps) stretch is the 20-second sunrise at wake.
/// While the device charges, the lively screens move gently at 15 fps instead.
struct SleepTimeline: TimelineSchedule {
    let schedule: SleepSchedule
    /// Seconds between overnight redraws: 300 normally, 60 when the corner clock is shown.
    let coarseInterval: TimeInterval
    /// Charging, with movement allowed.
    var lively = false

    static let smoothInterval: TimeInterval = 1.0 / 30.0

    func entries(from startDate: Date, mode: TimelineScheduleMode) -> Entries {
        Entries(schedule: schedule, coarse: coarseInterval, lively: lively, nextDate: startDate,
                lowFrequency: mode == .lowFrequency)
    }

    struct Entries: Sequence, IteratorProtocol {
        let schedule: SleepSchedule
        let coarse: TimeInterval
        let lively: Bool
        var nextDate: Date
        let lowFrequency: Bool

        mutating func next() -> Date? {
            let current = nextDate
            nextDate = SleepTimeline.date(after: current, schedule: schedule, coarse: coarse, lively: lively, lowFrequency: lowFrequency)
            return current
        }
    }

    /// Pure function so it can be unit-tested without SwiftUI.
    static func date(after current: Date, schedule: SleepSchedule, coarse: TimeInterval, lively: Bool = false, lowFrequency: Bool = false) -> Date {
        if schedule.needsSmoothAnimation(at: current) && !lowFrequency {
            return current.addingTimeInterval(smoothInterval)
        }
        if lively && !lowFrequency { return current.addingTimeInterval(Ambient.frameInterval) }
        // Next aligned coarse tick (e.g. on the 5-minute mark), but never skip a stage boundary.
        let t = current.timeIntervalSinceReferenceDate
        var candidate = Date(timeIntervalSinceReferenceDate: (floor(t / coarse) + 1) * coarse)
        for boundary in [schedule.warmupStart, schedule.wake, schedule.sunUp] where boundary > current && boundary < candidate {
            candidate = boundary
        }
        return candidate
    }
}
