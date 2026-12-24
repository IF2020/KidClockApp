import Foundation
import Combine

enum NightColor: String, CaseIterable, Identifiable {
    case amber
    case blue
    var id: String { rawValue }
    var label: String { self == .amber ? "Warm amber" : "Soft blue" }
}

enum WakeSound: String, CaseIterable, Identifiable {
    case silent
    case chime
    case birds
    case bells
    var id: String { rawValue }
    var label: String {
        switch self {
        case .silent: return "Silent (visual only)"
        case .chime: return "Soft chime"
        case .birds: return "Bird chirps"
        case .bells: return "Gentle bells"
        }
    }
}

/// Parent settings, saved on device only (no network, no analytics).
final class AppSettings: ObservableObject {
    private let defaults: UserDefaults

    @Published var weekdayWakeMinutes: Int { didSet { defaults.set(weekdayWakeMinutes, forKey: Keys.weekday) } }
    @Published var weekendWakeMinutes: Int { didSet { defaults.set(weekendWakeMinutes, forKey: Keys.weekend) } }
    @Published var showDigits: Bool { didSet { defaults.set(showDigits, forKey: Keys.digits) } }
    @Published var starsEnabled: Bool { didSet { defaults.set(starsEnabled, forKey: Keys.stars) } }
    @Published var starCount: Int { didSet { defaults.set(starCount, forKey: Keys.starCount) } }
    /// Software dimming of the artwork, 0.01...1.
    @Published var strokeOpacity: Double { didSet { defaults.set(strokeOpacity, forKey: Keys.opacity) } }
    /// Show the richer, moving screens while the device is charging.
    @Published var livelyWhenCharging: Bool { didSet { defaults.set(livelyWhenCharging, forKey: Keys.lively) } }
    @Published var nightColor: NightColor { didSet { defaults.set(nightColor.rawValue, forKey: Keys.color) } }
    @Published var wakeSound: WakeSound { didSet { defaults.set(wakeSound.rawValue, forKey: Keys.sound) } }
    /// Sleep sounds: what to play (see SoundChoice ids), the timer, volume, and whether it starts with Sleep Mode.
    @Published var sleepSoundID: String { didSet { defaults.set(sleepSoundID, forKey: Keys.sleepSound) } }
    @Published var sleepTimerMinutes: Int { didSet { defaults.set(sleepTimerMinutes, forKey: Keys.sleepTimer) } }
    @Published var sleepVolume: Double { didSet { defaults.set(sleepVolume, forKey: Keys.sleepVolume) } }
    @Published var soundWithSleepMode: Bool { didSet { defaults.set(soundWithSleepMode, forKey: Keys.soundWithSleep) } }
    @Published var pinEnabled: Bool { didSet { defaults.set(pinEnabled, forKey: Keys.pinEnabled) } }
    @Published var pin: String { didSet { defaults.set(pin, forKey: Keys.pin) } }
    @Published var efficientMornings: Int { didSet { defaults.set(efficientMornings, forKey: Keys.mornings) } }
    /// Battery percent per hour measured on this device during past nights. 0 until there is one.
    @Published var drainPerHour: Double { didSet { defaults.set(drainPerHour, forKey: Keys.drain) } }
    @Published var reviewRequested: Bool { didSet { defaults.set(reviewRequested, forKey: Keys.reviewed) } }
    /// Which look the app uses (Classic, Storybook, Dial, Sky Journey, Sleepy Buddy, Learn the Clock).
    @Published var designStyle: DesignStyle { didSet { defaults.set(designStyle.rawValue, forKey: Keys.style) } }
    /// Sleepy Buddy's bedtime routine: the steps ticked off, and the evening they belong to.
    @Published var routineDone: [String] { didSet { defaults.set(routineDone, forKey: Keys.routineDone) } }
    @Published var routineDay: String { didSet { defaults.set(routineDay, forKey: Keys.routineDay) } }

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        weekdayWakeMinutes = defaults.object(forKey: Keys.weekday) as? Int ?? (6 * 60 + 45)
        weekendWakeMinutes = defaults.object(forKey: Keys.weekend) as? Int ?? (7 * 60 + 15)
        showDigits = defaults.object(forKey: Keys.digits) as? Bool ?? false
        starsEnabled = defaults.object(forKey: Keys.stars) as? Bool ?? true
        starCount = defaults.object(forKey: Keys.starCount) as? Int ?? 8
        strokeOpacity = defaults.object(forKey: Keys.opacity) as? Double ?? 0.6
        livelyWhenCharging = defaults.object(forKey: Keys.lively) as? Bool ?? true
        nightColor = NightColor(rawValue: defaults.string(forKey: Keys.color) ?? "") ?? .amber
        wakeSound = WakeSound(rawValue: defaults.string(forKey: Keys.sound) ?? "") ?? .silent
        sleepSoundID = defaults.string(forKey: Keys.sleepSound) ?? SoundCatalog.defaultChoice.id
        sleepTimerMinutes = defaults.object(forKey: Keys.sleepTimer) as? Int ?? 15
        sleepVolume = defaults.object(forKey: Keys.sleepVolume) as? Double ?? 0.5
        soundWithSleepMode = defaults.object(forKey: Keys.soundWithSleep) as? Bool ?? false
        pinEnabled = defaults.object(forKey: Keys.pinEnabled) as? Bool ?? false
        pin = defaults.string(forKey: Keys.pin) ?? ""
        efficientMornings = defaults.object(forKey: Keys.mornings) as? Int ?? 0
        drainPerHour = defaults.object(forKey: Keys.drain) as? Double ?? 0
        reviewRequested = defaults.object(forKey: Keys.reviewed) as? Bool ?? false
        designStyle = DesignStyle(rawValue: defaults.string(forKey: Keys.style) ?? "") ?? .classic
        if let shot = ScreenshotScene.style { designStyle = shot }
        routineDone = defaults.stringArray(forKey: Keys.routineDone) ?? []
        routineDay = defaults.string(forKey: Keys.routineDay) ?? ""
    }

    /// The wake time that applies to the next morning: the weekend time on Friday and Saturday
    /// nights, the weekday time otherwise. Setting it changes whichever of the two applies.
    var tonightWakeMinutes: Int {
        get { tonightIsWeekend ? weekendWakeMinutes : weekdayWakeMinutes }
        set {
            if tonightIsWeekend { weekendWakeMinutes = newValue } else { weekdayWakeMinutes = newValue }
        }
    }

    var tonightIsWeekend: Bool {
        WakeCalculator.nextWakeIsWeekend(after: Date(), weekdayMinutes: weekdayWakeMinutes, weekendMinutes: weekendWakeMinutes)
    }

    enum Keys {
        static let lively = "livelyWhenCharging"
        static let weekday = "weekdayWakeMinutes"
        static let weekend = "weekendWakeMinutes"
        static let digits = "showDigits"
        static let stars = "starsEnabled"
        static let starCount = "starCount"
        static let opacity = "strokeOpacity"
        static let color = "nightColor"
        static let sound = "wakeSound"
        static let sleepSound = "sleepSoundID"
        static let sleepTimer = "sleepTimerMinutes"
        static let sleepVolume = "sleepVolume"
        static let soundWithSleep = "soundWithSleepMode"
        static let pinEnabled = "pinEnabled"
        static let pin = "parentPIN"
        static let mornings = "efficientMornings"
        static let drain = "drainPerHour"
        static let reviewed = "reviewRequested"
        static let style = "designStyle"
        static let routineDone = "routineDone"
        static let routineDay = "routineDay"
    }
}
