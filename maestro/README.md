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
  `TAB_PROFILE_IOS`, app ids).
- `AUTH_EMAIL` / `AUTH_PASSWORD` are **not** written to the file; pass them from
  the process environment/CI secrets only for `auth` flows.

Suites:

- `maestro/android/`: standard Maestro flows for Android (use these for the
  cases droidsim cannot execute: map/GMS pickers, browser login, system
  dialogs, etc.). `assistant-smoke.yaml` remains the existing assistant smoke.
- `maestro/ios/`: standard Maestro flows for the iOS simulator.
- droidsim: uses the same `params-<locale>.env` for the flows it supports.
