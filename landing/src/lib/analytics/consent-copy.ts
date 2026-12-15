import type { Locale } from '../../content/marketing/types';

export interface ConsentCopy {
  bannerAriaLabel: string;
  bannerTitle: string;
  bannerDescription: string;
  privacyLink: string;
  accept: string;
  reject: string;
  configure: string;
  settingsTitle: string;
  settingsDescription: string;
  analyticsLabel: string;
  enabled: string;
  disabled: string;
  save: string;
  revoke: string;
  close: string;
  footerPreferences: string;
}

export const PRIVACY_POLICY_URL = 'https://gcaguilar.github.io/biciradar-privacy-policy/';

export const consentCopy: Record<Locale, ConsentCopy> = {
  es: {
    bannerAriaLabel: 'Preferencias de analítica',
    bannerTitle: 'Tu privacidad importa',
    bannerDescription:
      'Usamos analítica opcional con PostHog Cloud EU para entender cómo se usa la web y mejorarla. No recogemos correos, nombres ni el contenido de formularios, y puedes cambiar tu decisión cuando quieras.',
    privacyLink: 'Política de privacidad',
    accept: 'Aceptar analítica',
    reject: 'Rechazar analítica',
    configure: 'Configurar',
    settingsTitle: 'Preferencias de analítica',
    settingsDescription:
      'La analítica es opcional. Si la rechazas, la web funciona exactamente igual y no se envían eventos de uso.',
    analyticsLabel: 'Analítica de producto (PostHog Cloud EU)',
    enabled: 'Activada',
    disabled: 'Desactivada',
    save: 'Aceptar analítica',
    revoke: 'Revocar consentimiento',
    close: 'Cerrar',
    footerPreferences: 'Preferencias de analítica',
  },
  en: {
    bannerAriaLabel: 'Analytics preferences',
    bannerTitle: 'Your privacy matters',
    bannerDescription:
      'We use optional analytics with PostHog Cloud EU to understand how the site is used and improve it. We do not collect emails, names, or form contents, and you can change your choice at any time.',
    privacyLink: 'Privacy policy',
    accept: 'Accept analytics',
    reject: 'Reject analytics',
    configure: 'Configure',
    settingsTitle: 'Analytics preferences',
    settingsDescription:
      'Analytics is optional. If you reject it, the site works exactly the same and no usage events are sent.',
    analyticsLabel: 'Product analytics (PostHog Cloud EU)',
    enabled: 'Enabled',
    disabled: 'Disabled',
    save: 'Accept analytics',
    revoke: 'Revoke consent',
    close: 'Close',
    footerPreferences: 'Analytics preferences',
  },
  ca: {
    bannerAriaLabel: "Preferències d'analítica",
    bannerTitle: 'La teva privacitat importa',
    bannerDescription:
      "Fem servir analítica opcional amb PostHog Cloud EU per entendre com es fa servir la web i millorar-la. No recollim correus, noms ni el contingut de formularis, i pots canviar la teva decisió quan vulguis.",
    privacyLink: 'Política de privadesa',
    accept: 'Acceptar analítica',
    reject: 'Rebutjar analítica',
    configure: 'Configurar',
    settingsTitle: "Preferències d'analítica",
    settingsDescription:
      "L'analítica és opcional. Si la rebutges, la web funciona exactament igual i no s'envien esdeveniments d'ús.",
    analyticsLabel: "Analítica de producte (PostHog Cloud EU)",
    enabled: 'Activada',
    disabled: 'Desactivada',
    save: 'Acceptar analítica',
    revoke: 'Revocar consentiment',
    close: 'Tancar',
    footerPreferences: "Preferències d'analítica",
  },
  gl: {
    bannerAriaLabel: 'Preferencias de analítica',
    bannerTitle: 'A túa privacidade importa',
    bannerDescription:
      'Usamos analítica opcional con PostHog Cloud EU para entender como se usa a web e melloral. Non recollemos correos, nomes nin o contido de formularios, e podes cambiar a túa decisión cando queiras.',
    privacyLink: 'Política de privacidade',
    accept: 'Aceptar analítica',
    reject: 'Rexeitar analítica',
    configure: 'Configurar',
    settingsTitle: 'Preferencias de analítica',
    settingsDescription:
      'A analítica é opcional. Se a rexeitas, a web funciona exactamente igual e non se envían eventos de uso.',
    analyticsLabel: 'Analítica de produto (PostHog Cloud EU)',
    enabled: 'Activada',
    disabled: 'Desactivada',
    save: 'Aceptar analítica',
    revoke: 'Revogar consentimento',
    close: 'Pechar',
    footerPreferences: 'Preferencias de analítica',
  },
  eu: {
    bannerAriaLabel: 'Analitika hobespenak',
    bannerTitle: 'Zure pribatutasuna garrantzitsua da',
    bannerDescription:
      'PostHog Cloud EU-rekin analitika aukerakoa erabiltzen dugu webgunea nola erabiltzen den ulertzeko eta hobetzeko. Ez ditugu biltzen posta elektronikoak, izenak edo inprimakien edukia, eta zure erabakia edozein momentuan aldatu dezakezu.',
    privacyLink: 'Pribatutasun politika',
    accept: 'Onartu analitika',
    reject: 'Ukatu analitika',
    configure: 'Konfiguratu',
    settingsTitle: 'Analitika hobespenak',
    settingsDescription:
      'Analitika aukerakoa da. Ukatzen baduzu, webguneak berdin funtzionatzen jarraituko du eta ez da erabilera gertaerarik bidaliko.',
    analyticsLabel: 'Produktu analitika (PostHog Cloud EU)',
    enabled: 'Aktibatuta',
    disabled: 'Desaktibatuta',
    save: 'Onartu analitika',
    revoke: 'Kendu baimena',
    close: 'Itxi',
    footerPreferences: 'Analitika hobespenak',
  },
};

export function getConsentCopy(locale: Locale): ConsentCopy {
  return consentCopy[locale] ?? consentCopy.es;
}
