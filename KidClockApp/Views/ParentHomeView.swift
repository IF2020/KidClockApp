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

    private let napOptions = [45, 60, 90, 120]

    var body: some View {
        NavigationStack {
          ScrollViewReader { proxy in
            Form {
                if let receipt = session.receipt {
                    Section {
                        ReceiptBanner(receipt: receipt)
                    }
                    .task(id: session.shouldRequestReview) {
                        guard session.shouldRequestReview else { return }
                        session.shouldRequestReview = false
                        try? await Task.sleep(nanoseconds: 1_200_000_000)
                        requestReview()
                    }
                }

                if settings.designStyle == .classic {
                    Section {
                        Button {
                            startNight()
                        } label: {
                            VStack(alignment: .leading, spacing: 4) {
                                Label("Start Sleep Mode", systemImage: "moon.zzz")
                                    .font(.headline)
                                Text(nextWakeText)
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                            .padding(.vertical, 6)
                        }
                        Button {
                            session.startDemo()
                        } label: {
                            Label("10-Second Bedtime Demo", systemImage: "play.circle")
                        }
                    } header: {
                        Text("Tonight")
                    } footer: {
                        Text("The demo shows Moon → Stars → Sunshine so you can explain the rule: stay in bed while the moon is sleeping; when the sun wakes up, you can get up.")
                    }
                } else {
                    Section {
                        TonightCard(style: settings.designStyle, start: startNight, demo: { session.startDemo() })
                    } header: {
                        Text("Tonight")
                    }
                }

                Section {
                    Picker("Look", selection: $settings.designStyle) {
                        ForEach(DesignStyle.allCases) { Text($0.label).tag($0) }
                    }
                    .id("look")
                } header: {
                    Text("Look")
                } footer: {
                    Text(settings.designStyle.blurb)
                }

                Section("Wake times") {
                    DatePicker("Weekdays", selection: timeBinding(\.weekdayWakeMinutes), displayedComponents: .hourAndMinute)
                    DatePicker("Weekends", selection: timeBinding(\.weekendWakeMinutes), displayedComponents: .hourAndMinute)
                }

                Section("Afternoon nap") {
                    HStack {
                        ForEach(napOptions, id: \.self) { minutes in
                            Button(napLabel(minutes)) {
                                session.startNap(minutes: minutes)
                                SoundPlayer.shared.startForSleepMode(settings: settings)
                            }
                            .buttonStyle(.bordered)
                            .frame(maxWidth: .infinity)
                        }
                    }
                    .id("nap")
                }

                SleepSoundsSection()

                Section("Display") {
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
                        Text("Moon brightness: \(Int(settings.strokeOpacity * 100))%")
                        Slider(value: $settings.strokeOpacity, in: 0.01...1)
                    }
                    StyledSkyView(style: settings.designStyle, input: previewInput)
                        .frame(height: 180)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .listRowInsets(EdgeInsets())
                }

                Section("Wake sound") {
                    Picker("Sound", selection: $settings.wakeSound) {
                        ForEach(WakeSound.allCases) { Text($0.label).tag($0) }
                    }
                    if settings.wakeSound != .silent {
                        Button("Preview sound") { ChimePlayer.shared.play(settings.wakeSound) }
                    }
                }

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
                    Text("Child-proof lock")
                } footer: {
                    Text("In Sleep Mode every tap is ignored. To exit, hold the small padlock in the bottom corner for 3 seconds.")
                }

                Section {
                    Text("100% offline. No internet, location, accounts or analytics. Settings stay on this device.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }
            .navigationTitle("MoonRise")
            .scrollContentBackground(settings.designStyle.background == nil ? .automatic : .hidden)
            .background(settings.designStyle.background ?? Color.clear)
            .tint(settings.designStyle.accent)
            .font(.system(.body, design: settings.designStyle.fontDesign))
            .sheet(isPresented: $showGuidedAccessTip) {
                GuidedAccessTipView()
            }
            .onAppear { pinDraft = settings.pin }
            .task { await showScreenshotScene(proxy) }
          }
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
        case .display:
            proxy.scrollTo("display", anchor: .top)
        default:
            break
        }
    }

    private func startNight() {
        session.startNight(settings: settings)
        SoundPlayer.shared.startForSleepMode(settings: settings)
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

    private var nextWakeText: String {
        let wake = WakeCalculator.nextWake(after: Date(),
                                           weekdayMinutes: settings.weekdayWakeMinutes,
                                           weekendMinutes: settings.weekendWakeMinutes)
        let time = wake.formatted(.dateTime.weekday(.wide).hour().minute())
        return "Sun rises \(time)"
    }

    private func napLabel(_ minutes: Int) -> String {
        minutes % 60 == 0 ? "\(minutes / 60)h" : "\(minutes)m"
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

/// "Sleep Cycle: 10h 15m • Battery used: 2% (Eco-OLED)"
private struct ReceiptBanner: View {
    let receipt: BatteryReceipt

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: receipt.wasUnpluggedOnly ? "battery.100" : "bolt.fill")
                .foregroundStyle(Color(red: 1, green: 0.72, blue: 0))
            VStack(alignment: .leading, spacing: 2) {
                Text("Good morning")
                    .font(.subheadline.weight(.semibold))
                Text(receipt.text)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 4)
    }
}
