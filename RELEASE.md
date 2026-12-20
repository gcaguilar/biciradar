# Release Checklist

## Version and shared release notes

- Update `VERSION`, `BUILD_NUMBER`, Android, Wear OS, `apple/project.yml`, and the checked-in Xcode project together.
- Set the Android `versionCode` to one more than the highest code previously used by either Android or Wear OS. Set the Wear OS code to Android +1, and keep the Apple build number aligned with Android.
- To re-release only the watch app (for example after a Play review rejection), run `tooling/project/bump_version.sh --wear-only`. It sets the Wear OS code to the highest code used so far + 1 and leaves `VERSION`, `BUILD_NUMBER`, Android and Apple untouched. Add the Play notes for the new code, then run `publish-play.yml` with `target=wear`. Play does not allow reusing a `versionCode` once a bundle was uploaded, even if its release was rejected.
- Add the new `versionName` to `ChangelogCatalog` and update its localized Compose resources in Spanish, English, Catalan, and Basque.
- Update the catalog ordering test so the new version is the first entry.

## Android and Wear OS

- Define `GOOGLE_MAPS_API_KEY` if you want real Android map tiles.
- Add [androidApp/google-services.json](androidApp/google-services.json) to enable Firebase Crashlytics on Android.
- Add [wearApp/google-services.json](wearApp/google-services.json) to enable Firebase Crashlytics on Wear OS.
- Configure release signing in `androidApp` and `wearApp`.
- Configure the backend/Auth0 secrets used by the Play release build:
  - `BICI_BACKEND_URL`: backend base URL, for example `https://api.biciradar.es`.
  - `BICI_AUTH0_DOMAIN`: tenant domain, for example `tenant.eu.auth0.com`.
  - `BICI_AUTH0_CLIENT_ID_ANDROID`: client ID of the Android Auth0 application.
  - `BICI_AUTH0_AUDIENCE`: API identifier that produces the access token.
  The Play workflow fails before building when any of them is missing, and
  `:androidApp:bundlePlaystoreRelease` refuses to create an AAB without them.
  Local release APKs built with `assemblePlaystoreRelease` still allow anonymous
  mode for smoke testing.
- Both apps share the same `applicationId` (com.gcaguilar.biciradar) and are published to the same Play Store listing using different form factor tracks.
- Update the localized Google Play release notes in `fastlane/metadata/android/{en-US,es-ES}/changelogs/<versionCode>.txt` for both the Android and Wear OS version codes. The Play workflow uploads them automatically.
- Generate builds:

```bash
./gradlew :androidApp:assemblePlaystoreRelease :wearApp:assemblePlaystoreRelease
```

### Play Console Form Factor Configuration

To publish both mobile and WearOS versions under the same app listing:

1. Go to Play Console → **Test and release** → **Setup** → **Advanced settings**
2. Select the **Form factors** tab
3. Click **Add form factor** → Select **Wear OS**
4. Upload Wear OS screenshots (minimum 384x384px, 1:1 aspect ratio)
5. Upload your Wear OS-enabled app bundle to a test track first
6. Return to Advanced settings and click **Manage** next to "Wear OS"
7. Opt-in to distribution and review the terms of service

The CI workflow (`.github/workflows/publish-play.yml`) resolves the destination
track from the manual `release_track` input:

- `closed_testing` (default): publishes the mobile app to the track named by
  `closed_track` (`alpha` by default, which is Play's standard closed testing
  track) and Wear OS to `wear:<closed_track>`.
- `production`: publishes the mobile app to `production` and Wear OS to
  `wear:production`.

The workflow uploads Android and Wear OS serially so their Google Play edits
never overlap. If Play answers "Changes cannot be sent for review automatically"
(typical after a rejection, or when the app has pending issues in Play Console),
it retries the upload with `changesNotSentForReview=true`; ticking
`changes_not_sent_for_review` skips the automatic attempt. The bundle is uploaded
and the edit committed, but you must then submit it for review from Play Console
(Publishing overview > Send changes for review).

`release_status` controls the release state:

- `completed` (default): the release goes live on the selected track
  immediately.
- `draft`: the release is created but is not sent for review; submit it manually
  from Play Console.
- `staged`: production only. Creates an `inProgress` staged rollout using
  `user_fraction` (default `0.1`).

The `prepare` job validates the combination of inputs and writes the resolved
tracks and status to the run summary. It also expands the `target` input into
the publish matrix: `all` publishes Android and Wear OS in parallel, while
`android` or `wear` publishes only that form factor. Android still maps
`update_criticality` to Play's `inAppUpdatePriority`.

To publish a build whose `versionCode` is new to Play, run the workflow with
`release_track=production`. To promote a build that is already available in
closed testing, use **Promote release** in Play Console (or the Play Developer
API tracks endpoint): the workflow always uploads the built AAB, and Play
rejects uploading a `versionCode` that already exists. A first production
rollout may require the app to have gone through an internal or closed track
beforehand.

Users will see one app listing, but Google Play serves the appropriate version based on their device.

## iOS and watchOS

- Add [apple/iosApp/GoogleService-Info.plist](apple/iosApp/GoogleService-Info.plist) to enable Firebase Crashlytics on iOS.
- Open [apple/BiciRadar.xcodeproj](apple/BiciRadar.xcodeproj).
- Configure `Team`, signing, and provisioning for `BiciRadar`, `BiciRadarWatch`, and their tests.
- For App Store publication from CI, configure the dedicated workflow in `.github/workflows/publish-ios-store.yml`.
- Add App Store Connect secrets `APP_STORE_CONNECT_ISSUER_ID`, `APP_STORE_CONNECT_KEY_ID`, and `APP_STORE_CONNECT_API_KEY_P8`.
- Add `GOOGLE_MAPS_API_KEY` if you want iOS CI builds to bundle the Google Maps key.
- Add review-compliance secrets `APP_REVIEW_CONTACT_FIRST_NAME`, `APP_REVIEW_CONTACT_LAST_NAME`, `APP_REVIEW_CONTACT_EMAIL`, `APP_REVIEW_CONTACT_PHONE`, and optional `APP_REVIEW_NOTES`.
- Add the repository variable `APP_USES_ENCRYPTION` and keep the App Store workflow secrets in a protected environment such as `app-store` for public repositories.
- Update the localized App Store release notes in `fastlane/metadata/ios/*/release_notes.txt` before publishing a new version. Keep `support_url.txt` and `privacy_url.txt` in each locale folder as well: App Store Connect rejects review submission when a version is missing its Support URL (`https://biciradar.es/contacto/`) or Privacy Policy URL (`https://gcaguilar.github.io/biciradar-privacy-policy/`). The store workflow uploads them before submitting the build for review.
- Keep `fastlane/app_rating_config.json` in sync with the App Store Connect age-rating questionnaire. It is sent via `app_rating_config_path` before submitting for review; Apple requires the newer boolean attributes (`socialMedia`, `socialMediaAgeRestricted`) to be set or review submission fails.
- Publication runs as two jobs: `publish-ios-store` builds and uploads the binary on a macOS runner (`fastlane ios upload_binary_to_app_store`), then `submit-for-review` waits for App Store Connect to finish processing and submits the build (`fastlane ios submit_to_app_store`) on a Linux runner. Locally, `fastlane ios release_to_app_store` still runs both steps in sequence.
- Set `APPLE_EXPORT_METHOD=app-store` and `APPLE_SIGNING_CERTIFICATE_TYPE=Apple Distribution` for the store workflow.
- Run `tooling/generic-mobile-ci/print_ios_store_ci_values.sh` locally to print the exact secret and variable values to paste into GitHub.
- Generate archives:

```bash
xcodebuild -project apple/BiciRadar.xcodeproj -scheme BiciRadar -configuration Release archive
xcodebuild -project apple/BiciRadar.xcodeproj -scheme BiciRadarWatch -configuration Release archive
```

## Account deletion

The App Store (Guideline 5.1.1(v)) and Google Play require apps with accounts to
offer in-app deletion. Profile shows **Cuenta → Eliminar cuenta** while a session
is active; it calls `DELETE /v1/me`, clears the local routine copy and signs out.

- The backend must delete the Auth0 identity with the Management API inside
  `DELETE /v1/me`. The client cannot do it, and a reviewer can sign in again to
  check that the account is really gone.
- Mention the path in `APP_REVIEW_NOTES`. See `docs/ACCOUNT_DELETION.md`.

## Firebase App Distribution

GitHub Actions can distribute installable internal builds directly to Firebase App Distribution:

- Android phone: debug APK
- Wear OS: debug APK when `FIREBASE_WEAR_ANDROID_APP_ID` is configured
- iOS: signed IPA for device installs

GitHub Actions does not upload simulator bundles to Firebase. Those remain GitHub artifacts:

- iOS Simulator: zipped `.app`
- watchOS Simulator: zipped `.app`

Repository secrets for CI distribution:

- `FIREBASE_SERVICE_ACCOUNT_JSON`
- `FIREBASE_ANDROID_APP_ID`
- `FIREBASE_WEAR_ANDROID_APP_ID` optional
- `FIREBASE_IOS_APP_ID`
- `APPLE_TEAM_ID`
- `APPLE_SIGNING_CERTIFICATE_P12_BASE64`
- `APPLE_SIGNING_CERTIFICATE_PASSWORD`
- `APPLE_PROVISIONING_PROFILE_BASE64`
- `APPLE_WIDGET_PROVISIONING_PROFILE_BASE64` (App Store production profile with Push Notifications enabled on `com.gcaguilar.biciradar.ios.widgets` for iOS 26 WidgetKit push; CI verifies the app/widget profiles grant `aps-environment=production`, match their bundle IDs, and match `APPLE_TEAM_ID` when set)
- `APPLE_KEYCHAIN_PASSWORD` optional

Repository variables:

- `FIREBASE_APP_DIST_GROUPS`
- `FIREBASE_APP_DIST_TESTERS`
- `APPLE_EXPORT_METHOD`
- `APPLE_SIGNING_CERTIFICATE_TYPE`

Recommended Apple export methods:

- `debugging` for development provisioning profiles
- `release-testing` for ad hoc style provisioning profiles

## Minimum QA

- Run `./tooling/project/run_smoke.sh wear <device>` on a Wear OS emulator or
  device before publishing Wear OS; it seeds a GBFS 3.0 city (Madrid by default)
  to cover the station parser regression that rejected the 0.24.0 update.
- Real location on Android, iPhone, Wear OS, and Apple Watch.
- Favorites synced between mobile and watch.
- Siri/App Shortcuts on Apple platforms.
- Android shortcuts and station lookup by name or number.
- Native routing to a station.
- Validate the configurable-radius fallback when there are no stations within the threshold.
