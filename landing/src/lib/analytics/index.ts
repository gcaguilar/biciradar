export type { PostHogRuntimeConfig } from './config';
export {
  DEFAULT_POSTHOG_HOST,
  DEFAULT_POSTHOG_KEY,
  DEFAULT_POSTHOG_UI_HOST,
  POSTHOG_PROJECT_ID,
  getAnalyticsConfig,
  resolveAnalyticsConfig,
} from './config';

export {
  ANALYTICS_CONSENT_EVENT,
  ANALYTICS_CONSENT_STORAGE_KEY,
  ANALYTICS_PREFERENCES_EVENT,
  openAnalyticsPreferences,
  parseAnalyticsConsent,
  readAnalyticsConsent,
  subscribeToAnalyticsConsent,
  subscribeToAnalyticsPreferences,
  writeAnalyticsConsent,
} from './consent';
export type { AnalyticsConsent, AnalyticsConsentChoice } from './consent';

export {
  configureAnalytics,
  initAnalytics,
  isAnalyticsClientReady,
  revokeAnalytics,
  sanitizeCaptureResult,
  sanitizeUrl,
  trackEvent,
} from './client';
export * from './events';
