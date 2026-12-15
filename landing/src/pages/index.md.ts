import type { APIRoute } from 'astro';
import { renderHomeMarkdown } from '../lib/markdown';

export const prerender = true;

export const GET: APIRoute = ({ site }) => {
  const body = renderHomeMarkdown(site, import.meta.env.BASE_URL);

  return new Response(body, {
    headers: {
      'Content-Type': 'text/markdown; charset=utf-8',
    },
  });
};
