/**
 * PostHog Cloud EU configuration for the static landing site.
 *
 * The project token is a public browser ingestion key (not a secret) and is
 * overridable through `PUBLIC_POSTHOG_KEY`. An empty explicit value disables
 * analytics for staging/preview builds. Development and test builds never
 * resolve a runtime config.
 */

export type PostHogRuntimeConfig = {
  key: string;
  host: string;
  uiHost: string;
};

export const DEFAULT_POSTHOG_KEY = 'phc_siCa7CbsjRQN73pTGZ5oJGhCmJPLg6PbJg2uJUZXZevh';
export const POSTHOG_PROJECT_ID = '358992';
export const DEFAULT_POSTHOG_HOST = 'https://eu.i.posthog.com';
export const DEFAULT_POSTHOG_UI_HOST = 'https://eu.posthog.com';

export type AnalyticsConfigEnv = {
  PROD?: boolean;
  PUBLIC_POSTHOG_KEY?: string;
  PUBLIC_POSTHOG_HOST?: string;
  PUBLIC_POSTHOG_UI_HOST?: string;
};

function resolveHttpsOrigin(value: string | undefined, fallback: string): string | null {
  const candidate = value?.trim() || fallback;

  try {
    const url = new URL(candidate);
    return url.protocol === 'https:' ? url.origin : null;
  } catch {
    return null;
  }
}

export function resolveAnalyticsConfig(env: AnalyticsConfigEnv): PostHogRuntimeConfig | null {
  // Development, preview and test runs must never report to a real project.
  if (!env.PROD) {
    return null;
  }

  // `undefined` uses the configured public project token; an explicitly empty
  // value lets a staging/preview build opt out completely.
  const key = env.PUBLIC_POSTHOG_KEY === undefined
    ? DEFAULT_POSTHOG_KEY
    : env.PUBLIC_POSTHOG_KEY.trim();
  if (!key) {
    return null;
  }

  const host = resolveHttpsOrigin(env.PUBLIC_POSTHOG_HOST, DEFAULT_POSTHOG_HOST);
  const uiHost = resolveHttpsOrigin(env.PUBLIC_POSTHOG_UI_HOST, DEFAULT_POSTHOG_UI_HOST);

  if (!host || !uiHost) {
    return null;
  }

  return { key, host, uiHost };
}

export function getAnalyticsConfig(): PostHogRuntimeConfig | null {
  const env = import.meta.env;

  return resolveAnalyticsConfig({
    PROD: env.PROD,
    PUBLIC_POSTHOG_KEY: typeof env.PUBLIC_POSTHOG_KEY === 'string' ? env.PUBLIC_POSTHOG_KEY : undefined,
    PUBLIC_POSTHOG_HOST: typeof env.PUBLIC_POSTHOG_HOST === 'string' ? env.PUBLIC_POSTHOG_HOST : undefined,
    PUBLIC_POSTHOG_UI_HOST: typeof env.PUBLIC_POSTHOG_UI_HOST === 'string' ? env.PUBLIC_POSTHOG_UI_HOST : undefined,
  });
}
