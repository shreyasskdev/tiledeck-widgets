import Foundation

/// The file in the app group through which the app and its widgets share the snapshot.
public enum SnapshotFile {
    private static let appID = "io.github.shreyasskdev.tiledeck"

    /// Nil when the app was installed without its app group. Everything but the widgets works then.
    private static var url: URL? {
        groups.lazy
            .compactMap { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: $0) }
            .first?
            .appendingPathComponent("widgets.json")
    }

    /// Tools that install apps outside the App Store put their own prefix on the app's ID and group.
    /// xtool keeps the two alike, and AltStore lists the group it made in Info.plist.
    private static var groups: [String] {
        var ids = [String]()
        if let bundleID = Bundle.main.bundleIdentifier, bundleID.contains(appID) {
            let isExtension = Bundle.main.bundleURL.pathExtension == "appex"
            ids.append(isExtension ? bundleID.split(separator: ".").dropLast().joined(separator: ".") : bundleID)
        }
        ids.append(appID)
        let renamed = Bundle.main.object(forInfoDictionaryKey: "ALTAppGroups") as? [String] ?? []
        return renamed + ids.map { "group.\($0)" }
    }

    public static func load() -> WidgetSnapshot? {
        guard let url, let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(WidgetSnapshot.self, from: data)
    }

    /// Nil removes it, for when the student signs out.
    public static func save(_ snapshot: WidgetSnapshot?) {
        guard let url else { return }
        guard let snapshot, let data = try? JSONEncoder().encode(snapshot) else {
            try? FileManager.default.removeItem(at: url)
            return
        }
        // Widgets are also drawn while the phone is locked, which the default protection wouldn't allow after a restart.
        try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }
}
