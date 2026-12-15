import type {
  CityKey,
  CityPageContent,
  FaqItemContent,
  Locale,
  LocaleContent,
} from '../content/marketing/types';

export type AvailabilityIcon = 'pin' | 'clock' | 'star' | 'bell';

export interface CityAvailabilityCard {
  icon: AvailabilityIcon;
  title: string;
  description: string;
}

export interface CityAvailabilityContent {
  kicker: string;
  title: string;
  intro: string;
  cards: CityAvailabilityCard[];
}

export interface CityPageMessaging {
  title: string;
  description: string;
  seoTitle: string;
  seoDescription: string;
  availability: CityAvailabilityContent;
  extraFaq: FaqItemContent[];
  otherCitiesTitle: string;
}

const brandByCity: Partial<Record<CityKey, string>> = {
  madrid: 'BiciMAD',
  barcelona: 'Bicing',
  sevilla: 'Sevici',
  valencia: 'Valenbisi',
  zaragoza: 'Bizi',
};

function getCityName(badge: string) {
  const [cityName = badge] = badge.split(' · ');
  return cityName.trim();
}

function esMessaging(cityKey: CityKey, cityName: string, brand?: string): CityPageMessaging {
  const isZaragoza = cityKey === 'zaragoza';
  const systemForTitle = brand && isZaragoza ? `Bizi ${cityName}` : brand;

  const extraFaq: FaqItemContent[] = [
    {
      question: `¿Cómo consulto la disponibilidad de ${brand ?? 'la bici pública'} cerca de mí?`,
      answer: `Abre BiciRadar, elige ${cityName} y activa tu ubicación. Verás la estación más cercana con bicis y la más cercana con huecos libres, con distancia y ruta a un toque.`,
    },
    {
      question: `¿Dónde veo el mapa de ${brand ?? `la bici pública de ${cityName}`} en tiempo real?`,
      answer:
        'En la pantalla principal de BiciRadar tienes el mapa con la disponibilidad actualizada desde los datos abiertos oficiales y la hora de la última actualización.',
    },
    {
      question: `¿Cada cuánto se actualizan los datos de ${brand ?? 'la bici pública'}?`,
      answer: `BiciRadar usa los datos abiertos oficiales de ${brand ?? 'cada sistema'} y muestra la marca de tiempo de la última actualización. La frecuencia depende de cada operador; si hay retraso, verás la última información disponible.`,
    },
  ];

  if (cityKey === 'madrid') {
    extraFaq.push({
      question: '¿Cómo desanclar una BiciMAD?',
      answer:
        'El desbloqueo, el desanclaje y el pago se hacen desde la base o la app oficial de BiciMAD. BiciRadar no gestiona alquileres: solo consulta la disponibilidad de bicis y huecos para que sepas a qué estación ir.',
    });
  }

  return {
    title: brand
      ? isZaragoza
        ? `Bizi en ${cityName}: mira bicis y huecos antes de salir`
        : `${brand} cerca de mí: mira bicis y huecos antes de salir`
      : `Bici pública en ${cityName}: mira bicis y huecos antes de salir`,
    description: brand
      ? `Consulta en tiempo real la disponibilidad de ${brand} en ${cityName}: encuentra la estación más cercana con bicis o huecos y evita desvíos antes de salir.`
      : `Consulta en tiempo real la disponibilidad de la bici pública en ${cityName}: encuentra la estación más cercana con bicis o huecos y evita desvíos antes de salir.`,
    seoTitle: systemForTitle
      ? isZaragoza
        ? `${systemForTitle}: bicis y huecos en tiempo real`
        : `${systemForTitle} cerca de mí: bicis y huecos en tiempo real`
      : `${cityName}: bicis y huecos en tiempo real`,
    seoDescription: brand
      ? isZaragoza
        ? `Consulta en tiempo real las estaciones de Bizi en ${cityName}: bicis y huecos cerca de ti, estación más cercana, mapa y avisos. Gratis en iOS y Android.`
        : `Mira en tiempo real qué estaciones de ${brand} tienen bicis y huecos cerca de ti en ${cityName}. Estación más cercana, mapa y avisos. Gratis en iOS y Android.`
      : `Consulta en tiempo real las estaciones de bici pública en ${cityName}: bicis y huecos cerca de ti, mapa y avisos antes de salir. Gratis en iOS y Android.`,
    availability: {
      kicker: 'Disponibilidad en tiempo real',
      title: brand
        ? `Disponibilidad de ${brand} en ${cityName} en tiempo real`
        : `Disponibilidad de la bici pública en ${cityName} en tiempo real`,
      intro: brand
        ? `BiciRadar te enseña la disponibilidad de ${brand} en ${cityName} con datos abiertos oficiales: la estación más cercana con bicis, la más cercana con huecos libres y la hora de la última actualización. Así decides antes de bajar a la calle.`
        : `BiciRadar te enseña la disponibilidad de la bici pública en ${cityName} con datos abiertos oficiales: la estación más cercana con bicis, la más cercana con huecos libres y la hora de la última actualización. Así decides antes de bajar a la calle.`,
      cards: [
        {
          icon: 'pin',
          title: 'Cerca de mí',
          description:
            'Con tu ubicación, la app separa la estación más cercana con bicis de la más cercana con huecos para devolver.',
        },
        {
          icon: 'clock',
          title: 'En tiempo real',
          description: brand
            ? `Consulta la disponibilidad actualizada de ${brand} y la hora de la última actualización antes de salir.`
            : `Consulta la disponibilidad actualizada de la bici pública en ${cityName} y la hora de la última actualización antes de salir.`,
        },
        {
          icon: 'star',
          title: 'Mapa, favoritas y avisos',
          description:
            'Guarda Casa, Trabajo y tus estaciones favoritas, mira el mapa y recibe avisos si tu estación se queda sin bicis o sin huecos.',
        },
      ],
    },
    extraFaq,
    otherCitiesTitle: 'Otras ciudades con bici pública',
  };
}

function enMessaging(cityKey: CityKey, cityName: string, brand?: string): CityPageMessaging {
  const extraFaq: FaqItemContent[] = [
    {
      question: `How do I check ${brand ?? 'public bike'} availability near me?`,
      answer: `Open BiciRadar, choose ${cityName} and enable your location. You will see the nearest station with bikes and the nearest with free docks, with distance and directions in one tap.`,
    },
    {
      question: `Where can I see the live ${brand ?? `${cityName} public bike`} map?`,
      answer:
        'The main screen in BiciRadar shows the map with availability updated from official open data and the time of the last update.',
    },
    {
      question: `How often is ${brand ?? 'public bike'} data updated?`,
      answer: `BiciRadar uses the official open data published for ${brand ?? 'each system'} and shows the last update timestamp. Frequency depends on each operator; if there is a delay, you will see the latest available information.`,
    },
  ];

  if (cityKey === 'madrid') {
    extraFaq.push({
      question: 'How do I undock a BiciMAD?',
      answer:
        'Unlocking, undocking and payment are handled at the docking point or in the official BiciMAD app. BiciRadar does not manage rentals: it only checks bike and dock availability so you know which station to head to.',
    });
  }

  return {
    title: brand
      ? `${brand} check: live bikes and docks in ${cityName}`
      : `Public bike share in ${cityName}: check live bikes and docks`,
    description: brand
      ? `Check ${brand} availability in real time in ${cityName}: find the nearest station with bikes or free docks and avoid wasted trips before you leave.`
      : `Check live public bike availability in ${cityName}: find the nearest station with bikes or free docks and avoid wasted trips before you leave.`,
    seoTitle: brand
      ? `${brand} check: live bikes & docks in ${cityName}`
      : `${cityName} bike share: live bikes & docks`,
    seoDescription: brand
      ? `Check ${brand} availability in real time: find the nearest station with bikes or free docks in ${cityName}, see the map and set alerts. Free on iOS and Android.`
      : `Check live public bike availability in ${cityName}: find bikes and free docks near you, see the map and set alerts before you leave. Free on iOS and Android.`,
    availability: {
      kicker: 'Live availability',
      title: brand
        ? `Live ${brand} availability in ${cityName}`
        : `Live public bike availability in ${cityName}`,
      intro: brand
        ? `BiciRadar shows ${brand} availability in ${cityName} from official open data: the nearest station with bikes, the nearest with free docks and the last update time, so you can decide before you head out.`
        : `BiciRadar shows public bike availability in ${cityName} from official open data: the nearest station with bikes, the nearest with free docks and the last update time, so you can decide before you head out.`,
      cards: [
        {
          icon: 'pin',
          title: 'Near me',
          description:
            'Using your location, the app separates the nearest station with bikes from the nearest with free docks to return a bike.',
        },
        {
          icon: 'clock',
          title: 'In real time',
          description: brand
            ? `Check the latest ${brand} availability and the last update time before you leave.`
            : `Check the latest public bike availability in ${cityName} and the last update time before you leave.`,
        },
        {
          icon: 'star',
          title: 'Map, favorites and alerts',
          description:
            'Save Home, Work and your favorite stations, check the map and get alerts when your station runs out of bikes or docks.',
        },
      ],
    },
    extraFaq,
    otherCitiesTitle: 'Other public bike cities',
  };
}

function caMessaging(cityKey: CityKey, cityName: string, brand?: string): CityPageMessaging {
  const extraFaq: FaqItemContent[] = [
    {
      question: `Com consulto la disponibilitat de ${brand ?? 'la bici pública'} a prop meu?`,
      answer: `Obre BiciRadar, tria ${cityName} i activa la ubicació. Veuràs l’estació més propera amb bicis i la més propera amb ancoratges lliures, amb distància i ruta amb un toc.`,
    },
    {
      question: `On puc veure el mapa de ${brand ?? `la bici pública de ${cityName}`} en temps real?`,
      answer:
        'A la pantalla principal de BiciRadar tens el mapa amb la disponibilitat actualitzada des de les dades obertes oficials i l’hora de l’última actualització.',
    },
    {
      question: `Cada quant s’actualitzen les dades de ${brand ?? 'la bici pública'}?`,
      answer: `BiciRadar utilitza les dades obertes oficials de ${brand ?? 'cada sistema'} i mostra la marca de temps de l’última actualització. La freqüència depèn de cada operador; si hi ha retard, veuràs la darrera informació disponible.`,
    },
  ];

  if (cityKey === 'madrid') {
    extraFaq.push({
      question: 'Com es desancora una BiciMAD?',
      answer:
        'El desbloqueig, el desancoratge i el pagament es fan des de la base o l’app oficial de BiciMAD. BiciRadar no gestiona lloguers: només consulta la disponibilitat de bicis i ancoratges perquè sàpigues a quina estació anar.',
    });
  }

  return {
    title: brand
      ? `${brand} a prop: mira bicis i ancoratges abans de sortir`
      : `Bici pública a ${cityName}: mira bicis i ancoratges abans de sortir`,
    description: brand
      ? `Consulta en temps real la disponibilitat de ${brand} a ${cityName}: troba l’estació més propera amb bicis o ancoratges i evita desviaments abans de sortir.`
      : `Consulta en temps real la disponibilitat de la bici pública a ${cityName}: troba l’estació més propera amb bicis o ancoratges i evita desviaments abans de sortir.`,
    seoTitle: brand
      ? `${brand} a prop: bicis i ancoratges en temps real`
      : `${cityName}: bicis i ancoratges en temps real`,
    seoDescription: brand
      ? `Consulta en temps real quines estacions de ${brand} tenen bicis i ancoratges a prop teu a ${cityName}. Estació més propera, mapa i avisos. Gratis a iOS i Android.`
      : `Consulta en temps real les estacions de bici pública a ${cityName}: bicis i ancoratges a prop teu, mapa i avisos abans de sortir. Gratis a iOS i Android.`,
    availability: {
      kicker: 'Disponibilitat en temps real',
      title: brand
        ? `Disponibilitat de ${brand} a ${cityName} en temps real`
        : `Disponibilitat de la bici pública a ${cityName} en temps real`,
      intro: brand
        ? `BiciRadar et mostra la disponibilitat de ${brand} a ${cityName} amb dades obertes oficials: l’estació més propera amb bicis, la més propera amb ancoratges lliures i l’hora de l’última actualització. Així decideixes abans de baixar al carrer.`
        : `BiciRadar et mostra la disponibilitat de la bici pública a ${cityName} amb dades obertes oficials: l’estació més propera amb bicis, la més propera amb ancoratges lliures i l’hora de l’última actualització. Així decideixes abans de baixar al carrer.`,
      cards: [
        {
          icon: 'pin',
          title: 'A prop',
          description:
            'Amb la teva ubicació, l’app separa l’estació més propera amb bicis de la més propera amb ancoratges per tornar.',
        },
        {
          icon: 'clock',
          title: 'En temps real',
          description: brand
            ? `Consulta la disponibilitat actualitzada de ${brand} i l’hora de l’última actualització abans de sortir.`
            : `Consulta la disponibilitat actualitzada de la bici pública a ${cityName} i l’hora de l’última actualització abans de sortir.`,
        },
        {
          icon: 'star',
          title: 'Mapa, preferides i avisos',
          description:
            'Guarda Casa, Feina i les teves estacions preferides, mira el mapa i rep avisos si la teva estació es queda sense bicis o sense ancoratges.',
        },
      ],
    },
    extraFaq,
    otherCitiesTitle: 'Altres ciutats amb bici pública',
  };
}

function glMessaging(cityKey: CityKey, cityName: string, brand?: string): CityPageMessaging {
  const extraFaq: FaqItemContent[] = [
    {
      question: `Como consulto a dispoñibilidade de ${brand ?? 'a bici pública'} preto de min?`,
      answer: `Abre BiciRadar, escolle ${cityName} e activa a localización. Verás a estación máis próxima con bicis e a máis próxima con prazas libres, con distancia e ruta nun toque.`,
    },
    {
      question: `Onde vexo o mapa de ${brand ?? `a bici pública de ${cityName}`} en tempo real?`,
      answer:
        'Na pantalla principal de BiciRadar tes o mapa coa dispoñibilidade actualizada desde os datos abertos oficiais e a hora da última actualización.',
    },
    {
      question: `Cada canto se actualizan os datos de ${brand ?? 'a bici pública'}?`,
      answer: `BiciRadar usa os datos abertos oficiais de ${brand ?? 'cada sistema'} e mostra a marca de tempo da última actualización. A frecuencia depende de cada operador; se hai atraso, verás a última información dispoñible.`,
    },
  ];

  if (cityKey === 'madrid') {
    extraFaq.push({
      question: 'Como se desancora unha BiciMAD?',
      answer:
        'O desbloqueo, o desancoraxe e o pago fanse desde a base ou a app oficial de BiciMAD. BiciRadar non xestiona alugueiros: só consulta a dispoñibilidade de bicis e prazas para que saibas a que estación ir.',
    });
  }

  return {
    title: brand
      ? `${brand} cerca de ti: mira bicis e prazas antes de saír`
      : `Bici pública en ${cityName}: mira bicis e prazas antes de saír`,
    description: brand
      ? `Consulta en tempo real a dispoñibilidade de ${brand} en ${cityName}: atopade a estación máis próxima con bicis ou prazas e evita desvíos antes de saír.`
      : `Consulta en tempo real a dispoñibilidade da bici pública en ${cityName}: atopade a estación máis próxima con bicis ou prazas e evita desvíos antes de saír.`,
    seoTitle: brand
      ? `${brand} cerca de ti: bicis e prazas en tempo real`
      : `${cityName}: bicis e prazas en tempo real`,
    seoDescription: brand
      ? `Consulta en tempo real que estacións de ${brand} teñen bicis e prazas preto de ti en ${cityName}. Estación máis próxima, mapa e avisos. Gratis en iOS e Android.`
      : `Consulta en tempo real as estacións de bici pública en ${cityName}: bicis e prazas preto de ti, mapa e avisos antes de saír. Gratis en iOS e Android.`,
    availability: {
      kicker: 'Dispoñibilidade en tempo real',
      title: brand
        ? `Dispoñibilidade de ${brand} en ${cityName} en tempo real`
        : `Dispoñibilidade da bici pública en ${cityName} en tempo real`,
      intro: brand
        ? `BiciRadar amósache a dispoñibilidade de ${brand} en ${cityName} con datos abertos oficiais: a estación máis próxima con bicis, a máis próxima con prazas libres e a hora da última actualización. Así decides antes de baixar á rúa.`
        : `BiciRadar amósache a dispoñibilidade da bici pública en ${cityName} con datos abertos oficiais: a estación máis próxima con bicis, a máis próxima con prazas libres e a hora da última actualización. Así decides antes de baixar á rúa.`,
      cards: [
        {
          icon: 'pin',
          title: 'Preto de ti',
          description:
            'Coa túa localización, a app separa a estación máis próxima con bicis da máis próxima con prazas para devolver.',
        },
        {
          icon: 'clock',
          title: 'En tempo real',
          description: brand
            ? `Consulta a dispoñibilidade actualizada de ${brand} e a hora da última actualización antes de saír.`
            : `Consulta a dispoñibilidade actualizada da bici pública en ${cityName} e a hora da última actualización antes de saír.`,
        },
        {
          icon: 'star',
          title: 'Mapa, favoritas e avisos',
          description:
            'Garda Casa, Traballo e as túas estacións favoritas, mira o mapa e recibe avisos se a túa estación queda sen bicis ou sen prazas.',
        },
      ],
    },
    extraFaq,
    otherCitiesTitle: 'Outras cidades con bici pública',
  };
}

function euMessaging(cityKey: CityKey, cityName: string, brand?: string): CityPageMessaging {
  const extraFaq: FaqItemContent[] = [
    {
      question: `Nola kontsultatu ${brand ?? 'bizikleta publikoaren'} erabilgarritasuna nire ondoan?`,
      answer: `Ireki BiciRadar, aukeratu ${cityName} eta aktibatu kokapena. Bizikletak dituen geltoki hurbilena eta leku libreak dituen hurbilena ikusiko dituzu, distantziarekin eta ibilbidearekin ukitu batean.`,
    },
    {
      question: `Non ikusi ${brand ?? `${cityName} hiriko bizikleta publikoaren`} mapa denbora errealean?`,
      answer:
        'BiciRadarren hasierako pantailan datu ireki ofizialetatik eguneratutako erabilgarritasunarekin eta azken eguneratze-orduarekin mapa ikusiko duzu.',
    },
    {
      question: `Zenbat aldiz eguneratzen dira ${brand ?? 'bizikleta publikoaren'} datuak?`,
      answer: `BiciRadarrek ${brand ?? 'sistema bakoitzaren'} datu ireki ofizialak erabiltzen ditu eta azken eguneratzearen denbora-marka erakusten du. Maiztasuna operadore bakoitzaren araberakoa da; atzerapena badago, eskuragarri dagoen azken informazioa ikusiko duzu.`,
    },
  ];

  if (cityKey === 'madrid') {
    extraFaq.push({
      question: 'Nola askatu BiciMAD bat?',
      answer:
        'Desblokeatzea, askatzea eta ordaintzea geltokian edo BiciMADen app ofizialean egiten dira. BiciRadarrek ez ditu alokairuak kudeatzen: bizikletak eta lekuak dauden baino ez du kontsultatzen, jakin dezazun zein geltokira joan.',
    });
  }

  return {
    title: brand
      ? `${brand} zure ondoan: begiratu bizikletak eta lekuak irten aurretik`
      : `Bizikleta publikoa ${cityName} hirian: begiratu bizikletak eta lekuak irten aurretik`,
    description: brand
      ? `Kontsultatu ${brand} bizikletak eta lekuak denbora errealean ${cityName} hirian: aurkitu bizikletak edo lekuak dituen geltoki hurbilena eta saihestu desbideratzeak irten aurretik.`
      : `Kontsultatu bizikleta publikoaren erabilgarritasuna denbora errealean ${cityName} hirian: aurkitu bizikletak edo lekuak dituen geltoki hurbilena eta saihestu desbideratzeak irten aurretik.`,
    seoTitle: brand
      ? `${brand} zure ondoan: bizikletak eta lekuak`
      : `${cityName}: bizikletak eta lekuak`,
    seoDescription: brand
      ? `Kontsultatu denbora errealean ${brand} geltokiek bizikletak eta lekuak dituzten zure ondoan ${cityName} hirian. Geltoki hurbilena, mapa eta abisuak. Doan iOS eta Androiden.`
      : `Kontsultatu denbora errealean ${cityName} hiriko bizikleta publikoaren geltokiak: bizikletak eta lekuak zure ondoan, mapa eta abisuak irten aurretik. Doan iOS eta Androiden.`,
    availability: {
      kicker: 'Denbora errealeko erabilgarritasuna',
      title: brand
        ? `${brand} erabilgarritasuna ${cityName} hirian denbora errealean`
        : `Bizikleta publikoaren erabilgarritasuna ${cityName} hirian denbora errealean`,
      intro: brand
        ? `BiciRadarrek ${brand} bizikleten erabilgarritasuna erakusten du ${cityName} hirian datu ireki ofizialekin: bizikletak dituen geltoki hurbilena, leku libreak dituen hurbilena eta azken eguneratze-ordua. Horrela kalera atera aurretik erabakitzen duzu.`
        : `BiciRadarrek bizikleta publikoaren erabilgarritasuna erakusten du ${cityName} hirian datu ireki ofizialekin: bizikletak dituen geltoki hurbilena, leku libreak dituen hurbilena eta azken eguneratze-ordua. Horrela kalera atera aurretik erabakitzen duzu.`,
      cards: [
        {
          icon: 'pin',
          title: 'Nire ondoan',
          description:
            'Zure kokapenarekin, appak bizikletak dituen geltoki hurbilena eta itzultzeko lekuak dituen hurbilena bereizten ditu.',
        },
        {
          icon: 'clock',
          title: 'Denbora errealean',
          description: brand
            ? `Kontsultatu ${brand}en azken erabilgarritasuna eta azken eguneratze-ordua irten aurretik.`
            : `Kontsultatu ${cityName} hiriko bizikleta publikoaren azken erabilgarritasuna eta azken eguneratze-ordua irten aurretik.`,
        },
        {
          icon: 'star',
          title: 'Mapa, gogokoak eta abisuak',
          description:
            'Gorde Etxea, Lana eta gogoko geltokiak, begiratu mapa eta jaso abisuak zure geltokia bizikletarik edo leku librerik gabe geratzen bada.',
        },
      ],
    },
    extraFaq,
    otherCitiesTitle: 'Bizikleta publikoa duten beste hiri batzuk',
  };
}

export function getCityPageMessaging(
  locale: Locale,
  cityKey: CityKey,
  city: CityPageContent,
): CityPageMessaging {
  const cityName = getCityName(city.badge);
  const brand = brandByCity[cityKey];

  switch (locale) {
    case 'es':
      return esMessaging(cityKey, cityName, brand);
    case 'en':
      return enMessaging(cityKey, cityName, brand);
    case 'ca':
      return caMessaging(cityKey, cityName, brand);
    case 'gl':
      return glMessaging(cityKey, cityName, brand);
    case 'eu':
      return euMessaging(cityKey, cityName, brand);
    default:
      return esMessaging(cityKey, cityName, brand);
  }
}

export function getCityPageFaqItems(content: LocaleContent, cityKey: CityKey) {
  const city = content.cityPages[cityKey];
  const messaging = getCityPageMessaging(content.locale, cityKey, city);
  return [...content.home.faq.items, ...city.faq, ...messaging.extraFaq];
}
