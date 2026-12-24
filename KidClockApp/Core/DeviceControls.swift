import UIKit

/// Hardware screen controls: 1% brightness overnight (5% while charging) and no auto-lock while the clock runs.
///
/// iOS drops an app's brightness when the device locks, and keeps it if the app is killed. So the
/// night level is applied again each time the app comes back, and the parent's own level is stored
/// so that it can be put back even after a relaunch.
@MainActor
enum ScreenControl {
    private static let savedKey = "savedBrightness"
    private static var savedBrightness: CGFloat? {
        get { (UserDefaults.standard.object(forKey: savedKey) as? Double).map { CGFloat($0) } }
        set {
            if let newValue {
                UserDefaults.standard.set(Double(newValue), forKey: savedKey)
            } else {
                UserDefaults.standard.removeObject(forKey: savedKey)
            }
        }
    }

    static let nightBrightness: CGFloat = 0.01
    /// Raised slightly once the sun is up so the morning signal is visible in daylight.
    static let morningBrightness: CGFloat = 0.2
    /// While charging there is power to spare, but the room should still be dark enough to sleep in.
    static let livelyNightBrightness: CGFloat = 0.05
    static let livelyMorningBrightness: CGFloat = 0.4

    /// Safe to call again at any point in a session.
    static func apply(dimHardware: Bool, morning: Bool, lively: Bool, keepAwake: Bool) {
        UIApplication.shared.isIdleTimerDisabled = keepAwake
        guard dimHardware else { return }
        if savedBrightness == nil { savedBrightness = UIScreen.main.brightness }
        let target = lively ? (morning ? livelyMorningBrightness : livelyNightBrightness)
            : (morning ? morningBrightness : nightBrightness)
        if abs(UIScreen.main.brightness - target) > 0.001 { UIScreen.main.brightness = target }
    }

    /// The app went to the background: give the parent their brightness back for now.
    static func suspend() {
        if let saved = savedBrightness { UIScreen.main.brightness = saved }
    }

    static func exitSleepMode() {
        UIApplication.shared.isIdleTimerDisabled = false
        suspend()
        savedBrightness = nil
    }
}

/// Reads the battery only while Sleep Trainer Mode is active. No polling: it listens for
/// the system's own charge-state notifications.
@MainActor
final class BatteryTracker {
    private var observer: NSObjectProtocol?

    /// One reading for the check before a night starts.
    static func read() -> (level: Float?, pluggedIn: Bool) {
        let device = UIDevice.current
        let wasMonitoring = device.isBatteryMonitoringEnabled
        device.isBatteryMonitoringEnabled = true
        defer { device.isBatteryMonitoringEnabled = wasMonitoring }
        let level = device.batteryLevel
        return (level >= 0 ? level : nil, device.batteryState == .charging || device.batteryState == .full)
    }

    func begin(now: Date = Date()) -> BatterySnapshot {
        let device = UIDevice.current
        device.isBatteryMonitoringEnabled = true
        let level = device.batteryLevel
        return BatterySnapshot(startLevel: level >= 0 ? level : nil,
                               startTimestamp: now,
                               wasUnpluggedOnly: device.batteryState == .unplugged)
    }

    /// Reports the charger being connected or pulled out during the night.
    func watchCharger(onChange: @escaping (Bool) -> Void) {
        stopWatching()
        observer = NotificationCenter.default.addObserver(forName: UIDevice.batteryStateDidChangeNotification,
                                                          object: nil, queue: .main) { _ in
            Task { @MainActor in
                let state = UIDevice.current.batteryState
                onChange(state == .charging || state == .full)
            }
        }
    }

    /// Returns the current level (nil if unknown) and whether a charger is attached now.
    func end() -> (level: Float?, pluggedIn: Bool) {
        let device = UIDevice.current
        let level = device.batteryLevel
        let pluggedNow = device.batteryState == .charging || device.batteryState == .full
        stopWatching()
        device.isBatteryMonitoringEnabled = false
        return (level >= 0 ? level : nil, pluggedNow)
    }

    private func stopWatching() {
        if let observer { NotificationCenter.default.removeObserver(observer) }
        observer = nil
    }
}
