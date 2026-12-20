import Foundation

#if canImport(ActivityKit)
import ActivityKit

@MainActor
final class SurfaceMonitoringActivityController {
    static let shared = SurfaceMonitoringActivityController()

    private struct PendingLiveActivityToken {
        let windowId: String
        let token: String
    }

    private var refreshTask: Task<Void, Never>?
    private var lastPublishedFingerprint: MonitoringSurfaceFingerprint?
    private var pushTokenObservers: [String: Task<Void, Never>] = [:]
    private var pendingPushTokens: [String: PendingLiveActivityToken] = [:]

    func startRefreshing() {
        guard #available(iOS 16.2, *) else { return }
        stopRefreshing()
        refreshTask = Task {
            await syncFromSurfaceSnapshot()
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 15_000_000_000)
                await syncFromSurfaceSnapshot()
            }
        }
    }

    func stopRefreshing() {
        refreshTask?.cancel()
        refreshTask = nil
    }

    func syncNow() {
        guard #available(iOS 16.2, *) else { return }
        Task {
            await syncFromSurfaceSnapshot()
        }
    }

    /// Called at app launch (including background relaunches triggered by an
    /// ActivityKit token rotation) so push-token observers are attached even
    /// before the UI scene appears.
    func resumeActiveActivityObservers() {
        guard #available(iOS 16.2, *) else { return }
        for activity in Activity<BiziMonitoringActivityAttributes>.activities
        where activity.activityState == .active || activity.activityState == .stale {
            observePushTokenUpdates(for: activity, windowId: activity.attributes.windowId)
        }
    }

    @available(iOS 16.2, *)
    private func syncFromSurfaceSnapshot() async {
        let session = BiziSurfaceStore.activeMonitoringSession()
        let activities = Activity<BiziMonitoringActivityAttributes>.activities.filter {
            $0.activityState == .active || $0.activityState == .stale
        }
        let liveIds = Set(activities.map(\.id))
        for (activityId, task) in pushTokenObservers where !liveIds.contains(activityId) {
            task.cancel()
        }
        pushTokenObservers = pushTokenObservers.filter { liveIds.contains($0.key) }
        pendingPushTokens = pendingPushTokens.filter { liveIds.contains($0.key) }

        let fingerprint = MonitoringSurfaceFingerprint(session: session)
        FavoritesSyncBridge.shared.syncMonitoringFromSurfaceSnapshot()

        guard let session else {
            for activity in activities {
                let finalSession = BiziSurfaceStore.latestMonitoringSession(
                    stationId: activity.attributes.stationId
                )
                await endActivity(activity, finalSession: finalSession)
            }
            if lastPublishedFingerprint != fingerprint {
                lastPublishedFingerprint = fingerprint
                await MainActor.run {
                    WidgetTimelineReloadScheduler.shared.scheduleReloads()
                }
            }
            return
        }

        let contentState = monitoringContentState(from: session)

        if let activity = activities.first(where: { $0.attributes.stationId == session.stationId }) {
            await activity.update(ActivityContent(state: contentState, staleDate: nil))
            observePushTokenUpdates(
                for: activity,
                windowId: session.windowId ?? activity.attributes.windowId
            )
            await retryPendingPushToken(for: activity)
            for otherActivity in activities where otherActivity.id != activity.id {
                await endActivity(
                    otherActivity,
                    finalSession: BiziSurfaceStore.latestMonitoringSession(
                        stationId: otherActivity.attributes.stationId
                    )
                )
            }
            if lastPublishedFingerprint != fingerprint {
                lastPublishedFingerprint = fingerprint
                await MainActor.run {
                    WidgetTimelineReloadScheduler.shared.scheduleReloads()
                }
            }
            return
        }

        let attributes = BiziMonitoringActivityAttributes(
            stationId: session.stationId,
            stationName: session.stationName,
            windowId: session.windowId
        )
        if let activity = try? Activity.request(
            attributes: attributes,
            content: ActivityContent(state: contentState, staleDate: nil),
            pushType: .token
        ) {
            observePushTokenUpdates(for: activity, windowId: session.windowId)
        }
        if lastPublishedFingerprint != fingerprint {
            lastPublishedFingerprint = fingerprint
            await MainActor.run {
                WidgetTimelineReloadScheduler.shared.scheduleReloads()
            }
        }
    }

    @available(iOS 16.2, *)
    private func observePushTokenUpdates(
        for activity: Activity<BiziMonitoringActivityAttributes>,
        windowId: String?
    ) {
        guard pushTokenObservers[activity.id] == nil else { return }
        let stationId = activity.attributes.stationId
        let fallbackWindowId = windowId ?? activity.attributes.windowId
        pushTokenObservers[activity.id] = Task { [weak self] in
            for await pushToken in activity.pushTokenUpdates {
                guard !Task.isCancelled else { return }
                let token = pushToken.biziHexEncodedString
                await self?.registerPushToken(
                    token,
                    activityId: activity.id,
                    stationId: stationId,
                    windowId: fallbackWindowId
                )
            }
        }
    }

    @available(iOS 16.2, *)
    private func registerPushToken(
        _ token: String,
        activityId: String,
        stationId: String,
        windowId: String?
    ) async {
        let resolvedWindowId =
            windowId ??
            BiziSurfaceStore.latestMonitoringSession(stationId: stationId)?.windowId
        guard let resolvedWindowId, !resolvedWindowId.isEmpty, !token.isEmpty else { return }
        let success = await BiziAppleGraph.shared.registerLiveActivityPushToken(
            windowId: resolvedWindowId,
            token: token
        )
        if success {
            pendingPushTokens.removeValue(forKey: activityId)
        } else {
            pendingPushTokens[activityId] = PendingLiveActivityToken(
                windowId: resolvedWindowId,
                token: token
            )
        }
    }

    @available(iOS 16.2, *)
    private func retryPendingPushToken(
        for activity: Activity<BiziMonitoringActivityAttributes>
    ) async {
        guard let pending = pendingPushTokens[activity.id] else { return }
        let success = await BiziAppleGraph.shared.registerLiveActivityPushToken(
            windowId: pending.windowId,
            token: pending.token
        )
        if success {
            pendingPushTokens.removeValue(forKey: activity.id)
        }
    }

    @available(iOS 16.2, *)
    private func endActivity(
        _ activity: Activity<BiziMonitoringActivityAttributes>,
        finalSession: AppleSurfaceMonitoringSession?
    ) async {
        pushTokenObservers.removeValue(forKey: activity.id)?.cancel()
        pendingPushTokens.removeValue(forKey: activity.id)
        let state = finalSession.map { monitoringContentState(from: $0) } ?? activity.content.state
        let content = ActivityContent(state: state, staleDate: nil)
        let dismissalPolicy: ActivityUIDismissalPolicy
        if finalSession?.status == .ended {
            dismissalPolicy = .immediate
        } else {
            dismissalPolicy = .after(Date().addingTimeInterval(5 * 60))
        }
        await activity.end(content, dismissalPolicy: dismissalPolicy)
    }
}

private struct MonitoringSurfaceFingerprint: Equatable {
    let stationId: String?
    let status: AppleSurfaceMonitoringStatus?
    let bikesAvailable: Int?
    let docksAvailable: Int?
    let lastUpdatedEpoch: Int64?
    let isActive: Bool
    let alternativeStationId: String?

    init(session: AppleSurfaceMonitoringSession?) {
        stationId = session?.stationId
        status = session?.status
        bikesAvailable = session?.bikesAvailable
        docksAvailable = session?.docksAvailable
        lastUpdatedEpoch = session?.lastUpdatedEpoch
        isActive = session?.isActive ?? false
        alternativeStationId = session?.alternativeStationId
    }
}

@available(iOS 16.1, *)
internal func monitoringContentState(
    from session: AppleSurfaceMonitoringSession
) -> BiziMonitoringActivityAttributes.ContentState {
    BiziMonitoringActivityAttributes.ContentState(
        bikesAvailable: session.bikesAvailable,
        docksAvailable: session.docksAvailable,
        statusText: monitoringSessionDisplayText(session),
        lastUpdatedEpoch: session.lastUpdatedEpoch,
        alternativeStationId: session.alternativeStationId,
        alternativeName: session.alternativeStationName,
        alternativeDistanceMeters: session.alternativeDistanceMeters,
        isActive: session.isActive,
        expiresAtEpoch: session.expiresAtEpoch
    )
}

@available(iOS 16.1, *)
internal func monitoringSessionDisplayText(_ session: AppleSurfaceMonitoringSession) -> String {
    switch session.status {
    case .monitoring:
        return "Monitorizando"
    case .changedToEmpty:
        return "Sin bicis"
    case .changedToFull:
        return "Sin huecos"
    case .alternativeAvailable:
        return "Alternativa disponible"
    case .ended:
        return "Finalizada"
    case .expired:
        return "Expirada"
    }
}

#else

@MainActor
final class SurfaceMonitoringActivityController {
    static let shared = SurfaceMonitoringActivityController()

    func startRefreshing() {}
    func stopRefreshing() {}
    func syncNow() {}
}

#endif
