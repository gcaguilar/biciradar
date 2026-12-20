import Foundation

enum BiziSharedStorage {
    static let appGroupIdentifier = "group.com.gcaguilar.biciradar"
    static let snapshotsDirectoryName = "bizi"
    static let snapshotFileName = "surface_snapshot.json"
    static let widgetPushTokenKey = "bizi.widget.push.token"
    static let widgetPushUpdatedAtKey = "bizi.widget.push.updatedAt"
    static let widgetPushWidgetKindsKey = "bizi.widget.push.widgetKinds"

    static var sharedDefaults: UserDefaults {
        UserDefaults(suiteName: appGroupIdentifier) ?? .standard
    }

    static func appGroupContainerURL() -> URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroupIdentifier)
    }

    static func snapshotsDirectoryURL() -> URL? {
        appGroupContainerURL()?.appendingPathComponent(snapshotsDirectoryName, isDirectory: true)
    }

    static func surfaceSnapshotURL() -> URL? {
        snapshotsDirectoryURL()?.appendingPathComponent(snapshotFileName)
    }

    static func favoritesSnapshotURL() -> URL? {
        snapshotsDirectoryURL()?.appendingPathComponent("favorites.json")
    }

    // MARK: - WidgetKit push token (iOS 26+)

    /// Persists the WidgetKit push token received by the widget extension so
    /// the host app can register it with the backend on its next sync.
    /// Called from `WidgetPushHandler.pushTokenDidChange(_:widgets:)`.
    static func saveWidgetPushToken(_ token: Data, widgetKinds: [String]) {
        guard !token.isEmpty else {
            clearWidgetPushToken()
            return
        }
        let defaults = sharedDefaults
        if widgetKinds.isEmpty {
            // No configured widget uses the handler anymore: stop remote pushes.
            clearWidgetPushToken()
            return
        }
        defaults.set(token.biziHexEncodedString, forKey: widgetPushTokenKey)
        defaults.set(Date().timeIntervalSince1970, forKey: widgetPushUpdatedAtKey)
        defaults.set(Array(Set(widgetKinds)).sorted(), forKey: widgetPushWidgetKindsKey)
    }

    static func clearWidgetPushToken() {
        let defaults = sharedDefaults
        defaults.removeObject(forKey: widgetPushTokenKey)
        defaults.removeObject(forKey: widgetPushUpdatedAtKey)
        defaults.removeObject(forKey: widgetPushWidgetKindsKey)
    }

    static func widgetPushToken() -> String? {
        guard let token = sharedDefaults.string(forKey: widgetPushTokenKey), !token.isEmpty else { return nil }
        return token
    }

    static func widgetPushWidgetKinds() -> [String] {
        sharedDefaults.stringArray(forKey: widgetPushWidgetKindsKey) ?? []
    }

    static func widgetPushTokenUpdatedAt() -> TimeInterval? {
        guard sharedDefaults.object(forKey: widgetPushUpdatedAtKey) != nil else { return nil }
        return sharedDefaults.double(forKey: widgetPushUpdatedAtKey)
    }
}

extension Data {
    var biziHexEncodedString: String {
        map { String(format: "%02x", $0) }.joined()
    }
}
