import Core
import Foundation

protocol WatchGraphClient {
    func nearbyStations(limit: Int) async throws -> [WatchStationSnapshot]
    func favoriteStations(favoriteIds: Set<String>) async throws -> [WatchStationSnapshot]
    func station(matching query: String?) async throws -> WatchStationSnapshot?
    func station(stationId: String) async throws -> WatchStationSnapshot?
    func availability(matching query: String?) async throws -> BiziAvailability?
    func availability(stationId: String) async throws -> BiziAvailability?
    func assistantReply(for action: any AssistantAction) async throws -> BiziAssistantReply
    func openRoute(to stationId: String) async throws -> WatchStationSnapshot?
}

extension BiziWatchGraph: WatchGraphClient {}

struct WatchShortcutRunner {
    let graph: any WatchGraphClient
    let favoriteIdsProvider: () async -> Set<String>
    let routeRequester: (String) async -> Bool

    init(
        graph: any WatchGraphClient = BiziWatchGraph.shared,
        favoriteIdsProvider: @escaping () async -> Set<String> = {
            await MainActor.run { WatchFavoritesSyncBridge.shared.favoriteIds }
        },
        routeRequester: @escaping (String) async -> Bool = { stationId in
            await MainActor.run { WatchFavoritesSyncBridge.shared.requestRoute(to: stationId) }
        }
    ) {
        self.graph = graph
        self.favoriteIdsProvider = favoriteIdsProvider
        self.routeRequester = routeRequester
    }

    func nearestStationDialog() async -> String {
        await assistantDialog(action: AssistantAction.NearestStation.shared)
    }

    func nearestStationWithBikesDialog() async -> String {
        await assistantDialog(action: AssistantAction.NearestStationWithBikes.shared)
    }

    func nearestStationWithSlotsDialog() async -> String {
        await assistantDialog(action: AssistantAction.NearestStationWithSlots.shared)
    }

    func favoriteStationsDialog() async -> String {
        let favoriteIds = await favoriteIdsProvider()
        do {
            let favorites = try await graph.favoriteStations(favoriteIds: favoriteIds)
            return BiziSpeech.spoken(
                .favorites(totalCount: favorites.count, names: Array(favorites.prefix(3).map(\.name))),
                onWatch: true
            )
        } catch {
            return BiziSpeech.text("speech.watch.error.data")
        }
    }

    func routeToStationDialog(stationName: String) async -> String {
        await routeToStationDialog(stationName: stationName, missing: BiziSpeech.text("speech.station.notFound"))
    }

    func routeToStationDialog(stationId: String) async -> String {
        do {
            guard let station = try await graph.station(stationId: stationId) else {
                return BiziSpeech.text("speech.station.notFound")
            }
            return await requestRoute(to: station)
        } catch {
            return BiziSpeech.text("speech.route.error")
        }
    }

    func stationStatusDialog(stationName: String) async -> String {
        await availabilityDialog({ try await graph.availability(matching: stationName) }, make: BiziAnswer.status)
    }

    func stationStatusDialog(stationId: String) async -> String {
        await availabilityDialog({ try await graph.availability(stationId: stationId) }, make: BiziAnswer.status)
    }

    func stationBikeCountDialog(stationName: String) async -> String {
        await availabilityDialog({ try await graph.availability(matching: stationName) }, make: BiziAnswer.bikes)
    }

    func stationBikeCountDialog(stationId: String) async -> String {
        await availabilityDialog({ try await graph.availability(stationId: stationId) }, make: BiziAnswer.bikes)
    }

    func stationSlotCountDialog(stationName: String) async -> String {
        await availabilityDialog({ try await graph.availability(matching: stationName) }, make: BiziAnswer.slots)
    }

    func stationSlotCountDialog(stationId: String) async -> String {
        await availabilityDialog({ try await graph.availability(stationId: stationId) }, make: BiziAnswer.slots)
    }

    func savedPlaceStatusDialog(savedPlace: String) async -> String {
        await availabilityDialog(
            { try await graph.availability(matching: savedPlace) },
            missing: BiziSpeech.savedPlaceNotSet(savedPlace),
            make: BiziAnswer.status
        )
    }

    func savedPlaceBikeCountDialog(savedPlace: String) async -> String {
        await availabilityDialog(
            { try await graph.availability(matching: savedPlace) },
            missing: BiziSpeech.savedPlaceNotSet(savedPlace),
            make: BiziAnswer.bikes
        )
    }

    func savedPlaceSlotCountDialog(savedPlace: String) async -> String {
        await availabilityDialog(
            { try await graph.availability(matching: savedPlace) },
            missing: BiziSpeech.savedPlaceNotSet(savedPlace),
            make: BiziAnswer.slots
        )
    }

    func savedPlaceRouteDialog(savedPlace: String) async -> String {
        await routeToStationDialog(stationName: savedPlace, missing: BiziSpeech.savedPlaceNotSet(savedPlace))
    }

    private func routeToStationDialog(stationName: String, missing: String) async -> String {
        do {
            guard let station = try await graph.station(matching: stationName) else {
                return missing
            }
            return await requestRoute(to: station)
        } catch {
            return BiziSpeech.text("speech.route.error")
        }
    }

    private func requestRoute(to station: WatchStationSnapshot) async -> String {
        let requested = await routeRequester(station.id)
        return requested
            ? BiziSpeech.spoken(.routeOpening(stationName: station.name), onWatch: true)
            : BiziSpeech.text("speech.route.watch.noPhone")
    }

    private func assistantDialog(action: any AssistantAction) async -> String {
        do {
            let reply = try await graph.assistantReply(for: action)
            return BiziSpeech.spoken(reply.answer, onWatch: true)
        } catch {
            return BiziSpeech.text("speech.watch.error.data")
        }
    }

    private func availabilityDialog(
        _ lookup: () async throws -> BiziAvailability?,
        missing: String? = nil,
        make: (BiziAvailability) -> BiziAnswer
    ) async -> String {
        do {
            guard let availability = try await lookup() else {
                return missing ?? BiziSpeech.text("speech.station.notFound")
            }
            return BiziSpeech.spoken(make(availability), onWatch: true)
        } catch {
            return BiziSpeech.text("speech.watch.error.data")
        }
    }
}
