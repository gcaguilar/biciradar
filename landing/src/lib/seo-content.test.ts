import { describe, expect, it } from 'vitest';
import { getLocaleContent } from '../content/marketing';
import { renderHomeMarkdown } from './markdown';
import { buildHomeStructuredData, buildOrganizationSchema } from './structured-data';

describe('renderHomeMarkdown', () => {
  it('renders the Spanish homepage with canonical, sources and machine-readable links', () => {
    const markdown = renderHomeMarkdown('https://biciradar.es', '/');

    expect(markdown).toContain('# BiciRadar');
    expect(markdown).toContain('Canonical: https://biciradar.es/');
    expect(markdown).toContain('https://github.com/MobilityData/gbfs');
    expect(markdown).toContain('https://biciradar.es/sobre-biciradar/');
    expect(markdown).toContain('https://biciradar.es/AGENTS.md');
    expect(markdown).toContain('https://biciradar.es/llms.txt');
  });
});

describe('structured data', () => {
  it('gives WebSite, Organization and the app stable @id values', () => {
    const content = getLocaleContent('es');
    const entries = buildHomeStructuredData(content, 'https://biciradar.es', '/', 'https://biciradar.es/');
    const byType = new Map(entries.map((entry) => [entry['@type'], entry]));

    expect(byType.get('Organization')?.['@id']).toBe('https://biciradar.es/#organization');
    expect(byType.get('WebSite')?.['@id']).toBe('https://biciradar.es/#website');
    expect(byType.get('WebSite')?.publisher).toEqual({ '@id': 'https://biciradar.es/#organization' });
    expect(byType.get('SoftwareApplication')?.['@id']).toBe('https://biciradar.es/#app');
    expect(byType.get('FAQPage')?.['@id']).toBe('https://biciradar.es/#faq');
    expect(byType.get('Person')?.jobTitle).toBeTruthy();
    expect(Array.isArray(byType.get('SoftwareApplication')?.screenshot)).toBe(true);
  });

  it('publishes only truthful country-level organization address data', () => {
    const organization = buildOrganizationSchema('https://biciradar.es', '/');

    expect(organization.address).toEqual({
      '@type': 'PostalAddress',
      addressCountry: 'ES',
    });
    expect(organization.sameAs).toEqual(['https://github.com/gcaguilar/biciradar']);
  });
});
