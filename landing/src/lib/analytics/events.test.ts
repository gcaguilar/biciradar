import { describe, expect, it } from 'vitest';
import {
  ANALYTICS_EVENT_CATALOG,
  buildCityPageClickEvent,
  buildCtaClickEvent,
  buildFaqOpenEvent,
  buildPageViewEvent,
  buildScrollDepthEvent,
  buildStoreDownloadClickEvent,
  sanitizeAnalyticsPayload,
} from './events';

const context = { locale: 'es', pageKind: 'home', routeKey: 'home' };

describe('landing analytics event catalog', () => {
  it('defines required properties as a subset of allowed properties', () => {
    for (const definition of Object.values(ANALYTICS_EVENT_CATALOG)) {
      for (const required of definition.requiredProperties) {
        expect(definition.allowedProperties).toContain(required);
      }
    }
  });

  it('builds page and interaction events with semantic context', () => {
    expect(buildPageViewEvent(context)).toEqual({
      name: 'page_view',
      payload: { locale: 'es', page_kind: 'home', route_key: 'home' },
    });

    expect(
      buildPageViewEvent({ locale: 'en', pageKind: 'city', routeKey: 'city_page', cityKey: 'madrid' }),
    ).toEqual({
      name: 'page_view',
      payload: {
        locale: 'en',
        page_kind: 'city',
        route_key: 'city_page',
        city_key: 'madrid',
      },
    });

    expect(
      buildStoreDownloadClickEvent({ ...context, store: 'app_store', placement: 'hero_ios' }),
    ).toEqual({
      name: 'store_download_click',
      payload: {
        locale: 'es',
        page_kind: 'home',
        route_key: 'home',
        store: 'app_store',
        placement: 'hero_ios',
      },
    });

    expect(
      buildCtaClickEvent({ ...context, ctaId: 'footer_beta', placement: 'footer' }),
    ).toEqual({
      name: 'cta_click',
      payload: {
        locale: 'es',
        page_kind: 'home',
        route_key: 'home',
        cta_id: 'footer_beta',
        placement: 'footer',
      },
    });

    expect(
      buildCityPageClickEvent({ ...context, cityKey: 'madrid', placement: 'home_featured' }),
    ).toEqual({
      name: 'city_page_click',
      payload: {
        locale: 'es',
        page_kind: 'home',
        route_key: 'home',
        city_key: 'madrid',
        placement: 'home_featured',
      },
    });

    expect(buildFaqOpenEvent({ ...context, faqKey: 'home_0' })).toEqual({
      name: 'faq_open',
      payload: {
        locale: 'es',
        page_kind: 'home',
        route_key: 'home',
        faq_key: 'home_0',
      },
    });

    expect(buildScrollDepthEvent({ ...context, percent: '75' })).toEqual({
      name: 'scroll_depth',
      payload: {
        locale: 'es',
        page_kind: 'home',
        route_key: 'home',
        percent: '75',
      },
    });
  });

  it('drops free text, emails, URLs, IDs, secrets and unknown keys', () => {
    expect(
      sanitizeAnalyticsPayload(
        {
          locale: 'es',
          page_kind: 'home',
          route_key: 'home',
          placement: 'hero_ios',
          faq_key: 'home pregunta privada',
          query: 'texto libre',
          email: 'persona@example.com',
          url: 'https://biciradar.es/ciudad?utm_source=x',
          station_id: '401',
          token: 'phc_secret',
          cta_id: 'not_a_real_cta',
          faq_open: 'yes',
        },
        'faq_open',
      ),
    ).toEqual({
      locale: 'es',
      page_kind: 'home',
      route_key: 'home',
    });

    expect(
      sanitizeAnalyticsPayload(
        {
          locale: 'es',
          page_kind: 'home',
          route_key: 'home',
          placement: 'hero; drop table',
          store: 'play_store',
        },
        'store_download_click',
      ),
    ).toEqual({
      locale: 'es',
      page_kind: 'home',
      route_key: 'home',
      store: 'play_store',
    });

    const hostile = buildFaqOpenEvent({
      ...context,
      faqKey: 'persona@example.com',
    });
    expect(hostile.payload).toEqual({
      locale: 'es',
      page_kind: 'home',
      route_key: 'home',
    });
  });
});
