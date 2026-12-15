import { describe, expect, it } from 'vitest';
import {
  DEFAULT_POSTHOG_HOST,
  DEFAULT_POSTHOG_KEY,
  DEFAULT_POSTHOG_UI_HOST,
  POSTHOG_PROJECT_ID,
  resolveAnalyticsConfig,
} from './config';

describe('analytics runtime configuration', () => {
  it('stays disabled outside production builds', () => {
    expect(resolveAnalyticsConfig({ PROD: false, PUBLIC_POSTHOG_KEY: 'phc_test' })).toBeNull();
    expect(resolveAnalyticsConfig({})).toBeNull();
  });

  it('uses the configured EU project token by default in production', () => {
    expect(resolveAnalyticsConfig({ PROD: true })).toEqual({
      key: DEFAULT_POSTHOG_KEY,
      host: DEFAULT_POSTHOG_HOST,
      uiHost: DEFAULT_POSTHOG_UI_HOST,
    });
    expect(DEFAULT_POSTHOG_KEY.startsWith('phc_')).toBe(true);
    expect(POSTHOG_PROJECT_ID).toBe('358992');
  });

  it('allows an explicit key override and explicit opt-out', () => {
    expect(resolveAnalyticsConfig({ PROD: true, PUBLIC_POSTHOG_KEY: 'phc_override' })?.key).toBe(
      'phc_override',
    );
    expect(resolveAnalyticsConfig({ PROD: true, PUBLIC_POSTHOG_KEY: '  ' })).toBeNull();
  });

  it('accepts only https ingestion hosts', () => {
    expect(
      resolveAnalyticsConfig({
        PROD: true,
        PUBLIC_POSTHOG_KEY: 'phc_test',
        PUBLIC_POSTHOG_HOST: 'https://ingest.example.net/path',
        PUBLIC_POSTHOG_UI_HOST: 'https://app.example.net/path',
      }),
    ).toEqual({
      key: 'phc_test',
      host: 'https://ingest.example.net',
      uiHost: 'https://app.example.net',
    });

    expect(
      resolveAnalyticsConfig({
        PROD: true,
        PUBLIC_POSTHOG_KEY: 'phc_test',
        PUBLIC_POSTHOG_HOST: 'http://insecure.example.net',
      }),
    ).toBeNull();
  });
});
