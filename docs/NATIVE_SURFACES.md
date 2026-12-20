# Native surfaces

This repo persists a compact surface snapshot for widgets, notifications, shortcuts, and watch surfaces.

## Shared snapshot

- Path: platform storage root + `surface_snapshot.json`
- Android / Wear OS root: app files directory under `/bizi`
- iOS / watchOS root: App Group container `group.com.gcaguilar.biciradar` under `/bizi`

The snapshot includes:

- favorite station summary
- nearby stations summary
- shared freshness and city state
- `monitoringSessions`: all concurrent surface monitoring sessions (one per
  station), plus `monitoringSession` as the first/legacy primary entry
- each session's backend `windowId` (the monitoring window that emits pushes;
  `null` for visual-only sessions such as watch handoffs without a backend
  window)
- active monitoring session when one exists
- suggested alternative station data when monitoring finds one
- terminal sessions retained in `monitoringSessions` with `isActive = false`,
  final status, counts, and alternative so widgets, watch surfaces,
  notifications, and the Live Activity can render the result.
  `visibleMonitoringSessions` returns active sessions followed by terminal
  sessions whose `lastUpdatedEpoch` is within the last 5 minutes
  (`TERMINAL_MONITORING_SESSION_RETENTION_MS`); older terminal entries are
  pruned from `monitoringSessions` in the snapshot, persistence, and bootstrap,
  and `clearMonitoring()` removes all sessions immediately.

## Shared use cases

- `GetFavoriteStations`
- `GetNearestStations`
- `GetStationStatus`
- `StartStationMonitoring`
- `StopStationMonitoring`
- `GetSuggestedAlternativeStation`
- `GetCachedStationSnapshot`
- `RefreshStationDataIfNeeded`

## Shared contracts and storage

- Snapshot repository: `shared/core/src/commonMain/kotlin/com/gcaguilar/biciradar/core/SurfaceRepositories.kt`
- Surface DTOs: `shared/core/src/commonMain/kotlin/com/gcaguilar/biciradar/core/SurfaceModels.kt`
- Monitoring repository: `shared/core/src/commonMain/kotlin/com/gcaguilar/biciradar/core/SurfaceMonitoringRepository.kt`
- Shared use cases: `shared/core/src/commonMain/kotlin/com/gcaguilar/biciradar/core/SurfaceUseCases.kt`

## Android

- Favorite home widget: `androidApp/src/main/kotlin/com/gcaguilar/biciradar/FavoriteStationWidgetProvider.kt`
- Nearby widget: `androidApp/src/main/kotlin/com/gcaguilar/biciradar/NearbyStationsWidgetProvider.kt`
- Quick actions widget: `androidApp/src/main/kotlin/com/gcaguilar/biciradar/QuickActionsWidgetProvider.kt`
- Commute widget: `androidApp/src/main/kotlin/com/gcaguilar/biciradar/CommuteWidgetProvider.kt`
- Ongoing monitoring notification (Android counterpart of Live Activity; Android 16+ / API 36+ Live Updates progress style): `androidApp/src/main/kotlin/com/gcaguilar/biciradar/TripMonitorService.kt`
- Monitoring notification rendering helpers: `androidApp/src/main/kotlin/com/gcaguilar/biciradar/AndroidSurfaceRendering.kt`
- Dynamic shortcuts: `androidApp/src/main/kotlin/com/gcaguilar/biciradar/AndroidDynamicShortcuts.kt`
- Launch / deep-link parsing: `androidApp/src/main/kotlin/com/gcaguilar/biciradar/AndroidLaunchRequestParser.kt`

Current Android monitoring surface:

- `TripMonitorService` keeps the ongoing foreground notification while at least
  one session is active and stops itself when none remains, removing the
  persistent notification.
- On Android 16+ (API 36+), a single active `Monitoring` session uses
  `NotificationCompat.ProgressStyle` with `CATEGORY_PROGRESS`, critical
  countdown text and the promoted-ongoing request; older Android releases and
  multi-session monitoring fall back to `BigTextStyle`.
- The normal high-priority alert push still presents the terminal result to the
  user.

Current Android shortcut coverage:

- dynamic launcher shortcuts for nearby, favorites, favorite monitoring, and saved places `Casa` / `Trabajo`
- shortcut ranking trims to the launcher limit while avoiding duplicate station-open entries when a saved place matches the favorite

Current Android deep links:

- `biciradar://home` (and `biciradar://nearby` alias)
- `biciradar://map`
- `biciradar://station/{id}`
- `biciradar://favorites`
- `biciradar://alerts`
- `biciradar://monitor/{id}`
- `biciradar://city/{id}`
- `biciradar://assistant?action=...&station_query=...` (Assistant deep links,
  Android-only; `action` values such as `favorite_stations`, `open_assistant`,
  `station_bike_count`, `station_slot_count` are parsed by
  `AndroidLaunchRequestParser`)

## Wear OS

- Main Wear dashboard: `wearApp/src/main/kotlin/com/gcaguilar/biciradar/wear/WearActivity.kt`
- Wear presentation helpers: `wearApp/src/main/kotlin/com/gcaguilar/biciradar/wear/WearStationPresentation.kt`
- Favorite Tile provider: `wearApp/src/main/kotlin/com/gcaguilar/biciradar/wear/FavoriteStationTileService.kt`

Current Wear OS coverage:

- nearby stations list
- favorites list with home/work ordering
- saved-place quick routes for `Casa` and `Trabajo`
- favorite quick-glance surface from the shared snapshot
- favorite Tile backed by the shared snapshot, with direct open into station detail
- active station monitoring card with countdown and alternative
- station detail actions for route, favorite toggle, start monitoring, and stop monitoring

## iOS

- Shared App Group helpers: `apple/sharedApple/BiziSharedStorage.swift`
- Snapshot reader: `apple/sharedApple/BiziSurfaceStore.swift`
- Live Activity controller: `apple/iosApp/SurfaceMonitoringActivityController.swift`
- Widget extension sources: `apple/iosWidgets`
- WidgetKit push handler (iOS 26+): `apple/iosWidgets/BiciRadarWidgets.swift` + `BiziWidgetPushHandler`
- Widget push token bridge: `apple/sharedApple/BiziSharedStorage.swift` + `ApplePushTokenProvider.swift`
- Push-driven surface contract: `docs/IOS_PUSH_SURFACES.md`
- App Intents / Shortcuts: `apple/iosApp/BiziShortcuts.swift`
- Home Screen quick actions: `apple/iosApp/BiziHomeScreenQuickActions.swift`
- Quick action tap handling: `apple/iosApp/BiziAppDelegate.swift`

Current iOS surface coverage:

- Home Screen widgets for favorite, nearby, and home/work quick access
- Configurable quick-station widget on iOS 17 for favorita, casa, or trabajo
- Nearby widget supports medium and large layouts
- Lock Screen widgets
- Live Activity for active monitoring with alternative details, tap-through to the suggested station, and Dynamic Island support; updated from the backend through ActivityKit push on terminal events (`pushType: .token`, token bound to the monitoring window); `windowId` is stored in the snapshot session and `BiziSurfaceStore.latestMonitoringSession(stationId:)` resolves retained terminal sessions for the final state
- App Intents and Siri Shortcuts with station and city parameters
- Home Screen quick actions (app icon long-press) for nearby, favorites, monitoring, and saved places `Casa` / `Trabajo`, derived from the same shared snapshot as Android

Current iOS deep links (shared with Home Screen quick actions, parsed by `AppleDeepLinkParser`):

- `biciradar://home`
- `biciradar://nearby`
- `biciradar://map`
- `biciradar://station/{id}`
- `biciradar://favorites`
- `biciradar://alerts`
- `biciradar://monitor/{id}`
- `biciradar://city/{id}`

iOS intentionally does not parse the Android `biciradar://assistant` host:
assistant actions on iOS are owned by Siri/App Intents (`BiziShortcuts.swift`).

## Apple Watch

- Watch app: `apple/watchApp`
- Shared watch snapshot model: `apple/watchShared/WatchSurfaceSnapshot.swift`
- WidgetKit complication: `apple/watchWidgets/BiciRadarWatchWidgets.swift`
- Watch parity notes: `docs/WATCH_PARITY_CHECKLIST.md`

Current Apple Watch coverage:

- nearby and favorites lists
- station detail with routing
- synced monitoring handoff from iPhone via `WatchConnectivity`
- complication for favorite station bikes, docks, and stale fallback
- monitoring card with alternative distance and handoff to the alternative station
- offline fallback from the shared App Group snapshot

## Project generation

Apple widget, watch, and complication targets are defined in `apple/project.yml`.
If the checked-in Xcode project is out of sync, regenerate `apple/BiciRadar.xcodeproj` from `apple/project.yml` before shipping from macOS.

## Profile validation in CI

`.github/workflows/publish-ios-store.yml` verifies both the iOS app and widget
provisioning profiles before building: `aps-environment = production`,
`application-identifier` matching `com.gcaguilar.biciradar.ios` /
`com.gcaguilar.biciradar.ios.widgets`, and `TeamIdentifier` matching
`APPLE_TEAM_ID` when that variable is set.
