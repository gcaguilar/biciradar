import Core
import MobileUi
import Foundation

protocol AppleGraphClient {
    func favoriteStations() async throws -> [BiziStationSnapshot]
    func station(matching query: String?) async throws -> BiziStationSnapshot?
    func station(stationId: String) async throws -> BiziStationSnapshot?
    func currentSelectedCity() async throws -> City
    func setSelectedCity(_ city: City) async throws
    func availability(matching query: String?) async throws -> BiziAvailability?
    func availability(stationId: String) async throws -> BiziAvailability?
    func assistantReply(for action: any AssistantAction) async throws -> BiziAssistantReply
}

extension BiziAppleGraph: AppleGraphClient {}

struct AppleShortcutRunner {
    let graph: any AppleGraphClient
    let saveLaunchRequest: (navigation.MobileLaunchRequest) async -> Void

    init(
        graph: any AppleGraphClient = BiziAppleGraph.shared,
        saveLaunchRequest: @escaping (navigation.MobileLaunchRequest) async -> Void = { request in
            await MainActor.run {
                AppleLaunchRequestStore.shared.save(request)
            }
        }
    ) {
        self.graph = graph
        self.saveLaunchRequest = saveLaunchRequest
    }

    // Consultas de voz: responden sin abrir la app, así que no dejan peticiones de lanzamiento
    // pendientes (si no, secuestrarían la siguiente apertura manual).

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
        do {
            let favorites = try await graph.favoriteStations()
            return BiziSpeech.spoken(
                .favorites(totalCount: favorites.count, names: Array(favorites.prefix(3).map(\.name)))
            )
        } catch {
            return BiziSpeech.text("speech.error.data")
        }
    }

    func openFavoriteStationDialog() async -> String {
        do {
            if let favorite = BiziSurfaceStore.favoriteStation() {
                await saveLaunchRequest(navigation.MobileLaunchRequest.ShowStation(stationId: favorite.id))
                return BiziSpeech.text("speech.open.favorite")
            }

            guard let favorite = (try await graph.favoriteStations()).first else {
                return BiziSpeech.text("speech.favorites.none")
            }
            await saveLaunchRequest(navigation.MobileLaunchRequest.ShowStation(stationId: favorite.id))
            return BiziSpeech.text("speech.open.favorite")
        } catch {
            return BiziSpeech.text("speech.error.data")
        }
    }

    func openNearbyStationsDialog() async -> String {
        await saveLaunchRequest(navigation.MobileLaunchRequest.Home.shared)
        return BiziSpeech.text("speech.open.nearby")
    }

    func monitorFavoriteStationDialog() async -> String {
        do {
            if let favorite = BiziSurfaceStore.favoriteStation() {
                await saveLaunchRequest(navigation.MobileLaunchRequest.MonitorStation(stationId: favorite.id))
                return BiziSpeech.text("speech.monitor.preparing")
            }

            guard let favorite = (try await graph.favoriteStations()).first else {
                return BiziSpeech.text("speech.favorites.none")
            }
            await saveLaunchRequest(navigation.MobileLaunchRequest.MonitorStation(stationId: favorite.id))
            return BiziSpeech.text("speech.monitor.preparing")
        } catch {
            return BiziSpeech.text("speech.monitor.error")
        }
    }

    func changeCityDialog(cityId: String) async -> String {
        guard let city = City.Companion.shared.fromId(id: cityId) else {
            return BiziSpeech.text("speech.city.notFound")
        }
        do {
            try await graph.setSelectedCity(city)
            await saveLaunchRequest(navigation.MobileLaunchRequest.SelectCity(cityId: city.id))
            return BiziSpeech.text("speech.city.changing", city.displayName)
        } catch {
            return BiziSpeech.text("speech.city.error")
        }
    }

    func stationStatusDialog(stationName: String?) async -> String {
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
        await routeToStationDialog(
            stationName: savedPlace,
            missing: BiziSpeech.savedPlaceNotSet(savedPlace)
        )
    }

    func routeToStationDialog(stationName: String) async -> String {
        await routeToStationDialog(stationName: stationName, missing: BiziSpeech.text("speech.station.notFound"))
    }

    func routeToStationDialog(stationId: String) async -> String {
        do {
            guard let station = try await graph.station(stationId: stationId) else {
                return BiziSpeech.text("speech.station.notFound")
            }
            await saveLaunchRequest(navigation.MobileLaunchRequest.RouteToStation(stationId: station.id))
            return BiziSpeech.text("speech.route.opening", station.name)
        } catch {
            return BiziSpeech.text("speech.route.error")
        }
    }

    private func routeToStationDialog(stationName: String, missing: String) async -> String {
        do {
            guard let station = try await graph.station(matching: stationName) else {
                return missing
            }
            await saveLaunchRequest(navigation.MobileLaunchRequest.RouteToStation(stationId: station.id))
            return BiziSpeech.text("speech.route.opening", station.name)
        } catch {
            return BiziSpeech.text("speech.route.error")
        }
    }

    private func assistantDialog(action: any AssistantAction) async -> String {
        do {
            let reply = try await graph.assistantReply(for: action)
            return BiziSpeech.spoken(reply.answer)
        } catch {
            return BiziSpeech.text("speech.error.data")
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
            return BiziSpeech.spoken(make(availability))
        } catch {
            return BiziSpeech.text("speech.error.data")
        }
    }
}
