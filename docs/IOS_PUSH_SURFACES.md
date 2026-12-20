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
is present; Android and iOS versions before 26 omit the field.

- The app triggers `subscriptionSyncService.syncNow()` on launch, foreground,
  background, and FCM registration changes so a token written by the widget
  extension reaches the backend on the next app lifecycle event.
- `widgetPushToken` can be `null` when no widget is configured; the backend
  should replace the stored token when a new one is received and clear it on
  APNs `410 Gone`/`Unregistered`.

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
app (`BiziSurfaceStore.readSnapshotBundle()`). A WidgetKit push by itself only
re-renders that snapshot, so the backend should send it in coordination with the
normal alert/data push that wakes/refreshes the app, and should throttle per
device/station to avoid burning the WidgetKit budget. Letting the widget fetch
from a backend endpoint is a separate follow-up.

### iOS 18.6–25 fallback

WidgetKit push is gated to iOS 26+. On older supported iOS versions the app
keeps the existing mechanisms:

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

{"pushToken":"<hex activitykit token>"}
```

- Failed registrations are kept in memory and retried on the next sync. When
  the app receives a normal alert push it also syncs the Activity locally, so a
  missed ActivityKit push is repaired on the next app run.
- If the Activity is ended locally, its final content state comes from the last
  snapshot session; terminal events keep the final state visible for 5 minutes.

### Backend APNs request

On the terminal event for the window send an ActivityKit push to the registered
activity token:

- `apns-push-type: liveactivity`
- `apns-topic: com.gcaguilar.biciradar.ios.push-type.liveactivity`
- `apns-priority: 10` for the terminal event (5 is also valid but delivery may
  be deferred)
- Same `pushEnvironment` (`sandbox`/`production`) as the device registration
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
  the Lock Screen (maximum 4 hours); omit it to use the default.
- The normal alert push to the device token (FCM) is still sent as today. The
  ActivityKit push is an additional update for the ongoing surface.
- Token rotation: replace the token whenever a new one is received. If APNs
  returns `410`/`Unregistered`, clear the stored activity token; the window can
  still deliver the normal alert push.
- Cancelling or expiring a window should forget its activity token; no further
  ActivityKit pushes are sent for closed windows.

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
- `TripMonitorService` stops when no session is active, while the normal
  high-priority alert notification presents the result to the user. It has no
  `POST_NOTIFICATIONS`/force-stop workaround and, like FCM on Android, still
  depends on notification permission and the app not being force-stopped.
- On Android 16+ the single-session countdown uses
  `NotificationCompat.ProgressStyle` with `CATEGORY_PROGRESS`,
  `setShortCriticalText(...)` and `setRequestPromotedOngoing(true)` so the
  ongoing notification can be promoted as a Live Update. It falls back to the
  existing BigTextStyle on older releases and for multi-session monitoring.
