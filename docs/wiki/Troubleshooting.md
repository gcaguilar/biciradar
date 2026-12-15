# Troubleshooting

## Voice command is not recognized

- Confirm the app is installed and updated.
- Say the full phrase including "Bici Radar".
- Retry with a simpler request first (for example nearest station).
- On Android, Assistant matching quality depends on the device and language model.

## Nearest station looks wrong

- Check location permission status in **Profile / Settings → Permissions**. If it was denied, use **Open settings** in the Nearby location banner or in Settings, or enable it from system settings.
- Disable battery saver for the app if background location refresh is restricted.
- Move to an open-sky area and retry.

## Favorites are missing

- Verify you are on the same account/session/device setup.
- Re-save Home/Work stations.
- On watch, ensure pairing/sync is active with iPhone.

## Data seems stale

- Pull to refresh (if available) or reopen the app.
- Network/provider feed may be delayed temporarily.

## Android emulator voice testing

The most reliable method is launching intents directly instead of natural voice capture.

## Website analytics (PostHog) are not showing visits

If you are validating the landing analytics:

- Analytics is optional and only loads after accepting the consent banner
  (or after enabling it from «Preferencias de analítica» in the footer).
- Before consenting there must be no requests to `eu.i.posthog.com` or
  `eu-assets.i.posthog.com` and no `ph_*` keys in storage.
- The public project token is configured in
  `landing/src/lib/analytics/config.ts` (project `358992`, EU Cloud) and can be
  overridden with `PUBLIC_POSTHOG_KEY`; an explicit empty value disables it.
- Verify the deployed domain is allowed in PostHog and that the project uses
  the EU region.
- Disable ad-blockers/privacy shields during testing.
- Check browser console and network tab for blocked script/CSP errors.
- If you use CSP, allow `'self'` plus the PostHog EU origins
  `https://eu.i.posthog.com` and `https://eu-assets.i.posthog.com` in
  `script-src` and `connect-src`, and keep the Trusted Types default policy
  used by the SDK's optional web-vitals extension.
