# BiciRadar landing

Astro static site for <https://biciradar.es>. The normal deployment is GitHub
Pages (`.github/workflows/deploy-landing.yml`); the Docker image is an
alternative Coolify/self-hosted target.

## Container image

The `Dockerfile` is a two-stage build:

- **build**: Node 26 builds `dist/` as the unprivileged `node` user. npm install
  scripts are disabled because the current dependency tree does not need them.
- **runtime**: the official `nginx:alpine` image serves the static output as
  UID/GID `101` and listens on port `8080`. `nginx.conf`
  replaces the root-based defaults so PID, logs and temp files live under
  `/tmp`. No packages are added; both stages upgrade the base image's zlib to
  the patched Alpine package.

Build and run locally:

```bash
docker build -t biciradar-landing .

docker run --rm \
  --name biciradar-landing \
  -p 127.0.0.1:8080:8080 \
  --read-only \
  --tmpfs /tmp:rw,noexec,nosuid,size=16m \
  --cap-drop ALL \
  --security-opt no-new-privileges:true \
  biciradar-landing
```

Open <http://127.0.0.1:8080/>.

The `--read-only` mode is supported because nginx writes its PID and temporary
files under `/tmp`; no other path needs to be writable.

## Coolify / reverse proxy

- Use container port **8080**, not 80.
- Use `http://127.0.0.1:8080/` as the health-check URL.
- Do not override the container user to `root` and do not add
  `NET_BIND_SERVICE`; the image is already rootless.
- Terminate TLS at the edge. The image sends HSTS and security headers, but the
  proxy must preserve them.

## Security notes

- Base images use floating major tags (`node:26-alpine`, `nginx:alpine`). The
  Docker Dependabot ecosystem remains configured in
  `.github/dependabot.yml`.
- Runtime: UID/GID `101`, no new runtime packages (only `apk upgrade zlib`),
  nginx version disclosure disabled, strict CSP and hardening headers enabled,
  only `GET`/`HEAD` allowed, dotfiles denied, request bodies limited, autoindex
  disabled.
- Build: unprivileged `node` user and `npm ci --ignore-scripts`.
- Client JavaScript is emitted as external `/_astro/*.js` chunks (Vite
  `assetsInlineLimit: 0`) so `script-src` does not need `'unsafe-inline'`.
  JSON-LD stays as an inline data block. Fonts are self-hosted from
  `src/assets/fonts`, so no Google Fonts or un-hashed third-party stylesheet is
  loaded. Trusted Types is enabled; the PostHog SDK is loaded lazily as a local
  Vite chunk after analytics consent and registers the CSP-allowed `default`
  policy only for its EU asset hosts.
- Behind Cloudflare or another TLS proxy, plain-HTTP requests are redirected to
  HTTPS. Cloudflare's `CF-Visitor` scheme takes precedence over
  `X-Forwarded-Proto` because a proxy behind Cloudflare (for example Cloudflare
  Tunnel to Coolify/Traefik) can rewrite the latter to `http` for its internal
  hop; fall back to `X-Forwarded-Proto` when `CF-Visitor` is absent. HSTS
  includes `includeSubDomains` and `preload`.
- `/index.md` is generated at build time and served when the homepage is
  requested with `Accept: text/markdown`; `public/AGENTS.md` and
  `/.well-known/agent-card.json` provide agent discovery metadata.
- Contact and support emails are upgraded client-side by an external script so
  Cloudflare's email obfuscation does not rewrite them into `/cdn-cgi/` links.
- `.dockerignore` keeps VCS data, environment files, build output, tests,
  `node_modules`, design sources, and email previews out of the build context.

## Dependency overrides

`package.json` pins `css-select` to `^7` and `css-what` to `^8.1.0` through
`overrides`. Astro pulls them in indirectly via `svgo@4.1.0`, whose own ranges
(`css-select@^6`, `css-what@^7`) resolve to versions with moderate advisory
findings (`GHSA-4x64-245j-54h4` and the css-what parser/stack advisories). The
patched releases are API-compatible with `svgo`; the Dockerfile and CI still
install the same tree with `npm ci`, and `bun.lock` carries the same versions.
Revisit the overrides when Astro ships a `svgo` release that depends on them
directly. Run `npm audit` after touching them; it must stay at zero findings.

## Analytics and consent

The landing site uses **PostHog Cloud EU** (project `358992`) only after an
explicit analytics opt-in. No SDK, script or storage write happens before the
visitor chooses in the consent banner; rejecting or revoking keeps the site
functional and clears PostHog's local persistence.

- Configuration: `src/lib/analytics/config.ts`. The public project ingestion
  token is compiled into the static build and can be overridden with
  `PUBLIC_POSTHOG_KEY` (`PUBLIC_POSTHOG_HOST`, `PUBLIC_POSTHOG_UI_HOST`); an
  explicit empty key disables analytics for preview/staging builds.
- Consent: `src/lib/analytics/consent.ts`, stored in
  `biciradar:analytics-consent:v1`. The banner and preferences dialog live in
  `src/components/marketing/AnalyticsConsent.astro`; the footer exposes a
  permanent preferences button.
- Events and privacy: `src/lib/analytics/events.ts` is an allowlist-based
  catalog (no free text, query strings, emails or field content).
  `src/lib/analytics/client.ts` enables no autocapture/session recording/
  heatmaps/person profiles and redacts payloads in `before_send`.
- CSP (`default.conf`): allows only `'self'` and the PostHog EU origins
  (`https://eu.i.posthog.com`, `https://eu-assets.i.posthog.com`) in
  `script-src`/`connect-src`, plus the Trusted Types `default` policy used by
  the SDK's optional web-vitals extension. GitHub Pages does not apply nginx
  headers; the strict CSP and security headers apply to the Docker/Coolify
  deployment.
- The legacy Umami loader and the pre-consent `biciradar:utm` storage were
  removed. The privacy policy at
  <https://gcaguilar.github.io/biciradar-privacy-policy/> documents PostHog Cloud
  EU, approximate GeoIP, the optional consent and withdrawal from «Preferencias
  de analítica».
