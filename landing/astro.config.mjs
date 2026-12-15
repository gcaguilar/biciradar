import { defineConfig } from 'astro/config';
import tailwindcss from '@tailwindcss/vite';

function normalizeBasePath(basePath = '/') {
  const trimmed = basePath.trim();

  if (!trimmed || trimmed === '/') {
    return '/';
  }

  const withoutEdgeSlashes = trimmed.replace(/^\/+|\/+$/g, '');
  return withoutEdgeSlashes ? `/${withoutEdgeSlashes}` : '/';
}

const site = process.env.PUBLIC_SITE_URL?.trim() || 'https://biciradar.es';
const base = normalizeBasePath(process.env.PUBLIC_BASE_PATH ?? '/');

export default defineConfig({
  output: 'static',
  site,
  base,
  vite: {
    plugins: [tailwindcss()],
    build: {
      // Keep client scripts as external /_astro/ files so the strict CSP does
      // not need 'unsafe-inline' or per-build hashes.
      assetsInlineLimit: 0,
    },
  },
});
