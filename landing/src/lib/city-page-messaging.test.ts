import { describe, expect, it } from 'vitest';
import { cityKeys, getLocaleContent, locales } from '../content/marketing';
import { getCityPageFaqItems, getCityPageMessaging } from './city-page-messaging';

describe('city page messaging', () => {
  it('aligns the main city pages with the queries from Search Console', () => {
    const cases = [
      ['es', 'barcelona', 'Bicing cerca de mí'],
      ['es', 'madrid', 'BiciMAD cerca de mí'],
      ['es', 'zaragoza', 'Bizi Zaragoza'],
      ['es', 'sevilla', 'Sevici cerca de mí'],
      ['es', 'valencia', 'Valenbisi cerca de mí'],
      ['en', 'barcelona', 'Bicing check'],
      ['en', 'madrid', 'BiciMAD check'],
      ['en', 'sevilla', 'Sevici check'],
      ['en', 'valencia', 'Valenbisi check'],
      ['en', 'zaragoza', 'Bizi check'],
    ] as const;

    for (const [locale, cityKey, expected] of cases) {
      const content = getLocaleContent(locale);
      const messaging = getCityPageMessaging(locale, cityKey, content.cityPages[cityKey]);

      expect(messaging.seoTitle).toContain(expected);
      expect(messaging.seoDescription).toContain(locale === 'en' ? 'real time' : 'tiempo real');
      expect(messaging.availability.title).toContain(locale === 'en' ? 'Live' : 'en tiempo real');
      expect(messaging.availability.cards).toHaveLength(3);
    }
  });

  it('keeps metadata within useful length limits and adds availability FAQ everywhere', () => {
    for (const locale of locales) {
      const content = getLocaleContent(locale);

      for (const cityKey of cityKeys) {
        const city = content.cityPages[cityKey];
        const messaging = getCityPageMessaging(locale, cityKey, city);
        const pageTitle = `${messaging.seoTitle} | ${content.common.citySeoTitleSuffix}`;

        expect(pageTitle.length).toBeLessThanOrEqual(70);
        expect(messaging.seoDescription.length).toBeLessThanOrEqual(175);
        expect(messaging.availability.cards).toHaveLength(3);
        expect(messaging.extraFaq.length).toBeGreaterThanOrEqual(3);
        expect(messaging.otherCitiesTitle.trim().length).toBeGreaterThan(0);

        const faqItems = getCityPageFaqItems(content, cityKey);
        expect(faqItems.length).toBe(
          content.home.faq.items.length + city.faq.length + messaging.extraFaq.length,
        );
        const questions = faqItems.map((item) => item.question);
        expect(new Set(questions).size).toBe(questions.length);
      }
    }
  });

  it('answers the BiciMAD unlock query honestly on the Madrid page', () => {
    const content = getLocaleContent('es');
    const faq = getCityPageFaqItems(content, 'madrid');

    expect(faq.some((item) => item.question.includes('desanclar una BiciMAD'))).toBe(true);
  });
});
