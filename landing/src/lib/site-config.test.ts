import { describe, expect, it } from 'vitest';
import { locales } from './i18n';
import {
  appStoreUrlForLocale,
  cityStoreUrls,
  playStoreUrlForLocale,
  resolveCityStoreUrls,
} from './site-config';

const applePage = 'https://apps.apple.com/us/app/biciradar/id6760931316?ppid=example';

describe('city store links', () => {
  it.each(locales)('retains the general listings without a custom campaign (%s)', (locale) => {
    const expected = {
      appStoreHref: appStoreUrlForLocale(locale),
      playStoreHref: playStoreUrlForLocale(locale),
    };
    expect(cityStoreUrls('valencia', locale)).toEqual(expected);
    expect(resolveCityStoreUrls(locale, {
      apple: { url: applePage, verifiedLocales: [] },
      play: { listing: 'zaragoza-bizi', verifiedLocales: [] },
    })).toEqual(expected);
  });

  it.each([
    ['zaragoza', 'es', 'https://apps.apple.com/es/app/biciradar/id6760931316?ppid=ff9c51b5-dbc2-40e0-b12d-63d6b0ad1ef2'],
    ['madrid', 'es', 'https://apps.apple.com/es/app/biciradar/id6760931316?ppid=6ae9624a-2cc9-4826-b984-3f5b07eec888'],
    ['barcelona', 'es', 'https://apps.apple.com/es/app/biciradar/id6760931316?ppid=ac770d4d-70f0-44ec-b486-c17c4a774753'],
    ['barcelona', 'ca', 'https://apps.apple.com/es/app/biciradar/id6760931316?ppid=ac770d4d-70f0-44ec-b486-c17c4a774753&l=ca'],
  ] as const)('uses the verified Apple custom page for %s (%s)', (city, locale, expected) => {
    expect(cityStoreUrls(city, locale)).toEqual({
      appStoreHref: expected,
      playStoreHref: playStoreUrlForLocale(locale),
    });
  });

  it.each(locales)('retains the general Apple link for unverified city locales (%s)', (locale) => {
    if (locale !== 'es') {
      expect(cityStoreUrls('madrid', locale).appStoreHref).toBe(appStoreUrlForLocale(locale));
      expect(cityStoreUrls('zaragoza', locale).appStoreHref).toBe(appStoreUrlForLocale(locale));
    }
    if (locale !== 'es' && locale !== 'ca') {
      expect(cityStoreUrls('barcelona', locale).appStoreHref).toBe(appStoreUrlForLocale(locale));
    }
  });

  it('switches Apple independently and keeps the originally verified storefront URL', () => {
    expect(resolveCityStoreUrls('es', {
      apple: { url: applePage, verifiedLocales: ['es'] },
      play: { listing: 'zaragoza-bizi', verifiedLocales: [] },
    })).toEqual({ appStoreHref: applePage, playStoreHref: playStoreUrlForLocale('es') });
  });

  it('preserves Play package and language when adding an approved listing', () => {
    const links = resolveCityStoreUrls('ca', {
      apple: { url: applePage, verifiedLocales: [] },
      play: { listing: 'barcelona-bicing', verifiedLocales: ['ca'] },
    });
    const target = new URL(links.playStoreHref);
    expect(target.origin).toBe('https://play.google.com');
    expect(Object.fromEntries(target.searchParams)).toEqual({
      id: 'com.gcaguilar.biciradar',
      hl: 'ca',
      listing: 'barcelona-bicing',
    });
    expect(links.appStoreHref).toBe(appStoreUrlForLocale('ca'));
  });

  it('does not send unverified locales to a custom page on either store', () => {
    expect(resolveCityStoreUrls('en', {
      apple: { url: applePage, verifiedLocales: ['es'] },
      play: { listing: 'barcelona-bicing', verifiedLocales: ['es', 'ca'] },
    })).toEqual({
      appStoreHref: appStoreUrlForLocale('en'),
      playStoreHref: playStoreUrlForLocale('en'),
    });
  });
});
