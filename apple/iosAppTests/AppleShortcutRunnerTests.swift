@testable import BiciRadar
import Core
import MobileUi
import XCTest

final class AppleShortcutRunnerTests: XCTestCase {
    override func setUp() {
        super.setUp()
        SpanishStrings.install()
    }

    // MARK: Favorites

    func testFavoriteStationsDialogListsThreeFavoritesWithoutOpeningTheApp() async {
        let recorder = LaunchRequestRecorder()
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(
                favorites: [
                    .fixture(id: "station-1", name: "Plaza España"),
                    .fixture(id: "station-2", name: "Plaza Aragón"),
                    .fixture(id: "station-3", name: "Universidad"),
                ]
            ),
            saveLaunchRequest: { request in await recorder.append(request) }
        )

        let dialog = await runner.favoriteStationsDialog()
        let requests = await recorder.requests()

        XCTAssertEqual(dialog, "Tienes 3 favoritas: Plaza España, Plaza Aragón y Universidad.")
        XCTAssertTrue(requests.isEmpty, "A voice-only query must not leave a pending launch request")
    }

    func testFavoriteStationsDialogOnlyListsFirstThreeStations() async {
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(
                favorites: [
                    .fixture(id: "station-1", name: "Plaza España"),
                    .fixture(id: "station-2", name: "Plaza Aragón"),
                    .fixture(id: "station-3", name: "Universidad"),
                    .fixture(id: "station-4", name: "Campus Río Ebro"),
                ]
            ),
            saveLaunchRequest: { _ in }
        )

        let dialog = await runner.favoriteStationsDialog()

        XCTAssertEqual(dialog, "Tienes 4 favoritas, entre ellas Plaza España, Plaza Aragón y Universidad.")
    }

    func testFavoriteStationsDialogHandlesEmptyFavoritesWithNextStep() async {
        let runner = AppleShortcutRunner(graph: FakeAppleGraph(), saveLaunchRequest: { _ in })

        let dialog = await runner.favoriteStationsDialog()

        XCTAssertEqual(dialog, "Aún no tienes favoritas. Guarda una estación en BiciRadar.")
    }

    func testFavoriteStationsDialogReportsErrorWithNextStep() async {
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(error: FakeGraphError.noReply),
            saveLaunchRequest: { _ in }
        )

        let dialog = await runner.favoriteStationsDialog()

        XCTAssertEqual(dialog, "No se pueden ver los datos ahora. Prueba en unos minutos o abre BiciRadar.")
    }

    // MARK: Opening screens

    func testOpenFavoriteStationDialogFallsBackToFavoriteListAndStoresRequest() async {
        let recorder = LaunchRequestRecorder()
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(favorites: [.fixture(id: "station-1", name: "Plaza España")]),
            saveLaunchRequest: { request in await recorder.append(request) }
        )

        let dialog = await runner.openFavoriteStationDialog()
        let requests = await recorder.requests()

        XCTAssertEqual(dialog, "Abriendo tu estación favorita.")
        XCTAssertEqual((requests.last as? navigation.MobileLaunchRequest.ShowStation)?.stationId, "station-1")
    }

    func testOpenNearbyStationsDialogStoresHomeRequest() async {
        let recorder = LaunchRequestRecorder()
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(),
            saveLaunchRequest: { request in await recorder.append(request) }
        )

        let dialog = await runner.openNearbyStationsDialog()
        let requests = await recorder.requests()

        XCTAssertEqual(dialog, "Abriendo las estaciones cercanas.")
        XCTAssertTrue(requests.last is navigation.MobileLaunchRequest.Home)
    }

    func testMonitorFavoriteStationDialogStoresMonitorRequest() async {
        let recorder = LaunchRequestRecorder()
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(favorites: [.fixture(id: "station-2", name: "Universidad")]),
            saveLaunchRequest: { request in await recorder.append(request) }
        )

        let dialog = await runner.monitorFavoriteStationDialog()
        let requests = await recorder.requests()

        XCTAssertEqual(dialog, "Preparando la vigilancia de tu estación favorita.")
        XCTAssertEqual((requests.last as? navigation.MobileLaunchRequest.MonitorStation)?.stationId, "station-2")
    }

    func testChangeCityDialogStoresSelectionAndUpdatesGraph() async {
        let recorder = LaunchRequestRecorder()
        let cityRecorder = CitySelectionRecorder()
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(onSetSelectedCity: { city in await cityRecorder.record(city) }),
            saveLaunchRequest: { request in await recorder.append(request) }
        )

        let dialog = await runner.changeCityDialog(cityId: "madrid")
        let requests = await recorder.requests()
        let selectedCityIds = await cityRecorder.selectedCityIds()

        XCTAssertEqual(dialog, "Cambiando a Madrid.")
        XCTAssertEqual(selectedCityIds, ["madrid"])
        XCTAssertEqual((requests.last as? navigation.MobileLaunchRequest.SelectCity)?.cityId, "madrid")
    }

    // MARK: Station availability wording

    func testStationStatusDialogWithSeveralBikesAndDocks() async {
        let dialog = await statusDialog(bikes: 5, slots: 3)

        XCTAssertEqual(dialog, "En Universidad hay 5 bicis y 3 huecos libres.")
    }

    func testStationStatusDialogWithOneBike() async {
        let dialog = await statusDialog(bikes: 1, slots: 4)

        XCTAssertEqual(dialog, "En Universidad queda 1 bici y hay 4 huecos libres.")
    }

    func testStationStatusDialogWithNoBikes() async {
        let dialog = await statusDialog(bikes: 0, slots: 6)

        XCTAssertEqual(dialog, "En Universidad no queda ninguna bici. Hay 6 huecos libres.")
    }

    func testStationStatusDialogWithOneDockAndNoDocks() async {
        let oneDock = await statusDialog(bikes: 5, slots: 1)
        let noDocks = await statusDialog(bikes: 5, slots: 0)

        XCTAssertEqual(oneDock, "En Universidad hay 5 bicis y 1 hueco libre.")
        XCTAssertEqual(noDocks, "En Universidad hay 5 bicis y no hay huecos libres.")
    }

    func testStationStatusDialogOldDataSaysWhenItWasTrue() async {
        let dialog = await statusDialog(
            bikes: 5,
            slots: 3,
            freshness: .init(isOffline: false, isStale: true, ageMinutes: 12)
        )

        XCTAssertEqual(dialog, "En Universidad había 5 bicis y 3 huecos hace 12 minutos.")
    }

    func testStationStatusDialogOfflineDoesNotPresentDataAsLive() async {
        let dialog = await statusDialog(
            bikes: 5,
            slots: 3,
            freshness: .init(isOffline: true, isStale: false, ageMinutes: 2)
        )

        XCTAssertEqual(dialog, "Sin conexión. La última vez que se actualizó, en Universidad había 5 bicis y 3 huecos.")
    }

    func testStationBikeCountDialogReportsStationByIdIdentifier() async {
        let runner = runnerWithStation(bikes: 7, slots: 5)

        let dialog = await runner.stationBikeCountDialog(stationId: "station-7")

        XCTAssertEqual(dialog, "En Universidad hay 7 bicis.")
    }

    func testStationSlotCountDialogReportsStationByIdIdentifier() async {
        let runner = runnerWithStation(bikes: 7, slots: 1)

        let dialog = await runner.stationSlotCountDialog(stationId: "station-7")

        XCTAssertEqual(dialog, "En Universidad hay 1 hueco libre.")
    }

    func testStationDialogsForUnknownStationSuggestNextStep() async {
        let runner = AppleShortcutRunner(graph: FakeAppleGraph(), saveLaunchRequest: { _ in })

        let dialog = await runner.stationStatusDialog(stationId: "missing")

        XCTAssertEqual(dialog, "No se encuentra esa estación. Prueba con el nombre o el número.")
    }

    func testStationDialogsReportErrorWithNextStep() async {
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(error: FakeGraphError.noReply),
            saveLaunchRequest: { _ in }
        )

        let dialog = await runner.stationBikeCountDialog(stationId: "station-7")

        XCTAssertEqual(dialog, "No se pueden ver los datos ahora. Prueba en unos minutos o abre BiciRadar.")
    }

    // MARK: Nearest

    func testNearestDialogUsesAssistantAnswerWithRoundedDistance() async {
        let reply = BiziAssistantReply(
            answer: .nearest(
                BiziAvailability(stationName: "Plaza España", bikes: 5, slots: 3, distanceMeters: 297),
                requiresBikes: true,
                requiresSlots: false,
                outsideRadius: false,
                radiusMeters: 500
            ),
            highlightedStationId: "station-1"
        )
        let runner = AppleShortcutRunner(graph: FakeAppleGraph(reply: reply), saveLaunchRequest: { _ in })

        let dialog = await runner.nearestStationWithBikesDialog()

        XCTAssertEqual(dialog, "La más cercana con bicis es Plaza España, a 300 metros. Hay 5 bicis y 3 huecos.")
    }

    func testNearestDialogOutsideRadiusExplainsRadiusAndKilometers() async {
        let reply = BiziAssistantReply(
            answer: .nearest(
                BiziAvailability(stationName: "Plaza España", bikes: 5, slots: 3, distanceMeters: 700),
                requiresBikes: true,
                requiresSlots: false,
                outsideRadius: true,
                radiusMeters: 500
            ),
            highlightedStationId: "station-1"
        )
        let runner = AppleShortcutRunner(graph: FakeAppleGraph(reply: reply), saveLaunchRequest: { _ in })

        let dialog = await runner.nearestStationWithBikesDialog()

        XCTAssertEqual(
            dialog,
            "No hay estaciones con bicis en tu radio de 500 metros. La más cercana es Plaza España, a 700 metros, con 5 bicis."
        )
    }

    func testNearestDialogWithoutLocationAsksForLocation() async {
        let reply = BiziAssistantReply(answer: .noLocation, highlightedStationId: nil)
        let runner = AppleShortcutRunner(graph: FakeAppleGraph(reply: reply), saveLaunchRequest: { _ in })

        let dialog = await runner.nearestStationDialog()

        XCTAssertEqual(dialog, "Falta tu ubicación. Actívala en Ajustes para buscar estaciones cercanas.")
    }

    func testNearestDialogOfflineAddsConnectionNote() async {
        var availability = BiziAvailability(stationName: "Plaza España", bikes: 5, slots: 3, distanceMeters: 120)
        availability.isOffline = true
        let reply = BiziAssistantReply(
            answer: .nearest(availability, requiresBikes: false, requiresSlots: false, outsideRadius: false, radiusMeters: 500),
            highlightedStationId: "station-1"
        )
        let runner = AppleShortcutRunner(graph: FakeAppleGraph(reply: reply), saveLaunchRequest: { _ in })

        let dialog = await runner.nearestStationDialog()

        XCTAssertEqual(
            dialog,
            "La más cercana es Plaza España, a 120 metros. Hay 5 bicis y 3 huecos. Sin conexión: son datos de la última actualización."
        )
    }

    func testNearestDialogReportsErrorWithNextStep() async {
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(error: FakeGraphError.noReply),
            saveLaunchRequest: { _ in }
        )

        let dialog = await runner.nearestStationDialog()

        XCTAssertEqual(dialog, "No se pueden ver los datos ahora. Prueba en unos minutos o abre BiciRadar.")
    }

    // MARK: Routes

    func testRouteDialogStoresRouteLaunchRequest() async {
        let recorder = LaunchRequestRecorder()
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(matchedStation: .fixture(id: "station-48", name: "Universidad")),
            saveLaunchRequest: { request in await recorder.append(request) }
        )

        let dialog = await runner.routeToStationDialog(stationName: "Universidad")
        let requests = await recorder.requests()

        XCTAssertEqual(dialog, "Abriendo la ruta a Universidad.")
        XCTAssertEqual((requests.last as? navigation.MobileLaunchRequest.RouteToStation)?.stationId, "station-48")
    }

    func testRouteDialogByIdentifierStoresRouteLaunchRequest() async {
        let recorder = LaunchRequestRecorder()
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(stationById: ["station-48": .fixture(id: "station-48", name: "Universidad")]),
            saveLaunchRequest: { request in await recorder.append(request) }
        )

        let dialog = await runner.routeToStationDialog(stationId: "station-48")
        let requests = await recorder.requests()

        XCTAssertEqual(dialog, "Abriendo la ruta a Universidad.")
        XCTAssertEqual((requests.last as? navigation.MobileLaunchRequest.RouteToStation)?.stationId, "station-48")
    }

    // MARK: Saved places

    func testSavedPlaceStatusDialogResolvesHomeAlias() async {
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(
                queryMatches: ["casa": .fixture(id: "station-home", name: "Plaza España", bikes: 8, slots: 4)]
            ),
            saveLaunchRequest: { _ in }
        )

        let dialog = await runner.savedPlaceStatusDialog(savedPlace: "casa")

        XCTAssertEqual(dialog, "En Plaza España hay 8 bicis y 4 huecos libres.")
    }

    func testSavedPlaceDialogsExplainWhenHomeOrWorkIsNotSet() async {
        let runner = AppleShortcutRunner(graph: FakeAppleGraph(), saveLaunchRequest: { _ in })

        let home = await runner.savedPlaceStatusDialog(savedPlace: "casa")
        let work = await runner.savedPlaceBikeCountDialog(savedPlace: "trabajo")
        let route = await runner.savedPlaceRouteDialog(savedPlace: "casa")

        XCTAssertEqual(home, "Todavía no has fijado Casa. Hazlo desde Favoritas.")
        XCTAssertEqual(work, "Todavía no has fijado Trabajo. Hazlo desde Favoritas.")
        XCTAssertEqual(route, "Todavía no has fijado Casa. Hazlo desde Favoritas.")
    }

    func testSavedPlaceRouteDialogStoresWorkRouteLaunchRequest() async {
        let recorder = LaunchRequestRecorder()
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(queryMatches: ["trabajo": .fixture(id: "station-work", name: "Campus Río Ebro")]),
            saveLaunchRequest: { request in await recorder.append(request) }
        )

        let dialog = await runner.savedPlaceRouteDialog(savedPlace: "trabajo")
        let requests = await recorder.requests()

        XCTAssertEqual(dialog, "Abriendo la ruta a Campus Río Ebro.")
        XCTAssertEqual((requests.last as? navigation.MobileLaunchRequest.RouteToStation)?.stationId, "station-work")
    }

    func testSavedPlaceBikeAndSlotCountDialogs() async {
        let runner = AppleShortcutRunner(
            graph: FakeAppleGraph(
                queryMatches: [
                    "casa": .fixture(id: "station-home", name: "Plaza España", bikes: 8, slots: 4),
                    "trabajo": .fixture(id: "station-work", name: "Campus Río Ebro", bikes: 5, slots: 9),
                ]
            ),
            saveLaunchRequest: { _ in }
        )

        let bikes = await runner.savedPlaceBikeCountDialog(savedPlace: "casa")
        let slots = await runner.savedPlaceSlotCountDialog(savedPlace: "trabajo")

        XCTAssertEqual(bikes, "En Plaza España hay 8 bicis.")
        XCTAssertEqual(slots, "En Campus Río Ebro hay 9 huecos libres.")
    }

    // MARK: Wording helpers

    func testDistanceIsSpokenAsWordsRoundedToTens() {
        XCTAssertEqual(BiziSpeech.distancePhrase(297), "a 300 metros")
        XCTAssertEqual(BiziSpeech.distancePhrase(3), "a 10 metros")
        XCTAssertEqual(BiziSpeech.distancePhrase(1200), "a 1,2 kilómetros")
        XCTAssertEqual(BiziSpeech.distancePhrase(1000), "a 1 kilómetro")
        XCTAssertEqual(BiziSpeech.distancePhrase(996), "a 1 kilómetro")
        XCTAssertEqual(BiziSpeech.distancePhrase(2040), "a 2 kilómetros")
    }

    func testAgeIsSpokenInMinutesOrHours() {
        XCTAssertEqual(BiziSpeech.agoPhrase(minutes: 1), "hace 1 minuto")
        XCTAssertEqual(BiziSpeech.agoPhrase(minutes: 12), "hace 12 minutos")
        XCTAssertEqual(BiziSpeech.agoPhrase(minutes: 60), "hace 1 hora")
        XCTAssertEqual(BiziSpeech.agoPhrase(minutes: 190), "hace 3 horas")
    }

    func testSpokenRepliesAvoidForbiddenPhrasing() {
        let answers: [BiziAnswer] = [
            .noFavorites, .noLocation, .stationNotFound, .dataUnavailable,
            .noNearest(requiresBikes: true, requiresSlots: false),
            .routeOpening(stationName: "Universidad"),
        ]
        for answer in answers {
            let text = BiziSpeech.spoken(answer)
            XCTAssertFalse(text.contains("No he "), text)
            XCTAssertFalse(text.contains("He pedido"), text)
            XCTAssertFalse(text.contains("Bizi"), text)
            XCTAssertFalse(text.contains("MISSING"), text)
        }
    }

    // MARK: Helpers

    private func statusDialog(
        bikes: Int,
        slots: Int,
        freshness: FakeAppleGraph.Freshness = .init()
    ) async -> String {
        let runner = runnerWithStation(bikes: bikes, slots: slots, freshness: freshness)
        return await runner.stationStatusDialog(stationId: "station-7")
    }

    private func runnerWithStation(
        bikes: Int,
        slots: Int,
        freshness: FakeAppleGraph.Freshness = .init()
    ) -> AppleShortcutRunner {
        AppleShortcutRunner(
            graph: FakeAppleGraph(
                stationById: ["station-7": .fixture(id: "station-7", name: "Universidad", bikes: bikes, slots: slots)],
                freshness: freshness
            ),
            saveLaunchRequest: { _ in }
        )
    }
}

private actor LaunchRequestRecorder {
    private var storedRequests: [navigation.MobileLaunchRequest] = []

    func append(_ request: navigation.MobileLaunchRequest) {
        storedRequests.append(request)
    }

    func requests() -> [navigation.MobileLaunchRequest] {
        storedRequests
    }
}

private actor CitySelectionRecorder {
    private var selectedIds: [String] = []

    func record(_ city: City) {
        selectedIds.append(city.id)
    }

    func selectedCityIds() -> [String] {
        selectedIds
    }
}

private struct FakeAppleGraph: AppleGraphClient {
    var favorites: [BiziStationSnapshot] = []
    var matchedStation: BiziStationSnapshot?
    var queryMatches: [String: BiziStationSnapshot] = [:]
    var stationById: [String: BiziStationSnapshot] = [:]
    var currentCity: City = City.Companion.shared.defaultCity()
    var onSetSelectedCity: ((City) async -> Void)?
    var freshness = Freshness()
    var reply: BiziAssistantReply?
    var error: Error?

    struct Freshness {
        var isOffline = false
        var isStale = false
        var ageMinutes: Int?
    }

    func favoriteStations() async throws -> [BiziStationSnapshot] {
        if let error { throw error }
        return favorites
    }

    func station(matching query: String?) async throws -> BiziStationSnapshot? {
        guard let query else { return matchedStation }
        return queryMatches[query] ?? matchedStation
    }

    func station(stationId: String) async throws -> BiziStationSnapshot? {
        stationById[stationId]
    }

    func availability(matching query: String?) async throws -> BiziAvailability? {
        if let error { throw error }
        return try await station(matching: query).map(availability(of:))
    }

    func availability(stationId: String) async throws -> BiziAvailability? {
        if let error { throw error }
        return stationById[stationId].map(availability(of:))
    }

    func currentSelectedCity() async throws -> City {
        currentCity
    }

    func setSelectedCity(_ city: City) async throws {
        await onSetSelectedCity?(city)
    }

    func assistantReply(for action: any AssistantAction) async throws -> BiziAssistantReply {
        if let error { throw error }
        guard let reply else { throw FakeGraphError.noReply }
        return reply
    }

    private func availability(of station: BiziStationSnapshot) -> BiziAvailability {
        BiziAvailability(
            stationName: station.name,
            bikes: station.bikesAvailable,
            slots: station.slotsFree,
            distanceMeters: station.distanceMeters,
            isOffline: freshness.isOffline,
            isStale: freshness.isStale,
            ageMinutes: freshness.ageMinutes
        )
    }
}

private enum FakeGraphError: Error {
    case noReply
}

private extension BiziStationSnapshot {
    static func fixture(
        id: String,
        name: String,
        address: String = "Centro",
        bikes: Int = 4,
        slots: Int = 6,
        distance: Int = 120
    ) -> BiziStationSnapshot {
        BiziStationSnapshot(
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
            .appendingPathComponent("iosApp/es.lproj/Localizable.strings")
        let table = NSDictionary(contentsOf: url) as? [String: String] ?? [:]
        BiziSpeech.lookup = { key in table[key] ?? "MISSING(\(key))" }
    }
}
