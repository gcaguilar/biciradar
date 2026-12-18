export function normalizeCitySearch(value: string) {
  return value
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim();
}

export function matchesCitySearch(query: string, label: string) {
  const searchableLabel = normalizeCitySearch(label);
  const terms = normalizeCitySearch(query).split(' ').filter(Boolean);
  return terms.every((term) => searchableLabel.includes(term));
}
