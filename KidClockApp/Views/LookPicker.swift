import SwiftUI

/// Every look as a small picture of its night screen, so parents choose by eye rather than by name.
struct LookPicker: View {
    @Binding var selection: DesignStyle
    @Environment(\.horizontalSizeClass) private var sizeClass

    var body: some View {
        let count = sizeClass == .regular ? 6 : 3
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10, alignment: .top), count: count), spacing: 14) {
            ForEach(DesignStyle.allCases) { style in
                tile(style)
            }
        }
        .padding(.vertical, 6)
    }

    private func tile(_ style: DesignStyle) -> some View {
        let selected = style == selection
        return Button {
            selection = style
        } label: {
            VStack(spacing: 6) {
                LookThumbnail(style: style)
                    .frame(height: 118)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .overlay {
                        RoundedRectangle(cornerRadius: 12)
                            .strokeBorder(selected ? selection.accent : Color.gray.opacity(0.35), lineWidth: selected ? 3 : 1)
                    }
                    .overlay(alignment: .topTrailing) {
                        if selected {
                            Image(systemName: "checkmark.circle.fill")
                                .symbolRenderingMode(.palette)
                                .foregroundStyle(selection.lightParentScreen ? Color.white : Color.black, selection.accent)
                                .font(.title3)
                                .padding(7)
                        }
                    }
                Text(style.label)
                    .font(.system(.footnote, design: selection.fontDesign).weight(selected ? .semibold : .regular))
                    .foregroundStyle(Color.primary)
                    .multilineTextAlignment(.center)
                    .lineLimit(2)
                    .minimumScaleFactor(0.8)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(style.label)
        .accessibilityHint(style.blurb)
        .accessibilityAddTraits(selected ? [.isButton, .isSelected] : .isButton)
    }
}

/// A still of one look at eight minutes past ten at night. Only depends on the look, so it is drawn once.
private struct LookThumbnail: View {
    let style: DesignStyle

    private static let now = Calendar.current.date(bySettingHour: 22, minute: 8, second: 0, of: Date()) ?? Date()
    private static let input = SceneInput(
        state: NightState(stage: .deepNight, starsRemaining: 0.7, warmth: 0.35, morph: 0),
        progress: 0.3, now: now, wake: now.addingTimeInterval(8.87 * 3600), warmupStart: now.addingTimeInterval(8.37 * 3600),
        nightColor: .amber, dim: 1, starsEnabled: true, starCount: 8, burnIn: .zero)

    var body: some View {
        StyledSkyView(style: style, input: Self.input)
    }
}
