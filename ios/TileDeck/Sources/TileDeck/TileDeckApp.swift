import BackgroundTasks
import SwiftUI

@main
struct TileDeckApp: App {
    @State private var store = AppStore()
    @Environment(\.scenePhase) private var scenePhase

    /// Also listed in Support/TileDeck-Info.plist.
    private static let refreshID = "io.github.shreyasskdev.tiledeck.refresh"

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environment(store)
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .background, store.account != nil { Self.scheduleRefresh() }
        }
        .backgroundTask(.appRefresh(Self.refreshID)) {
            await Self.scheduleRefresh()
            await store.refreshInBackground()
        }
    }

    /// iOS picks the actual time and may wait much longer, depending on how often the app is used.
    private static func scheduleRefresh() {
        let request = BGAppRefreshTaskRequest(identifier: refreshID)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 60 * 60)
        try? BGTaskScheduler.shared.submit(request)
    }
}
