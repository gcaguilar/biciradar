import type { Locale, LocaleContent } from '../content/marketing/types';
import type { CityKey } from '../content/marketing/types';
import { appStoreUrlForLocale, playStoreUrlForLocale, siteConfig } from './site-config';
import { getCityPageFaqItems } from './city-page-messaging';
import { absolutePageUrl, absoluteUrl } from '../utils/site';

export const siteAuthor = {
  name: 'Guillermo Castella',
  jobTitle: 'Desarrollador de software',
} as const;

function getRootUrl(site: URL | string, basePath: string) {
  return absolutePageUrl('/', site, basePath);
}

export function getStructuredDataIds(site: URL | string, basePath = '/') {
  const rootUrl = getRootUrl(site, basePath);
  return {
    organization: `${rootUrl}#organization`,
    website: `${rootUrl}#website`,
    software: `${rootUrl}#app`,
    author: `${rootUrl}#author`,
  };
}

export function buildOrganizationSchema(site: URL | string, basePath = '/') {
  const rootUrl = getRootUrl(site, basePath);
  const ids = getStructuredDataIds(site, basePath);

  return {
    '@context': 'https://schema.org',
    '@type': 'Organization',
    '@id': ids.organization,
    name: siteConfig.siteName,
    url: rootUrl,
    logo: absoluteUrl('/favicon.svg', site, basePath),
    email: siteConfig.contactEmail,
    contactPoint: {
      '@type': 'ContactPoint',
      email: siteConfig.supportEmail,
      contactType: 'customer support',
      availableLanguage: ['es', 'en'],
    },
    address: {
      '@type': 'PostalAddress',
      addressCountry: 'ES',
    },
    areaServed: 'ES',
    sameAs: [siteConfig.githubUrl],
    founder: { '@id': ids.author },
  };
}

export function buildAuthorSchema(site: URL | string, basePath = '/') {
  const rootUrl = getRootUrl(site, basePath);
  const ids = getStructuredDataIds(site, basePath);

  return {
    '@context': 'https://schema.org',
    '@type': 'Person',
    '@id': ids.author,
    name: siteAuthor.name,
    url: `${rootUrl}sobre-biciradar/`,
    jobTitle: siteAuthor.jobTitle,
    knowsAbout: [
      'bicicleta pública',
      'GBFS',
      'datos abiertos',
      'Kotlin Multiplatform',
      'aplicaciones móviles',
    ],
    sameAs: [siteConfig.githubUrl],
    worksFor: { '@id': ids.organization },
  };
}

export function buildWebsiteSchema(
  content: LocaleContent,
  site: URL | string,
  basePath = '/',
) {
  const rootUrl = getRootUrl(site, basePath);
  const ids = getStructuredDataIds(site, basePath);

  return {
    '@context': 'https://schema.org',
    '@type': 'WebSite',
    '@id': ids.website,
    name: content.metadata.siteName,
    url: rootUrl,
    inLanguage: content.locale,
    description: content.home.seo.description,
    publisher: { '@id': ids.organization },
  };
}

export function buildSoftwareApplicationSchema(
  content: LocaleContent,
  site: URL | string,
  basePath = '/',
) {
  const ids = getStructuredDataIds(site, basePath);
  const screenshots = [
    absoluteUrl('/screenshots/app-map.webp', site, basePath),
    absoluteUrl('/screenshots/app-nearby.webp', site, basePath),
  ];

  return {
    '@context': 'https://schema.org',
    '@type': 'SoftwareApplication',
    '@id': ids.software,
    name: 'BiciRadar',
    applicationCategory: 'TravelApplication',
    applicationSubCategory: 'Public bike availability',
    operatingSystem: 'iOS, Android, watchOS, Wear OS',
    inLanguage: content.locale,
    description: content.home.seo.description,
    url: getRootUrl(site, basePath),
    downloadUrl: [
      appStoreUrlForLocale(content.locale),
      playStoreUrlForLocale(content.locale),
    ],
    image: screenshots[0],
    screenshot: screenshots,
    featureList: content.home.solution.cards.map((card) => card.title),
    offers: { '@type': 'Offer', price: '0', priceCurrency: 'EUR' },
    publisher: { '@id': ids.organization },
    author: { '@id': ids.author },
  };
}

export function buildFaqSchema(
  items: Array<{ question: string; answer: string }>,
  pageUrl: string,
  site: URL | string,
  basePath = '/',
) {
  const ids = getStructuredDataIds(site, basePath);

  return {
    '@context': 'https://schema.org',
    '@type': 'FAQPage',
    '@id': `${pageUrl}#faq`,
    isPartOf: { '@id': ids.website },
    mainEntity: items.map((item) => ({
      '@type': 'Question',
      name: item.question,
      acceptedAnswer: {
        '@type': 'Answer',
        text: item.answer,
      },
    })),
  };
}

export function buildHomeStructuredData(
  content: LocaleContent,
  site: URL | string,
  basePath = '/',
  pageUrl = absolutePageUrl('/', site, basePath),
) {
  return [
    buildOrganizationSchema(site, basePath),
    buildAuthorSchema(site, basePath),
    buildWebsiteSchema(content, site, basePath),
    buildFaqSchema(content.home.faq.items, pageUrl, site, basePath),
    buildSoftwareApplicationSchema(content, site, basePath),
  ];
}

export function buildCityStructuredData(
  content: LocaleContent,
  cityKey: CityKey,
  pageTitle: string,
  pageDescription: string,
  locale: Locale,
  canonicalPath: string,
  site: URL | string,
  basePath = '/',
) {
  const pageUrl = absolutePageUrl(canonicalPath, site, basePath);
  const homeUrl = absolutePageUrl(locale === 'es' ? '/' : `/${locale}/`, site, basePath);
  const ids = getStructuredDataIds(site, basePath);
  const city = content.cityPages[cityKey];
  const faqItems = getCityPageFaqItems(content, cityKey);

  return [
    buildOrganizationSchema(site, basePath),
    buildWebsiteSchema(content, site, basePath),
    {
      '@context': 'https://schema.org',
      '@type': 'WebPage',
      '@id': `${pageUrl}#webpage`,
      name: pageTitle,
      description: pageDescription,
      inLanguage: locale,
      url: pageUrl,
      isPartOf: { '@id': ids.website },
      breadcrumb: { '@id': `${pageUrl}#breadcrumb` },
      publisher: { '@id': ids.organization },
    },
    {
      '@context': 'https://schema.org',
      '@type': 'BreadcrumbList',
      '@id': `${pageUrl}#breadcrumb`,
      itemListElement: [
        {
          '@type': 'ListItem',
          position: 1,
          name: content.metadata.siteName,
          item: homeUrl,
        },
        {
          '@type': 'ListItem',
          position: 2,
          name: city.title,
          item: pageUrl,
        },
      ],
    },
    buildFaqSchema(faqItems, pageUrl, site, basePath),
  ];
}
