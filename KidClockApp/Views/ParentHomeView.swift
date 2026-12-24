import SwiftUI
import StoreKit

/// The parent control screen: schedules, nap timer, display options, lock settings and the
/// morning battery receipt.
struct ParentHomeView: View {
    @EnvironmentObject private var settings: AppSettings
    @EnvironmentObject private var session: SessionController
    @Environment(\.requestReview) private var requestReview
    @State private var showGuidedAccessTip = false
    @State private var pinDraft = ""
    @State private var pendingStart: PendingStart?

    private let napOptions = [45, 60, 90, 120]

    private var style: DesignStyle { settings.designStyle }

    var body: some View {
        NavigationStack {
            ScrollViewReader { proxy in
                Form {
                    Group {
                        receiptSection
                        tonightSection
                        lookSection
                        wakeTimesSection
                        napSection
                        SleepSoundsSection()
                        displaySection
                        wakeSoundSection
                        lockSection
                        privacySection
                    }
                    .listRowBackground(style.card)
                }
                .navigationTitle("MoonRise")
                .lookBackground(style)
                .sheet(isPresented: $showGuidedAccessTip) {
                    GuidedAccessTipView()
                }
                .onAppear { pinDraft = settings.pin }
                .alert("Will it last until the sun?", isPresented: warningShown, presenting: pendingStart) { pending in
                    Button("Start anyway") { pending.start() }
                    Button("Not yet", role: .cancel) {}
                } message: { pending in
                    Text(pending.warning)
                }
                .task { await showScreenshotScene(proxy) }
            }
        }
    }

    // MARK: Sections

    @ViewBuilder private var receiptSection: some View {
        if let receipt = session.receipt {
            Section {
                ReceiptBanner(receipt: receipt, style: style)
            }
            .task(id: session.shouldRequestReview) {
                guard session.shouldRequestReview else { return }
                session.shouldRequestReview = false
                try? await Task.sleep(nanoseconds: 1_200_000_000)
                requestReview()
            }
        }
    }

    private var tonightSection: some View {
        Section {
            TonightCard(style: style, start: startNight, demo: { session.startDemo() })
        } header: {
            LookText("Tonight", style)
        } footer: {
            if style == .classic {
                LookText("The demo shows Moon → Stars → Sunshine so you can explain the rule: stay in bed while the moon is sleeping; when the sun wakes up, you can get up.", style)
            }
        }
    }

    private var lookSection: some View {
        Section {
            LookPicker(selection: $settings.designStyle)
                .id("look")
        } header: {
            LookText("Look", style)
        } footer: {
            LookText(style.blurb, style)
        }
    }

    private var wakeTimesSection: some View {
        Section {
            DatePicker("Weekdays", selection: timeBinding(\.weekdayWakeMinutes), displayedComponents: .hourAndMinute)
            DatePicker("Weekends", selection: timeBinding(\.weekendWakeMinutes), displayedComponents: .hourAndMinute)
        } header: {
            LookText("Wake times", style)
        }
    }

    private var napSection: some View {
        Section {
            HStack(spacing: 8) {
                ForEach(napOptions, id: \.self) { minutes in
                    Button {
                        checkThenStart(duration: TimeInterval(minutes * 60)) { session.startNap(minutes: minutes) }
                    } label: {
                        Text(napLabel(minutes))
                            .fontWeight(.medium)
                            .lineLimit(1)
                            .minimumScaleFactor(0.8)
                            .frame(maxWidth: .infinity, minHeight: 32)
                    }
                    .buttonStyle(.bordered)
                    .accessibilityLabel("Start a \(minutes) minute nap")
                }
            }
            .id("nap")
        } header: {
            LookText("Afternoon nap", style)
        } footer: {
            LookText("Tap a length to start the nap now. The sun comes up when it's over.", style)
        }
    }

    private var displaySection: some View {
        Section {
            Toggle("Show small clock digits (big kids)", isOn: $settings.showDigits)
                .id("display")
            Toggle("Countdown stars", isOn: $settings.starsEnabled)
            if settings.starsEnabled {
                Stepper("Stars: \(settings.starCount)", value: $settings.starCount, in: 5...12)
            }
            Picker("Night colour", selection: $settings.nightColor) {
                ForEach(NightColor.allCases) { Text($0.label).tag($0) }
            }
            VStack(alignment: .leading) {
                HStack {
                    Text("Moon brightness")
                    Spacer()
                    Text("\(Int((settings.strokeOpacity * 100).rounded()))%")
                        .monospacedDigit()
                        .foregroundStyle(.secondary)
                }
                Slider(value: $settings.strokeOpacity, in: 0.01...1) { Text("Moon brightness") }
            }
            Toggle(isOn: $settings.livelyWhenCharging) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Livelier pictures while charging")
                    Text("Glowing, gently moving scenes. On battery the screen stays simple, to last the night.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }
            StyledSkyView(style: style, input: previewInput)
                .frame(height: 180)
                .frame(maxWidth: .infinity)
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .padding(.vertical, 6)
        } header: {
            LookText("Display", style)
        }
    }

    private var wakeSoundSection: some View {
        Section {
            Picker("Sound", selection: $settings.wakeSound) {
                ForEach(WakeSound.allCases) { Text($0.label).tag($0) }
            }
            if settings.wakeSound != .silent {
                Button("Preview sound") { ChimePlayer.shared.play(settings.wakeSound) }
            }
        } header: {
            LookText("Wake sound", style)
        }
    }

    private var lockSection: some View {
        Section {
            Toggle("Also ask for a parent PIN", isOn: $settings.pinEnabled)
            if settings.pinEnabled {
                SecureField("4-digit PIN", text: $pinDraft)
                    .keyboardType(.numberPad)
                    .onChange(of: pinDraft) { value in
                        let digits = String(value.filter(\.isNumber).prefix(4))
                        if digits != value { pinDraft = digits }
                        if digits.count == 4 { settings.pin = digits }
                    }
                if settings.pin.count != 4 {
                    Text("Enter 4 digits to turn the PIN on.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }
            Button {
                showGuidedAccessTip = true
            } label: {
                Label("Stop kids leaving the app (Guided Access)", systemImage: "hand.raised")
            }
        } header: {
            LookText("Child-proof lock", style)
        } footer: {
            LookText("In Sleep Mode every tap is ignored. To exit, hold the small padlock in the bottom corner for 3 seconds.", style)
        }
    }

    private var privacySection: some View {
        Section {
        } footer: {
            LookText("100% offline. No internet, location, accounts or analytics. Settings stay on this device.", style)
        }
    }

    /// Debug screenshot runs only (see ScreenshotScene): scroll to a section and start a sound.
    @MainActor
    private func showScreenshotScene(_ proxy: ScrollViewProxy) async {
        guard let scene = ScreenshotScene.current else { return }
        try? await Task.sleep(nanoseconds: 600_000_000)
        switch scene {
        case .sounds:
            let choice = SoundChoice(id: settings.sleepSoundID) ?? SoundCatalog.defaultChoice
            SoundPlayer.shared.play(choice, timerMinutes: settings.sleepTimerMinutes, volume: settings.sleepVolume)
            proxy.scrollTo("nap", anchor: .top)
        case .receipt:
            session.receipt = BatteryReceipt(elapsed: 10.25 * 3600, batteryDelta: 2, wasUnpluggedOnly: true)
        case .display:
            proxy.scrollTo("display", anchor: .top)
        default:
            break
        }
    }

    private func startNight() {
        let duration = SessionController.nextWake(settings: settings).timeIntervalSinceNow
        checkThenStart(duration: duration) { session.startNight(settings: settings) }
    }

    /// Starts straight away, unless the battery or a power setting could stop the clock before wake time.
    private func checkThenStart(duration: TimeInterval, _ begin: @escaping () -> Void) {
        let start = {
            begin()
            SoundPlayer.shared.startForSleepMode(settings: settings)
        }
        if let warning = session.startWarning(settings: settings, duration: duration) {
            pendingStart = PendingStart(warning: warning, start: start)
        } else {
            start()
        }
    }

    private var warningShown: Binding<Bool> {
        Binding { pendingStart != nil } set: { if !$0 { pendingStart = nil } }
    }

    /// A still of the night screen for the Display section's preview.
    private var previewInput: SceneInput {
        let now = Date()
        return SceneInput(state: NightState(stage: .deepNight, starsRemaining: 0.7, warmth: 0, morph: 0),
                          progress: 0.3, now: now, wake: now.addingTimeInterval(8 * 3600),
                          warmupStart: now.addingTimeInterval(7.5 * 3600), nightColor: settings.nightColor,
                          dim: settings.strokeOpacity, starsEnabled: settings.starsEnabled,
                          starCount: settings.starCount, burnIn: .zero)
    }

    private func napLabel(_ minutes: Int) -> String {
        switch minutes {
        case 60: return "1 hr"
        case 90: return "1½ hr"
        case 120: return "2 hr"
        default: return "\(minutes) min"
        }
    }

    private func timeBinding(_ keyPath: ReferenceWritableKeyPath<AppSettings, Int>) -> Binding<Date> {
        Binding {
            let minutes = settings[keyPath: keyPath]
            return Calendar.current.date(bySettingHour: minutes / 60, minute: minutes % 60, second: 0, of: Date()) ?? Date()
        } set: { date in
            let c = Calendar.current.dateComponents([.hour, .minute], from: date)
            settings[keyPath: keyPath] = (c.hour ?? 0) * 60 + (c.minute ?? 0)
        }
    }
}

/// A night or nap waiting for the parent to read a battery warning.
private struct PendingStart {
    let warning: String
    let start: () -> Void
}

/// Section headings and footers in the look's own tint, readable on every page colour.
struct LookText: View {
    private let text: String
    private let style: DesignStyle

    init(_ text: String, _ style: DesignStyle) {
        self.text = text
        self.style = style
    }

    var body: some View {
        Text(text).foregroundStyle(style.secondaryInk)
    }
}

extension View {
    /// The look's page colour, accent and typeface, shared by the parent screen and its sub-pages.
    func lookBackground(_ style: DesignStyle) -> some View {
        self
            .scrollContentBackground(style.background == nil ? .automatic : .hidden)
            .background(style.background ?? Color.clear)
            .tint(style.accent)
            .font(.system(.body, design: style.fontDesign))
    }
}

/// "Sleep Cycle: 10h 15m • Battery used: 12%"
private struct ReceiptBanner: View {
    let receipt: BatteryReceipt
    let style: DesignStyle

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: receipt.wasUnpluggedOnly ? "battery.100" : "bolt.fill")
                .font(.title3)
                .foregroundStyle(style.accent)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text("Good morning")
                    .font(.headline)
                Text(receipt.text)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 4)
    }
}
