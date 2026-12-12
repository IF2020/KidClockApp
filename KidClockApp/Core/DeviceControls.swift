import UIKit

/// Hardware screen controls: 1% brightness overnight and no auto-lock while the clock runs.
@MainActor
enum ScreenControl {
    private static var savedBrightness: CGFloat?

    static let nightBrightness: CGFloat = 0.01
    /// Raised slightly once the sun is up so the morning signal is visible in daylight.
    static let morningBrightness: CGFloat = 0.2

    static func enterSleepMode(dimHardware: Bool) {
        UIApplication.shared.isIdleTimerDisabled = true
        if savedBrightness == nil {
            savedBrightness = UIScreen.main.brightness
        }
        if dimHardware {
            UIScreen.main.brightness = nightBrightness
        }
    }

    static func setMorning() {
        if UIScreen.main.brightness < morningBrightness {
            UIScreen.main.brightness = morningBrightness
        }
    }

    static func exitSleepMode() {
        UIApplication.shared.isIdleTimerDisabled = false
        if let saved = savedBrightness {
            UIScreen.main.brightness = saved
        }
        savedBrightness = nil
    }
}

/// Reads the battery only while Sleep Trainer Mode is active. No polling: it listens for
/// the system's own charge-state notifications.
@MainActor
final class BatteryTracker {
    private var observer: NSObjectProtocol?

    func begin(now: Date = Date()) -> BatterySnapshot {
        let device = UIDevice.current
        device.isBatteryMonitoringEnabled = true
        let level = device.batteryLevel
        return BatterySnapshot(startLevel: level >= 0 ? level : nil,
                               startTimestamp: now,
                               wasUnpluggedOnly: device.batteryState == .unplugged)
    }

    /// Watches for the charger being connected during the night.
    func watchForCharging(onPluggedIn: @escaping () -> Void) {
        stopWatching()
        observer = NotificationCenter.default.addObserver(forName: UIDevice.batteryStateDidChangeNotification,
                                                          object: nil, queue: .main) { _ in
            Task { @MainActor in
                let state = UIDevice.current.batteryState
                if state == .charging || state == .full {
                    onPluggedIn()
                }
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
