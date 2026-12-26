import AppIntents
import Core
import MobileUi
import Foundation
import OSLog
import SwiftUI
import UIKit
import WidgetKit

@main
struct BiciRadarApp: App {
    @Environment(\.scenePhase) private var scenePhase

    /// Receives Home Screen quick-action taps and forwards them as launch requests.
    @UIApplicationDelegateAdaptor(BiziAppDelegate.self) private var appDelegate

    /// The one live Compose instance, owned by `BiziComposeShell` and mounted by
    /// `NativeNavContentView`. Deep links, pending launch requests and the final
    /// background check all go through this same wrapper — there is no second,
    /// unmounted copy.
    @MainActor
    private var composeWrapper: BiziMainViewControllerWrapper { BiziComposeShell.model.wrapper }

    init() {
        FavoritesSyncBridge.shared.activate()
        FavoritesSyncBridge.shared.syncWatchContextFromAppGroup()
        FirebaseBootstrap.configureIfAvailable()
        GoogleMapsBootstrap.configureIfAvailable()
        BiziBackgroundTaskHandler.registerTasks()
        Task { @MainActor in
            SurfaceMonitoringActivityController.shared.resumeActiveActivityObservers()
        }
        Task {
            BiziAppShortcuts.updateAppShortcutParameters()
        }
    }

    var body: some Scene {
        WindowGroup {
            NativeNavContentView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color(uiColor: .systemBackground))
                // Deliberately NOT ignoring the safe area here: the native tab bar inside
                // NativeNavContentView needs it to sit in the right place. The Compose
                // layer ignores it on its own (see ComposeShellView) so BiziMobileApp keeps
                // applying its own window insets, exactly as it did before the shell.
                .onAppear(perform: applyPendingLaunchRequest)
                .onAppear {
                    SurfaceMonitoringActivityController.shared.startRefreshing()
                    FavoritesSyncBridge.shared.syncWatchContextFromAppGroup()
                    // Long-press menu is derived from the shared snapshot; refresh it on launch.
                    BiziHomeScreenQuickActionPublisher.publish()
                    AppleSurfaceRefreshCoordinator.shared.refreshNow(
                        reason: "initial app appear",
                        forceDataRefresh: false
                    )
                    // Register for APNs silently; notification authorization is requested in
                    // context by the shared alert/routine flow, never on first launch.
                    UIApplication.shared.registerForRemoteNotifications()
                    DeviceRegistrationSyncCoordinator.shared.requestSync()
                }
                .onOpenURL { url in
                    guard let request = AppleDeepLinkParser.parse(url) else { return }
                    AppleLaunchRequestStore.shared.save(request)
                    applyPendingLaunchRequest()
                }
                // A quick action tapped while the scene is already active does not change the
                // scene phase, so apply the stored request directly.
                .onReceive(NotificationCenter.default.publisher(for: .biziHomeScreenQuickActionRequested)) { _ in
                    applyPendingLaunchRequest()
                }
                .onChange(of: scenePhase) { _, newPhase in
                    switch newPhase {
                    case .active:
                        applyPendingLaunchRequest()
                        FavoritesSyncBridge.shared.syncWatchContextFromAppGroup()
                        SurfaceMonitoringActivityController.shared.startRefreshing()
                        BiziHomeScreenQuickActionPublisher.publish()
                        AppleSurfaceRefreshCoordinator.shared.refreshNow(
                            reason: "scene active",
                            forceDataRefresh: true
                        )
                        DeviceRegistrationSyncCoordinator.shared.requestSync()
                    case .background:
                        BiziBackgroundTaskHandler.scheduleAppRefresh()
                        handleBackgroundTransitionForMonitoring()
                        FavoritesSyncBridge.shared.syncWatchContextFromAppGroup()
                        FavoritesSyncBridge.shared.syncMonitoringFromSurfaceSnapshot()
                        SurfaceMonitoringActivityController.shared.stopRefreshing()
                        AppleSurfaceRefreshCoordinator.shared.scheduleRefresh(
                            reason: "scene background",
                            forceDataRefresh: false,
                            syncMonitoring: true,
                            delayNanoseconds: 250_000_000
                        )
                        DeviceRegistrationSyncCoordinator.shared.requestSync()
                    default:
                        SurfaceMonitoringActivityController.shared.stopRefreshing()
                        break
                    }
                }
        }
    }

    @MainActor
    private func applyPendingLaunchRequest() {
        guard let request = AppleLaunchRequestStore.shared.takePendingRequest() else { return }
        composeWrapper.updateLaunchRequest(request: request)
    }

    @MainActor
    private func handleBackgroundTransitionForMonitoring() {
        let bgTask = UIApplication.shared.beginBackgroundTask(withName: "BiziTripMonitor") {
            // Expiry handler — time ran out, do nothing further
        }
        guard bgTask != .invalid else { return }

        composeWrapper.doFinalBackgroundCheck {
            UIApplication.shared.endBackgroundTask(bgTask)
        }
    }
}

/// Coalesces device/subscription sync requests from launch/foreground/background
/// transitions so only one task runs at a time and a request that arrives while
/// a sync is in flight triggers one follow-up pass after it completes.
@MainActor
final class DeviceRegistrationSyncCoordinator {
    static let shared = DeviceRegistrationSyncCoordinator()

    private var pending = false
    private var task: Task<Void, Never>?

    func requestSync() {
        pending = true
        guard task == nil else { return }
        task = Task { [weak self] in
            await self?.runPendingSyncs()
        }
    }

    private func runPendingSyncs() async {
        while pending {
            pending = false
            await syncOnce()
        }
        task = nil
    }

    private func syncOnce() async {
        let backgroundTask = UIApplication.shared.beginBackgroundTask(
            withName: "BiziDeviceRegistration"
        ) {}
        defer {
            if backgroundTask != .invalid {
                UIApplication.shared.endBackgroundTask(backgroundTask)
            }
        }
        await BiziAppleGraph.shared.syncDeviceRegistration()
    }
}

@MainActor
final class WidgetTimelineReloadScheduler {
    static let shared = WidgetTimelineReloadScheduler()

    private var reloadTask: Task<Void, Never>?

    func scheduleReloads() {
        reloadTask?.cancel()
        reloadTask = Task { @MainActor in
            let delays: [UInt64] = [0, 2, 8, 15].map { UInt64($0) * 1_000_000_000 }
            for delay in delays {
                if delay > 0 {
                    try? await Task.sleep(nanoseconds: delay)
                }
                guard !Task.isCancelled else { return }
                WidgetCenter.shared.reloadAllTimelines()
            }
        }
    }
}

@MainActor
final class AppleSurfaceRefreshCoordinator {
    static let shared = AppleSurfaceRefreshCoordinator()

    typealias RefreshRunner = @MainActor (String, Bool, Bool) async -> Void

    private static let logger = Logger(
        subsystem: "com.gcaguilar.biciradar.ios",
        category: "AppleSurfaceRefresh"
    )

    private let refreshRunner: RefreshRunner
    private var delayTask: Task<Void, Never>?
    private var refreshTask: Task<Void, Never>?
    private var delayGeneration = 0
    private var pendingRequestReady = false
    private var pendingForceDataRefresh = false
    private var pendingSyncMonitoring = false
    private var pendingReason = "surface refresh"

    init(refreshRunner: RefreshRunner? = nil) {
        self.refreshRunner = refreshRunner ?? { reason, forceDataRefresh, syncMonitoring in
            await AppleSurfaceRefreshCoordinator.performDefaultRefresh(
                reason: reason,
                forceDataRefresh: forceDataRefresh,
                syncMonitoring: syncMonitoring
            )
        }
    }

    func refreshNow(
        reason: String,
        forceDataRefresh: Bool = false,
        syncMonitoring: Bool = true
    ) {
        enqueue(
            reason: reason,
            forceDataRefresh: forceDataRefresh,
            syncMonitoring: syncMonitoring,
            delayNanoseconds: 0
        )
    }

    func scheduleRefresh(
        reason: String,
        forceDataRefresh: Bool = false,
        syncMonitoring: Bool = true,
        delayNanoseconds: UInt64 = 750_000_000
    ) {
        enqueue(
            reason: reason,
            forceDataRefresh: forceDataRefresh,
            syncMonitoring: syncMonitoring,
            delayNanoseconds: delayNanoseconds
        )
    }

    private func enqueue(
        reason: String,
        forceDataRefresh: Bool,
        syncMonitoring: Bool,
        delayNanoseconds: UInt64
    ) {
        pendingForceDataRefresh = pendingForceDataRefresh || forceDataRefresh
        pendingSyncMonitoring = pendingSyncMonitoring || syncMonitoring
        pendingReason = reason

        // Only the delayed start is cancellable; an executing refresh is never cancelled
        // or overlapped. New requests coalesce into one follow-up after it completes.
        delayGeneration += 1
        delayTask?.cancel()
        delayTask = nil
        let generation = delayGeneration

        if delayNanoseconds > 0 {
            // Never demote an immediate request that is already queued for the next
            // refresh; coalesce into it instead of making it wait for this timer.
            if !pendingRequestReady {
                delayTask = Task { @MainActor [weak self] in
                    try? await Task.sleep(nanoseconds: delayNanoseconds)
                    guard !Task.isCancelled else { return }
                    self?.delayElapsed(generation: generation)
                }
            } else {
                startRefreshIfIdle()
            }
        } else {
            pendingRequestReady = true
            startRefreshIfIdle()
        }
    }

    private func delayElapsed(generation: Int) {
        guard generation == delayGeneration else { return }
        delayTask = nil
        pendingRequestReady = true
        startRefreshIfIdle()
    }

    private func startRefreshIfIdle() {
        guard refreshTask == nil, pendingRequestReady else { return }
        let forceDataRefresh = pendingForceDataRefresh
        let syncMonitoring = pendingSyncMonitoring
        let reason = pendingReason
        pendingForceDataRefresh = false
        pendingSyncMonitoring = false
        pendingRequestReady = false

        refreshTask = Task { @MainActor [weak self] in
            await self?.performRefresh(
                reason: reason,
                forceDataRefresh: forceDataRefresh,
                syncMonitoring: syncMonitoring
            )
            self?.finishRefresh()
        }
    }

    private func finishRefresh() {
        refreshTask = nil
        startRefreshIfIdle()
    }

    private func performRefresh(
        reason: String,
        forceDataRefresh: Bool,
        syncMonitoring: Bool
    ) async {
        await refreshRunner(reason, forceDataRefresh, syncMonitoring)
    }

    private static func performDefaultRefresh(
        reason: String,
        forceDataRefresh: Bool,
        syncMonitoring: Bool
    ) async {
        do {
            if forceDataRefresh {
                try await BiziAppleGraph.shared.refreshData(forceRefresh: true)
            } else {
                _ = try await BiziAppleGraph.shared.refreshWidgetData(reloadTimelines: false)
            }

            // Snapshot just changed: keep the Home Screen long-press menu in sync.
            BiziHomeScreenQuickActionPublisher.publish()
            WidgetTimelineReloadScheduler.shared.scheduleReloads()

            if syncMonitoring {
                FavoritesSyncBridge.shared.syncMonitoringFromSurfaceSnapshot()
                SurfaceMonitoringActivityController.shared.syncNow()
            }
        } catch {
            logger.error("Surface refresh failed (\(reason, privacy: .public)): \(error.localizedDescription, privacy: .public)")
        }
    }
}

struct IOSAssistantShortcutsView: View {
    var body: some View {
        List {
            Label("Estación más cercana", systemImage: "location.circle")
            Label("Mis favoritas", systemImage: "heart.circle")
            Label("Estado de estación", systemImage: "info.circle")
            Label("Ruta a estación", systemImage: "map.circle")
        }
        .navigationTitle("Atajos")
    }
}
