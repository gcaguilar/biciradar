const loadAnalytics = () => {
  if (document.querySelector('script[data-website-id="f6f1d487-ffc6-43d8-a627-fb6c43c601e4"]')) {
    return;
  }

  const analyticsUrl = 'https://cloud.umami.is/script.js';
  const trustedTypes = (
    window as typeof window & {
      trustedTypes?: {
        createPolicy: (
          name: string,
          rules: { createScriptURL: (input: string) => string },
        ) => { createScriptURL: (input: string) => string };
      };
    }
  ).trustedTypes;
  const scriptUrl = trustedTypes
    ? trustedTypes
        .createPolicy('biciradar-analytics', { createScriptURL: (input) => input })
        .createScriptURL(analyticsUrl)
    : analyticsUrl;

  const script = document.createElement('script');
  script.src = scriptUrl;
  script.defer = true;
  script.setAttribute('data-website-id', 'f6f1d487-ffc6-43d8-a627-fb6c43c601e4');
  document.head.append(script);
};

if ('requestIdleCallback' in window) {
  window.requestIdleCallback(loadAnalytics, { timeout: 2500 });
} else {
  window.addEventListener('load', () => window.setTimeout(loadAnalytics, 1), { once: true });
}
