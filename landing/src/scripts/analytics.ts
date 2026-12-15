import { getAnalyticsConfig } from '../lib/analytics/config';
import { configureAnalytics, trackEvent } from '../lib/analytics/client';
import { readAnalyticsConsent, subscribeToAnalyticsConsent } from '../lib/analytics/consent';
import {
  buildCityPageClickEvent,
  buildCtaClickEvent,
  buildFaqOpenEvent,
  buildPageViewEvent,
  buildScrollDepthEvent,
  buildStoreDownloadClickEvent,
  type PageContext,
} from '../lib/analytics/events';

interface AnalyticsConfigElement extends HTMLElement {
  dataset: DOMStringMap & {
    locale?: string;
    pageKind?: string;
    routeKey?: string;
    cityKey?: string;
  };
}

const LEGACY_STORAGE_KEYS = ['biciradar:utm'];

function cleanupLegacyStorage(): void {
  if (typeof window === 'undefined') return;
  for (const store of [window.localStorage, window.sessionStorage]) {
    try {
      for (const key of LEGACY_STORAGE_KEYS) {
        store.removeItem(key);
      }
    } catch {
      // Storage may be blocked; nothing else to clean.
    }
  }
}

function readPageContext(): PageContext {
  const element = document.querySelector<AnalyticsConfigElement>('[data-analytics-config]');
  const locale = element?.dataset.locale || 'es';
  const pageKind = element?.dataset.pageKind || 'home';
  const routeKey = element?.dataset.routeKey || pageKind;
  const cityKey = element?.dataset.cityKey || undefined;

  return { locale, pageKind, routeKey, ...(cityKey ? { cityKey } : {}) };
}

const config = getAnalyticsConfig();

if (config && typeof window !== 'undefined' && typeof document !== 'undefined') {
  cleanupLegacyStorage();

  const context = readPageContext();
  configureAnalytics(config);

  let pageViewSent = false;
  const firedMilestones = new Set<number>();

  const sendPageView = () => {
    if (pageViewSent || readAnalyticsConsent() !== 'granted') return;
    pageViewSent = true;
    trackEvent(buildPageViewEvent(context));
  };

  const onScroll = () => {
    if (readAnalyticsConsent() !== 'granted') return;
    const scrollable = document.documentElement.scrollHeight - window.innerHeight;
    if (scrollable <= 0) return;
    const percent = Math.round((window.scrollY / scrollable) * 100);

    for (const milestone of [25, 50, 75, 100] as const) {
      if (percent >= milestone && !firedMilestones.has(milestone)) {
        firedMilestones.add(milestone);
        trackEvent(buildScrollDepthEvent({ ...context, percent: String(milestone) }));
      }
    }
  };

  subscribeToAnalyticsConsent((consent) => {
    if (consent === 'granted') {
      sendPageView();
      onScroll();
    } else {
      // Allow a later re-grant on the same page to emit one fresh pageview.
      pageViewSent = false;
    }
  });

  if (readAnalyticsConsent() === 'granted') {
    sendPageView();
  }

  document.addEventListener('click', (event) => {
    const target = event.target instanceof Element ? event.target.closest('[data-track-event]') : null;
    if (!(target instanceof HTMLElement)) return;

    const eventName = target.dataset.trackEvent || '';
    const placement = target.dataset.trackPlacement || 'unknown';

    if (eventName === 'store_download_click') {
      const store = target.dataset.trackStore;
      if (store === 'app_store' || store === 'play_store') {
        trackEvent(buildStoreDownloadClickEvent({ ...context, store, placement }));
      }
      return;
    }

    if (eventName === 'city_page_click') {
      const cityKey = target.dataset.trackCityKey;
      if (cityKey) {
        trackEvent(buildCityPageClickEvent({ ...context, cityKey, placement }));
      }
      return;
    }

    if (eventName === 'cta_click') {
      const ctaId = target.dataset.trackCtaId;
      if (ctaId) {
        trackEvent(buildCtaClickEvent({ ...context, ctaId, placement }));
      }
      return;
    }

    // Backwards-compatible aliases for any old attributes left in markup.
    const legacyCtaIds: Record<string, string> = {
      hero_cta_click: 'hero_cta',
      footer_beta_click: 'footer_beta',
      github_click: 'github',
    };
    const legacyCtaId = legacyCtaIds[eventName];
    if (legacyCtaId) {
      trackEvent(buildCtaClickEvent({ ...context, ctaId: legacyCtaId, placement }));
    }
  });

  document.addEventListener(
    'toggle',
    (event) => {
      const target = event.target;
      if (!(target instanceof HTMLDetailsElement) || !target.open || !target.matches('[data-faq-item]')) {
        return;
      }
      const faqKey = target.dataset.faqKey;
      if (faqKey) {
        trackEvent(buildFaqOpenEvent({ ...context, faqKey }));
      }
    },
    true,
  );

  window.addEventListener('scroll', onScroll, { passive: true });
  onScroll();
}
