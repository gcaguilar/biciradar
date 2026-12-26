import Core
import MobileUi
import Foundation
import WidgetKit

struct BiziStationSnapshot: Identifiable, Hashable {
    let id: String
    let name: String
    let address: String
    let bikesAvailable: Int
    let slotsFree: Int
    let distanceMeters: Int
}

// MARK: - BiziSharedGraph

/// Grafo de dependencias KMP **único** para toda la app iOS: lo usan tanto la UI de
/// Compose (`NativeShellModel` → `MainViewControllerWrapper`) como `BiziAppleGraph`
/// (widgets, atajos, sincronización con el reloj y refresco en segundo plano).
///
/// Antes, `BiziAppleGraph` creaba su propio grafo vía `MobileGraphFactory.shared.create(...)`
/// mientras que la UI de Compose creaba OTRO (al pasar `graph: nil` a `MainViewControllerWrapper`,
/// que internamente hace `MobileGraph.Companion.create(...)`). Eso daba lugar a DOS instancias
/// independientes de `FavoritesRepository`/`StationsRepository` (cada una con su propio estado
/// en memoria y su propio listener reactivo sobre la base de datos): marcar un favorito desde la
/// pestaña Cerca (grafo de Compose) no se reflejaba en la pestaña Favoritos si por lo que fuera
/// acababa leyendo del otro grafo, y sobre todo cualquier sincronización disparada por
/// `BiziAppleGraph` (watch connectivity, refresco de widgets en `scenePhase == .active`) operaba
/// sobre una copia en memoria obsoleta, pudiendo persistir snapshots desactualizados. Al reiniciar
/// la app ambos grafos se recreaban leyendo el mismo fichero/BD desde cero, por lo que el dato
/// "se corregía solo" — el síntoma exacto que dio pie a esta unificación.
///
/// Ahora sólo existe UNA instancia de `IOSPlatformBindings` y UNA de `SharedGraph` en todo el
/// proceso, creadas de forma perezosa (lazy `static let`, con las garantías de inicialización
/// única y segura de Swift) la primera vez que cualquiera de los dos consumidores las toca.
enum BiziSharedGraph {
    static let platformBindings: platform.IOSPlatformBindings = {
        let configuration = AppleAppConfiguration.make()
        let bindings = platform.IOSPlatformBindings(
            appConfiguration: configuration,
            remoteConfigBridge: FirebaseBootstrap.remoteConfigBridge,
            crashlyticsBridge: FirebaseBootstrap.crashlyticsBridge
        )
        if configuration.auth0Configured {
            bindings.authProviderOverride = platform.Auth0AuthProvider(
                gateway: Auth0Service(configuration: configuration)
            )
        } else {
            #if DEBUG
            if configuration.backendConfigured {
                // Local smoke testing against a backend with AUTH_DISABLED=true.
                bindings.authProviderOverride = auth.DevAuthProvider.shared
            }
            #endif
        }
        bindings.deviceTokenProviderOverride = ApplePushTokenProvider()
        return bindings
    }()

    static let graph: any SharedGraph = {
        let graph = MobileUi.di.MobileGraphFactory.shared.create(platformBindings: platformBindings)
        platformBindings.onGraphCreated(graph: graph)
        return graph
    }()
}

// MARK: - BiziAppleGraph

/// Actor que expone el grafo de dependencias KMP compartido ([BiziSharedGraph]) a través
/// de una API async/await cómoda para SwiftUI, widgets, atajos y watch connectivity.
///
/// **Antes** este actor accedía al grafo KMP mediante reflexión dinámica
/// (`NSClassFromString`, `NSSelectorFromString`, `unsafeBitCast`), lo que
/// convertía cambios de API en fallos en runtime y dejaba la integración sin
/// contrato compilable.
///
/// **Ahora** todas las operaciones se delegan a `BiziAppleFacade` — una facade KMP con
/// tipos estáticos — sobre el grafo único de [BiziSharedGraph]. Cualquier cambio de API
/// rompe la compilación de Xcode, no el runtime.
actor BiziAppleGraph {
    static let shared = BiziAppleGraph()

    /// Facade tipada. Se construye la primera vez que se llama a `ensureFacade()`.
    private var _facade: BiziAppleFacade?
    private var facadeBootstrapTask: Task<Void, Error>?
    private var facadeBootstrapGeneration = 0

    // MARK: - Public API

    func refreshData(forceRefresh: Bool = false) async throws {
        let facade = try await ensureFacade()
        _ = try await facade.refreshData(forceRefresh: forceRefresh)
    }

    func currentSelectedCity() async throws -> City {
        let facade = try await ensureFacade()
        return facade.currentSelectedCity()
    }

    func setSelectedCity(_ city: City) async throws {
        let facade = try await ensureFacade()
        try await facade.setSelectedCity(city: city)
    }

    func nearestStation() async throws -> BiziStationSnapshot? {
        try await refreshIfNeeded()
        let station = try await ensureFacade().nearestStation()
        return station.map(snapshot(from:))
    }

    func nearestStationWithBikes() async throws -> BiziStationSnapshot? {
        try await refreshIfNeeded()
        let station = try await ensureFacade().nearestStationWithBikes()
        return station.map(snapshot(from:))
    }

    func nearestStationWithSlots() async throws -> BiziStationSnapshot? {
        try await refreshIfNeeded()
        let station = try await ensureFacade().nearestStationWithSlots()
        return station.map(snapshot(from:))
    }

    func favoriteStations() async throws -> [BiziStationSnapshot] {
        try await refreshIfNeeded()
        let stations = try await ensureFacade().favoriteStations()
        return stations.map(snapshot(from:))
    }

    func syncFavoritesFromPeer() async throws {
        let facade = try await ensureFacade()
        try await facade.syncFavoritesFromPeer()
    }

    func suggestedStations(limit: Int = 8) async throws -> [BiziStationSnapshot] {
        try await refreshIfNeeded()
        let stations = try await ensureFacade().suggestedStations(limit: Int32(limit))
        return stations.map(snapshot(from:))
    }

    func nearbyStations(limit: Int = 5) async throws -> [BiziStationSnapshot] {
        try await refreshIfNeeded()
        let stations = try await ensureFacade().nearbyStations(limit: Int32(limit))
        return stations.map(snapshot(from:))
    }

    func stationSuggestions(matching query: String, limit: Int = 8) async throws -> [BiziStationSnapshot] {
        try await refreshIfNeeded()
        let stations = try await ensureFacade().stationSuggestions(query: query, limit: Int32(limit))
        return stations.map(snapshot(from:))
    }

    func station(matching query: String?) async throws -> BiziStationSnapshot? {
        try await refreshIfNeeded()
        let station = try await ensureFacade().stationMatchingQuery(query: query)
        return station.map(snapshot(from:))
    }

    func station(stationId: String) async throws -> BiziStationSnapshot? {
        try await refreshIfNeeded()
        let facade = try await ensureFacade()
        let station = facade.stationById(stationId: stationId)
        return station.map(snapshot(from:))
    }

    func assistantReply(for action: any AssistantAction) async throws -> BiziAssistantReply {
        let refreshed = try await refreshIfNeeded()
        let resolution = try await ensureFacade().assistantResponse(action: action)
        var reply = BiziAssistantReply(core: resolution)
        reply.answer = reply.answer.markingOffline(!refreshed)
        return reply
    }

    func availability(matching query: String?) async throws -> BiziAvailability? {
        let refreshed = try await refreshIfNeeded()
        let facade = try await ensureFacade()
        guard let station = try await facade.stationMatchingQuery(query: query) else { return nil }
        return BiziAvailability(core: facade.availabilityOf(station: station)).markingOffline(!refreshed)
    }

    func availability(stationId: String) async throws -> BiziAvailability? {
        let refreshed = try await refreshIfNeeded()
        let facade = try await ensureFacade()
        guard let station = facade.stationById(stationId: stationId) else { return nil }
        return BiziAvailability(core: facade.availabilityOf(station: station)).markingOffline(!refreshed)
    }

    func routeToStation(named query: String?) async throws -> BiziStationSnapshot? {
        let facade = try await ensureFacade()
        let station = try await facade.routeToStation(query: query)
        return station.map(snapshot(from:))
    }

    /// Handles a backend push: publishes it (trip auto-cancel), refreshes the
    /// station cache and widgets, and deep-links to the station on tap.
    func handlePushData(data: [String: String]) async {
        guard let facade = try? await ensureFacade() else { return }
        try? await facade.onPushData(data: data)

        await MainActor.run {
            WidgetTimelineReloadScheduler.shared.scheduleReloads()
            SurfaceMonitoringActivityController.shared.syncNow()
            if let stationId = data["stationId"], !stationId.isEmpty {
                AppleLaunchRequestStore.shared.save(navigation.MobileLaunchRequest.ShowStation(stationId: stationId))
                NotificationCenter.default.post(name: .biziHomeScreenQuickActionRequested, object: nil)
            }
        }
    }

    /// Sends the Live Activity's APNs token to the backend so the open
    /// monitoring window can emit its terminal update without app polling.
    /// Returns the Kotlin result code: `0` registered, `1` retryable failure,
    /// `2` permanent failure.
    func registerLiveActivityPushToken(windowId: String, token: String) async -> Int32 {
        guard !windowId.isEmpty, !token.isEmpty else { return 2 }
        do {
            let facade = try await ensureFacade()
            return try await facade.registerLiveActivityPushToken(windowId: windowId, token: token)
        } catch {
            return 1
        }
    }

    /// Bootstraps the shared graph before pushing the device/subscription state,
    /// so early lifecycle syncs never send an empty subscriptions payload from
    /// repositories that have not restored favorites, alerts, or the city yet.
    func syncDeviceRegistration() async {
        do {
            _ = try await ensureFacade()
        } catch {
            return
        }
        try? await BiziSharedGraph.graph.subscriptionSyncService.syncNow()
    }

    @discardableResult
    func refreshWidgetData(reloadTimelines: Bool = true) async throws -> Bool {
        let success = try await BiziSharedGraph.graph.refreshWidgetDataUseCase.execute()
        guard success else { return false }
        if reloadTimelines {
            await MainActor.run {
                WidgetCenter.shared.reloadAllTimelines()
            }
        }
        return true
    }

    // MARK: - Private helpers

    private func bootstrapFacade(generation: Int) async throws {
        do {
            let newFacade = BiziAppleFacade.Companion.shared.create(graph: BiziSharedGraph.graph)
            try await newFacade.bootstrap()
            if facadeBootstrapGeneration == generation {
                _facade = newFacade
                facadeBootstrapTask = nil
            }
        } catch {
            if facadeBootstrapGeneration == generation {
                facadeBootstrapTask = nil
            }
            throw error
        }
    }

    private func ensureFacade() async throws -> BiziAppleFacade {
        try Task.checkCancellation()
        if let existing = _facade { return existing }

        let task: Task<Void, Error>
        if let existingTask = facadeBootstrapTask {
            task = existingTask
        } else {
            facadeBootstrapGeneration &+= 1
            let generation = facadeBootstrapGeneration
            let newTask = Task<Void, Error> { [self] in
                try await self.bootstrapFacade(generation: generation)
            }
            facadeBootstrapTask = newTask
            task = newTask
        }

        do {
            try await task.value
            try Task.checkCancellation()
            guard let facade = _facade else {
                throw AppleGraphError.missingGraphBinding("facade")
            }
            return facade
        } catch {
            if Task.isCancelled {
                throw CancellationError()
            }
            throw error
        }
    }

    /// Refresca datos de estaciones sin regenerar el snapshot de superficie. Devuelve si el
    /// refresco tuvo éxito para que cada llamada marque sus respuestas como offline localmente,
    /// sin compartir estado mutable entre llamadas solapadas.
    @discardableResult
    private func refreshIfNeeded(forceRefresh: Bool = false) async throws -> Bool {
        let facade = try await ensureFacade()
        do {
            try await facade.refreshStations(forceRefresh: forceRefresh)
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

    private func snapshot(from station: Station) -> BiziStationSnapshot {
        BiziStationSnapshot(
            id: station.id,
            name: station.name,
            address: station.address,
            bikesAvailable: Int(station.bikesAvailable),
            slotsFree: Int(station.slotsFree),
            distanceMeters: Int(station.distanceMeters)
        )
    }
}

// MARK: - Cancellation detection

private func isCancellationFailure(_ error: Error) -> Bool {
    if error is CancellationError { return true }
    let nsError = error as NSError
    if nsError.domain == NSURLErrorDomain && nsError.code == NSURLErrorCancelled {
        return true
    }
    if nsError.domain.localizedCaseInsensitiveContains("cancellation") {
        return true
    }
    if nsError.localizedDescription.localizedCaseInsensitiveContains("cancellation") {
        return true
    }
    if String(reflecting: type(of: error)).localizedCaseInsensitiveContains("cancellation") {
        return true
    }
    if String(reflecting: error).localizedCaseInsensitiveContains("cancellation") {
        return true
    }
    if let kotlinException = nsError.userInfo["KotlinException"] {
        if String(reflecting: type(of: kotlinException))
            .localizedCaseInsensitiveContains("cancellation") {
            return true
        }
        if String(reflecting: kotlinException).localizedCaseInsensitiveContains("cancellation") {
            return true
        }
    }
    if String(describing: nsError.userInfo).localizedCaseInsensitiveContains("cancellation") {
        return true
    }
    if let underlying = nsError.userInfo[NSUnderlyingErrorKey] as? Error,
       isCancellationFailure(underlying) {
        return true
    }
    return false
}

// MARK: - Errors

enum AppleGraphError: LocalizedError {
    case emptyAssistantResponse
    case missingGraphBinding(String)

    var errorDescription: String? {
        switch self {
        case .emptyAssistantResponse:
            return "No se recibió respuesta del asistente."
        case let .missingGraphBinding(selector):
            return "No se pudo invocar el selector \(selector) del grafo iOS."
        }
    }
}
