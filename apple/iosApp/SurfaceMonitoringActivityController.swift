import Foundation

enum LiveActivityTokenRegistrationResult: Int32, Equatable {
    case registered = 0
    case retryableFailure = 1
    case permanentFailure = 2

    init(kotlinResult: Int32) {
        self = Self(rawValue: kotlinResult) ?? .retryableFailure
    }
}

struct PendingLiveActivityToken: Equatable {
    let windowId: String
    let token: String
    let attempts: Int
    let nextRetryAt: Date
}

enum LiveActivityTokenRetryPolicy {
    static let maxAttempts = 5
    static let backoffSeconds: [TimeInterval] = [15, 30, 60, 120, 300]

    static func shouldRetry(failedAttempts: Int) -> Bool {
        failedAttempts < maxAttempts
    }

    static func delay(afterFailedAttempt attempt: Int) -> TimeInterval {
        let index = min(max(attempt - 1, 0), backoffSeconds.count - 1)
        return backoffSeconds[index]
    }

    static func pendingAfterFailure(
        windowId: String,
        token: String,
        previous: PendingLiveActivityToken?,
        now: Date
    ) -> PendingLiveActivityToken? {
        let priorAttempts: Int
        if let previous, previous.windowId == windowId, previous.token == token {
            priorAttempts = previous.attempts
        } else {
            priorAttempts = 0
        }
        let attempts = priorAttempts + 1
        guard shouldRetry(failedAttempts: attempts) else { return nil }
        return PendingLiveActivityToken(
            windowId: windowId,
            token: token,
            attempts: attempts,
            nextRetryAt: now.addingTimeInterval(delay(afterFailedAttempt: attempts))
        )
    }

    static func isRetryDue(_ pending: PendingLiveActivityToken, now: Date) -> Bool {
        pending.attempts < maxAttempts && now >= pending.nextRetryAt
    }
}

func shouldRecreateMonitoringActivity(
    existingWindowId: String?,
    sessionWindowId: String?
) -> Bool {
    existingWindowId != sessionWindowId
}

func monitoringActivityRetentionInterval(
    finalStatus: AppleSurfaceMonitoringStatus?
) -> TimeInterval {
    switch finalStatus {
    case .some(.changedToEmpty), .some(.changedToFull), .some(.alternativeAvailable):
        return 5 * 60
    case .some(.monitoring), .some(.ended), .some(.expired), .none:
        return 0
    }
}

#if canImport(ActivityKit)
import ActivityKit

@MainActor
final class SurfaceMonitoringActivityController {
    static let shared = SurfaceMonitoringActivityController()

    private struct PushTokenIdentity: Equatable {
        let windowId: String
        let token: String
    }

    private struct PushTokenRetryHandle {
        let generation: Int
        let task: Task<Void, Never>
    }

    private var refreshTask: Task<Void, Never>?
    private var syncTask: Task<Void, Never>?
    private var syncPending = false
    private var lastPublishedFingerprint: MonitoringSurfaceFingerprint?
    private var pushTokenObservers: [String: Task<Void, Never>] = [:]
    private var pushTokenRetryTasks: [String: PushTokenRetryHandle] = [:]
    private var pushTokenRetryGeneration = 0
    private var pendingPushTokens: [String: PendingLiveActivityToken] = [:]
    private var blockedPushTokens: [String: PushTokenIdentity] = [:]

    func startRefreshing() {
        guard #available(iOS 16.2, *) else { return }
        stopRefreshing()
        refreshTask = Task { @MainActor [weak self] in
            guard let self else { return }
            while !Task.isCancelled {
                self.requestSync()
                do {
                    try await Task.sleep(nanoseconds: 15_000_000_000)
                } catch {
                    return
                }
            }
        }
    }

    /// Cancels the periodic loop. Any already-running sync finishes safely on its own;
    /// serialized sync state guarantees the next request runs at most one follow-up.
    func stopRefreshing() {
        refreshTask?.cancel()
        refreshTask = nil
    }

    func syncNow() {
        guard #available(iOS 16.2, *) else { return }
        requestSync()
    }

    @available(iOS 16.2, *)
    private func requestSync() {
        syncPending = true
        guard syncTask == nil else { return }
        syncTask = Task { [weak self] in
            await self?.runPendingSyncs()
        }
    }

    @available(iOS 16.2, *)
    private func runPendingSyncs() async {
        while syncPending {
            syncPending = false
            await syncFromSurfaceSnapshot()
        }
        syncTask = nil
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
        for (activityId, handle) in pushTokenRetryTasks where !liveIds.contains(activityId) {
            handle.task.cancel()
        }
        pushTokenRetryTasks = pushTokenRetryTasks.filter { liveIds.contains($0.key) }
        pendingPushTokens = pendingPushTokens.filter { liveIds.contains($0.key) }
        blockedPushTokens = blockedPushTokens.filter { liveIds.contains($0.key) }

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

        var replacedActivityId: String?
        if let activity = activities.first(where: { $0.attributes.stationId == session.stationId }) {
            if shouldRecreateMonitoringActivity(
                existingWindowId: activity.attributes.windowId,
                sessionWindowId: session.windowId
            ) {
                await endActivity(activity, finalSession: nil)
                replacedActivityId = activity.id
            } else {
                await activity.update(ActivityContent(state: contentState, staleDate: nil))
                observePushTokenUpdates(for: activity, windowId: session.windowId)
                schedulePushTokenRetry(for: activity)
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
        }

        let attributes = BiziMonitoringActivityAttributes(
            stationId: session.stationId,
            stationName: session.stationName,
            windowId: session.windowId
        )
        let createdActivity = try? Activity.request(
            attributes: attributes,
            content: ActivityContent(state: contentState, staleDate: nil),
            pushType: .token
        )
        if let createdActivity {
            observePushTokenUpdates(for: createdActivity, windowId: session.windowId)
        }
        var activityIdsToKeep = Set<String>()
        if let createdActivity {
            activityIdsToKeep.insert(createdActivity.id)
        }
        if let replacedActivityId {
            activityIdsToKeep.insert(replacedActivityId)
        }
        for otherActivity in activities where !activityIdsToKeep.contains(otherActivity.id) {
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
        let identity = PushTokenIdentity(windowId: resolvedWindowId, token: token)
        if let pending = pendingPushTokens[activityId] {
            if pending.windowId == resolvedWindowId, pending.token == token { return }
            pendingPushTokens.removeValue(forKey: activityId)
            cancelPushTokenRetryTask(activityId: activityId)
        }
        if let blocked = blockedPushTokens[activityId] {
            if blocked == identity {
                cancelPushTokenRetryTask(activityId: activityId)
                return
            }
            blockedPushTokens.removeValue(forKey: activityId)
        }
        cancelPushTokenRetryTask(activityId: activityId)
        let result = LiveActivityTokenRegistrationResult(
            kotlinResult: await BiziAppleGraph.shared.registerLiveActivityPushToken(
                windowId: resolvedWindowId,
                token: token
            )
        )
        guard !Task.isCancelled else { return }
        applyPushTokenRegistrationResult(
            result,
            activityId: activityId,
            identity: identity,
            previousPending: nil
        )
    }

    @available(iOS 16.2, *)
    private func schedulePushTokenRetry(
        for activity: Activity<BiziMonitoringActivityAttributes>
    ) {
        let activityId = activity.id
        guard pushTokenRetryTasks[activityId] == nil else { return }
        guard let pending = pendingPushTokens[activityId] else { return }
        guard LiveActivityTokenRetryPolicy.isRetryDue(pending, now: Date()) else { return }

        let identity = PushTokenIdentity(windowId: pending.windowId, token: pending.token)
        pushTokenRetryGeneration &+= 1
        let generation = pushTokenRetryGeneration
        let task = Task { @MainActor [weak self] in
            guard let self else { return }
            guard !Task.isCancelled, self.pendingPushTokens[activityId] == pending else {
                self.removePushTokenRetryTask(activityId: activityId, generation: generation)
                return
            }
            let result = LiveActivityTokenRegistrationResult(
                kotlinResult: await BiziAppleGraph.shared.registerLiveActivityPushToken(
                    windowId: pending.windowId,
                    token: pending.token
                )
            )
            guard !Task.isCancelled else {
                self.removePushTokenRetryTask(activityId: activityId, generation: generation)
                return
            }
            // Ignore a stale response if the pending token/window changed or the
            // activity ended while the network call was in flight.
            guard self.pendingPushTokens[activityId] == pending else {
                self.removePushTokenRetryTask(activityId: activityId, generation: generation)
                return
            }
            self.applyPushTokenRegistrationResult(
                result,
                activityId: activityId,
                identity: identity,
                previousPending: pending
            )
            self.removePushTokenRetryTask(activityId: activityId, generation: generation)
        }
        pushTokenRetryTasks[activityId] = PushTokenRetryHandle(
            generation: generation,
            task: task
        )
    }

    private func cancelPushTokenRetryTask(activityId: String) {
        pushTokenRetryTasks.removeValue(forKey: activityId)?.task.cancel()
    }

    private func removePushTokenRetryTask(activityId: String, generation: Int) {
        guard let handle = pushTokenRetryTasks[activityId], handle.generation == generation else {
            return
        }
        pushTokenRetryTasks.removeValue(forKey: activityId)
    }

    private func applyPushTokenRegistrationResult(
        _ result: LiveActivityTokenRegistrationResult,
        activityId: String,
        identity: PushTokenIdentity,
        previousPending: PendingLiveActivityToken?,
        now: Date = Date()
    ) {
        switch result {
        case .registered:
            pendingPushTokens.removeValue(forKey: activityId)
            blockedPushTokens.removeValue(forKey: activityId)
        case .permanentFailure:
            pendingPushTokens.removeValue(forKey: activityId)
            blockedPushTokens[activityId] = identity
        case .retryableFailure:
            if let pending = LiveActivityTokenRetryPolicy.pendingAfterFailure(
                windowId: identity.windowId,
                token: identity.token,
                previous: previousPending,
                now: now
            ) {
                pendingPushTokens[activityId] = pending
                blockedPushTokens.removeValue(forKey: activityId)
            } else {
                pendingPushTokens.removeValue(forKey: activityId)
                blockedPushTokens[activityId] = identity
            }
        }
    }

    @available(iOS 16.2, *)
    private func endActivity(
        _ activity: Activity<BiziMonitoringActivityAttributes>,
        finalSession: AppleSurfaceMonitoringSession?
    ) async {
        pushTokenObservers.removeValue(forKey: activity.id)?.cancel()
        cancelPushTokenRetryTask(activityId: activity.id)
        pendingPushTokens.removeValue(forKey: activity.id)
        blockedPushTokens.removeValue(forKey: activity.id)
        let state = finalSession.map { monitoringContentState(from: $0) } ?? activity.content.state
        let content = ActivityContent(state: state, staleDate: nil)
        let retentionInterval = monitoringActivityRetentionInterval(finalStatus: finalSession?.status)
        let dismissalPolicy: ActivityUIDismissalPolicy =
            retentionInterval > 0
                ? .after(Date().addingTimeInterval(retentionInterval))
                : .immediate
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
    func resumeActiveActivityObservers() {}
}

#endif
