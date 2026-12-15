import { getLocaleContent } from '../content/marketing';
import { appStoreUrlForLocale, playStoreUrlForLocale, siteConfig } from './site-config';
import { absolutePageUrl, absoluteUrl } from '../utils/site';

export function renderHomeMarkdown(site: URL | string, basePath = '/') {
  const content = getLocaleContent('es');
  const home = content.home;
  const homeUrl = absolutePageUrl('/', site, basePath);
  const aboutUrl = absolutePageUrl('/sobre-biciradar/', site, basePath);
  const editorialUrl = absolutePageUrl('/politica-editorial/', site, basePath);
  const contactUrl = absolutePageUrl('/contacto/', site, basePath);
  const llmsUrl = absoluteUrl('/llms.txt', site, basePath);
  const agentsUrl = absoluteUrl('/AGENTS.md', site, basePath);

  return `# ${content.metadata.siteName}

> ${home.seo.description}

Canonical: ${homeUrl}

## ${home.hero.title}

${home.hero.description}

- ${home.hero.microcopy}
${home.hero.trust.map((item) => `- ${item}`).join('\n')}

## ${home.solution.title}

${home.solution.intro}

${home.solution.cards.map((card) => `- **${card.title}**: ${card.description}`).join('\n')}

${home.solution.note}

## ${home.showcase.title}

${home.showcase.intro}

${home.showcase.items.map((item) => `- **${item.title}**: ${item.description}`).join('\n')}

## ${home.howItWorks.title}

${home.howItWorks.steps.map((step) => `${step.number}. **${step.title}**: ${step.description}`).join('\n')}

## ${home.cities.title}

${home.cities.description}

${home.cities.items.map((city) => `- ${city.name} · ${city.system}: ${city.description}`).join('\n')}

${home.cities.moreLabel}

## ${home.sources.title}

${home.sources.intro}

${home.sources.standards.map((item) => `- [${item.label}](${item.href}): ${item.description}`).join('\n')}

${home.sources.systemsLabel}: ${home.sources.systems.map((system) => `[${system.label}](${system.href})`).join(', ')}

${home.sources.editorialNote}

- [${home.sources.aboutLabel}](${aboutUrl})
- [${home.sources.editorialLabel}](${editorialUrl})

## ${home.faq.title}

${home.faq.items.map((item) => `### ${item.question}\n\n${item.answer}`).join('\n\n')}

## ${home.midCta.title}

${home.midCta.description}

- [${home.midCta.primaryCta.label}](${appStoreUrlForLocale('es')})
- [${home.midCta.secondaryCta.label}](${playStoreUrlForLocale('es')})

## Contacto y proyecto

- Contacto: ${contactUrl}
- Código abierto: ${siteConfig.githubUrl}
- Descripción para agentes: ${agentsUrl}
- Resumen LLM: ${llmsUrl}
`;
}
