import Foundation
import Combine

/// Owns the running sleep session (night, nap or demo) and the morning receipt.
@MainActor
final class SessionController: ObservableObject {
    @Published private(set) var schedule: SleepSchedule?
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
            return
        }
        restore()
    }

    var isActive: Bool { schedule != nil }

    // MARK: Starting

    func startNight(settings: AppSettings, now: Date = Date()) {
        let wake = WakeCalculator.nextWake(after: now,
                                           weekdayMinutes: settings.weekdayWakeMinutes,
                                           weekendMinutes: settings.weekendWakeMinutes)
        begin(.night(from: now, until: wake))
    }

    func startNap(minutes: Int, now: Date = Date()) {
        begin(.nap(from: now, duration: TimeInterval(minutes * 60)))
    }

    func startDemo(now: Date = Date()) {
        receipt = nil
        schedule = .demo(from: now)
        ScreenControl.enterSleepMode(dimHardware: false)
    }

    private func begin(_ newSchedule: SleepSchedule) {
        receipt = nil
        schedule = newSchedule
        snapshot = battery.begin(now: newSchedule.start)
        battery.watchForCharging { [weak self] in
            guard let self else { return }
            self.snapshot?.wasUnpluggedOnly = false
            self.persist()
        }
        ScreenControl.enterSleepMode(dimHardware: true)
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
        guard let s = schedule, s.kind == .demo, now >= s.wake.addingTimeInterval(4) else { return }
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
            return
        }
        schedule = s
        if let bData = defaults.data(forKey: "activeSnapshot"),
           let b = try? dec.decode(BatterySnapshot.self, from: bData) {
            snapshot = b
        }
        _ = battery.begin()
        battery.watchForCharging { [weak self] in
            self?.snapshot?.wasUnpluggedOnly = false
            self?.persist()
        }
        ScreenControl.enterSleepMode(dimHardware: true)
    }
}
