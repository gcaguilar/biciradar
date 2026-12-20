# Maestro flows

All Maestro runs share a single generated parameter file per locale:

```bash
python3 tooling/project/maestro_i18n.py --locale es \
  --out build/maestro/params-es.env
python3 tooling/project/maestro_i18n.py --check maestro/android maestro/ios
```

`params-<locale>.env` contains:

- `L_<key>`: localized UI strings generated from
  `shared/mobile-ui/src/commonMain/composeResources`.
- Shared test parameters from `maestro/params/defaults.env` and
  `maestro/params/<locale>.env` (`CITY_*`, `TEST_*`, `SYS_*`, `AUTH_*_FIELD`,
  `RUN_AUTH`, app ids). The Settings tab uses the same `${L_settings}` label and
  `id: "tab_settings"` on Android and iOS.
- `AUTH_EMAIL` / `AUTH_PASSWORD` are **not** written to the file; pass them from
  the process environment/CI secrets only for `auth` flows.
- `RUN_AUTH=false` by default; set `RUN_AUTH=true` together with
  `AUTH_EMAIL`/`AUTH_PASSWORD` to enable the optional login steps in
  `10-profile-account.yaml` (and other auth-gated flows).
- `TEST_STATION_NAME` must be overridden with a station visible in the current
  live feed of the target city. Flows search in Nearby (`shared/save_favorite.yaml`)
  so list order no longer matters, but the name still has to exist in the feed.
  `TEST_STATION_QUERY` is the URL-safe substring/station number used by
  `assistant-smoke.yaml` deep links; override it together with
  `TEST_STATION_NAME` when the default no longer matches.

Suites:

- `maestro/android/`: standard Maestro flows for Android (use these for the
  cases droidsim cannot execute: map/GMS pickers, browser login, system
  dialogs, etc.). `assistant-smoke.yaml` exercises Android Assistant deep links
  (`biciradar://assistant?action=...&station_query=...`) and the Shortcuts
  screen; the `assistant` host is declared in `MainActivity`'s intent filter and
  is Android-only (iOS assistant actions use Siri/App Intents). Run it with
  `./tooling/project/run_smoke.sh android-assistant [device-id]`, which
  generates the locale params file and passes it to Maestro.
- `maestro/ios/`: standard Maestro flows for the iOS simulator.
- `maestro/wear/`: Wear OS device smoke on an emulator/physical watch
  (`smoke.yaml`). Run it with `./tooling/project/run_smoke.sh wear [device-id]`:
  the runner builds and installs the debug APK, clears app data, grants location
  and notification permissions, seeds `WEAR_CITY` (default `madrid`, a GBFS 3.0
  feed so ISO-8601 `last_reported` parsing stays covered) through the
  debug-only `WearDebugTestReceiver`, and runs the flow. The flow uses stable
  Wear tags only, so it is locale-independent. It covers station loading in a
  GBFS 3.0 city (the regression behind the rejected 0.24.0 Wear update),
  station detail stats, adding a favorite, the Favorites tab, and monitoring
  without a paired phone not leaving a fake countdown.
- droidsim: uses the same `params-<locale>.env` for the flows it supports.

## Accessibility labels and test tags

Stable, localized-independent tags live in `BiziTestTags`
(`shared/mobile-ui/.../UiTestTags.kt`) and are applied with
`Modifier.testTag(...)`:

- `onboarding_*`, `favorites_alerts_button`, `map_recenter`,
  `map_filter_<FILTER_NAME>`, `tab_*`
  (`tab_nearby`, `tab_map`, `tab_favorites`, `tab_trip`, `tab_settings`);
- `station_row_<id>`, `station_save_toggle`, `station_alert_add`, `station_alert_row_<ruleId>`,
  `station_alerts_marker`, `station_alert_bell_<id>`, plus station card actions;
- `profile_*` section actions and stable tags (`profile_account_*`,
  `profile_permissions_section`, `profile_open_settings`, `profile_about_section`),
  routine day/dropdown/save controls.

Wear OS uses `WearTestTags` (`wearApp/.../WearTestTags.kt`): `wear_root`,
`wear_dashboard`, `wear_loading`, `wear_error`, `wear_retry`, `wear_refresh`,
`wear_favorite_card`, `wear_monitoring_card`, `wear_monitor_favorite`,
`wear_stop_monitoring`, `wear_tab_nearby`, `wear_tab_favorites`,
`wear_station_row_<id>`, `wear_station_detail`, `wear_station_name`,
`wear_stat_bikes`, `wear_stat_docks`, `wear_route_on_watch`,
`wear_route_on_phone`, `wear_monitor_station`, `wear_favorite_toggle`,
`wear_back` and `wear_saved_place_<id>`. The Wear root enables
`testTagsAsResourceId` just like the phone app.

`maestro_i18n.py --check` also validates that the five native iOS tab keys
(`tab_nearby`, `tab_map`, `tab_favorites`, `tab_trip`, `tab_settings`) exist in
every `apple/iosApp/*.lproj/Localizable.strings` and match the Compose primary
tab labels (`nearby`, `map`, `favorites`, `trip`, `settings`).

`BiziMobileApp` applies `.biziTestTagsAsResourceId()` at the Compose root. On
Android that sets `testTagsAsResourceId = true`, so UiAutomator/Maestro sees
each `Modifier.testTag(...)` as a `resource-id` and matches it with
`tapOn: { id: "tag" }` / `assertVisible: { id: "tag" }`. On iOS Compose exposes
the same tag through its accessibility identifier, and the native
`UITabBarItem` sets `accessibilityIdentifier` explicitly to the same `tab_*`
values. Prefer these ids over `index` selectors and repeated localized text;
icon-only controls also keep a localized `contentDescription` for
TalkBack/VoiceOver.

## Account-gated alerts, trip note and profile flows (11-15)

Numbered flows mirrored in `maestro/android/` and `maestro/ios/`; none of them
logs in (they run signed out, no `RUN_AUTH` needed):

- `11-alerts-need-account-station.yaml`: station detail "Add alert" button
  (`station_alert_add`, available on any station, saved or not) opens the full-screen aviso editor with
  `alert_access_prompt` at the top; accepts either the account variant ('Las alertas necesitan una cuenta' +
  `alert_access_sign_in`) or the local-only 'Alertas no disponibles'; Save stays disabled.
- `12-alerts-need-account-favorites.yaml`: same prompt from the Favorites alert
  chip: the station's alert sheet opens, and its "Add alert" (`station_alert_add`) leads to the same editor.
- `13-trip-without-account.yaml`: signed-out Trip lets you pick a destination and
  shows the 'Vigilar necesita una cuenta...' note with the sign-in action; the old
  full-screen 'Necesitas una cuenta' wall must be absent (this replaces the former
  `05-trip-requires-account`).
- `14-profile-alerts-routines.yaml`: 'Alertas y rutinas' section;
  `profile_alerts_action` and `profile_routines_action` open the right screens
  and back returns.
- `15-profile-clear-usage.yaml`: 'Borrar datos de uso' confirmation dialog
  (`profile_clear_usage_data` / `profile_clear_usage_confirm`), cancel, confirm and
  the 'Datos de uso borrados.' result.

Not covered (needs seeded history / usage counters): the station-detail hourly
expectation line and the Casa/Trabajo suggestion card
(`home_work_suggestion_*`). Both depend on accumulated availability history and
opened-station counters that cannot be seeded from Maestro without test data, so
no flaky flow is provided.
