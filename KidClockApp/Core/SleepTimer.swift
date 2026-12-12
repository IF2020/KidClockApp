import Foundation

/// The sleep timer that turns the lullaby or noise off by itself, fading out over the last 30 seconds.
struct SleepTimer: Equatable {
    /// Choices offered to the parent, in minutes. 0 means "keep playing".
    static let options = [0, 5, 10, 15, 30, 60]
    static let fadeSeconds: TimeInterval = 30

    let start: Date
    let minutes: Int

    var end: Date { start.addingTimeInterval(TimeInterval(minutes * 60)) }

    func remaining(at now: Date) -> TimeInterval { max(0, end.timeIntervalSince(now)) }
    func isFinished(at now: Date) -> Bool { remaining(at: now) <= 0 }

    /// 1 while playing normally, then down to 0 across the final fade.
    func volumeFactor(at now: Date) -> Double {
        let fade = min(Self.fadeSeconds, TimeInterval(minutes * 60))
        return min(1, max(0, remaining(at: now) / fade))
    }

    static func label(_ minutes: Int) -> String {
        minutes == 0 ? "Off" : minutes == 60 ? "1 h" : "\(minutes) min"
    }

    /// "12:05" for the countdown shown on the parent screen.
    static func countdown(_ seconds: TimeInterval) -> String {
        let s = Int(seconds.rounded(.up))
        return String(format: "%d:%02d", s / 60, s % 60)
    }
}
