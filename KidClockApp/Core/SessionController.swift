import Foundation
import Combine

/// Owns the running sleep session (night, nap or demo) and the morning receipt.
@MainActor
final class SessionController: ObservableObject {
    @Published private(set) var schedule: SleepSchedule?
    /// A charger is attached. Kept up to date while a session runs.
    @Published private(set) var isCharging = false
    @Published var receipt: BatteryReceipt?
    /// Set when the third efficient morning completes; the parent screen asks for a review.
    @Published var shouldRequestReview = false

    private let battery = BatteryTracker()
    private var snapshot: BatterySnapshot?
    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        if let scene = ScreenshotScene.current {
            schedule = scene.schedule()
            isCharging = ScreenshotScene.charging
            return
        }
        restore()
    }

    var isActive: Bool { schedule != nil }

    /// Show the richer, moving screens: only with power to spare, and only if the parent wants them.
    var isLively: Bool { isCharging && (defaults.object(forKey: AppSettings.Keys.lively) as? Bool ?? true) }

    /// The charger may have come or gone while the app was in the background.
    func returnedToFront() {
        if isActive && ScreenshotScene.current == nil { isCharging = BatteryTracker.read().pluggedIn }
        refreshScreen()
    }

    private func chargerChanged(_ pluggedIn: Bool) {
        isCharging = pluggedIn
        refreshScreen()
        if pluggedIn {
            snapshot?.wasUnpluggedOnly = false
            persist()
        }
    }

    // MARK: Starting

    func startNight(settings: AppSettings, now: Date = Date()) {
        begin(.night(from: now, until: Self.nextWake(settings: settings, now: now)))
    }

    static func nextWake(settings: AppSettings, now: Date = Date()) -> Date {
        WakeCalculator.nextWake(after: now,
                                weekdayMinutes: settings.weekdayWakeMinutes,
                                weekendMinutes: settings.weekendWakeMinutes)
    }

    /// Anything that could stop the clock reaching the sun, to show before starting. Nil when all is well.
    func startWarning(settings: AppSettings, duration: TimeInterval) -> String? {
        let battery = BatteryTracker.read()
        var parts: [String] = []
        if let low = BatteryForecast.warning(level: battery.level, pluggedIn: battery.pluggedIn,
                                             duration: duration, measuredDrain: settings.drainPerHour) {
            parts.append(low)
        }
        // iOS power saving can lock the screen even though the app asks it to stay on.
        if ProcessInfo.processInfo.isLowPowerModeEnabled {
            parts.append("Low Power Mode is on and may turn the screen off during the night. You can turn it off in Settings, under Battery.")
        }
        return parts.isEmpty ? nil : parts.joined(separator: "\n\n")
    }

    /// Sets brightness and auto-lock for this moment of the session. Called at each change of stage
    /// and whenever the app comes back to the front, because locking the device resets both.
    func refreshScreen(now: Date = Date()) {
        guard let schedule, ScreenshotScene.current == nil else { return }
        ScreenControl.apply(dimHardware: schedule.kind != .demo, morning: now >= schedule.wake, lively: isLively,
                            keepAwake: schedule.keepsScreenOn(at: now))
    }

    func startNap(minutes: Int, now: Date = Date()) {
        begin(.nap(from: now, duration: TimeInterval(minutes * 60)))
    }

    func startDemo(now: Date = Date()) {
        receipt = nil
        isCharging = BatteryTracker.read().pluggedIn
        schedule = .demo(from: now)
        refreshScreen(now: now)
    }

    private func begin(_ newSchedule: SleepSchedule) {
        receipt = nil
        schedule = newSchedule
        snapshot = battery.begin(now: newSchedule.start)
        isCharging = BatteryTracker.read().pluggedIn
        battery.watchCharger { [weak self] in self?.chargerChanged($0) }
        refreshScreen(now: newSchedule.start)
        persist()
    }

    // MARK: Ending

    /// Called after the parent's 3-second hold (or PIN). Builds the battery receipt.
    func stop(settings: AppSettings, now: Date = Date()) {
        guard let current = schedule else { return }
        ScreenControl.exitSleepMode()
        schedule = nil

        if current.kind == .demo {
            clearPersisted()
            return
        }

        let end = battery.end()
        if var snap = snapshot {
            if end.pluggedIn { snap.wasUnpluggedOnly = false }
            let r = BatteryReceipt.make(from: snap, endLevel: end.level, end: now)
            receipt = r
            if let rate = BatteryForecast.learn(from: r, previous: settings.drainPerHour) { settings.drainPerHour = rate }
            let reachedSun = now >= current.wake
            if current.kind == .night && reachedSun && r.isEfficient {
                settings.efficientMornings += 1
                if settings.efficientMornings >= 3 && !settings.reviewRequested {
                    settings.reviewRequested = true
                    shouldRequestReview = true
                }
            }
        }
        snapshot = nil
        clearPersisted()
    }

    /// Demo sessions end by themselves a few seconds after the sun appears.
    func finishDemoIfNeeded(now: Date = Date()) {
        guard let s = schedule, s.kind == .demo, now >= s.sunUp.addingTimeInterval(4) else { return }
        schedule = nil
        ScreenControl.exitSleepMode()
    }

    // MARK: Persistence (so a relaunch in the night resumes the same session)

    private func persist() {
        let enc = JSONEncoder()
        if let schedule, let data = try? enc.encode(schedule) { defaults.set(data, forKey: "activeSchedule") }
        if let snapshot, let data = try? enc.encode(snapshot) { defaults.set(data, forKey: "activeSnapshot") }
    }

    private func clearPersisted() {
        defaults.removeObject(forKey: "activeSchedule")
        defaults.removeObject(forKey: "activeSnapshot")
    }

    private func restore() {
        let dec = JSONDecoder()
        guard let sData = defaults.data(forKey: "activeSchedule"),
              let s = try? dec.decode(SleepSchedule.self, from: sData),
              s.kind != .demo,
              Date() < s.wake.addingTimeInterval(6 * 3600) else {
            clearPersisted()
            // If the app was killed during an old night, the screen may still be at 1%.
            ScreenControl.exitSleepMode()
            return
        }
        schedule = s
        if let bData = defaults.data(forKey: "activeSnapshot"),
           let b = try? dec.decode(BatterySnapshot.self, from: bData) {
            snapshot = b
        }
        _ = battery.begin()
        isCharging = BatteryTracker.read().pluggedIn
        battery.watchCharger { [weak self] in self?.chargerChanged($0) }
        refreshScreen()
    }
}
