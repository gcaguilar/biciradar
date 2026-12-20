# iOS push-driven surfaces (WidgetKit + Live Activity)

This document describes what the iOS client sends to the backend and what the
backend must send over APNs. The backend lives in its own repository; this is
the client-side contract implemented by the app, widget extension, and shared
Kotlin client.

## WidgetKit push notifications (iOS 26+)

WidgetKit push notifications complement the 15-minute timeline. They are
opportunistic and still count against WidgetKit's budget, like any other widget
reload.

### Client setup

- The widget extension (`com.gcaguilar.biciradar.ios.widgets`) has the Push
  Notifications capability (`aps-environment` in
  `apple/iosWidgets/BiciRadarWidgets.entitlements`).
- On iOS 26+, every widget configuration registers `BiziWidgetPushHandler` via
  `.pushHandler(...)`.
- `BiziWidgetPushHandler.pushTokenDidChange(_:widgets:)` stores the hex-encoded
  token, the configured widget kinds, and the update timestamp in the App Group
  defaults (`apple/sharedApple/BiziSharedStorage.swift`). When no widget is
  configured it clears the token.
- The host app reads that token in `ApplePushTokenProvider.widgetPushToken()`
  and sends it as the optional `widgetPushToken` field of `POST /v1/devices`:

```json
{
  "fid": "firebase-installation-id",
  "platform": "ios",
  "appId": "com.gcaguilar.biciradar.ios",
  "locale": "es",
  "pushEnvironment": "production",
  "widgetPushToken": "<hex apns token>"
}
```

`SubscriptionSyncService` and `MonitoringWindowService` include it whenever it
is present; Android and iOS < 26 omit the field.

- The app triggers `subscriptionSyncService.syncNow()` on launch, foreground,
  background, and FCM registration changes so a token written by the widget
  extension reaches the backend on the next app lifecycle event.
- `widgetPushToken` lifecycle contract:
  - The field is optional. Omitting it from `POST /v1/devices` means "no
    change"; the backend must keep any stored token and must not delete it.
  - The client clears the token in the App Group when no widgets remain
    configured (`saveWidgetPushToken` with empty widget kinds or an empty
    token) and stops sending `widgetPushToken`. Because absence means no
    change, that local cleanup does not clear the server copy; the backend
    clears it on APNs `410 Gone`/`Unregistered` or through the documented TTL
    (for example, 30 days without renewal).
  - A newly received token replaces the stored token. Full tokens must not be
    written to logs; log at most a short prefix or hash if needed.
  - An explicit cleanup endpoint or signal (for example,
    `DELETE /v1/devices/{id}/widget-push-token` or `widgetPushToken: ""`) is a
    future extension, not part of the current client contract.

### Backend APNs request

When watched station data changes and a widget refresh is worth spending budget
on, send to the stored widget token:

- `apns-push-type: widgets`
- `apns-topic: com.gcaguilar.biciradar.ios.widgets.push-type.widgets`
- `apns-priority: 5` (opportunistic; the system coalesces and budgets delivery)
- APNs environment from the device's `pushEnvironment` (`sandbox` vs
  `production`)
- Payload:

```json
{
  "aps": {
    "content-changed": true
  }
}
```

The widget then reloads its timeline. Important: the current widget extension
does not fetch data itself; it reads the App Group snapshot written by the host
app (`BiziSurfaceStore.readSnapshotBundle()`). A WidgetKit push only asks
WidgetKit to reload the timeline from that existing snapshot—if the snapshot is
stale, the widget re-renders the same data. The backend should therefore send
it in coordination with the normal alert/data push that wakes/refreshes the
app, and should throttle per device/station to avoid burning the WidgetKit
budget. Letting the widget fetch from a backend endpoint is a separate
follow-up.

### iOS < 26 fallback

WidgetKit push is gated to iOS 26+. On iOS < 26 (the minimum deployment target
is iOS 18.6) the app keeps the existing mechanisms:

- WidgetKit timeline `.after(now + 15 min)`
- `WidgetCenter.shared.reloadAllTimelines()` after foreground/background
  refreshes, alert pushes, and `BGAppRefreshTask`
- `BGAppRefreshTask` (`com.gcaguilar.biciradar.ios.refresh`) as an opportunistic
  cache-only refresh

No periodic polling is added; iOS does not guarantee arbitrary intervals.

## Live Activity combined with server monitoring

Server monitoring remains the source of truth. The Live Activity is a visual
Lock Screen / Dynamic Island surface for the active monitoring window and is
updated by push only on terminal events (no continuous polling).

### Client setup

- The app is already signed in and has opened a monitoring window; the local
  `SurfaceMonitoringSession` carries `windowId`.
- `SurfaceMonitoringActivityController` starts the Activity with
  `pushType: .token` and observes `activity.pushTokenUpdates`.
- Each token update is hex-encoded and sent to the backend with the monitoring
  window id:

```http
PUT /v1/monitoring-windows/{windowId}/live-activity-token
Authorization: Bearer <access token>
Content-Type: application/json

{"pushToken":"<hex activitykit token>","pushEnvironment":"sandbox","locale":"es"}
```

- `pushEnvironment` and `locale` are optional context fields sourced from the
  same `DeviceTokenProvider` used by `POST /v1/devices`. They take precedence
  over the backend fallback to the user's last registered iOS device; omitting
  them keeps old-client compatibility and lets the backend use that fallback.
- Validation: `pushEnvironment` must be `sandbox` or `production`, and `locale`
  must be at most 64 characters. The client omits invalid values (unknown
  environment, blank or over-long locale) so the backend applies its fallback;
  sending an invalid value directly returns `400`, which retry handling treats
  as a permanent failure. The request body remains capped at 1024 bytes.
- Token registration retries transient failures with bounded exponential
  backoff and a maximum attempt limit. Permanent HTTP responses (`400`, `401`,
  `403`, `404`, `409`, `410`) stop retries for that token/window; transient
  failures (network errors, `429`, `5xx`) are retried. Failed registrations are
  kept in memory and retried on the next sync. Never log the full token; log at
  most a short prefix or hash if needed.
- When the app receives a normal alert push it also syncs the Activity locally,
  so a missed ActivityKit push is repaired on the next app run.
- Terminal states and dismissal:
  - Result states (`ChangedToEmpty`, `ChangedToFull`, `AlternativeAvailable`)
    end the Activity with the final snapshot content state and keep it visible
    on the Lock Screen for 5 minutes.
  - `Ended`, `Expired`, and session cleanup dismiss the Activity immediately.
  - When `isActive == false`, the Live Activity UI hides the countdown timer.
- If the Activity is ended locally, its final content state comes from the last
  snapshot session.

### Backend APNs request

On the terminal event for the window send an ActivityKit push to the registered
activity token:

- `apns-push-type: liveactivity`
- `apns-topic: com.gcaguilar.biciradar.ios.push-type.liveactivity`
- `apns-priority: 10` for the terminal event (5 is also valid but delivery may
  be deferred)
- Same `pushEnvironment` (`sandbox`/`production`) as the device registration.
  When the activity token registration carried `pushEnvironment`/`locale`, use
  those values for this push; otherwise fall back to the last registered iOS
  device.
- Payload (must be ≤ 4 KB; `content-state` keys must match
  `BiziMonitoringActivityAttributes.ContentState` exactly):

```json
{
  "aps": {
    "timestamp": 1730000000,
    "event": "end",
    "content-state": {
      "bikesAvailable": 0,
      "docksAvailable": 8,
      "statusText": "Sin bicis",
      "lastUpdatedEpoch": 1730000000000,
      "alternativeStationId": "57",
      "alternativeName": "Puerta del Carmen",
      "alternativeDistanceMeters": 210,
      "isActive": false,
      "expiresAtEpoch": 1730000600000
    },
    "dismissal-date": 1730000300
  }
}
```

Notes:

- `event` is `update` or `end`. Always include the final `content-state`, even
  for `end`.
- `timestamp` and `dismissal-date` are seconds since 1970; `lastUpdatedEpoch`
  and `expiresAtEpoch` are milliseconds, matching the rest of the app DTOs.
- `statusText` is the localized status label (`Monitorizando`, `Sin bicis`,
  `Sin huecos`, `Alternativa disponible`, `Finalizada`, `Expirada`). Backend
  already knows the device locale for alert pushes.
- Optional alternative fields can be omitted/`null` when there is no
  alternative. `dismissal-date` controls how long an ended Activity stays on
  the Lock Screen (maximum 4 hours). For terminal result states
  (`ChangedToEmpty`, `ChangedToFull`, `AlternativeAvailable`) use a 5-minute
  dismissal (for example, `dismissal-date = timestamp + 300`); `Ended` and
  `Expired` are dismissed immediately on the client. Omitting `dismissal-date`
  falls back to ActivityKit's default.
- The normal alert push to the device token (FCM) is still sent as today. The
  ActivityKit push is an additional update for the ongoing surface.
- Token rotation: replace the token whenever a new one is received. If APNs
  returns `410`/`Unregistered`, clear the stored activity token; the window can
  still deliver the normal alert push.
- Cancelling or expiring a window should forget its activity token; no further
  ActivityKit pushes are sent for closed windows.

### Monitoring events and status mapping

The backend data payload (`PushMessage`) carries `routineId`, `event`, and an
optional `alternative`. Only the terminal events below close the surface
monitoring session: `BIKES_EMPTY`, `BIKES_EQUALS_ZERO`, `DOCKS_EMPTY`,
`DOCKS_FULL`, `DOCKS_EQUALS_ZERO`, and `STATION_UNAVAILABLE`. Non-terminal
events such as `*_AVAILABLE` and `*_LOW`, and unknown events, refresh station
data/alerts as applicable but leave the session active and must not send an
ActivityKit `end`. An `alternative` does not make a non-terminal event
terminal.

- The target session is the one for the payload `stationId`, and it must be
  active. For a monitoring-window session, `routineId` carries the ephemeral
  `windowId` returned when the window was opened, not a routine id. If both
  values are present and non-blank, they must match; if either is missing or
  blank, the active session for that station can still be closed.
- Valid alternatives have a non-blank `alternative.stationId`. On a terminal
  event, a valid alternative takes precedence over the event-specific status
  and maps to `AlternativeAvailable`, while still preserving the zero count for
  `BIKES_*`/`DOCKS_*` terminal events (`bikesAvailable = 0` or
  `docksAvailable = 0`). Window cancellation and expiry also end the session
  (see above).
- Status mapping (`SurfaceMonitoringStatus` / `statusText`):
  - active monitoring window -> `Monitoring` / `Monitorizando`
  - terminal `BIKES_EMPTY` or `BIKES_EQUALS_ZERO` without a valid alternative
    -> `ChangedToEmpty` / `Sin bicis`, with `bikesAvailable = 0`
  - terminal `DOCKS_EMPTY`, `DOCKS_FULL`, or `DOCKS_EQUALS_ZERO` without a
    valid alternative -> `ChangedToFull` / `Sin huecos`, with
    `docksAvailable = 0`
  - terminal event with a valid alternative -> `AlternativeAvailable` /
    `Alternativa disponible` (zero counts preserved as above)
  - `STATION_UNAVAILABLE` without a valid alternative -> `Ended` / `Finalizada`
  - explicit stop/cancel -> `Ended` / `Finalizada`; window timeout ->
    `Expired` / `Expirada`

## Android equivalent

Android already has the counterpart surface: `TripMonitorService` is a
foreground service that renders an ongoing, low-importance notification with
the active station(s), live countdown, stop/favorite/share/map/alternative
actions, and refreshes every second from
`ObserveSurfaceMonitoring.state`.

- No ActivityKit-style token or special backend push type is needed. The
  existing FCM alert/data push reaches `BiciRadarMessagingService`, which calls
  `PushMessageHandler.onDataMessage`; the shared handler now marks the session
  with its terminal status and alternative, so widgets/watch/notification
  surfaces see the same final state as iOS.
- `TripMonitorService` renders the foreground notification while sessions are
  active and stops itself when no active session remains, so the persistent
  notification disappears. The normal high-priority alert notification still
  presents the result to the user. It has no `POST_NOTIFICATIONS`/force-stop
  workaround and, like FCM on Android, still depends on notification permission
  and the app not being force-stopped.
- Only on Android 16+ (API 36+), a single active session countdown uses
  `NotificationCompat.ProgressStyle` with `CATEGORY_PROGRESS`,
  `setShortCriticalText(...)` and `setRequestPromotedOngoing(true)` so the
  ongoing notification can be promoted as a Live Update. On older Android
  releases and for multi-session monitoring it falls back to
  `BigTextStyle`.
