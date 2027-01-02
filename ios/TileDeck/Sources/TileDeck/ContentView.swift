import SwiftUI

struct ContentView: View {
    @Environment(AppStore.self) private var store
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        if store.account == nil {
            SignInView()
        } else {
            TabView {
                OverviewView()
                    .tabItem {
                        Label("Overview", systemImage: "chart.pie.fill")
                    }

                CalendarView()
                    .tabItem {
                        Label("Calendar", systemImage: "calendar")
                    }

                CourseworkView()
                    .tabItem {
                        Label("Work", systemImage: "doc.text.fill")
                    }

                SettingsView()
                    .tabItem {
                        Label("Settings", systemImage: "gearshape.fill")
                    }
            }
            .task {
                // iOS can also start the app in the background, which has its own refresh.
                if scenePhase != .background { await store.refreshOnOpen() }
            }
            .onChange(of: scenePhase) { _, phase in
                if phase == .active {
                    Task { await store.refreshOnForeground() }
                }
            }
        }
    }
}
