import SwiftUI

/// A dim padlock that unlocks only after being held for 3 full seconds.
/// A thin ring fills while it's held so the parent knows to keep pressing.
struct PadlockHoldButton: View {
    static let holdDuration: Double = 3
    var idleColor = Color(white: 0.12)
    let onUnlock: () -> Void

    @State private var progress: CGFloat = 0
    @State private var isPressing = false

    var body: some View {
        ZStack {
            Circle()
                .trim(from: 0, to: progress)
                .stroke(Color(white: 0.35), style: StrokeStyle(lineWidth: 1.5, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .frame(width: 40, height: 40)
            Image(systemName: "lock")
                .font(.system(size: 15, weight: .light))
                .foregroundStyle(isPressing ? Color(white: 0.4) : idleColor)
        }
        .frame(width: 64, height: 64)
        .contentShape(Rectangle())
        .onLongPressGesture(minimumDuration: Self.holdDuration, maximumDistance: 30) {
            progress = 0
            isPressing = false
            onUnlock()
        } onPressingChanged: { pressing in
            isPressing = pressing
            if pressing {
                withAnimation(.linear(duration: Self.holdDuration)) { progress = 1 }
            } else {
                withAnimation(.easeOut(duration: 0.2)) { progress = 0 }
            }
        }
        .accessibilityLabel("Parent unlock. Hold for three seconds.")
    }
}

/// Optional 4-digit parent PIN asked for after the 3-second hold.
struct PINPadView: View {
    let expected: String
    let onSuccess: () -> Void
    let onCancel: () -> Void

    @State private var entered = ""
    @State private var wrong = false

    private let keys = ["1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫"]

    var body: some View {
        ZStack {
            Color.black.opacity(0.96).ignoresSafeArea()
            VStack(spacing: 28) {
                Text(wrong ? "Wrong PIN, try again" : "Parent PIN")
                    .font(.system(.headline, design: .rounded))
                    .foregroundStyle(Color(white: wrong ? 0.6 : 0.45))
                HStack(spacing: 16) {
                    ForEach(0..<4, id: \.self) { i in
                        Circle()
                            .stroke(Color(white: 0.4), lineWidth: 1)
                            .background(Circle().fill(i < entered.count ? Color(white: 0.4) : .clear))
                            .frame(width: 14, height: 14)
                    }
                }
                LazyVGrid(columns: Array(repeating: GridItem(.fixed(76), spacing: 18), count: 3), spacing: 18) {
                    ForEach(keys, id: \.self) { key in
                        if key.isEmpty {
                            Color.clear.frame(width: 76, height: 76)
                        } else {
                            Button { press(key) } label: {
                                Text(key)
                                    .font(.system(size: 28, weight: .light, design: .rounded))
                                    .foregroundStyle(Color(white: 0.5))
                                    .frame(width: 76, height: 76)
                                    .overlay(Circle().stroke(Color(white: 0.2), lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(key == "⌫" ? "Delete" : key)
                        }
                    }
                }
                Button(action: onCancel) {
                    Text("Cancel")
                        .foregroundStyle(Color(white: 0.55))
                        .frame(minWidth: 120, minHeight: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .task {
            // Close by itself if left open, so the screen returns to pure black.
            try? await Task.sleep(nanoseconds: 30_000_000_000)
            onCancel()
        }
    }

    private func press(_ key: String) {
        wrong = false
        if key == "⌫" {
            if !entered.isEmpty { entered.removeLast() }
            return
        }
        guard entered.count < 4 else { return }
        entered.append(key)
        if entered.count == 4 {
            if entered == expected {
                onSuccess()
            } else {
                wrong = true
                entered = ""
            }
        }
    }
}
