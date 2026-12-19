# BiciRadar Android Macrobenchmark

`com.android.test` module for startup/performance measurement and Baseline Profile
generation for `:androidApp` (`playstore` flavor).

## Requirements

- A connected physical Android device (API 29+; API 33+ is recommended for
  Baseline Profile generation without root). Emulator results are not reliable
  for release decisions.
- A machine with the Android SDK and hardware acceleration. Do not run these
  jobs on `ubuntu-slim`; follow the runner policy in `AGENTS.md`.

## Commands

```bash
# Run cold/warm startup benchmarks against the release-like benchmark variant.
./gradlew :macrobenchmark:connectedBenchmarkReleaseAndroidTest

# Generate/update the Baseline and Startup Profiles. The task is variant-qualified
# because :androidApp only has the playstore flavor:
./gradlew :androidApp:generatePlaystoreReleaseBaselineProfile
```

The run above uses the connected device by default (`useConnectedDevices = true`).
If you configure a Gradle-managed device in `macrobenchmark/build.gradle.kts`, add it
to `baselineProfile { managedDevices += "..." }` and set `useConnectedDevices = false`.

The generator currently covers cold startup (`includeInStartupProfile = true`).
Startup benchmarks are skipped while the plugin runs profile generation; run them
separately with `connectedBenchmarkReleaseAndroidTest`. Extend
`BaselineProfileGenerator` with Nearby, station detail, favorites and map journeys
using stable UI Automator selectors when available.

The Baseline Profile Gradle plugin creates the synthetic `benchmark` and
`nonMinified` build types; profile generation runs against the non-minified,
profileable variant while `release` still enables R8 and resource shrinking.
Generated files are committed under
`androidApp/src/playstoreRelease/generated/baselineProfiles/` so release builds
package them into `assets/dexopt/baseline.prof` and `startup.prof`.

Results on debug builds/emulators (especially with SwiftShader) are useful for
finding regressions and startup work, not for claiming final production
milliseconds. Re-run these benchmarks on physical hardware before/after
startup changes.
