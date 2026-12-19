import SwiftUI

@main
struct KidClockApp: App {
    @StateObject private var settings = AppSettings()
    @StateObject private var session = SessionController()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(settings)
                .environmentObject(session)
        }
    }
}

struct RootView: View {
    @EnvironmentObject private var session: SessionController
    @EnvironmentObject private var settings: AppSettings

    var body: some View {
        ZStack {
            if ScreenshotScene.current == .picker {
                NavigationStack {
                    Color.clear
                        .navigationTitle("MoonRise")
                        .navigationDestination(isPresented: .constant(true)) { SoundPickerView() }
                }
            } else if let schedule = session.schedule {
                SleepModeView(schedule: schedule)
                    .transition(.opacity)
            } else {
                ParentHomeView()
                    .transition(.opacity)
            }
        }
        .animation(.easeInOut(duration: 0.4), value: session.isActive)
        // Storybook, Sky Journey and Learn the Clock use a light parent screen; Sleep Mode is always dark.
        .preferredColorScheme(settings.designStyle.lightParentScreen && !session.isActive ? .light : .dark)
    }
}
