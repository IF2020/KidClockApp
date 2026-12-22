import Foundation

/// The app's look. Classic is the original line-art moon; the others are the design
/// directions picked from the UX exploration. Each one changes the parent's "Tonight" card and
/// the night, warm-up and wake screens the child sees. Schedules and sounds are shared.
enum DesignStyle: String, CaseIterable, Identifiable, Codable {
    case classic
    case storybook
    case dial
    case sky
    case buddy
    case clock

    var id: String { rawValue }

    var label: String {
        switch self {
        case .classic: return "Classic"
        case .storybook: return "Storybook"
        case .dial: return "The Dial"
        case .sky: return "Sky Journey"
        case .buddy: return "Sleepy Buddy"
        case .clock: return "Learn the Clock"
        }
    }

    var blurb: String {
        switch self {
        case .classic: return "A thin moon that morphs into a sun. Darkest screen."
        case .storybook: return "A picture-book moon in a nightcap over a little house."
        case .dial: return "A ring that fills up through the night until the sun."
        case .sky: return "The moon travels across the sky; the sun rises over the hills."
        case .buddy: return "Pip does the bedtime routine, sleeps with your child and wakes up with them."
        case .clock: return "A real clock face with a sun at wake-up time."
        }
    }

    /// Light parent screen (cream/paper) rather than the black one.
    var lightParentScreen: Bool { self == .storybook || self == .sky || self == .clock }

    /// The morning screen is bright (sky, paper or mint) rather than a gold sun on black.
    var brightMorning: Bool { self != .classic && self != .dial }

    /// The clock face shows hands, so it needs a redraw every minute rather than every five.
    var needsMinuteRedraws: Bool { self == .clock }
}

/// Maths shared by the Dial and Clock styles: converting between a time of day and an angle.
enum ClockMath {
    /// Angle in degrees, clockwise from 12 o'clock, on a 24-hour dial (midnight at the top).
    static func dial24Angle(minutes: Int) -> Double {
        Double(((minutes % 1440) + 1440) % 1440) / 1440 * 360
    }

    /// Angle in degrees on a 12-hour clock face (12 at the top).
    static func clock12Angle(minutes: Int) -> Double {
        Double(((minutes % 720) + 720) % 720) / 720 * 360
    }

    /// Minutes after midnight for an angle on the 24-hour dial, rounded to `step` minutes.
    static func minutes(dial24Angle angle: Double, step: Int = 5) -> Int {
        let a = (angle.truncatingRemainder(dividingBy: 360) + 360).truncatingRemainder(dividingBy: 360)
        let raw = a / 360 * 1440
        return (Int((raw / Double(step)).rounded()) * step) % 1440
    }

    /// A morning wake-up time (always AM) for an angle on the 12-hour clock face.
    static func morningMinutes(clock12Angle angle: Double, step: Int = 5) -> Int {
        let a = (angle.truncatingRemainder(dividingBy: 360) + 360).truncatingRemainder(dividingBy: 360)
        let raw = a / 360 * 720
        return (Int((raw / Double(step)).rounded()) * step) % 720
    }

    /// Angle (degrees clockwise from the top) of a point relative to the centre, y pointing down.
    static func angle(dx: Double, dy: Double) -> Double {
        let deg = atan2(dx, -dy) * 180 / .pi
        return deg < 0 ? deg + 360 : deg
    }

    /// Keeps a wake time inside sensible morning hours (04:00–11:00).
    static func clampMorning(_ minutes: Int) -> Int {
        min(11 * 60, max(4 * 60, minutes))
    }
}

extension SleepSchedule {
    /// 0 at the start of the session, 1 at wake.
    func progress(at now: Date) -> Double {
        clamp01(now.timeIntervalSince(start) / max(1, duration))
    }
}

extension WakeCalculator {
    /// True when the next wake-up falls on a Saturday or Sunday (so "tonight" edits the weekend time).
    static func nextWakeIsWeekend(after now: Date, weekdayMinutes: Int, weekendMinutes: Int,
                                  calendar: Calendar = .current) -> Bool {
        let wake = nextWake(after: now, weekdayMinutes: weekdayMinutes, weekendMinutes: weekendMinutes, calendar: calendar)
        return calendar.isDateInWeekend(wake)
    }
}
