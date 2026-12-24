import SwiftUI

/// One-tap helper explaining how to stop a toddler pressing Home or swiping out of the app.
struct GuidedAccessTipView: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List {
                Section("Set up once") {
                    step(1, "Open Settings → Accessibility → Guided Access.")
                    step(2, "Turn Guided Access on and set a passcode you'll remember.")
                    step(3, "In Display Auto-Lock, choose Never so the screen stays on.")
                }
                Section("Every bedtime") {
                    step(1, "Open MoonRise and tap Start Sleep Mode.")
                    step(2, "Triple-click the side button (or the Home button on older devices).")
                    step(3, "Tap Start. Your child can't leave the app now.")
                }
                Section("If the device isn't plugged in") {
                    step(1, "Turn Low Power Mode off, and Adaptive Power too if you have it (Settings → Battery). Both can switch the screen off.")
                    step(2, "Turn on Airplane Mode if you don't need calls. It saves battery and keeps notifications away.")
                }
                Section("In the morning") {
                    step(1, "Triple-click the side or Home button and enter your passcode.")
                    step(2, "Hold the padlock for 3 seconds to see the battery receipt.")
                }
            }
            .navigationTitle("Guided Access")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }

    private func step(_ n: Int, _ text: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 12) {
            Text("\(n)")
                .font(.footnote.weight(.bold))
                .frame(width: 22, height: 22)
                .background(Circle().fill(Color.orange.opacity(0.25)))
            Text(text)
        }
    }
}
