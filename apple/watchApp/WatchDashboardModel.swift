import Core
import Foundation
import SwiftUI
import WidgetKit

@MainActor
final class WatchDashboardModel: ObservableObject {
    private struct RefreshRequest {
        var favoriteIds: Set<String>
        var homeStationId: String?
        var workStationId: String?
        var forceRefresh: Bool
    }

    private let graph: any WatchGraphClient
    private let surfaceStore: any WatchSurfaceSnapshotStoring
    @Published private(set) var nearbyStations: [WatchStationSnapshot]
    @Published private(set) var favoriteStations: [WatchStationSnapshot]
    @Published private(set) var isLoading = false
    @Published private(set) var errorMessage: String?
    private var pendingRequest: RefreshRequest?

    init(
        graph: any WatchGraphClient = BiziWatchGraph.shared,
        surfaceStore: any WatchSurfaceSnapshotStoring = WatchSurfaceSnapshotStore.shared
    ) {
        self.graph = graph
        self.surfaceStore = surfaceStore
        let cachedSnapshot = surfaceStore.read()
        _nearbyStations = Published(initialValue: cachedSnapshot?.nearbyStations ?? [])
        _favoriteStations = Published(initialValue: cachedSnapshot?.favoriteStations ?? [])
    }

    func refresh(
        favoriteIds: Set<String>,
        homeStationId: String? = nil,
        workStationId: String? = nil,
        forceRefresh: Bool = false
    ) async {
        guard !Task.isCancelled else { return }
        let request = RefreshRequest(
            favoriteIds: favoriteIds,
            homeStationId: homeStationId,
            workStationId: workStationId,
            forceRefresh: forceRefresh
        )

        // Synchronous on MainActor before any suspension: an overlapping request is not
        // dropped; its latest inputs are coalesced into one follow-up pass after the
        // current refresh completes, so station/snapshot work never overlaps.
        if isLoading {
            if var pending = pendingRequest {
                pending.favoriteIds = request.favoriteIds
                pending.homeStationId = request.homeStationId
                pending.workStationId = request.workStationId
                pending.forceRefresh = pending.forceRefresh || request.forceRefresh
                pendingRequest = pending
            } else {
                pendingRequest = request
            }
            return
        }

        withAnimation(.easeOut(duration: 0.18)) {
            isLoading = true
            errorMessage = nil
        }

        await performRefresh(request)
        while let next = pendingRequest {
            pendingRequest = nil
            errorMessage = nil
            // The queued caller has returned. Its work must survive cancellation
            // of the first caller, while remaining serialized with that refresh.
            await Task { @MainActor in await self.performRefresh(next) }.value
        }

        withAnimation(.easeOut(duration: 0.18)) {
            isLoading = false
        }
    }

    private func performRefresh(_ request: RefreshRequest) async {
        do {
            if request.forceRefresh, let watchGraph = graph as? BiziWatchGraph {
                try await watchGraph.refreshData(forceRefresh: true)
            }
            let nearbyStations = try await graph.nearbyStations(limit: 5)
            let favoriteStations = orderedFavoriteStations(
                try await graph.favoriteStations(favoriteIds: request.favoriteIds),
                homeStationId: request.homeStationId,
                workStationId: request.workStationId
            )
            guard pendingRequest == nil, !Task.isCancelled else { return }
            surfaceStore.write(
                WatchSurfaceSnapshotBundle(
                    generatedAtEpoch: Int64(Date().timeIntervalSince1970 * 1000),
                    nearbyStations: nearbyStations,
                    favoriteStations: favoriteStations
                )
            )
            withAnimation(.spring(response: 0.36, dampingFraction: 0.82)) {
                self.nearbyStations = nearbyStations
                self.favoriteStations = favoriteStations
            }
            WidgetCenter.shared.reloadAllTimelines()
        } catch {
            guard pendingRequest == nil, !Task.isCancelled, !isCancellationFailure(error) else { return }
            let cachedSnapshot = surfaceStore.read()
            withAnimation(.easeOut(duration: 0.18)) {
                errorMessage = friendlyMessage(for: error)
                nearbyStations = cachedSnapshot?.nearbyStations ?? []
                favoriteStations = orderedFavoriteStations(
                    cachedSnapshot?.favoriteStations.filter { request.favoriteIds.contains($0.id) } ?? [],
                    homeStationId: request.homeStationId,
                    workStationId: request.workStationId
                )
            }
        }
    }

    private func orderedFavoriteStations(
        _ favorites: [WatchStationSnapshot],
        homeStationId: String?,
        workStationId: String?
    ) -> [WatchStationSnapshot] {
        favorites.sorted { lhs, rhs in
            let lhsPriority = lhs.favoritePriority(homeStationId: homeStationId, workStationId: workStationId)
            let rhsPriority = rhs.favoritePriority(homeStationId: homeStationId, workStationId: workStationId)
            if lhsPriority != rhsPriority {
                return lhsPriority > rhsPriority
            }
            if lhs.distanceMeters != rhs.distanceMeters {
                return lhs.distanceMeters < rhs.distanceMeters
            }
            return lhs.name.localizedCaseInsensitiveCompare(rhs.name) == .orderedAscending
        }
    }

    private func friendlyMessage(for error: Error) -> String {
        error.localizedDescription
    }
}

private extension WatchStationSnapshot {
    func favoritePriority(homeStationId: String?, workStationId: String?) -> Int {
        if id == homeStationId { return 400 }
        if id == workStationId { return 380 }
        return 100
    }
}
