import Foundation

/// Battery facts captured when the parent starts a night.
struct BatterySnapshot: Codable, Equatable {
    /// 0...1, or nil when the device can't report it (e.g. Simulator).
    var startLevel: Float?
    var startTimestamp: Date
    /// Stays true only if the device was unplugged for the whole session.
    var wasUnpluggedOnly: Bool
}

/// The morning battery receipt shown after the parent unlocks.
struct BatteryReceipt: Equatable {
    var elapsed: TimeInterval
    /// Whole percentage points used, or nil when unknown.
    var batteryDelta: Int?
    var wasUnpluggedOnly: Bool

    static func make(from snapshot: BatterySnapshot, endLevel: Float?, end: Date) -> BatteryReceipt {
        var delta: Int?
        if let s = snapshot.startLevel, let e = endLevel, s >= 0, e >= 0 {
            delta = max(0, Int(((s - e) * 100).rounded()))
        }
        return BatteryReceipt(elapsed: end.timeIntervalSince(snapshot.startTimestamp),
                              batteryDelta: delta,
                              wasUnpluggedOnly: snapshot.wasUnpluggedOnly)
    }

    var text: String {
        let cycle = "Sleep Cycle: \(DurationText.short(elapsed))"
        if wasUnpluggedOnly, let d = batteryDelta {
            return "\(cycle) • Battery used: \(d)%"
        }
        return wasUnpluggedOnly ? cycle : "\(cycle) • Plugged in"
    }

    /// Counts toward the review prompt: plugged in, or unplugged with at most 3% used.
    var isEfficient: Bool {
        if !wasUnpluggedOnly { return true }
        guard let d = batteryDelta else { return true }
        return d <= 3
    }
}

/// Works out, before a night starts, whether the battery is likely to last until the sun.
enum BatteryForecast {
    /// Percent per hour assumed until this device has a night of its own to go by. An estimate on the
    /// cautious side: phones with only an always-on display lit already use about 1% an hour.
    static let defaultDrainPerHour = 2.5
    /// Percentage points to have left at wake.
    static let reserve = 5.0
    /// Shorter sessions say too little, because some devices report the battery in 5% steps.
    static let shortestUsefulSession: TimeInterval = 4 * 3600

    /// Percent of battery the session needs, 1...100. `measuredDrain` is this device's own rate, 0 if unknown.
    static func needed(for duration: TimeInterval, measuredDrain: Double) -> Int {
        let rate = measuredDrain > 0 ? measuredDrain : defaultDrainPerHour
        return min(100, max(1, Int((max(0, duration) / 3600 * rate + reserve).rounded(.up))))
    }

    /// What to tell the parent before starting, or nil when the device is plugged in, has enough
    /// charge, or can't report its battery.
    static func warning(level: Float?, pluggedIn: Bool, duration: TimeInterval, measuredDrain: Double) -> String? {
        guard !pluggedIn, let level, level >= 0 else { return nil }
        let percent = Int((level * 100).rounded())
        let need = needed(for: duration, measuredDrain: measuredDrain)
        guard percent < need else { return nil }
        return "The battery is at \(percent)%, and lasting until the sun comes up may take about \(need)%. If it runs out, the screen goes dark. Plug in if you can."
    }

    /// The new drain rate after a session, or nil if the session can't teach us anything.
    /// Goes up at once but comes down slowly, so one good night doesn't hide a real problem.
    static func learn(from receipt: BatteryReceipt, previous: Double) -> Double? {
        guard receipt.wasUnpluggedOnly, let used = receipt.batteryDelta,
              receipt.elapsed >= shortestUsefulSession else { return nil }
        let rate = min(20, max(0.5, Double(used) / (receipt.elapsed / 3600)))
        return previous > rate ? (previous + rate) / 2 : rate
    }
}
