import Core
import Foundation
import MapKit

actor BiziWatchGraph {
    static let shared = BiziWatchGraph()

    private let bindings = platform.WatchOSPlatformBindings(
        appConfiguration: AppConfiguration.Companion.shared.createDefault()
    )

    private lazy var graph: any SharedGraph = di.CoreGraph.Companion.shared.create(
        platformBindings: bindings
    )
    private let bootstrap = AppleGraphBootstrap()

    // MARK: - Public API

    func nearbyStations(limit: Int = 5) async throws -> [WatchStationSnapshot] {
        try await refreshStationData()
        return try await graph.getNearbyStationList.execute(limit: Int32(limit)).map(snapshot(from:))
    }

    func nearestStation() async throws -> WatchStationSnapshot? {
        try await refreshStationData()
        return try await graph.findNearestStation.execute().map(snapshot(from:))
    }

    func nearestStationWithBikes() async throws -> WatchStationSnapshot? {
        try await refreshStationData()
        return try await graph.findNearestStationWithBikes.execute().map(snapshot(from:))
    }

    func nearestStationWithSlots() async throws -> WatchStationSnapshot? {
        try await refreshStationData()
        return try await graph.findNearestStationWithSlots.execute().map(snapshot(from:))
    }

    func favoriteStations(favoriteIds: Set<String>) async throws -> [WatchStationSnapshot] {
        try await refreshStationData()
        return try await graph.getFavoriteStationList.execute()
            .filter { favoriteIds.contains($0.id) }
            .map(snapshot(from:))
    }

    func suggestedStations(limit: Int = 8) async throws -> [WatchStationSnapshot] {
        try await refreshStationData()
        return try await graph.getSuggestedStations.execute(limit: Int32(limit)).map(snapshot(from:))
    }

    func stationSuggestions(matching query: String, limit: Int = 8) async throws -> [WatchStationSnapshot] {
        try await refreshStationData()
        let stations = try await graph.filterStationsByQuery.execute(query: query)
        if stations.isEmpty {
            return try await suggestedStations(limit: limit)
        }
        return Array(stations.prefix(limit).map(snapshot(from:)))
    }

    func station(stationId: String) async throws -> WatchStationSnapshot? {
        try await refreshStationData()
        return graph.findStationById.execute(stationId: stationId).map(snapshot(from:))
    }

    func station(matching query: String?) async throws -> WatchStationSnapshot? {
        try await refreshStationData()
        return try await graph.findStationMatchingQuery.execute(query: query).map(snapshot(from:))
    }

    func assistantReply(for action: any AssistantAction) async throws -> BiziAssistantReply {
        let refreshed = try await refreshKeepingCache()
        let resolution = try await graph.resolveAssistantIntent.execute(action: action)
        var reply = BiziAssistantReply(core: resolution)
        reply.answer = reply.answer.markingOffline(!refreshed)
        return reply
    }

    func availability(matching query: String?) async throws -> BiziAvailability? {
        let refreshed = try await refreshKeepingCache()
        guard let station = try await graph.findStationMatchingQuery.execute(query: query) else { return nil }
        return BiziAvailability(core: graph.resolveAssistantIntent.availabilityOf(station: station))
            .markingOffline(!refreshed)
    }

    func availability(stationId: String) async throws -> BiziAvailability? {
        let refreshed = try await refreshKeepingCache()
        guard let station = graph.findStationById.execute(stationId: stationId) else { return nil }
        return BiziAvailability(core: graph.resolveAssistantIntent.availabilityOf(station: station))
            .markingOffline(!refreshed)
    }

    func openRoute(to stationId: String) async throws -> WatchStationSnapshot? {
        try await refreshStationData()
        guard let station = graph.findStationById.execute(stationId: stationId) else { return nil }
        // Maps must be launched from the main thread; this actor runs on its own executor.
        let opened = await Self.openWalkingRoute(
            name: station.name,
            latitude: station.location.latitude,
            longitude: station.location.longitude
        )
        guard opened else { throw WatchRouteError.couldNotOpenMaps }
        return snapshot(from: station)
    }

    @MainActor
    private static func openWalkingRoute(name: String, latitude: Double, longitude: Double) -> Bool {
        let destination = MKMapItem(
            placemark: MKPlacemark(coordinate: CLLocationCoordinate2D(latitude: latitude, longitude: longitude))
        )
        destination.name = name
        // Passing the current location as an explicit source makes Maps compute the walking
        // route right away instead of waiting on a start point.
        return MKMapItem.openMaps(
            with: [MKMapItem.forCurrentLocation(), destination],
            launchOptions: [MKLaunchOptionsDirectionsModeKey: MKLaunchOptionsDirectionsModeWalking]
        )
    }

    func refreshData(forceRefresh: Bool = false) async throws {
        try await refreshStationData(forceRefresh: forceRefresh, refreshSnapshot: true)
    }

    // MARK: - Private helpers

    /// Carga/refresca estaciones sin regenerar el snapshot de superficie salvo que se pida.
    private func refreshStationData(
        forceRefresh: Bool = false,
        refreshSnapshot: Bool = false
    ) async throws {
        try await ensureBootstrapped()
        _ = try await graph.refreshStationDataIfNeeded.execute(
            forceRefresh: forceRefresh,
            refreshSnapshot: refreshSnapshot
        )
    }

    /// Refresca los datos; si falla se responde con la caché pero recordando el fallo localmente.
    private func refreshKeepingCache() async throws -> Bool {
        do {
            try await refreshStationData()
            return true
        } catch {
            if isCancellationFailure(error) {
                throw error
            }
            if Task.isCancelled {
                throw CancellationError()
            }
            return false
        }
    }

    private func runBootstrap() async throws {
        try await graph.bootstrapSession.execute()
    }

    private func ensureBootstrapped() async throws {
        try await bootstrap.ensure { try await self.runBootstrap() }
    }

    private func snapshot(from station: Station) -> WatchStationSnapshot {
        WatchStationSnapshot(
            id: station.id,
            name: station.name,
            address: station.address,
            bikesAvailable: Int(station.bikesAvailable),
            slotsFree: Int(station.slotsFree),
            distanceMeters: Int(station.distanceMeters)
        )
    }
}

enum WatchRouteError: Error {
    case couldNotOpenMaps
}
