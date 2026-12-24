import SwiftUI

/// The child-facing screen. Every touch is swallowed except a 3-second hold on the corner padlock.
struct SleepModeView: View {
    let schedule: SleepSchedule

    @EnvironmentObject private var settings: AppSettings
    @EnvironmentObject private var session: SessionController
    @State private var showPIN = false
    @State private var playedWake = false
    @State private var returns = 0
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let minuteTicks = settings.showDigits || settings.designStyle.needsMinuteRedraws
        let lively = session.isLively
        TimelineView(SleepTimeline(schedule: schedule, coarseInterval: minuteTicks ? 60 : 300,
                                   lively: lively && !reduceMotion)) { context in
            let state = schedule.state(at: context.date)
            // With Reduce Motion on, the lively picture is a still.
            let time: Double? = lively ? (reduceMotion ? 3 : context.date.timeIntervalSince(schedule.start)) : nil
            let shift = BurnInShift.offset(at: context.date)
            ZStack {
                StyledSkyView(style: settings.designStyle,
                              input: SceneInput(state: state,
                                                progress: schedule.progress(at: context.date),
                                                now: context.date,
                                                wake: schedule.wake,
                                                warmupStart: schedule.warmupStart,
                                                nightColor: settings.nightColor,
                                                dim: schedule.kind == .demo ? max(settings.strokeOpacity, 0.8) : settings.strokeOpacity,
                                                starsEnabled: settings.starsEnabled,
                                                starCount: settings.starCount,
                                                burnIn: CGSize(width: shift.x, height: shift.y),
                                                time: time))

                if settings.showDigits && schedule.kind != .demo {
                    CornerClock(date: context.date,
                                color: lively ? hexColor(state.morph > 0.5 ? 0x2B2540 : LivelyPalette.ink(settings.nightColor))
                                    : SkyView.strokeColor(for: state, night: settings.nightColor),
                                opacity: max(0.25, settings.strokeOpacity))
                        .offset(x: shift.x, y: shift.y)
                }

                if schedule.kind == .demo {
                    DemoCaption(stage: state.stage, onBright: settings.designStyle.brightMorning && state.morph > 0.5)
                }
            }
            .task(id: state.stage) {
                await handleStage(state.stage)
            }
            .task(id: schedule.keepsScreenOn(at: context.date)) {
                session.refreshScreen()
            }
        }
        // A fresh timeline after a lock or app switch, so the picture is right the moment it shows.
        .id("\(returns) \(lively)")
        .onChange(of: scenePhase) { phase in
            switch phase {
            case .active:
                returns += 1
                session.returnedToFront()
            case .background:
                ScreenControl.suspend()
            default:
                break
            }
        }
        // Swallow every tap and swipe so toddlers can't change anything.
        .contentShape(Rectangle())
        .onTapGesture {}
        .gesture(DragGesture(minimumDistance: 0).onChanged { _ in })
        .overlay(alignment: .bottomTrailing) {
            PadlockHoldButton(idleColor: padlockColor) {
                if settings.pinEnabled && settings.pin.count == 4 {
                    showPIN = true
                } else {
                    session.stop(settings: settings)
                }
            }
            .padding(24)
        }
        .overlay {
            if showPIN {
                PINPadView(expected: settings.pin,
                           onSuccess: { showPIN = false; session.stop(settings: settings) },
                           onCancel: { showPIN = false })
            }
        }
        .statusBarHidden(true)
        .persistentSystemOverlays(.hidden)
        .ignoresSafeArea()
        .task {
            // The demo ends by itself a few seconds after the sun appears.
            guard schedule.kind == .demo else { return }
            try? await Task.sleep(nanoseconds: UInt64((schedule.duration + schedule.morph + 4.2) * 1_000_000_000))
            session.finishDemoIfNeeded()
        }
    }

    /// Barely there at night; easy to find once the sun is up.
    private var padlockColor: Color {
        // Near-black already stands out on the bright mornings.
        if session.isLively { return Color(white: playedWake ? 0.2 : 0.35) }
        return playedWake && !settings.designStyle.brightMorning ? Color(white: 0.45) : Color(white: 0.12)
    }

    @MainActor
    private func handleStage(_ stage: NightStage) async {
        guard stage == .okToWake, !playedWake else { return }
        playedWake = true
        guard schedule.kind != .demo else { return }
        session.refreshScreen(now: max(Date(), schedule.wake))
        // The sun is up: any lullaby or noise still playing gives way to the wake sound.
        SoundPlayer.shared.stop()
        // Only chime if we reached wake time recently (not when relaunched hours later).
        if Date().timeIntervalSince(schedule.wake) < 10 * 60 {
            ChimePlayer.shared.play(settings.wakeSound)
        }
    }
}

/// Small, dim digits in the corner for big kids learning to tell the time.
private struct CornerClock: View {
    let date: Date
    let color: Color
    let opacity: Double

    var body: some View {
        VStack {
            Spacer()
            HStack {
                Text(date, format: .dateTime.hour().minute())
                    .font(.system(size: 18, weight: .light, design: .rounded).monospacedDigit())
                    .foregroundStyle(color)
                    .opacity(opacity)
                    .padding(28)
                Spacer()
            }
        }
        .allowsHitTesting(false)
    }
}

/// Short words for the parent to read aloud during the 10-second demo.
private struct DemoCaption: View {
    let stage: NightStage
    /// The morning sky is behind the words, so they need dark ink.
    let onBright: Bool

    var body: some View {
        VStack {
            Text(text)
                .font(.system(.title3, design: .rounded))
                .foregroundStyle(onBright ? hexColor(0x2B2540) : Color(white: 0.62))
                .frame(maxWidth: 520)
                .multilineTextAlignment(.center)
                .padding(.top, 60)
                .padding(.horizontal, 24)
            Spacer()
        }
        .allowsHitTesting(false)
    }

    private var text: String {
        switch stage {
        case .deepNight: return "The moon is sleeping. Stay in bed while the stars go out."
        case .warmup: return "The moon is getting warm. Morning is coming. Stay in bed quietly."
        case .okToWake: return "The sun is awake! Now you can come and get Mummy and Daddy."
        }
    }
}
