import Foundation

/// Battery facts captured when the parent starts a night.
struct BatterySnapshot: Codable, Equatable {
    /// 0...1, or nil when the device can't report it (e.g. Simulator).
    var startLevel: Float?
    var startTimestamp: Date
    /// Stays true only if the device was unplugged for the whole session.
    var wasUnpluggedOnly: Bool
}

/// The morning "battery efficiency receipt" shown after the parent unlocks.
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
            return "\(cycle) • Battery used: \(d)% (Eco-OLED)"
        }
        return "\(cycle) • Eco-OLED Active (Zero Blue Light)"
    }

    /// Counts toward the review prompt: plugged in, or unplugged with at most 3% used.
    var isEfficient: Bool {
        if !wasUnpluggedOnly { return true }
        guard let d = batteryDelta else { return true }
        return d <= 3
    }
}
