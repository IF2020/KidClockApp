import SwiftUI

extension DesignStyle {
    /// Buttons, toggles and links on the parent screen.
    var accent: Color {
        switch self {
        case .classic: return hexColor(0xFFB800)
        case .storybook: return hexColor(0x3B3470)
        case .dial: return hexColor(0xF5B83D)
        case .sky: return hexColor(0x22305E)
        case .buddy: return hexColor(0x8FDCC0)
        case .clock: return hexColor(0x1F3B5A)
        }
    }

    /// Page colour behind the parent screen's cards (nil keeps the system black).
    var background: Color? {
        switch self {
        case .classic: return nil
        case .storybook: return hexColor(0xF3EBDD)
        case .dial: return hexColor(0x0B0C0E)
        case .sky: return hexColor(0xE6EAF5)
        case .buddy: return hexColor(0x2A1E5C)
        case .clock: return hexColor(0xF2ECDF)
        }
    }

    var fontDesign: Font.Design {
        switch self {
        case .classic, .dial: return .default
        case .storybook: return .serif
        case .sky, .buddy, .clock: return .rounded
        }
    }
}

/// Formats minutes after midnight as a local time, e.g. "7:15 AM".
func clockText(_ minutes: Int) -> String {
    let d = Calendar.current.date(bySettingHour: minutes / 60, minute: minutes % 60, second: 0, of: Date()) ?? Date()
    return d.formatted(date: .omitted, time: .shortened)
}

/// Minutes after midnight without AM/PM, e.g. "7:15", for tight spaces.
func shortClockText(_ minutes: Int) -> String {
    let d = Calendar.current.date(bySettingHour: minutes / 60, minute: minutes % 60, second: 0, of: Date()) ?? Date()
    return d.formatted(.dateTime.hour(.defaultDigits(amPM: .omitted)).minute())
}

/// The "Tonight" card at the top of the parent screen, drawn in the chosen look.
struct TonightCard: View {
    let style: DesignStyle
    let start: () -> Void
    let demo: () -> Void

    var body: some View {
        switch style {
        case .storybook: StorybookCard(start: start, demo: demo)
        case .dial: DialCard(start: start, demo: demo)
        case .sky: SkyCard(start: start, demo: demo)
        case .buddy: BuddyCard(start: start, demo: demo)
        case .clock, .classic: ClockCard(start: start, demo: demo)
        }
    }
}

/// The big start button each card ends with.
private struct StartButton: View {
    let title: String
    let color: Color
    let textColor: Color
    let design: Font.Design
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(.title3, design: design).weight(.bold))
                .foregroundStyle(textColor)
                .frame(maxWidth: .infinity, minHeight: 54)
                .background(Capsule().fill(color))
        }
        .buttonStyle(.borderless)
    }
}

private struct DemoLink: View {
    let action: () -> Void
    var body: some View {
        Button("Show the 10-second bedtime demo", action: action)
            .font(.footnote)
            .buttonStyle(.borderless)
    }
}

// MARK: - Storybook

private struct StorybookCard: View {
    @EnvironmentObject private var settings: AppSettings
    let start: () -> Void
    let demo: () -> Void

    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: "moon.zzz.fill")
                .font(.system(size: 44))
                .foregroundStyle(hexColor(0xE0A82E))
                .accessibilityHidden(true)
            Text("Moon sleeps until")
                .font(.system(.subheadline, design: .serif))
                .foregroundStyle(.secondary)
            HStack(spacing: 18) {
                nudge("minus", "15 minutes earlier", -15)
                Text(clockText(settings.tonightWakeMinutes))
                    .font(.system(size: 44, weight: .bold, design: .serif))
                    .monospacedDigit()
                    .minimumScaleFactor(0.6)
                    .lineLimit(1)
                nudge("plus", "15 minutes later", 15)
            }
            Text(settings.tonightIsWeekend ? "Weekend morning" : "Weekday morning")
                .font(.system(.footnote, design: .serif))
                .foregroundStyle(.secondary)
            StartButton(title: "Tuck in", color: hexColor(0x2B2540), textColor: hexColor(0xFBF6EC), design: .serif, action: start)
            DemoLink(action: demo)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 8)
    }

    private func nudge(_ symbol: String, _ label: String, _ delta: Int) -> some View {
        Button {
            settings.tonightWakeMinutes = ClockMath.clampMorning(settings.tonightWakeMinutes + delta)
        } label: {
            Image(systemName: symbol)
                .font(.title3.weight(.bold))
                .frame(width: 48, height: 48)
                .overlay(Circle().stroke(lineWidth: 2))
        }
        .buttonStyle(.borderless)
        .accessibilityLabel(label)
    }
}

// MARK: - The Dial

private struct DialCard: View {
    @EnvironmentObject private var settings: AppSettings
    let start: () -> Void
    let demo: () -> Void
    private let side: CGFloat = 260

    var body: some View {
        let now = Date()
        let wake = WakeCalculator.nextWake(after: now, weekdayMinutes: settings.weekdayWakeMinutes, weekendMinutes: settings.weekendWakeMinutes)
        let nowMin = Calendar.current.component(.hour, from: now) * 60 + Calendar.current.component(.minute, from: now)
        VStack(spacing: 14) {
            ZStack {
                Canvas { ctx, size in
                    let c = CGPoint(x: size.width / 2, y: size.height / 2)
                    let R = size.width / 2 - 30
                    let amber = hexColor(0xF5B83D)
                    ctx.stroke(circlePath(c, R), with: .color(Color(white: 0.16)), lineWidth: 26)
                    let a0 = ClockMath.dial24Angle(minutes: nowMin)
                    var a1 = ClockMath.dial24Angle(minutes: settings.tonightWakeMinutes)
                    if a1 < a0 { a1 += 360 }
                    var arc = Path()
                    arc.addArc(center: c, radius: R, startAngle: .degrees(a0 - 90), endAngle: .degrees(a1 - 90), clockwise: false)
                    ctx.stroke(arc, with: .color(amber), style: StrokeStyle(lineWidth: 26, lineCap: .round))
                    for (i, label) in ["12", "6", "12", "6"].enumerated() {
                        ctx.draw(Text(label).font(.caption2).foregroundColor(Color(white: 0.6)),
                                 at: polar(c, Double(i) * .pi / 2, R + 22))
                    }
                    let moonP = polar(c, a0 * .pi / 180, R)
                    ctx.fill(circlePath(moonP, 17), with: .color(.black))
                    ctx.stroke(circlePath(moonP, 17), with: .color(amber), lineWidth: 3)
                    fillCrescent(ctx, center: moonP, r: 9, color: amber)
                    let sunP = polar(c, a1 * .pi / 180, R)
                    ctx.fill(circlePath(sunP, 19), with: .color(amber))
                    ctx.fill(circlePath(sunP, 7), with: .color(.black))
                }
                VStack(spacing: 2) {
                    Text(DurationText.short(wake.timeIntervalSince(now)))
                        .font(.system(size: 34, weight: .bold))
                        .monospacedDigit()
                    Text("of night").font(.footnote).foregroundStyle(.secondary)
                }
            }
            .frame(width: side, height: side)
            .contentShape(Circle())
            .gesture(DragGesture(minimumDistance: 0).onChanged { g in
                let angle = ClockMath.angle(dx: Double(g.location.x - side / 2), dy: Double(g.location.y - side / 2))
                settings.tonightWakeMinutes = ClockMath.clampMorning(ClockMath.minutes(dial24Angle: angle))
            })
            .accessibilityElement()
            .accessibilityLabel("Wake-up time \(clockText(settings.tonightWakeMinutes))")
            .accessibilityAdjustableAction { dir in
                let delta = dir == .increment ? 5 : -5
                settings.tonightWakeMinutes = ClockMath.clampMorning(settings.tonightWakeMinutes + delta)
            }

            HStack(spacing: 10) {
                tile("Bedtime", now.formatted(date: .omitted, time: .shortened), .primary)
                tile(settings.tonightIsWeekend ? "Sun up (weekend)" : "Sun up", clockText(settings.tonightWakeMinutes), hexColor(0xF5B83D))
            }
            Text("Drag the sun around the ring").font(.footnote).foregroundStyle(.secondary)
            StartButton(title: "Start night", color: hexColor(0xF5B83D), textColor: .black, design: .default, action: start)
            DemoLink(action: demo)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 8)
    }

    private func tile(_ title: String, _ value: String, _ color: Color) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(title).font(.caption).foregroundStyle(.secondary)
            Text(value).font(.title3.weight(.bold)).foregroundStyle(color).monospacedDigit()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(RoundedRectangle(cornerRadius: 14).fill(Color(white: 0.1)))
    }
}

// MARK: - Sky Journey

private struct SkyCard: View {
    @EnvironmentObject private var settings: AppSettings
    let start: () -> Void
    let demo: () -> Void
    private let navy = hexColor(0x22305E)

    var body: some View {
        let now = Date()
        let wake = WakeCalculator.nextWake(after: now, weekdayMinutes: settings.weekdayWakeMinutes, weekendMinutes: settings.weekendWakeMinutes)
        let end = Calendar.current.date(bySettingHour: 11, minute: 0, second: 0, of: wake) ?? wake.addingTimeInterval(4 * 3600)
        let span = max(3600, end.timeIntervalSince(now))
        VStack(alignment: .leading, spacing: 12) {
            Text("Tonight's sky").font(.system(.title3, design: .rounded).weight(.bold))
            GeometryReader { geo in
                let W = geo.size.width - 36
                let x = 18 + W * CGFloat(min(1, max(0, wake.timeIntervalSince(now) / span)))
                let warmX = 18 + W * CGFloat(min(1, max(0, wake.addingTimeInterval(-SleepSchedule.nightWarmup).timeIntervalSince(now) / span)))
                ZStack(alignment: .topLeading) {
                    Capsule().fill(hexColor(0xDCE2F2)).frame(width: W, height: 8).offset(x: 18, y: 30)
                    Capsule().fill(navy).frame(width: max(8, warmX - 18), height: 8).offset(x: 18, y: 30)
                    Rectangle().fill(hexColor(0xF0A93B)).frame(width: max(0, x - warmX), height: 8).offset(x: warmX, y: 30)
                    Circle().fill(navy).frame(width: 30, height: 30)
                        .overlay(Image(systemName: "moon.fill").font(.caption).foregroundStyle(hexColor(0xFFE08A)))
                        .offset(x: 3, y: 19)
                    Circle().fill(hexColor(0xF0A93B)).frame(width: 34, height: 34)
                        .overlay(Image(systemName: "sun.max.fill").font(.caption).foregroundStyle(.white))
                        .offset(x: x - 17, y: 17)
                    Text("now").font(.caption2.weight(.bold)).foregroundStyle(.secondary).offset(x: 6, y: 58)
                    Text(clockText(settings.tonightWakeMinutes)).font(.caption.weight(.bold)).foregroundStyle(navy)
                        .fixedSize().offset(x: min(geo.size.width - 60, max(0, x - 26)), y: 0)
                    Text("11 AM").font(.caption2.weight(.bold)).foregroundStyle(.secondary).offset(x: geo.size.width - 40, y: 58)
                }
                .contentShape(Rectangle())
                .gesture(DragGesture(minimumDistance: 0).onChanged { g in
                    let frac = Double(min(1, max(0, (g.location.x - 18) / W)))
                    let d = now.addingTimeInterval(frac * span)
                    let m = Calendar.current.component(.hour, from: d) * 60 + Calendar.current.component(.minute, from: d)
                    settings.tonightWakeMinutes = ClockMath.clampMorning(Int((Double(m) / 5).rounded()) * 5)
                })
            }
            .frame(height: 76)
            .accessibilityElement()
            .accessibilityLabel("Sunrise at \(clockText(settings.tonightWakeMinutes))")
            .accessibilityAdjustableAction { dir in
                settings.tonightWakeMinutes = ClockMath.clampMorning(settings.tonightWakeMinutes + (dir == .increment ? 5 : -5))
            }
            Text("Drag the sun. The stars start to fade 30 minutes before sunrise.")
                .font(.footnote).foregroundStyle(.secondary)
            HStack(spacing: 4) {
                ForEach(Array(["M", "T", "W", "T", "F", "S", "S"].enumerated()), id: \.offset) { item in
                    let i = item.offset
                    let day = item.element
                    VStack(spacing: 2) {
                        Text(day).font(.caption2).foregroundStyle(.secondary)
                        Text(shortClockText(i >= 5 ? settings.weekendWakeMinutes : settings.weekdayWakeMinutes))
                            .font(.caption.weight(.bold))
                            .foregroundStyle(i >= 5 ? hexColor(0xB96A0A) : navy)
                            .minimumScaleFactor(0.7).lineLimit(1)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .padding(.vertical, 8)
            .background(RoundedRectangle(cornerRadius: 12).fill(hexColor(0xEEF1FA)))
            StartButton(title: "Start the journey", color: navy, textColor: .white, design: .rounded, action: start)
            DemoLink(action: demo).frame(maxWidth: .infinity)
        }
        .padding(.vertical, 8)
    }
}

// MARK: - Sleepy Buddy

private struct BuddyCard: View {
    @EnvironmentObject private var settings: AppSettings
    let start: () -> Void
    let demo: () -> Void
    private let steps = ["Bath", "Pyjamas on", "Brush teeth", "Story"]
    private let mint = hexColor(0x8FDCC0)
    private let purple = hexColor(0x2A1E5C)

    /// The routine resets each evening (the "evening" runs noon to noon).
    private var today: String {
        let d = Date().addingTimeInterval(-12 * 3600)
        let c = Calendar.current.dateComponents([.year, .month, .day], from: d)
        return "\(c.year ?? 0)-\(c.month ?? 0)-\(c.day ?? 0)"
    }

    private var done: Set<String> { settings.routineDay == today ? Set(settings.routineDone) : [] }

    var body: some View {
        let left = steps.filter { !done.contains($0) }.count
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 12) {
                Canvas { ctx, size in
                    drawPip(ctx, center: CGPoint(x: size.width / 2, y: size.height * 0.6), s: size.width * 0.36,
                            body: mint, line: purple, awake: true)
                }
                .frame(width: 70, height: 70)
                .accessibilityHidden(true)
                Text(left == 0 ? "All done! Let's go to sleep." : "\(left) more job\(left == 1 ? "" : "s"), then I'll go to sleep with you!")
                    .font(.system(.subheadline, design: .rounded).weight(.semibold))
                    .foregroundStyle(purple)
                    .padding(10)
                    .background(RoundedRectangle(cornerRadius: 14).fill(.white))
            }
            Text("Bedtime routine").font(.system(.footnote, design: .rounded).weight(.semibold)).foregroundStyle(.secondary)
            ForEach(steps, id: \.self) { step in
                let isDone = done.contains(step)
                Button {
                    var set = done
                    if isDone { set.remove(step) } else { set.insert(step) }
                    settings.routineDay = today
                    settings.routineDone = steps.filter(set.contains)
                } label: {
                    HStack(spacing: 12) {
                        Image(systemName: isDone ? "checkmark.circle.fill" : "circle")
                            .font(.title2)
                            .foregroundStyle(isDone ? mint : Color.secondary)
                        Text(step)
                            .font(.system(.body, design: .rounded).weight(.semibold))
                            .strikethrough(isDone)
                            .foregroundStyle(isDone ? .secondary : .primary)
                        Spacer()
                    }
                    .padding(.vertical, 10)
                    .padding(.horizontal, 12)
                    .background(RoundedRectangle(cornerRadius: 14).fill(hexColor(0x3A2D78)))
                }
                .buttonStyle(.borderless)
                .accessibilityAddTraits(isDone ? .isSelected : [])
            }
            Text("Pip wakes up at \(clockText(settings.tonightWakeMinutes))")
                .font(.system(.footnote, design: .rounded)).foregroundStyle(.secondary)
            StartButton(title: "Night night, Pip", color: mint, textColor: purple, design: .rounded, action: start)
            DemoLink(action: demo).frame(maxWidth: .infinity)
        }
        .padding(.vertical, 8)
    }
}

// MARK: - Learn the Clock

private struct ClockCard: View {
    @EnvironmentObject private var settings: AppSettings
    let start: () -> Void
    let demo: () -> Void
    private let side: CGFloat = 240
    private let ink = hexColor(0x1F3B5A)

    var body: some View {
        VStack(spacing: 12) {
            Text("When can we get up?").font(.system(.title3, design: .rounded).weight(.bold))
            Canvas { ctx, size in
                let c = CGPoint(x: size.width / 2, y: size.height / 2)
                let R = size.width / 2 - 18
                ctx.fill(circlePath(c, R), with: .color(.white))
                ctx.stroke(circlePath(c, R), with: .color(ink.opacity(0.3)), lineWidth: 4)
                let wakeA = ClockMath.clock12Angle(minutes: settings.tonightWakeMinutes)
                var band = Path()
                band.addArc(center: c, radius: R - 14, startAngle: .degrees(wakeA - 15 - 90), endAngle: .degrees(wakeA - 90), clockwise: false)
                ctx.stroke(band, with: .color(hexColor(0xF3A04A)), style: StrokeStyle(lineWidth: 12, lineCap: .round))
                for i in 1...12 {
                    ctx.draw(Text("\(i)").font(.system(size: 18, weight: .semibold, design: .rounded)).foregroundColor(ink),
                             at: polar(c, Double(i) * .pi / 6, R - 36))
                }
                let sp = polar(c, wakeA * .pi / 180, R)
                ctx.fill(circlePath(sp, 15), with: .color(hexColor(0xFFC23D)))
                ctx.stroke(circlePath(sp, 15), with: .color(ink), lineWidth: 2)
                var hands = Path()
                hands.move(to: c); hands.addLine(to: polar(c, wakeA * .pi / 180, R * 0.5))
                ctx.stroke(hands, with: .color(ink), style: StrokeStyle(lineWidth: 8, lineCap: .round))
                var minute = Path()
                minute.move(to: c); minute.addLine(to: polar(c, Double(settings.tonightWakeMinutes % 60) / 60 * 2 * .pi, R * 0.78))
                ctx.stroke(minute, with: .color(ink), style: StrokeStyle(lineWidth: 4, lineCap: .round))
                ctx.fill(circlePath(c, 6), with: .color(ink))
            }
            .frame(width: side, height: side)
            .contentShape(Circle())
            .gesture(DragGesture(minimumDistance: 0).onChanged { g in
                let angle = ClockMath.angle(dx: Double(g.location.x - side / 2), dy: Double(g.location.y - side / 2))
                settings.tonightWakeMinutes = ClockMath.clampMorning(ClockMath.morningMinutes(clock12Angle: angle))
            })
            .accessibilityElement()
            .accessibilityLabel("Wake-up time \(clockText(settings.tonightWakeMinutes))")
            .accessibilityAdjustableAction { dir in
                settings.tonightWakeMinutes = ClockMath.clampMorning(settings.tonightWakeMinutes + (dir == .increment ? 5 : -5))
            }
            Text(clockText(settings.tonightWakeMinutes))
                .font(.system(size: 30, weight: .bold, design: .rounded)).monospacedDigit()
            Text("Drag the sun sticker to where the little hand points at wake-up.")
                .font(.system(.footnote, design: .rounded)).foregroundStyle(.secondary).multilineTextAlignment(.center)
            StartButton(title: "Start night clock", color: ink, textColor: .white, design: .rounded, action: start)
            DemoLink(action: demo)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 8)
    }
}
