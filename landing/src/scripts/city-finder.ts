import { matchesCitySearch } from '../lib/city-search';

for (const root of document.querySelectorAll<HTMLElement>('[data-city-finder]')) {
  const controls = root.querySelector<HTMLElement>('[data-city-filter-controls]');
  const input = root.querySelector<HTMLInputElement>('[data-city-filter-input]');
  const status = root.querySelector<HTMLElement>('[data-city-filter-status]');
  const empty = root.querySelector<HTMLElement>('[data-city-filter-empty]');
  if (!controls || !input || !status || !empty) continue;

  const resultsTemplate = root.dataset.resultsTemplate ?? '';
  const noResults = empty.textContent?.trim() ?? '';
  const groups = Array.from(root.querySelectorAll<HTMLElement>('[data-city-filter-group]')).map((element) => ({
    element,
    entries: Array.from(element.querySelectorAll<HTMLElement>('[data-city-filter-label]')),
  }));
  const filterCities = (query: string) => {
    let count = 0;
    for (const { element, entries } of groups) {
      let visible = 0;
      for (const entry of entries) {
        const match = matchesCitySearch(query, entry.dataset.cityFilterLabel ?? '');
        entry.hidden = !match;
        if (match) visible++;
      }
      element.hidden = visible === 0;
      count += visible;
    }
    empty.hidden = count !== 0;
    const message = count === 0 ? noResults : resultsTemplate.replace('{count}', String(count));
    if (status.textContent !== message) status.textContent = message;
  };

  input.addEventListener('input', () => filterCities(input.value));
  // Progressive enhancement: links are visible if this script never loads.
  controls.hidden = false;
  filterCities(input.value);
}
