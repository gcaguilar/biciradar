import Core
import XCTest

final class WatchShortcutRunnerTests: XCTestCase {
    override func setUp() {
        super.setUp()
        SpanishStrings.install()
    }

    // MARK: Favorites

    func testFavoritesDialogListsSyncedStations() async {
        let runner = makeRunner(
            graph: FakeWatchGraph(
                favorites: [
                    .fixture(id: "station-1", name: "Plaza España"),
                    .fixture(id: "station-2", name: "Plaza Aragón"),
                    .fixture(id: "station-3", name: "Universidad"),
                ]
            ),
            favoriteIds: ["station-1", "station-2", "station-3"]
        )

        let dialog = await runner.favoriteStationsDialog()

        XCTAssertEqual(dialog, "Tienes 3 favoritas: Plaza España, Plaza Aragón y Universidad.")
    }

    func testFavoritesDialogWithoutFavoritesExplainsNextStep() async {
        let runner = makeRunner(graph: FakeWatchGraph())

        let dialog = await runner.favoriteStationsDialog()

        XCTAssertEqual(dialog, "Aún no hay favoritas en el reloj. Guárdalas en BiciRadar en el iPhone.")
    }

    // MARK: Availability wording

    func testBikeCountDialogReportsMatchingStation() async {
        let runner = makeRunner(
            graph: FakeWatchGraph(matchedStation: .fixture(id: "station-48", name: "Universidad", bikes: 7, slots: 5))
        )

        let dialog = await runner.stationBikeCountDialog(stationName: "Universidad")

        XCTAssertEqual(dialog, "En Universidad hay 7 bicis.")
    }

    func testStationStatusDialogUsesPluralRules() async {
        let many = await statusDialog(bikes: 5, slots: 3)
        let oneBike = await statusDialog(bikes: 1, slots: 4)
        let noBikes = await statusDialog(bikes: 0, slots: 6)
        let oneDock = await statusDialog(bikes: 5, slots: 1)

        XCTAssertEqual(many, "En Universidad hay 5 bicis y 3 huecos libres.")
        XCTAssertEqual(oneBike, "En Universidad queda 1 bici y hay 4 huecos libres.")
        XCTAssertEqual(noBikes, "En Universidad no queda ninguna bici. Hay 6 huecos libres.")
        XCTAssertEqual(oneDock, "En Universidad hay 5 bicis y 1 hueco libre.")
    }

    func testStationStatusDialogOldDataSaysAge() async {
        let dialog = await statusDialog(bikes: 5, slots: 3, isStale: true, ageMinutes: 12)

        XCTAssertEqual(dialog, "En Universidad había 5 bicis y 3 huecos hace 12 minutos.")
    }

    func testStationStatusDialogOfflineIsNotPresentedAsLive() async {
        let dialog = await statusDialog(bikes: 5, slots: 3, isOffline: true)

        XCTAssertEqual(dialog, "Sin conexión. La última vez que se actualizó, en Universidad había 5 bicis y 3 huecos.")
    }

    func testStationDialogErrorSuggestsNextStep() async {
        let runner = makeRunner(graph: FakeWatchGraph(error: FakeWatchError.failed))

        let dialog = await runner.stationStatusDialog(stationName: "Universidad")

        XCTAssertEqual(dialog, "No se pueden ver los datos ahora. Prueba en unos minutos o abre BiciRadar en el reloj.")
    }

    func testUnknownStationSuggestsNextStep() async {
        let runner = makeRunner(graph: FakeWatchGraph())

        let dialog = await runner.stationStatusDialog(stationName: "Nada")

        XCTAssertEqual(dialog, "No se encuentra esa estación. Prueba con el nombre o el número.")
    }

    // MARK: Nearest

    func testNearestDialogUsesRoundedSpokenDistance() async {
        let reply = BiziAssistantReply(
            answer: .nearest(
                BiziAvailability(stationName: "Plaza España", bikes: 5, slots: 3, distanceMeters: 1200),
                requiresBikes: false,
                requiresSlots: true,
                outsideRadius: false,
                radiusMeters: 1500
            ),
            highlightedStationId: "station-1"
        )
        let runner = makeRunner(graph: FakeWatchGraph(reply: reply))

        let dialog = await runner.nearestStationWithSlotsDialog()

        XCTAssertEqual(dialog, "La más cercana con huecos es Plaza España, a 1,2 kilómetros. Hay 5 bicis y 3 huecos.")
    }

    func testNearestDialogWithoutStationsDoesNotMentionBizi() async {
        let reply = BiziAssistantReply(answer: .noNearest(requiresBikes: false, requiresSlots: false), highlightedStationId: nil)
        let runner = makeRunner(graph: FakeWatchGraph(reply: reply))

        let dialog = await runner.nearestStationDialog()

        XCTAssertEqual(dialog, "No hay estaciones cerca. Amplía el radio en Ajustes o abre BiciRadar.")
        XCTAssertFalse(dialog.contains("Bizi"))
    }

    func testNearestDialogErrorSuggestsNextStep() async {
        let runner = makeRunner(graph: FakeWatchGraph(error: FakeWatchError.failed))

        let dialog = await runner.nearestStationDialog()

        XCTAssertEqual(dialog, "No se pueden ver los datos ahora. Prueba en unos minutos o abre BiciRadar en el reloj.")
    }

    // MARK: Routes

    func testRouteDialogConfirmsPhoneHandoff() async {
        let runner = WatchShortcutRunner(
            graph: FakeWatchGraph(matchedStation: .fixture(id: "station-48", name: "Universidad")),
            favoriteIdsProvider: { [] },
            routeRequester: { stationId in
                XCTAssertEqual(stationId, "station-48")
                return true
            }
        )

        let dialog = await runner.routeToStationDialog(stationName: "Universidad")

        XCTAssertEqual(dialog, "Abriendo la ruta a Universidad en el iPhone.")
    }

    func testRouteDialogWithoutPhoneContactExplainsNextStep() async {
        let runner = WatchShortcutRunner(
            graph: FakeWatchGraph(matchedStation: .fixture(id: "station-48", name: "Universidad")),
            favoriteIdsProvider: { [] },
            routeRequester: { _ in false }
        )

        let dialog = await runner.routeToStationDialog(stationName: "Universidad")

        XCTAssertEqual(dialog, "No se puede contactar con el iPhone. Acércalo e inténtalo de nuevo.")
    }

    // MARK: Saved places

    func testSavedPlaceStatusDialogResolvesHomeAlias() async {
        let runner = makeRunner(
            graph: FakeWatchGraph(
                queryMatches: ["casa": .fixture(id: "station-home", name: "Plaza España", bikes: 8, slots: 4)]
            )
        )

        let dialog = await runner.savedPlaceStatusDialog(savedPlace: "casa")

        XCTAssertEqual(dialog, "En Plaza España hay 8 bicis y 4 huecos libres.")
    }

    func testSavedPlaceNotSetExplainsHowToSetIt() async {
        let runner = makeRunner(graph: FakeWatchGraph())

        let home = await runner.savedPlaceStatusDialog(savedPlace: "casa")
        let work = await runner.savedPlaceSlotCountDialog(savedPlace: "trabajo")
        let route = await runner.savedPlaceRouteDialog(savedPlace: "trabajo")

        XCTAssertEqual(home, "Todavía no has fijado Casa. Hazlo desde Favoritas.")
        XCTAssertEqual(work, "Todavía no has fijado Trabajo. Hazlo desde Favoritas.")
        XCTAssertEqual(route, "Todavía no has fijado Trabajo. Hazlo desde Favoritas.")
    }

    func testSavedPlaceRouteDialogUsesWorkAliasForHandoff() async {
        let runner = WatchShortcutRunner(
            graph: FakeWatchGraph(
                queryMatches: ["trabajo": .fixture(id: "station-work", name: "Campus Río Ebro")]
            ),
            favoriteIdsProvider: { [] },
            routeRequester: { stationId in
                XCTAssertEqual(stationId, "station-work")
                return true
            }
        )

        let dialog = await runner.savedPlaceRouteDialog(savedPlace: "trabajo")

        XCTAssertEqual(dialog, "Abriendo la ruta a Campus Río Ebro en el iPhone.")
    }

    func testSavedPlaceBikeAndSlotCountDialogs() async {
        let runner = makeRunner(
            graph: FakeWatchGraph(
                queryMatches: [
                    "casa": .fixture(id: "station-home", name: "Plaza España", bikes: 8, slots: 4),
                    "trabajo": .fixture(id: "station-work", name: "Campus Río Ebro", bikes: 5, slots: 9),
                ]
            )
        )

        let bikes = await runner.savedPlaceBikeCountDialog(savedPlace: "casa")
        let slots = await runner.savedPlaceSlotCountDialog(savedPlace: "trabajo")

        XCTAssertEqual(bikes, "En Plaza España hay 8 bicis.")
        XCTAssertEqual(slots, "En Campus Río Ebro hay 9 huecos libres.")
    }

    // MARK: Wording helpers

    func testDistanceIsSpokenAsWordsRoundedToTens() {
        XCTAssertEqual(BiziSpeech.distancePhrase(297), "a 300 metros")
        XCTAssertEqual(BiziSpeech.distancePhrase(1200), "a 1,2 kilómetros")
        XCTAssertEqual(BiziSpeech.distancePhrase(1000), "a 1 kilómetro")
    }

    func testNounsFollowPluralRules() {
        XCTAssertEqual(BiziSpeech.bikesNoun(1), "1 bici")
        XCTAssertEqual(BiziSpeech.bikesNoun(5), "5 bicis")
        XCTAssertEqual(BiziSpeech.slotsNoun(1), "1 hueco")
        XCTAssertEqual(BiziSpeech.slotsNoun(3), "3 huecos")
    }

    // MARK: Helpers

    private func makeRunner(graph: FakeWatchGraph, favoriteIds: Set<String> = []) -> WatchShortcutRunner {
        WatchShortcutRunner(
            graph: graph,
            favoriteIdsProvider: { favoriteIds },
            routeRequester: { _ in true }
        )
    }

    private func statusDialog(
        bikes: Int,
        slots: Int,
        isOffline: Bool = false,
        isStale: Bool = false,
        ageMinutes: Int? = nil
    ) async -> String {
        let graph = FakeWatchGraph(
            matchedStation: .fixture(id: "station-48", name: "Universidad", bikes: bikes, slots: slots),
            isOffline: isOffline,
            isStale: isStale,
            ageMinutes: ageMinutes
        )
        return await makeRunner(graph: graph).stationStatusDialog(stationName: "Universidad")
    }
}

private enum FakeWatchError: Error {
    case failed
}

private struct FakeWatchGraph: WatchGraphClient {
    var nearby: [WatchStationSnapshot] = []
    var favorites: [WatchStationSnapshot] = []
    var matchedStation: WatchStationSnapshot?
    var queryMatches: [String: WatchStationSnapshot] = [:]
    var stationById: [String: WatchStationSnapshot] = [:]
    var isOffline = false
    var isStale = false
    var ageMinutes: Int?
    var reply: BiziAssistantReply?
    var error: Error?

    func nearbyStations(limit: Int) async throws -> [WatchStationSnapshot] {
        Array(nearby.prefix(limit))
    }

    func favoriteStations(favoriteIds: Set<String>) async throws -> [WatchStationSnapshot] {
        favorites.filter { favoriteIds.contains($0.id) }
    }

    func station(matching query: String?) async throws -> WatchStationSnapshot? {
        guard let query else { return matchedStation }
        return queryMatches[query] ?? matchedStation
    }

    func station(stationId: String) async throws -> WatchStationSnapshot? {
        stationById[stationId] ?? matchedStation
    }

    func availability(matching query: String?) async throws -> BiziAvailability? {
        if let error { throw error }
        return try await station(matching: query).map(availability(of:))
    }

    func availability(stationId: String) async throws -> BiziAvailability? {
        if let error { throw error }
        return try await station(stationId: stationId).map(availability(of:))
    }

    func assistantReply(for action: any AssistantAction) async throws -> BiziAssistantReply {
        if let error { throw error }
        guard let reply else { throw FakeWatchError.failed }
        return reply
    }

    func openRoute(to stationId: String) async throws -> WatchStationSnapshot? {
        matchedStation
    }

    private func availability(of station: WatchStationSnapshot) -> BiziAvailability {
        BiziAvailability(
            stationName: station.name,
            bikes: station.bikesAvailable,
            slots: station.slotsFree,
            distanceMeters: station.distanceMeters,
            isOffline: isOffline,
            isStale: isStale,
            ageMinutes: ageMinutes
        )
    }
}

private extension WatchStationSnapshot {
    static func fixture(
        id: String,
        name: String,
        address: String = "Centro",
        bikes: Int = 4,
        slots: Int = 6,
        distance: Int = 120
    ) -> WatchStationSnapshot {
        WatchStationSnapshot(
            id: id,
            name: name,
            address: address,
            bikesAvailable: bikes,
            slotsFree: slots,
            distanceMeters: distance
        )
    }
}

/// Carga el `es.lproj` real para que los tests no dependan del idioma del simulador y a la vez
/// comprueben que cada clave `speech.*` existe.
private enum SpanishStrings {
    static func install(file: String = #filePath) {
        let url = URL(fileURLWithPath: file)
            .deletingLastPathComponent()
            .deletingLastPathComponent()
            .appendingPathComponent("watchApp/es.lproj/Localizable.strings")
        let table = NSDictionary(contentsOf: url) as? [String: String] ?? [:]
        BiziSpeech.lookup = { key in table[key] ?? "MISSING(\(key))" }
    }
}
