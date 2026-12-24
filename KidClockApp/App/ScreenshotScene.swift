import Foundation

/// Debug builds only: lets the screenshot workflow open the app straight into one screen,
/// e.g. `xcrun simctl launch booted com.kidclock.moonrise -MRScene night`.
/// Release builds always return nil, so none of this reaches the App Store.
enum ScreenshotScene: String {
    case home, receipt, sounds, picker, display, night, warmup, morph, sun, demo

    static var current: ScreenshotScene? {
        #if DEBUG
        return UserDefaults.standard.string(forKey: "MRScene").flatMap(ScreenshotScene.init(rawValue:))
        #else
        return nil
        #endif
    }

    /// Debug builds only: `-MRStyle dial` opens the app in that look without saving it.
    static var style: DesignStyle? {
        #if DEBUG
        return UserDefaults.standard.string(forKey: "MRStyle").flatMap(DesignStyle.init(rawValue:))
        #else
        return nil
        #endif
    }

    /// Debug builds only: `-MRCharging YES` shows the lively screens. Simulators can't report a charger.
    static var charging: Bool {
        #if DEBUG
        return UserDefaults.standard.bool(forKey: "MRCharging")
        #else
        return false
        #endif
    }

    /// A fixed point in a night for the child-facing scenes.
    func schedule(now: Date = Date()) -> SleepSchedule? {
        let h: TimeInterval = 3600
        switch self {
        case .night: return .night(from: now.addingTimeInterval(-2 * h), until: now.addingTimeInterval(8 * h))
        case .warmup: return .night(from: now.addingTimeInterval(-9 * h), until: now.addingTimeInterval(15 * 60))
        case .morph: return .night(from: now.addingTimeInterval(-10 * h), until: now.addingTimeInterval(-2))
        case .sun: return .night(from: now.addingTimeInterval(-11 * h), until: now.addingTimeInterval(-h))
        case .demo: return .demo(from: now.addingTimeInterval(-60))
        default: return nil
        }
    }
}
