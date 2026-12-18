import { describe, expect, it } from 'vitest';
import { matchesCitySearch } from './city-search';

describe('city finder', () => {
  it('matches either the place name or the network', () => {
    expect(matchesCitySearch('BiZi', 'Zaragoza · Bizi')).toBe(true);
    expect(matchesCitySearch('Zarago', 'Zaragoza · Bizi')).toBe(true);
    expect(matchesCitySearch('bizi zaragoza', 'Zaragoza · Bizi')).toBe(true);
    expect(matchesCitySearch('valenbisi', 'Zaragoza · Bizi')).toBe(false);
  });

  it('ignores accents, case, punctuation and extra spaces', () => {
    expect(matchesCitySearch('  A CORUNA  ', 'A Coruña · Bicicoruña')).toBe(true);
    expect(matchesCitySearch('gasteiz vitoria', 'Vitoria-Gasteiz · Vitoria')).toBe(true);
  });

  it('requires all words and restores the list when the query is empty', () => {
    expect(matchesCitySearch('barcelona bizi', 'Barcelona · Bicing')).toBe(false);
    expect(matchesCitySearch('', 'Barcelona · Bicing')).toBe(true);
  });
});
