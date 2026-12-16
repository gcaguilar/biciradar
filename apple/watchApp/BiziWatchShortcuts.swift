import AppIntents
import Core

enum WatchSavedPlaceShortcut: String, AppEnum {
    case home
    case work

    static var typeDisplayRepresentation = TypeDisplayRepresentation(name: "Estación guardada")
    static var caseDisplayRepresentations: [WatchSavedPlaceShortcut: DisplayRepresentation] = [
        .home: DisplayRepresentation(title: "Casa"),
        .work: DisplayRepresentation(title: "Trabajo")
    ]

    var spokenQuery: String {
        switch self {
        case .home: return "casa"
        case .work: return "trabajo"
        }
    }
}

struct WatchNearestStationIntent: AppIntent {
    static var title: LocalizedStringResource = "Estación cercana en reloj"
    static var openAppWhenRun: Bool = false

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().nearestStationDialog()
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchNearestStationWithBikesIntent: AppIntent {
    static var title: LocalizedStringResource = "Estación cercana con bicis en reloj"
    static var openAppWhenRun: Bool = false

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().nearestStationWithBikesDialog()
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchNearestStationWithSlotsIntent: AppIntent {
    static var title: LocalizedStringResource = "Estación cercana con huecos en reloj"
    static var openAppWhenRun: Bool = false

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().nearestStationWithSlotsDialog()
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchFavoriteStationsIntent: AppIntent {
    static var title: LocalizedStringResource = "Favoritas en reloj"
    static var openAppWhenRun: Bool = false

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().favoriteStationsDialog()
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchStationStatusIntent: AppIntent {
    static var title: LocalizedStringResource = "Estado de estación en reloj"
    static var openAppWhenRun: Bool = false

    @Parameter(
        title: "Estación",
        requestValueDialog: IntentDialog("¿Qué estación quieres consultar?")
    )
    var station: WatchStationShortcutEntity

    static var parameterSummary: some ParameterSummary {
        Summary("Cómo está \(\.$station)")
    }

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().stationStatusDialog(stationId: station.id)
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchRouteToStationIntent: AppIntent {
    static var title: LocalizedStringResource = "Ruta desde reloj"
    static var openAppWhenRun: Bool = false

    @Parameter(
        title: "Estación",
        requestValueDialog: IntentDialog("¿A qué estación quieres ir?")
    )
    var station: WatchStationShortcutEntity

    static var parameterSummary: some ParameterSummary {
        Summary("Llévame a \(\.$station)")
    }

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().routeToStationDialog(stationId: station.id)
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchSavedPlaceStatusIntent: AppIntent {
    static var title: LocalizedStringResource = "Estado de casa o trabajo en reloj"
    static var openAppWhenRun: Bool = false

    @Parameter(
        title: "Estación guardada",
        requestValueDialog: IntentDialog("¿Quieres consultar casa o trabajo?")
    )
    var savedPlace: WatchSavedPlaceShortcut

    static var parameterSummary: some ParameterSummary {
        Summary("Cómo está \(\.$savedPlace)")
    }

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().savedPlaceStatusDialog(savedPlace: savedPlace.spokenQuery)
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchSavedPlaceBikeCountIntent: AppIntent {
    static var title: LocalizedStringResource = "Bicis en casa o trabajo en reloj"
    static var openAppWhenRun: Bool = false

    @Parameter(
        title: "Estación guardada",
        requestValueDialog: IntentDialog("¿Quieres consultar casa o trabajo?")
    )
    var savedPlace: WatchSavedPlaceShortcut

    static var parameterSummary: some ParameterSummary {
        Summary("Cuántas bicis hay en \(\.$savedPlace)")
    }

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().savedPlaceBikeCountDialog(savedPlace: savedPlace.spokenQuery)
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchSavedPlaceSlotCountIntent: AppIntent {
    static var title: LocalizedStringResource = "Huecos en casa o trabajo en reloj"
    static var openAppWhenRun: Bool = false

    @Parameter(
        title: "Estación guardada",
        requestValueDialog: IntentDialog("¿Quieres consultar casa o trabajo?")
    )
    var savedPlace: WatchSavedPlaceShortcut

    static var parameterSummary: some ParameterSummary {
        Summary("Cuántos huecos hay en \(\.$savedPlace)")
    }

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().savedPlaceSlotCountDialog(savedPlace: savedPlace.spokenQuery)
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchSavedPlaceRouteIntent: AppIntent {
    static var title: LocalizedStringResource = "Ruta a casa o trabajo en reloj"
    static var openAppWhenRun: Bool = false

    @Parameter(
        title: "Estación guardada",
        requestValueDialog: IntentDialog("¿Quieres ir a casa o a trabajo?")
    )
    var savedPlace: WatchSavedPlaceShortcut

    static var parameterSummary: some ParameterSummary {
        Summary("Llévame a \(\.$savedPlace)")
    }

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().savedPlaceRouteDialog(savedPlace: savedPlace.spokenQuery)
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchStationBikeCountIntent: AppIntent {
    static var title: LocalizedStringResource = "Bicis en estación en reloj"
    static var openAppWhenRun: Bool = false

    @Parameter(
        title: "Estación",
        requestValueDialog: IntentDialog("¿De qué estación quieres saber las bicis?")
    )
    var station: WatchStationShortcutEntity

    static var parameterSummary: some ParameterSummary {
        Summary("Cuántas bicis hay en \(\.$station)")
    }

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().stationBikeCountDialog(stationId: station.id)
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchStationSlotCountIntent: AppIntent {
    static var title: LocalizedStringResource = "Huecos en estación en reloj"
    static var openAppWhenRun: Bool = false

    @Parameter(
        title: "Estación",
        requestValueDialog: IntentDialog("¿De qué estación quieres saber los huecos?")
    )
    var station: WatchStationShortcutEntity

    static var parameterSummary: some ParameterSummary {
        Summary("Cuántos huecos hay en \(\.$station)")
    }

    func perform() async throws -> some IntentResult {
        let dialog = await WatchShortcutRunner().stationSlotCountDialog(stationId: station.id)
        return .result(dialog: IntentDialog(stringLiteral: dialog))
    }
}

struct WatchBiziAppShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        // Max 10 App Shortcuts per app. WatchStationBikeCountIntent / WatchStationSlotCountIntent
        // keep working as Shortcuts actions but lose their Siri phrases (the station status
        // answer already says bikes and docks) to make room for the Casa/Trabajo count intents.
        AppShortcut(
            intent: WatchNearestStationIntent(),
            phrases: [
                "Estación más cercana en \(.applicationName)",
                "Qué estación hay cerca con \(.applicationName)",
                "En \(.applicationName) qué estación tengo cerca"
            ],
            shortTitle: "Cercana",
            systemImageName: "location.circle"
        )
        AppShortcut(
            intent: WatchNearestStationWithBikesIntent(),
            phrases: [
                "Hay bicis cerca en \(.applicationName)",
                "Dónde cojo una bici con \(.applicationName)",
                "Con \(.applicationName) dónde hay bicis"
            ],
            shortTitle: "Con bicis",
            systemImageName: "bicycle.circle"
        )
        AppShortcut(
            intent: WatchNearestStationWithSlotsIntent(),
            phrases: [
                "Dónde dejo la bici con \(.applicationName)",
                "Hay huecos cerca en \(.applicationName)",
                "Con \(.applicationName) dónde aparco la bici"
            ],
            shortTitle: "Con huecos",
            systemImageName: "parkingsign.circle"
        )
        AppShortcut(
            intent: WatchFavoriteStationsIntent(),
            phrases: [
                "Mis favoritas en \(.applicationName)",
                "Qué favoritas tengo con \(.applicationName)",
                "Con \(.applicationName) dime mis favoritas"
            ],
            shortTitle: "Favoritas",
            systemImageName: "heart.circle"
        )
        AppShortcut(
            intent: WatchStationStatusIntent(),
            phrases: [
                "Cómo está \(\.$station) en \(.applicationName)",
                "Estado de \(\.$station) con \(.applicationName)",
                "En \(.applicationName) cómo está \(\.$station)"
            ],
            shortTitle: "Estado",
            systemImageName: "info.circle"
        )
        AppShortcut(
            intent: WatchRouteToStationIntent(),
            phrases: [
                "Ruta a \(\.$station) con \(.applicationName)",
                "Llévame a \(\.$station) con \(.applicationName)",
                "Cómo llego a \(\.$station) en \(.applicationName)"
            ],
            shortTitle: "Ruta",
            systemImageName: "map.circle"
        )
        AppShortcut(
            intent: WatchSavedPlaceStatusIntent(),
            phrases: [
                "Cómo está \(\.$savedPlace) en \(.applicationName)",
                "Qué tal \(\.$savedPlace) con \(.applicationName)",
                "Estado de \(\.$savedPlace) en \(.applicationName)"
            ],
            shortTitle: "Casa/Trabajo",
            systemImageName: "house.circle"
        )
        AppShortcut(
            intent: WatchSavedPlaceBikeCountIntent(),
            phrases: [
                "Cuántas bicis hay en \(\.$savedPlace) con \(.applicationName)",
                "Hay bicis en \(\.$savedPlace) con \(.applicationName)",
                "Bicis en \(\.$savedPlace) en \(.applicationName)"
            ],
            shortTitle: "Bicis casa",
            systemImageName: "bicycle.circle"
        )
        AppShortcut(
            intent: WatchSavedPlaceSlotCountIntent(),
            phrases: [
                "Cuántos huecos hay en \(\.$savedPlace) con \(.applicationName)",
                "Hay huecos en \(\.$savedPlace) con \(.applicationName)",
                "Huecos en \(\.$savedPlace) en \(.applicationName)"
            ],
            shortTitle: "Huecos casa",
            systemImageName: "parkingsign.circle"
        )
        AppShortcut(
            intent: WatchSavedPlaceRouteIntent(),
            phrases: [
                "Ruta a \(\.$savedPlace) con \(.applicationName)",
                "Llévame a \(\.$savedPlace) con \(.applicationName)",
                "Cómo llego a \(\.$savedPlace) en \(.applicationName)"
            ],
            shortTitle: "Ruta casa",
            systemImageName: "house.circle"
        )
    }
}
