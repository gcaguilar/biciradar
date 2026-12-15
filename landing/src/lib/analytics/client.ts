/**
 * PostHog lifecycle for the static landing page.
 *
 * The SDK is imported only after explicit consent, and every capture is
 * guarded again at send time. `before_send` is the final redaction barrier:
 * it strips query strings/fragments from URLs, removes person-data keys and
 * drops queued events once consent has been revoked.
 */

import type { CaptureResult, PostHog, PostHogConfig } from 'posthog-js';
import type { PostHogRuntimeConfig } from './config';
import {
  readAnalyticsConsent,
  subscribeToAnalyticsConsent,
  type AnalyticsConsentChoice,
} from './consent';
import { sanitizeAnalyticsPayload, type AnalyticsTrackedEvent } from './events';

type MutableCaptureResult = {
  event: string;
  properties?: Record<string, unknown>;
  $set?: Record<string, unknown>;
  $set_once?: Record<string, unknown>;
};

const DENIED_PROPERTY_KEYS = new Set([
  'q',
  'query',
  'search',
  'input',
  'value',
  'email',
  'e-mail',
  'name',
  'first_name',
  'last_name',
  'password',
  'passwd',
  'phone',
  'telephone',
  'mobile',
  'token',
  'secret',
  'api_key',
  'apikey',
  'authorization',
  'credit_card',
  'card_number',
  'nif',
  'nie',
  'dni',
  'address',
  '$set',
  '$set_once',
  '$initial_person_info',
  '$ip',
]);

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const MAX_SANITIZE_DEPTH = 5;
const DEFAULT_POSTHOG_ASSET_ORIGIN = 'https://eu-assets.i.posthog.com';
const CAMPAIGN_PROPERTY_PATTERN = /(utm_|gclid|fbclid|msclkid|mc_|_hs|session_entry_)/i;
const EXTRA_DENIED_AUTOMATIC_KEYS = new Set([
  '$raw_user_agent',
  '$initial_person_info',
  '$ip',
]);
let trustedTypesPolicyRegistered = false;

type TrustedTypesPolicy = {
  createScriptURL: (input: string) => string;
};

type TrustedTypesWindow = Window & {
  trustedTypes?: {
    createPolicy: (
      name: string,
      rules: { createScriptURL: (input: string) => string },
    ) => TrustedTypesPolicy;
  };
};

/**
 * PostHog loads its optional web-vitals extension with a dynamically created
 * <script>. Our nginx CSP requires Trusted Types for script sinks, so register
 * the `default` policy allowed by the CSP and restrict it to the PostHog hosts.
 * No script is created before consent; this only runs inside initAnalytics().
 */
function ensureTrustedTypesPolicy(runtime: PostHogRuntimeConfig): void {
  if (trustedTypesPolicyRegistered || typeof window === 'undefined') {
    return;
  }

  const trustedTypes = (window as TrustedTypesWindow).trustedTypes;
  if (!trustedTypes?.createPolicy) {
    return;
  }

  trustedTypesPolicyRegistered = true;

  const allowedOrigins = new Set<string>([
    new URL(runtime.host).origin,
    new URL(DEFAULT_POSTHOG_ASSET_ORIGIN).origin,
  ]);

  try {
    trustedTypes.createPolicy('default', {
      createScriptURL: (input: string) => {
        try {
          const url = new URL(input, window.location.href);
          if (allowedOrigins.has(url.origin)) {
            return url.toString();
          }
        } catch {
          // Fall through to the rejection below.
        }
        throw new TypeError('Blocked untrusted script URL');
      },
    });
  } catch {
    // Another script may have registered the default policy already.
  }
}

let client: PostHog | null = null;
let sdk: PostHog | null = null;
let sdkInitialized = false;
let sdkToken: string | null = null;
let initPromise: Promise<PostHog | null> | null = null;
let runtimeConfig: PostHogRuntimeConfig | null = null;
let consentListenerActive = false;
let lastHandledConsent: AnalyticsConsentChoice | null = null;
let needsRegrantPageview = false;

export function configureAnalytics(runtime: PostHogRuntimeConfig | null): void {
  const runtimeChanged = runtime !== runtimeConfig;
  runtimeConfig = runtime;

  if (typeof window === 'undefined' || !runtime) {
    return;
  }

  if (!consentListenerActive) {
    subscribeToAnalyticsConsent(handleConsentChange);
    consentListenerActive = true;
  }

  if (runtimeChanged) {
    reconcileCurrentConsent();
  }
}

function applyConsentToSdk(consent: AnalyticsConsentChoice): void {
  if (consent === 'granted') {
    if (runtimeConfig) {
      void initAnalytics(runtimeConfig);
    }
    return;
  }
  revokeAnalytics();
}

function handleConsentChange(consent: AnalyticsConsentChoice): void {
  if (consent === lastHandledConsent) {
    return;
  }
  lastHandledConsent = consent;
  applyConsentToSdk(consent);
}

function reconcileCurrentConsent(): void {
  const consent = readAnalyticsConsent();
  if (consent === 'unknown') {
    return;
  }
  lastHandledConsent = consent;
  applyConsentToSdk(consent);
}

function isUrlProperty(key: string): boolean {
  const lower = key.toLowerCase();
  return (
    lower.includes('url') ||
    lower.includes('href') ||
    lower.includes('pathname') ||
    lower.endsWith('referrer') ||
    lower.startsWith('$initial_ref')
  );
}

/** Keeps origin + path, drops query strings, fragments and userinfo. */
export function sanitizeUrl(value: string): string {
  try {
    const url = new URL(value, 'http://biciradar.local');
    const origin = url.origin === 'http://biciradar.local' ? '' : url.origin;
    return `${origin}${url.pathname}`;
  } catch {
    return '';
  }
}

function sanitizeValue(key: string, value: unknown, depth: number): unknown {
  if (value === null || value === undefined) {
    return undefined;
  }

  if (typeof value === 'string') {
    if (EMAIL_PATTERN.test(value.trim())) {
      return undefined;
    }
    return isUrlProperty(key) ? sanitizeUrl(value) : value;
  }

  if (typeof value === 'number' || typeof value === 'boolean') {
    return value;
  }

  if (depth >= MAX_SANITIZE_DEPTH) {
    return undefined;
  }

  if (Array.isArray(value)) {
    return value
      .map((entry) => sanitizeValue(key, entry, depth + 1))
      .filter((entry) => entry !== undefined);
  }

  if (typeof value === 'object') {
    return sanitizeProperties(value as Record<string, unknown>, depth + 1);
  }

  return undefined;
}

function sanitizeProperties(
  properties: Record<string, unknown> | undefined,
  depth = 0,
): Record<string, unknown> | undefined {
  if (!properties) {
    return undefined;
  }

  const sanitized: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(properties)) {
    const lowerKey = key.toLowerCase();
    if (
      DENIED_PROPERTY_KEYS.has(lowerKey) ||
      EXTRA_DENIED_AUTOMATIC_KEYS.has(lowerKey) ||
      CAMPAIGN_PROPERTY_PATTERN.test(key)
    ) {
      continue;
    }
    const next = sanitizeValue(key, value, depth);
    if (next !== undefined) {
      sanitized[key] = next;
    }
  }

  return Object.keys(sanitized).length > 0 ? sanitized : undefined;
}

/** Final redaction barrier applied by the SDK immediately before delivery. */
export function sanitizeCaptureResult(event: CaptureResult): CaptureResult | null {
  // A revoke can happen while events are waiting in the SDK's internal queue.
  // Dropping them here, as well as in trackEvent(), prevents a flush after
  // consent withdrawal from sending queued events.
  if (readAnalyticsConsent() !== 'granted') {
    return null;
  }

  const mutable = event as unknown as MutableCaptureResult;
  // The SDK stores the project API key in `properties.token`. `token` is on the
  // denylist for caller-supplied data, but dropping the SDK's own key makes
  // PostHog reject every event, so carry it through the redaction untouched.
  const projectToken = mutable.properties?.token;
  mutable.properties = sanitizeProperties(mutable.properties) ?? {};
  if (typeof projectToken === 'string' && projectToken) {
    mutable.properties.token = projectToken;
  }

  // BiciRadar never sets person properties. Dropping $set/$set_once closes the
  // only path by which a person profile could be enriched from an event.
  delete mutable.$set;
  delete mutable.$set_once;

  return event;
}

function buildPostHogConfig(runtime: PostHogRuntimeConfig): Partial<PostHogConfig> {
  return {
    api_host: runtime.host,
    ui_host: runtime.uiHost,
    defaults: '2026-08-30',
    autocapture: false,
    capture_pageview: 'history_change',
    capture_pageleave: 'if_capture_pageview',
    save_campaign_params: false,
    save_referrer: false,
    capture_dead_clicks: false,
    rageclick: false,
    capture_exceptions: false,
    capture_heatmaps: false,
    capture_performance: {
      web_vitals: true,
      network_timing: false,
      web_vitals_allowed_metrics: ['LCP', 'INP', 'CLS'],
    },
    disable_session_recording: true,
    disable_surveys: true,
    disable_conversations: true,
    disable_product_tours: true,
    disable_web_experiments: true,
    logs: { captureConsoleLogs: false },
    advanced_disable_flags: true,
    internal_or_test_user_hostname: null,
    person_profiles: 'never',
    opt_out_capturing_by_default: true,
    persistence: 'localStorage',
    debug: false,
    before_send: sanitizeCaptureResult,
  };
}

function clearPostHogPersistence(): void {
  if (typeof window === 'undefined') {
    return;
  }

  const isPostHogKey = (key: string) => {
    const lower = key.toLowerCase();
    return lower.includes('posthog') || lower.startsWith('ph_');
  };

  for (const store of [window.localStorage, window.sessionStorage]) {
    try {
      const keys = Array.from({ length: store.length }, (_, index) => store.key(index));
      for (const key of keys) {
        if (key && isPostHogKey(key)) {
          store.removeItem(key);
        }
      }
    } catch {
      // Storage may be blocked; opt-out still prevents further captures.
    }
  }

  try {
    for (const cookie of document.cookie.split(';')) {
      const name = cookie.split('=')[0]?.trim();
      if (name && isPostHogKey(name)) {
        document.cookie = `${name}=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/`;
      }
    }
  } catch {
    // Ignore cookie access failures.
  }
}

function clearSdkConsentKey(): void {
  const token = sdkToken ?? runtimeConfig?.key;
  if (typeof window === 'undefined' || !token) {
    return;
  }

  const key = `__ph_opt_in_out_${token}`;
  try {
    window.localStorage.removeItem(key);
  } catch {
    // Storage may be blocked; opt-out still prevents further captures.
  }
  try {
    document.cookie = `${key}=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/`;
  } catch {
    // Ignore cookie access failures.
  }
}

export function isAnalyticsClientReady(): boolean {
  return client !== null;
}

export async function initAnalytics(runtime: PostHogRuntimeConfig): Promise<PostHog | null> {
  if (typeof window === 'undefined' || readAnalyticsConsent() !== 'granted') {
    return null;
  }

  sdkToken = runtime.key;
  if (client) {
    return client;
  }

  if (initPromise) {
    return initPromise;
  }

  initPromise = (async () => {
    try {
      ensureTrustedTypesPolicy(runtime);

      if (!sdk) {
        const { default: posthog } = await import('posthog-js');
        sdk = posthog;
      }

      if (readAnalyticsConsent() !== 'granted') {
        return null;
      }

      if (!sdkInitialized) {
        sdk.init(runtime.key, buildPostHogConfig(runtime));
        sdkInitialized = true;
      } else {
        // A previous revoke disabled persistence; re-enable it before starting
        // a fresh anonymous identity and opting back in.
        sdk.set_config({ disable_persistence: false });
        sdk.reset(true);
      }

      if (readAnalyticsConsent() !== 'granted') {
        return null;
      }

      sdk.opt_in_capturing({ captureEventName: false });
      client = sdk;

      if (needsRegrantPageview) {
        client.capture('$pageview');
        needsRegrantPageview = false;
      }

      return client;
    } catch {
      client = null;
      return null;
    } finally {
      initPromise = null;
    }
  })();

  return initPromise;
}

export function revokeAnalytics(): void {
  const activeClient = client ?? (sdk && sdkInitialized ? sdk : null);
  const hadActiveSession = client !== null || sdkInitialized;
  if (activeClient) {
    try {
      // Disable persistence before reset so the debounced persistence write
      // (defaults >= 2026-05-30 uses 250 ms) cannot recreate PostHog keys after
      // our cleanup below.
      activeClient.set_config({ disable_persistence: true });
      activeClient.opt_out_capturing();
      activeClient.reset(true);
    } catch {
      // Best effort: the consent flag already blocks future trackEvent calls.
    }
  }

  client = null;
  initPromise = null;
  clearPostHogPersistence();
  clearSdkConsentKey();
  if (typeof window !== 'undefined') {
    // Belt-and-braces for SDK versions that still flush a trailing persistence
    // write after reset/revoke.
    window.setTimeout(() => {
      clearPostHogPersistence();
      clearSdkConsentKey();
    }, 500);
  }
  if (hadActiveSession) {
    needsRegrantPageview = true;
  }
}

function captureWhenReady(name: string, payload: ReturnType<typeof sanitizeAnalyticsPayload>): void {
  if (typeof window === 'undefined' || readAnalyticsConsent() !== 'granted') {
    return;
  }

  if (!client && !initPromise && runtimeConfig) {
    void initAnalytics(runtimeConfig);
  }

  if (client && !client.has_opted_out_capturing()) {
    client.capture(name, payload);
    return;
  }

  if (initPromise) {
    void initPromise.then((instance) => {
      if (
        instance &&
        readAnalyticsConsent() === 'granted' &&
        !instance.has_opted_out_capturing()
      ) {
        instance.capture(name, payload);
      }
    });
  }
}

export function trackEvent(event: AnalyticsTrackedEvent): void {
  captureWhenReady(event.name, sanitizeAnalyticsPayload(event.payload, event.name));
}
