import type { CityKey, Locale } from '../../content/marketing/types';

/**
 * Central event dictionary for the BiciRadar landing page.
 *
 * Every payload is built here and validated by `sanitizeAnalyticsPayload`.
 * Properties are short stable tokens/enums; localized copy, free text, emails,
 * URLs and query strings are never valid property values.
 */

export type AnalyticsEventValue = string | number | boolean | null | undefined;
export type AnalyticsPageKind = 'home' | 'city' | 'info' | 'contact' | 'companion';
export type AnalyticsLocale = Locale;
export type AnalyticsCityKey = CityKey;
export type AnalyticsStore = 'app_store' | 'play_store';
export type AnalyticsCtaId =
  | 'header_download'
  | 'hero_cta'
  | 'footer_beta'
  | 'github'
  | 'city_final_beta';
export type AnalyticsScrollMilestone = '25' | '50' | '75' | '100';

export type AnalyticsTrackedEventName =
  | 'page_view'
  | 'cta_click'
  | 'store_download_click'
  | 'city_page_click'
  | 'faq_open'
  | 'scroll_depth';

type AllowedPayloadKey =
  | 'locale'
  | 'page_kind'
  | 'route_key'
  | 'city_key'
  | 'placement'
  | 'store'
  | 'cta_id'
  | 'faq_key'
  | 'percent';

export type AnalyticsEventPayload = Partial<Record<AllowedPayloadKey, AnalyticsEventValue>>;

export type AnalyticsTrackedEvent = {
  name: AnalyticsTrackedEventName;
  payload?: AnalyticsEventPayload;
};

export type AnalyticsEventDefinition = {
  name: AnalyticsTrackedEventName;
  description: string;
  allowedProperties: readonly AllowedPayloadKey[];
  requiredProperties: readonly AllowedPayloadKey[];
  privacy: 'anonymous_aggregate';
};

export const ANALYTICS_EVENT_CATALOG: Record<AnalyticsTrackedEventName, AnalyticsEventDefinition> = {
  page_view: {
    name: 'page_view',
    description: 'Custom product view of a landing page with semantic page context.',
    allowedProperties: ['locale', 'page_kind', 'route_key', 'city_key'],
    requiredProperties: ['locale', 'page_kind', 'route_key'],
    privacy: 'anonymous_aggregate',
  },
  cta_click: {
    name: 'cta_click',
    description: 'A call to action or navigation CTA was clicked.',
    allowedProperties: ['locale', 'page_kind', 'route_key', 'city_key', 'cta_id', 'placement'],
    requiredProperties: ['locale', 'page_kind', 'route_key', 'cta_id', 'placement'],
    privacy: 'anonymous_aggregate',
  },
  store_download_click: {
    name: 'store_download_click',
    description: 'An App Store or Google Play download link was clicked.',
    allowedProperties: ['locale', 'page_kind', 'route_key', 'city_key', 'store', 'placement'],
    requiredProperties: ['locale', 'page_kind', 'route_key', 'store', 'placement'],
    privacy: 'anonymous_aggregate',
  },
  city_page_click: {
    name: 'city_page_click',
    description: 'A link to a city landing page was clicked.',
    allowedProperties: ['locale', 'page_kind', 'route_key', 'city_key', 'placement'],
    requiredProperties: ['locale', 'page_kind', 'route_key', 'city_key', 'placement'],
    privacy: 'anonymous_aggregate',
  },
  faq_open: {
    name: 'faq_open',
    description: 'A FAQ item was opened, identified by stable key instead of its text.',
    allowedProperties: ['locale', 'page_kind', 'route_key', 'city_key', 'faq_key'],
    requiredProperties: ['locale', 'page_kind', 'route_key', 'faq_key'],
    privacy: 'anonymous_aggregate',
  },
  scroll_depth: {
    name: 'scroll_depth',
    description: 'A page scroll depth milestone was reached.',
    allowedProperties: ['locale', 'page_kind', 'route_key', 'city_key', 'percent'],
    requiredProperties: ['locale', 'page_kind', 'route_key', 'percent'],
    privacy: 'anonymous_aggregate',
  },
};

const ALL_ALLOWED_PAYLOAD_KEYS = Object.values(ANALYTICS_EVENT_CATALOG).flatMap(
  (definition) => definition.allowedProperties,
);
const ALLOWED_KEYS_BY_EVENT = Object.fromEntries(
  Object.entries(ANALYTICS_EVENT_CATALOG).map(([name, definition]) => [
    name,
    new Set<string>(definition.allowedProperties),
  ]),
) as unknown as Record<AnalyticsTrackedEventName, ReadonlySet<string>>;

const EMAIL_PATTERN = /[^\s@]+@[^\s@]+\.[^\s@]+/;
const SAFE_TOKEN_PATTERN = /^[\p{L}\p{N}][\p{L}\p{N}_.:-]{0,63}$/u;
const LONG_DIGITS_PATTERN = /\d{8,}/;
const TOKEN_PREFIX_PATTERN = /^(phc|phx|sk|pk|rk|ghp|gho|github_pat|bearer)[_-]/i;

const CITY_KEYS = new Set<string>([
  'madrid',
  'barcelona',
  'sevilla',
  'valencia',
  'zaragoza',
  'bilbao',
  'murcia',
  'leon',
  'valladolid',
  'palma',
  'las_palmas',
  'a_coruna',
  'gijon',
  'vitoria_gasteiz',
  'pamplona',
  'castellon',
  'santander',
  'girona',
  'gran_canaria',
]);

const ENUM_PROPERTY_VALUES: Partial<Record<AllowedPayloadKey, ReadonlySet<string>>> = {
  locale: new Set(['es', 'en', 'ca', 'gl', 'eu']),
  page_kind: new Set(['home', 'city', 'info', 'contact', 'companion']),
  city_key: CITY_KEYS,
  store: new Set(['app_store', 'play_store']),
  cta_id: new Set(['header_download', 'hero_cta', 'footer_beta', 'github', 'city_final_beta']),
  percent: new Set(['25', '50', '75', '100']),
};

const ALL_ALLOWED_PAYLOAD_KEY_SET = new Set<string>(ALL_ALLOWED_PAYLOAD_KEYS);

function isValidToken(value: string): boolean {
  if (value.length === 0 || value.length > 64) return false;
  if (EMAIL_PATTERN.test(value)) return false;
  if (SAFE_TOKEN_PATTERN.test(value) === false) return false;
  if (LONG_DIGITS_PATTERN.test(value)) return false;
  if (TOKEN_PREFIX_PATTERN.test(value)) return false;
  return true;
}

export function sanitizeAnalyticsPayload(
  payload: AnalyticEventPayloadLike | undefined,
  eventName?: AnalyticsTrackedEventName,
): AnalyticsEventPayload {
  if (!payload || typeof payload !== 'object') {
    return {};
  }

  const allowedForEvent = eventName
    ? ALLOWED_KEYS_BY_EVENT[eventName]
    : ALL_ALLOWED_PAYLOAD_KEY_SET;
  if (!allowedForEvent) {
    return {};
  }

  const sanitized: AnalyticsEventPayload = {};

  for (const [key, value] of Object.entries(payload)) {
    if (!allowedForEvent.has(key)) continue;
    if (value === null || value === undefined) continue;

    if (typeof value !== 'string') continue;
    const trimmed = value.trim();
    if (!isValidToken(trimmed)) continue;

    const enumValues = ENUM_PROPERTY_VALUES[key as AllowedPayloadKey];
    if (enumValues && !enumValues.has(trimmed)) continue;

    sanitized[key as AllowedPayloadKey] = trimmed;
  }

  return sanitized;
}

type AnalyticEventPayloadLike = Record<string, unknown>;

function basePayload(context: PageContext): AnalyticsEventPayload {
  return {
    locale: context.locale,
    page_kind: context.pageKind,
    route_key: context.routeKey,
    ...(context.cityKey ? { city_key: context.cityKey } : {}),
  };
}

function buildEvent(
  name: AnalyticsTrackedEventName,
  payload: AnalyticEventPayloadLike,
): AnalyticsTrackedEvent {
  return { name, payload: sanitizeAnalyticsPayload(payload, name) };
}

export interface PageContext {
  locale: AnalyticsLocale | string;
  pageKind: AnalyticsPageKind | string;
  routeKey: string;
  cityKey?: AnalyticsCityKey | string;
}

export function buildPageViewEvent(context: PageContext): AnalyticsTrackedEvent {
  return buildEvent('page_view', basePayload(context));
}

export function buildCtaClickEvent(
  input: PageContext & { ctaId: AnalyticsCtaId | string; placement: string },
): AnalyticsTrackedEvent {
  return buildEvent('cta_click', {
    ...basePayload(input),
    cta_id: input.ctaId,
    placement: input.placement,
  });
}

export function buildStoreDownloadClickEvent(
  input: PageContext & { store: AnalyticsStore | string; placement: string },
): AnalyticsTrackedEvent {
  return buildEvent('store_download_click', {
    ...basePayload(input),
    store: input.store,
    placement: input.placement,
  });
}

export function buildCityPageClickEvent(
  input: PageContext & { cityKey: AnalyticsCityKey | string; placement: string },
): AnalyticsTrackedEvent {
  return buildEvent('city_page_click', {
    ...basePayload(input),
    city_key: input.cityKey,
    placement: input.placement,
  });
}

export function buildFaqOpenEvent(
  input: PageContext & { faqKey: string },
): AnalyticsTrackedEvent {
  return buildEvent('faq_open', {
    ...basePayload(input),
    faq_key: input.faqKey,
  });
}

export function buildScrollDepthEvent(
  input: PageContext & { percent: AnalyticsScrollMilestone | string },
): AnalyticsTrackedEvent {
  return buildEvent('scroll_depth', {
    ...basePayload(input),
    percent: input.percent,
  });
}
