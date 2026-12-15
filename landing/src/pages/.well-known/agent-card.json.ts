import type { APIRoute } from 'astro';
import packageJson from '../../../package.json';
import { absolutePageUrl, resolveSiteUrl } from '../../utils/site';

export const prerender = true;

export const GET: APIRoute = ({ site }) => {
  const siteUrl = resolveSiteUrl(site);
  const homeUrl = absolutePageUrl('/', siteUrl, import.meta.env.BASE_URL);

  return Response.json(
    {
      name: 'BiciRadar',
      description:
        'Public website for BiciRadar, an app that shows public bike and dock availability from official open-data feeds in Spanish cities.',
      url: homeUrl,
      version: packageJson.version,
      protocolVersion: '0.3.0',
      provider: {
        organization: 'BiciRadar',
        url: homeUrl,
      },
      capabilities: {
        streaming: false,
        pushNotifications: false,
        stateTransitionHistory: false,
      },
      defaultInputModes: ['text/plain'],
      defaultOutputModes: ['text/plain', 'text/markdown', 'text/html'],
      skills: [
        {
          id: 'homepage',
          name: 'BiciRadar overview',
          description: 'Spanish homepage with product overview, official data sources and FAQ.',
          tags: ['biciradar', 'bike-sharing', 'spain', 'gbfs', 'open-data'],
          examples: ['What is BiciRadar?', 'Which cities and bike systems are covered?'],
          inputModes: ['text/plain'],
          outputModes: ['text/plain', 'text/html'],
        },
      ],
    },
    {
      headers: {
        'Content-Type': 'application/json; charset=utf-8',
      },
    },
  );
};
