import { describe, expect, it } from 'vitest';
import { locales } from '../../lib/i18n';
import { getCityTripTip } from './city-trip-tips';

describe('pilot city trip tips', () => {
  it.each(locales)('provides localised, distinct instructions and primary sources (%s)', (locale) => {
    const madrid = getCityTripTip('madrid', locale);
    const barcelona = getCityTripTip('barcelona', locale);
    const zaragoza = getCityTripTip('zaragoza', locale);
    expect(madrid?.href).toBe('https://www.bicimad.com/bicimad');
    expect(barcelona?.href).toBe(locale === 'ca'
      ? 'https://www.bicing.barcelona/smou-app'
      : 'https://www.bicing.barcelona/es/smou-app');
    expect(zaragoza?.href).toBe('https://bizi.zaragoza.es/es/preguntas-frecuentes');
    const copy = [madrid, barcelona, zaragoza].map((tip) => tip?.body);
    expect(copy.every((body) => typeof body === 'string' && body.length > 50)).toBe(true);
    expect(new Set(copy).size).toBe(3);
  });

  it('does not add the pilot content to other city pages', () => {
    expect(getCityTripTip('valencia', 'es')).toBeUndefined();
  });
});
