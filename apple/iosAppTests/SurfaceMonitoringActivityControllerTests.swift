@testable import BiciRadar
import XCTest

@available(iOS 16.1, *)
final class SurfaceMonitoringActivityControllerTests: XCTestCase {
    func testMonitoringContentStateIncludesAlternativeDetails() throws {
        let session = AppleSurfaceMonitoringSession(
            stationId: "station-1",
            stationName: "Plaza España",
            cityId: "zaragoza",
            kind: .bikes,
            status: .alternativeAvailable,
            bikesAvailable: 0,
            docksAvailable: 8,
            statusLevel: .empty,
            startedAtEpoch: 1_000,
            expiresAtEpoch: 2_000,
            lastUpdatedEpoch: 1_500,
            isActive: true,
            windowId: "window-1",
            alternativeStationId: "station-2",
            alternativeStationName: "Puerta del Carmen",
            alternativeDistanceMeters: 320
        )

        let contentState = monitoringContentState(from: session)

        XCTAssertEqual(contentState.statusText, "Alternativa disponible")
        XCTAssertEqual(contentState.alternativeStationId, "station-2")
        XCTAssertEqual(contentState.alternativeName, "Puerta del Carmen")
        XCTAssertEqual(contentState.alternativeDistanceMeters, 320)
        XCTAssertEqual(contentState.alternativeSummaryText, "Alt: Puerta del Carmen · 320 m")
        XCTAssertEqual(contentState.alternativeStationURL?.absoluteString, "biciradar://station/station-2")
        XCTAssertEqual(contentState.expiresAtEpoch, 2_000)
    }

    func testMonitoringSessionDisplayTextMapsFinalStates() throws {
        let endedSession = AppleSurfaceMonitoringSession(
            stationId: "station-1",
            stationName: "Plaza España",
            cityId: "zaragoza",
            kind: .bikes,
            status: .ended,
            bikesAvailable: 0,
            docksAvailable: 8,
            statusLevel: .empty,
            startedAtEpoch: 1_000,
            expiresAtEpoch: 2_000,
            lastUpdatedEpoch: 1_500,
            isActive: false,
            windowId: "window-1",
            alternativeStationId: nil,
            alternativeStationName: nil,
            alternativeDistanceMeters: nil
        )

        XCTAssertEqual(monitoringSessionDisplayText(endedSession), "Finalizada")
    }

    func testMonitoringContentStateMarksStaleUpdates() throws {
        let nowEpoch = Int64(Date().timeIntervalSince1970 * 1000)
        let session = AppleSurfaceMonitoringSession(
            stationId: "station-1",
            stationName: "Plaza España",
            cityId: "zaragoza",
            kind: .bikes,
            status: .monitoring,
            bikesAvailable: 1,
            docksAvailable: 9,
            statusLevel: .low,
            startedAtEpoch: nowEpoch - 180_000,
            expiresAtEpoch: nowEpoch + 300_000,
            lastUpdatedEpoch: nowEpoch - 120_000,
            isActive: true,
            windowId: "window-1",
            alternativeStationId: nil,
            alternativeStationName: nil,
            alternativeDistanceMeters: nil
        )

        let contentState = monitoringContentState(from: session)

        XCTAssertEqual(contentState.lastUpdatedEpoch, session.lastUpdatedEpoch)
        XCTAssertTrue(contentState.isStale)
    }

    func testRecreatesActivityOnlyWhenWindowIdChanges() {
        XCTAssertFalse(
            shouldRecreateMonitoringActivity(existingWindowId: "window-1", sessionWindowId: "window-1")
        )
        XCTAssertTrue(
            shouldRecreateMonitoringActivity(existingWindowId: "window-1", sessionWindowId: "window-2")
        )
        XCTAssertTrue(
            shouldRecreateMonitoringActivity(existingWindowId: nil, sessionWindowId: "window-1")
        )
        XCTAssertTrue(
            shouldRecreateMonitoringActivity(existingWindowId: "window-1", sessionWindowId: nil)
        )
        XCTAssertFalse(
            shouldRecreateMonitoringActivity(existingWindowId: nil, sessionWindowId: nil)
        )
    }

    func testTokenRegistrationResultMapsKotlinCodes() {
        XCTAssertEqual(LiveActivityTokenRegistrationResult(kotlinResult: 0), .registered)
        XCTAssertEqual(LiveActivityTokenRegistrationResult(kotlinResult: 1), .retryableFailure)
        XCTAssertEqual(LiveActivityTokenRegistrationResult(kotlinResult: 2), .permanentFailure)
        XCTAssertEqual(LiveActivityTokenRegistrationResult(kotlinResult: 99), .retryableFailure)
    }

    func testTokenRetryPolicyUsesBoundedBackoffAndStopsAtMaxAttempts() {
        XCTAssertEqual(LiveActivityTokenRetryPolicy.delay(afterFailedAttempt: 1), 15)
        XCTAssertEqual(LiveActivityTokenRetryPolicy.delay(afterFailedAttempt: 2), 30)
        XCTAssertEqual(LiveActivityTokenRetryPolicy.delay(afterFailedAttempt: 3), 60)
        XCTAssertEqual(LiveActivityTokenRetryPolicy.delay(afterFailedAttempt: 4), 120)
        XCTAssertEqual(LiveActivityTokenRetryPolicy.delay(afterFailedAttempt: 5), 300)
        XCTAssertEqual(LiveActivityTokenRetryPolicy.delay(afterFailedAttempt: 6), 300)
        XCTAssertTrue(LiveActivityTokenRetryPolicy.shouldRetry(failedAttempts: 4))
        XCTAssertFalse(LiveActivityTokenRetryPolicy.shouldRetry(failedAttempts: 5))
        XCTAssertFalse(LiveActivityTokenRetryPolicy.shouldRetry(failedAttempts: 6))
    }

    func testPendingTokenBackoffResetsForNewTokenOrWindow() {
        let start = Date(timeIntervalSince1970: 1_000)
        let first = LiveActivityTokenRetryPolicy.pendingAfterFailure(
            windowId: "window-1",
            token: "token-1",
            previous: nil,
            now: start
        )
        let firstPending = first
        XCTAssertEqual(firstPending?.attempts, 1)
        XCTAssertEqual(firstPending?.nextRetryAt, start.addingTimeInterval(15))
        if let firstPending {
            XCTAssertFalse(
                LiveActivityTokenRetryPolicy.isRetryDue(
                    firstPending,
                    now: start.addingTimeInterval(14)
                )
            )
            XCTAssertTrue(
                LiveActivityTokenRetryPolicy.isRetryDue(
                    firstPending,
                    now: start.addingTimeInterval(15)
                )
            )
        }

        let second = LiveActivityTokenRetryPolicy.pendingAfterFailure(
            windowId: "window-1",
            token: "token-1",
            previous: first,
            now: start.addingTimeInterval(15)
        )
        XCTAssertEqual(second?.attempts, 2)
        XCTAssertEqual(second?.nextRetryAt, start.addingTimeInterval(45))

        let resetToken = LiveActivityTokenRetryPolicy.pendingAfterFailure(
            windowId: "window-1",
            token: "token-2",
            previous: second,
            now: start.addingTimeInterval(45)
        )
        XCTAssertEqual(resetToken?.attempts, 1)
        XCTAssertEqual(resetToken?.nextRetryAt, start.addingTimeInterval(60))

        let resetWindow = LiveActivityTokenRetryPolicy.pendingAfterFailure(
            windowId: "window-2",
            token: "token-1",
            previous: second,
            now: start.addingTimeInterval(45)
        )
        XCTAssertEqual(resetWindow?.attempts, 1)
        XCTAssertEqual(resetWindow?.nextRetryAt, start.addingTimeInterval(60))

        var pending = first
        var now = start
        for _ in 2...5 {
            pending = LiveActivityTokenRetryPolicy.pendingAfterFailure(
                windowId: "window-1",
                token: "token-1",
                previous: pending,
                now: now
            )
            if let pending {
                now = pending.nextRetryAt
            }
        }
        XCTAssertNil(pending)
    }

    func testMonitoringActivityRetentionOnlyKeepsTerminalResultStates() {
        XCTAssertEqual(monitoringActivityRetentionInterval(finalStatus: nil), 0)
        XCTAssertEqual(monitoringActivityRetentionInterval(finalStatus: .ended), 0)
        XCTAssertEqual(monitoringActivityRetentionInterval(finalStatus: .expired), 0)
        XCTAssertEqual(monitoringActivityRetentionInterval(finalStatus: .monitoring), 0)
        XCTAssertEqual(
            monitoringActivityRetentionInterval(finalStatus: .changedToEmpty),
            5 * 60
        )
        XCTAssertEqual(
            monitoringActivityRetentionInterval(finalStatus: .changedToFull),
            5 * 60
        )
        XCTAssertEqual(
            monitoringActivityRetentionInterval(finalStatus: .alternativeAvailable),
            5 * 60
        )
    }
}

@MainActor
final class AppleSurfaceRefreshCoordinatorTests: XCTestCase {
    func testSameTurnRefreshMergesFlagsBeforeStarting() async {
        let recorder = RefreshCallRecorder()
        let started = expectation(description: "merged refresh")
        recorder.onCallRecorded = { _ in started.fulfill() }
        let coordinator = AppleSurfaceRefreshCoordinator { reason, force, sync in
            await recorder.record(reason: reason, forceDataRefresh: force, syncMonitoring: sync)
        }
        coordinator.refreshNow(reason: "force", forceDataRefresh: true, syncMonitoring: false)
        coordinator.refreshNow(reason: "sync")
        await fulfillment(of: [started], timeout: 1)
        withExtendedLifetime(coordinator) {}
        XCTAssertEqual(recorder.calls, [RefreshCall(reason: "sync", forceDataRefresh: true, syncMonitoring: true)])
    }

    func testCancellationUsesErrorIdentityInsteadOfMessage() {
        let ordinary = NSError(domain: "cancellation", code: 1, userInfo: [
            NSLocalizedDescriptionKey: "Cancellation service unavailable"
        ])
        XCTAssertFalse(isCancellationFailure(ordinary))
        XCTAssertTrue(isCancellationFailure(CancellationError()))
        XCTAssertTrue(isCancellationFailure(NSError(domain: "wrapper", code: 1, userInfo: [
            NSUnderlyingErrorKey: URLError(.cancelled)
        ])))
    }

    func testCancelledWaiterDoesNotDiscardSuccessfulStartup() async throws {
        let bootstrap = AppleGraphBootstrap()
        let recorder = RefreshCallRecorder()
        let started = expectation(description: "bootstrap started")
        recorder.holdNextCall()
        recorder.onCallRecorded = { _ in started.fulfill() }
        let waiter = Task {
            try await bootstrap.ensure {
                await recorder.record(reason: "bootstrap", forceDataRefresh: false, syncMonitoring: false)
            }
        }
        await fulfillment(of: [started], timeout: 1)
        waiter.cancel()
        recorder.releaseHeldCall()
        do {
            try await waiter.value
            XCTFail("Cancelled waiter returned success")
        } catch is CancellationError {}
        try await bootstrap.ensure { XCTFail("Cancelled waiter discarded successful startup") }
    }

    func testBootstrapRetriesFailureAndCachesSuccess() async throws {
        let bootstrap = AppleGraphBootstrap()
        do {
            try await bootstrap.ensure { throw URLError(.timedOut) }
            XCTFail("Expected startup failure")
        } catch let error as URLError {
            XCTAssertEqual(error.code, .timedOut)
        }
        try await bootstrap.ensure {}
        try await bootstrap.ensure { XCTFail("Repeated successful bootstrap") }
    }

    func testDelayedRequestDoesNotDemoteReadyImmediateFollowUp() async {
        let firstStarted = expectation(description: "first refresh started")
        let followUpStarted = expectation(description: "follow-up refresh started")
        let recorder = RefreshCallRecorder()
        recorder.onCallRecorded = { count in
            if count == 1 { firstStarted.fulfill() }
            if count == 2 { followUpStarted.fulfill() }
        }
        let coordinator = AppleSurfaceRefreshCoordinator { reason, force, sync in
            await recorder.record(
                reason: reason,
                forceDataRefresh: force,
                syncMonitoring: sync
            )
        }

        recorder.holdNextCall()
        coordinator.refreshNow(reason: "initial")
        await fulfillment(of: [firstStarted], timeout: 1)
        XCTAssertEqual(recorder.calls.count, 1)

        coordinator.refreshNow(
            reason: "immediate",
            forceDataRefresh: false,
            syncMonitoring: false
        )
        coordinator.scheduleRefresh(
            reason: "delayed",
            forceDataRefresh: true,
            syncMonitoring: false,
            delayNanoseconds: 5_000_000_000
        )

        recorder.releaseHeldCall()
        await fulfillment(of: [followUpStarted], timeout: 0.5)

        XCTAssertEqual(
            recorder.calls,
            [
                RefreshCall(reason: "initial", forceDataRefresh: false, syncMonitoring: true),
                RefreshCall(reason: "delayed", forceDataRefresh: true, syncMonitoring: false)
            ]
        )
    }
}

private struct RefreshCall: Equatable {
    let reason: String
    let forceDataRefresh: Bool
    let syncMonitoring: Bool
}

@MainActor
private final class RefreshCallRecorder {
    private(set) var calls: [RefreshCall] = []
    var onCallRecorded: ((Int) -> Void)?
    private var shouldHoldNextCall = false
    private var gateContinuations: [CheckedContinuation<Void, Never>] = []

    func holdNextCall() {
        shouldHoldNextCall = true
    }

    func releaseHeldCall() {
        let continuations = gateContinuations
        gateContinuations.removeAll()
        for continuation in continuations {
            continuation.resume()
        }
    }

    func record(
        reason: String,
        forceDataRefresh: Bool,
        syncMonitoring: Bool
    ) async {
        calls.append(
            RefreshCall(
                reason: reason,
                forceDataRefresh: forceDataRefresh,
                syncMonitoring: syncMonitoring
            )
        )
        onCallRecorded?(calls.count)
        if shouldHoldNextCall {
            shouldHoldNextCall = false
            await withCheckedContinuation { continuation in
                gateContinuations.append(continuation)
            }
        }
    }
}
