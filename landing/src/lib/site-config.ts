import type { Locale } from '../content/marketing/types';
import type { CityKey } from '../content/marketing/types';

const APP_STORE_APP_ID = '6760931316';

const appStoreUrlByLocale: Record<Locale, string> = {
  es: `https://apps.apple.com/es/app/biciradar/id${APP_STORE_APP_ID}`,
  en: `https://apps.apple.com/us/app/biciradar/id${APP_STORE_APP_ID}`,
  ca: `https://apps.apple.com/es/app/biciradar/id${APP_STORE_APP_ID}`,
  gl: `https://apps.apple.com/es/app/biciradar/id${APP_STORE_APP_ID}`,
  eu: `https://apps.apple.com/es/app/biciradar/id${APP_STORE_APP_ID}`,
};

const cityToSystem: Record<CityKey, string> = {
  madrid: 'bicimad',
  barcelona: 'bicing',
  sevilla: 'sevici',
  valencia: 'valenbisi',
  zaragoza: 'bizi',
  bilbao: 'bilbao',
  leon: 'leon',
  valladolid: 'valladolid',
  palma: 'palma',
  las_palmas: 'laspalmas',
  a_coruna: 'acoruna',
  vitoria_gasteiz: 'vitoria',
  santander: 'santander',
};

const PLAY_PACKAGE = 'com.gcaguilar.biciradar';

const playStoreHl: Record<Locale, string> = {
  es: 'es',
  en: 'en',
  ca: 'ca',
  gl: 'gl',
  eu: 'eu',
};

export function appStoreUrlForLocale(locale: Locale): string {
  return appStoreUrlByLocale[locale];
}

export function playStoreUrlForLocale(locale: Locale): string {
  return `https://play.google.com/store/apps/details?id=${PLAY_PACKAGE}&hl=${playStoreHl[locale]}`;
}

type CityStoreListing = {
  apple?: { url: string; localizedUrls?: Partial<Record<Locale, string>>; verifiedLocales: readonly Locale[] };
  play?: { listing: string; verifiedLocales: readonly Locale[] };
};

// These IDs come from the store consoles, not the city slugs. Enable a locale
// only after the public storefront shows the city's custom copy. An HTTP 200
// alone is not sufficient: the store can fall back to the general listing.
const cityStoreListings: Partial<Record<CityKey, CityStoreListing>> = {
  zaragoza: {
    apple: {
      url: 'https://apps.apple.com/es/app/biciradar/id6760931316?ppid=ff9c51b5-dbc2-40e0-b12d-63d6b0ad1ef2',
      verifiedLocales: ['es'],
    },
    play: { listing: 'zaragoza-bizi', verifiedLocales: [] },
  },
  madrid: {
    apple: {
      url: 'https://apps.apple.com/es/app/biciradar/id6760931316?ppid=6ae9624a-2cc9-4826-b984-3f5b07eec888',
      verifiedLocales: ['es'],
    },
    play: { listing: 'madrid-bicimad', verifiedLocales: [] },
  },
  barcelona: {
    apple: {
      url: 'https://apps.apple.com/es/app/biciradar/id6760931316?ppid=ac770d4d-70f0-44ec-b486-c17c4a774753',
      localizedUrls: { ca: 'https://apps.apple.com/es/app/biciradar/id6760931316?ppid=ac770d4d-70f0-44ec-b486-c17c4a774753&l=ca' },
      verifiedLocales: ['es', 'ca'],
    },
    play: { listing: 'barcelona-bicing', verifiedLocales: [] },
  },
};

export function resolveCityStoreUrls(locale: Locale, custom?: CityStoreListing) {
  const appStoreHref = custom?.apple?.verifiedLocales.includes(locale)
    ? (custom.apple.localizedUrls?.[locale] ?? custom.apple.url)
    : appStoreUrlForLocale(locale);
  const playUrl = new URL(playStoreUrlForLocale(locale));
  if (custom?.play?.verifiedLocales.includes(locale)) {
    playUrl.searchParams.set('listing', custom.play.listing);
  }
  return { appStoreHref, playStoreHref: playUrl.toString() };
}

export function cityStoreUrls(cityKey: CityKey, locale: Locale) {
  return resolveCityStoreUrls(locale, cityStoreListings[cityKey]);
}

export function cityToDeepLink(cityKey: CityKey, locale: Locale): string {
  const system = cityToSystem[cityKey];
  return `biciradar://${system}?hl=${playStoreHl[locale]}`;
}

export { cityToSystem };

export const siteConfig = {
  siteName: 'BiciRadar',
  siteUrl: 'https://biciradar.es',
  supportEmail: 'soporte@biciradar.es',
  contactEmail: 'hola@biciradar.es',
  appStoreUrl: appStoreUrlByLocale.es,
  playStoreUrl: playStoreUrlForLocale('es'),
  githubUrl: 'https://github.com/gcaguilar/biciradar',
  contentLastModified: '2026-12-15',
} as const;
