interface WebMcpConfig {
  locale: string;
  homeHref: string;
  downloadSectionSelector: string;
  appStoreHref: string;
  playStoreHref: string;
  cityLinks: Array<{ key: string; href: string }>;
}

interface ModelContext {
  provideContext?: (context: { tools: unknown[] }) => Promise<void> | void;
  registerTool?: (...args: unknown[]) => Promise<void> | void;
}

const configElement = document.querySelector<HTMLElement>('[data-webmcp-config]');
const config = configElement?.dataset.webmcpConfig
  ? (JSON.parse(configElement.dataset.webmcpConfig) as WebMcpConfig)
  : null;
const modelContext =
  typeof navigator !== 'undefined'
    ? (navigator as Navigator & { modelContext?: ModelContext }).modelContext
    : undefined;

if (config && modelContext) {
  const cityHrefByKey = Object.fromEntries(
    config.cityLinks.map((city) => [city.key, new URL(city.href, window.location.origin).toString()]),
  );

  const tools = [
    {
      name: 'biciradar.get_page_context',
      description: 'Return the current BiciRadar landing-page context, including locale and store links.',
      inputSchema: {
        type: 'object',
        additionalProperties: false,
        properties: {},
      },
      execute: async () => ({
        locale: config.locale,
        homeUrl: new URL(config.homeHref, window.location.origin).toString(),
        storeLinks: {
          ios: config.appStoreHref,
          android: config.playStoreHref,
        },
      }),
    },
    {
      name: 'biciradar.list_supported_cities',
      description: 'List the city landing pages currently linked from the homepage.',
      inputSchema: {
        type: 'object',
        additionalProperties: false,
        properties: {},
      },
      execute: async () => ({
        cities: config.cityLinks.map((city) => ({
          key: city.key,
          url: cityHrefByKey[city.key],
        })),
      }),
    },
    {
      name: 'biciradar.open_city_page',
      description: 'Navigate to a BiciRadar city landing page.',
      inputSchema: {
        type: 'object',
        additionalProperties: false,
        required: ['cityKey'],
        properties: {
          cityKey: {
            type: 'string',
            enum: config.cityLinks.map((city) => city.key),
          },
        },
      },
      execute: async ({ cityKey }: { cityKey: string }) => {
        const targetUrl = cityHrefByKey[cityKey];
        if (!targetUrl) {
          throw new Error(`Unsupported city key: ${cityKey}`);
        }

        window.location.assign(targetUrl);
        return { ok: true, navigatedTo: targetUrl };
      },
    },
    {
      name: 'biciradar.focus_beta_signup',
      description: 'Scroll to the download section and optionally focus a platform link.',
      inputSchema: {
        type: 'object',
        additionalProperties: false,
        properties: {
          operatingSystem: {
            type: 'string',
            enum: ['ios', 'android', 'both'],
          },
        },
      },
      execute: async ({ operatingSystem }: { operatingSystem?: string } = {}) => {
        const section = document.querySelector(config.downloadSectionSelector);
        if (!(section instanceof HTMLElement)) {
          throw new Error('Download section not found.');
        }

        section.scrollIntoView({ behavior: 'smooth', block: 'start' });

        const targetLink =
          operatingSystem === 'android'
            ? section.querySelector('[data-track-store="play_store"]')
            : section.querySelector('[data-track-store="app_store"]');

        if (targetLink instanceof HTMLAnchorElement) {
          targetLink.focus({ preventScroll: true });
        }

        return { ok: true, focused: true };
      },
    },
    {
      name: 'biciradar.open_store_listing',
      description: 'Open the BiciRadar App Store or Google Play listing.',
      inputSchema: {
        type: 'object',
        additionalProperties: false,
        required: ['platform'],
        properties: {
          platform: {
            type: 'string',
            enum: ['ios', 'android'],
          },
        },
      },
      execute: async ({ platform }: { platform: string }) => {
        const targetUrl = platform === 'ios' ? config.appStoreHref : config.playStoreHref;
        window.location.assign(targetUrl);
        return { ok: true, navigatedTo: targetUrl };
      },
    },
  ];

  const registerTools = async () => {
    try {
      if (typeof modelContext.provideContext === 'function') {
        try {
          await modelContext.provideContext({ tools });
          return;
        } catch {
          // Fall through to the per-tool compatibility path.
        }
      }

      if (typeof modelContext.registerTool === 'function') {
        for (const tool of tools) {
          try {
            await modelContext.registerTool(tool);
          } catch {
            await modelContext.registerTool(
              tool.name,
              {
                description: tool.description,
                inputSchema: tool.inputSchema,
              },
              tool.execute,
            );
          }
        }
      }
    } catch (error) {
      console.error('WebMCP registration failed', error);
    }
  };

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', () => void registerTools(), { once: true });
  } else {
    void registerTools();
  }
}
