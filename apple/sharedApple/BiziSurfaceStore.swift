import Foundation

enum BiziSurfaceStore {
    static let staleThresholdSeconds: TimeInterval = 15 * 60

    static func readSnapshotBundle() -> AppleSurfaceSnapshotBundle? {
        guard let url = BiziSharedStorage.surfaceSnapshotURL() else { return nil }
        guard let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(AppleSurfaceSnapshotBundle.self, from: data)
    }

    static func favoriteStation() -> AppleSurfaceStationSnapshot? {
        readSnapshotBundle()?.favoriteStation
    }

    static func activeMonitoringSession() -> AppleSurfaceMonitoringSession? {
        newest(monitoringSessions().filter(\.isActive))
    }

    /// Last known session for a station (active or terminal), used to finish a
    /// Live Activity with its final content state after a backend push.
    static func latestMonitoringSession(stationId: String? = nil) -> AppleSurfaceMonitoringSession? {
        selectLatestMonitoringSession(from: monitoringSessions(), stationId: stationId)
    }

    static func selectLatestMonitoringSession(
        from sessions: [AppleSurfaceMonitoringSession],
        stationId: String? = nil
    ) -> AppleSurfaceMonitoringSession? {
        if let stationId {
            return newest(sessions.filter { $0.stationId == stationId })
        }
        return newest(sessions.filter(\.isActive)) ?? newest(sessions)
    }

    private static func newest(
        _ sessions: [AppleSurfaceMonitoringSession]
    ) -> AppleSurfaceMonitoringSession? {
        sessions.max { lhs, rhs in
            if lhs.lastUpdatedEpoch != rhs.lastUpdatedEpoch {
                return lhs.lastUpdatedEpoch < rhs.lastUpdatedEpoch
            }
            if lhs.startedAtEpoch != rhs.startedAtEpoch {
                return lhs.startedAtEpoch < rhs.startedAtEpoch
            }
            if lhs.isActive != rhs.isActive {
                return !lhs.isActive
            }
            return lhs.expiresAtEpoch < rhs.expiresAtEpoch
        }
    }

    private static func monitoringSessions() -> [AppleSurfaceMonitoringSession] {
        guard let bundle = readSnapshotBundle() else { return [] }
        let stored = bundle.monitoringSessions ?? []
        if !stored.isEmpty { return stored }
        return bundle.monitoringSession.map { [$0] } ?? []
    }

    static func relativeUpdateText(lastUpdatedEpoch: Int64?) -> String {
        guard let lastUpdatedEpoch else { return "Datos no disponibles" }
        let lastUpdated = Date(timeIntervalSince1970: TimeInterval(lastUpdatedEpoch) / 1000)
        let formatter = RelativeDateTimeFormatter()
        formatter.unitsStyle = .short
        return formatter.localizedString(for: lastUpdated, relativeTo: Date())
    }

    static func isStale(lastUpdatedEpoch: Int64?) -> Bool {
        guard let lastUpdatedEpoch else { return true }
        let lastUpdated = Date(timeIntervalSince1970: TimeInterval(lastUpdatedEpoch) / 1000)
        return Date().timeIntervalSince(lastUpdated) >= staleThresholdSeconds
    }

    static func freshnessText(lastUpdatedEpoch: Int64?) -> String {
        guard let lastUpdatedEpoch else { return "Datos no disponibles" }
        if isStale(lastUpdatedEpoch: lastUpdatedEpoch) {
            return "Datos desactualizados"
        }
        return relativeUpdateText(lastUpdatedEpoch: lastUpdatedEpoch)
    }
}

enum AppleSurfaceSnapshotSlot: String, CaseIterable {
    case favorite
    case home
    case work

    var widgetTitle: String {
        switch self {
        case .favorite:
            return "Favorita"
        case .home:
            return "Casa"
        case .work:
            return "Trabajo"
        }
    }

    func widgetFallbackMessage(state: AppleSurfaceState?) -> String {
        guard let state else { return "Abre la app para actualizar" }
        if BiziSurfaceStore.isStale(lastUpdatedEpoch: state.lastSyncEpoch) {
            return "Abre la app para actualizar"
        }
        switch self {
        case .favorite:
            return state.hasFavoriteStation ? "Datos no disponibles" : "Configura una estación favorita"
        case .home:
            return "Elige tu estación de casa"
        case .work:
            return "Elige tu estación de trabajo"
        }
    }
}

struct AppleSurfaceSnapshotBundle: Decodable {
    let generatedAtEpoch: Int64
    let favoriteStation: AppleSurfaceStationSnapshot?
    let homeStation: AppleSurfaceStationSnapshot?
    let workStation: AppleSurfaceStationSnapshot?
    let nearbyStations: [AppleSurfaceStationSnapshot]
    let monitoringSession: AppleSurfaceMonitoringSession?
    let monitoringSessions: [AppleSurfaceMonitoringSession]?
    let state: AppleSurfaceState

    func station(for slot: AppleSurfaceSnapshotSlot) -> AppleSurfaceStationSnapshot? {
        switch slot {
        case .favorite:
            return favoriteStation
        case .home:
            return homeStation
        case .work:
            return workStation
        }
    }
}

struct AppleSurfaceStationSnapshot: Decodable, Hashable, Identifiable {
    let id: String
    let nameShort: String
    let nameFull: String
    let cityId: String
    let latitude: Double
    let longitude: Double
    let bikesAvailable: Int
    let docksAvailable: Int
    let statusTextShort: String
    let statusLevel: AppleSurfaceStatusLevel
    let lastUpdatedEpoch: Int64
    let distanceMeters: Int?
    let isFavorite: Bool
    let alternativeStationId: String?
    let alternativeStationName: String?
    let alternativeDistanceMeters: Int?
}

struct AppleSurfaceMonitoringSession: Decodable, Hashable {
    let stationId: String
    let stationName: String
    let cityId: String
    let kind: AppleSurfaceMonitoringKind
    let status: AppleSurfaceMonitoringStatus
    let bikesAvailable: Int
    let docksAvailable: Int
    let statusLevel: AppleSurfaceStatusLevel
    let startedAtEpoch: Int64
    let expiresAtEpoch: Int64
    let lastUpdatedEpoch: Int64
    let isActive: Bool
    let windowId: String?
    let alternativeStationId: String?
    let alternativeStationName: String?
    let alternativeDistanceMeters: Int?

    var remainingSeconds: Int {
        max(Int((expiresAtEpoch - Int64(Date().timeIntervalSince1970 * 1000)) / 1000), 0)
    }
}

struct AppleSurfaceState: Decodable, Hashable {
    let hasLocationPermission: Bool
    let hasNotificationPermission: Bool
    let hasFavoriteStation: Bool
    let isDataFresh: Bool
    let lastSyncEpoch: Int64?
    let cityId: String
    let cityName: String
    let userLatitude: Double?
    let userLongitude: Double?
}

enum AppleSurfaceStatusLevel: String, Decodable {
    case good = "Good"
    case low = "Low"
    case empty = "Empty"
    case full = "Full"
    case unavailable = "Unavailable"
}

enum AppleSurfaceMonitoringKind: String, Decodable {
    case bikes = "Bikes"
    case docks = "Docks"
}

enum AppleSurfaceMonitoringStatus: String, Decodable {
    case monitoring = "Monitoring"
    case changedToEmpty = "ChangedToEmpty"
    case changedToFull = "ChangedToFull"
    case alternativeAvailable = "AlternativeAvailable"
    case ended = "Ended"
    case expired = "Expired"
}
