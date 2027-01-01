import SwiftUI

struct ContentView: View {
    @Environment(AppStore.self) private var store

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
        }
    }
}
