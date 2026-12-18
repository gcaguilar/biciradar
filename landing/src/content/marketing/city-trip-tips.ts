import type { CityKey, Locale } from './types';

type PilotCity = Extract<CityKey, 'madrid' | 'barcelona' | 'zaragoza'>;
interface TripTip { title: string; body: string }

const tips: Record<PilotCity, Record<Locale, TripTip>> = {
  madrid: {
    es: { title: 'Si tu estación de bicimad está llena', body: 'Busca una segunda base con huecos cerca de tu destino. Si al llegar está todo ocupado, bicimad permite devolver la bici sin anclarla, pero solo dentro del perímetro de esa estación. Cierra el candado y comprueba que la pantalla confirma el fin del viaje antes de marcharte.' },
    en: { title: 'If your bicimad station is full', body: 'Look for a second station with free docks near your destination. If every dock is taken when you arrive, bicimad allows an undocked return, but only within that station’s designated area. Close the lock and check that the screen confirms your ride has ended before walking away.' },
    ca: { title: 'Si la teva estació de bicimad és plena', body: 'Mira si hi ha una altra base amb ancoratges lliures a prop de la destinació. Si en arribar no hi ha lloc, bicimad permet retornar la bici sense ancorar-la, però només dins del perímetre de l’estació. Tanca el cadenat i comprova a la pantalla que el trajecte ha acabat abans de marxar.' },
    gl: { title: 'Se a túa estación de bicimad está chea', body: 'Mira se hai outra base con ancoraxes libres preto do destino. Se ao chegar non hai sitio, bicimad permite devolver a bici sen ancorala, pero só dentro do perímetro da estación. Pecha o cadeado e comproba na pantalla que a viaxe rematou antes de marchar.' },
    eu: { title: 'Bicimad geltokia beteta badago', body: 'Begiratu helmugatik gertu beste geltoki batean toki librerik dagoen. Iristen zarenean ainguraleku guztiak beteta badaude, bicimadek bizikleta ainguratu gabe itzultzeko aukera ematen du, baina geltokiaren perimetroaren barruan bakarrik. Itxi giltzarrapoa eta egiaztatu pantailan bidaia amaitu dela alde egin aurretik.' },
  },
  barcelona: {
    es: { title: 'Si al devolver una Bicing no queda hueco', body: 'Busca una segunda estación cerca del destino antes de salir. Si tu estación está llena cuando llegues, puedes pedir tiempo adicional en SMOU y dirigirte a otra base con huecos. No dejes la bici en la calle: ánclala y comprueba en SMOU que el trayecto ha terminado.' },
    en: { title: 'If there’s no free dock for your Bicing bike', body: 'Pick a backup station near your destination before leaving. If the first station is full when you arrive, you can request extra time in SMOU and head to another station with free docks. Don’t leave the bike on the street: dock it and check in SMOU that the ride has ended.' },
    ca: { title: 'Si no hi ha cap ancoratge lliure per al Bicing', body: 'Abans de sortir, tria una segona estació a prop del destí. Si quan hi arribes la primera és plena, pots demanar temps addicional a l’app SMOU i anar a una altra estació amb ancoratges lliures. No deixis la bici al carrer: ancora-la i comprova a l’SMOU que el trajecte s’ha acabat.' },
    gl: { title: 'Se non hai onde deixar a Bicing', body: 'Antes de saír, busca unha segunda estación preto do destino. Se a primeira está chea cando chegues, podes pedir tempo adicional en SMOU e ir a outra estación con ancoraxes libres. Non deixes a bici na rúa: ancóraa e comproba en SMOU que a viaxe rematou.' },
    eu: { title: 'Bicing bizikleta itzultzeko tokirik ez badago', body: 'Irten aurretik, aukeratu helmugatik gertu dagoen ordezko geltoki bat. Iritsitakoan lehen geltokia beteta badago, eskatu denbora gehiago SMOU aplikazioan eta joan toki libreak dituen beste geltoki batera. Ez utzi bizikleta kalean: ainguratu eta egiaztatu SMOUn bidaia amaitu dela.' },
  },
  zaragoza: {
    es: { title: 'Comprueba que tu viaje en BiZi se ha cerrado', body: 'Localiza un hueco cerca del destino antes de salir. Al devolver la BiZi, espera la luz verde del anclaje y revisa que el final del trayecto figure en el historial de la app oficial. Si sigue abierto, no te fíes del mapa para confirmarlo: consulta las indicaciones de BiZi.' },
    en: { title: 'Check that your BiZi ride has ended', body: 'Look for a free dock near your destination before you leave. When you return the bike, wait for the dock’s green light and check the official app’s trip history for an end time. If the ride still appears open, don’t use the map as confirmation: check BiZi’s instructions.' },
    ca: { title: 'Comprova que el trajecte amb BiZi s’ha tancat', body: 'Abans de sortir, busca un ancoratge lliure a prop del destí. Quan tornis la BiZi, espera el llum verd de l’ancoratge i comprova a l’historial de l’app oficial que hi consta el final del trajecte. Si encara surt obert, no et refiïs del mapa: consulta les indicacions de BiZi.' },
    gl: { title: 'Comproba que a viaxe de BiZi rematou', body: 'Antes de saír, busca unha ancoraxe libre preto do destino. Ao devolver a BiZi, agarda pola luz verde e comproba no historial da app oficial que figura o final da viaxe. Se aínda aparece en curso, non deas a devolución por confirmada polo mapa: consulta as indicacións de BiZi.' },
    eu: { title: 'Egiaztatu BiZi bidaia amaitu dela', body: 'Abiatu aurretik, bilatu ainguraleku libre bat helmugatik gertu. BiZi itzultzean, itxaron ainguralekuko argia berde jarri arte, eta begiratu aplikazio ofizialeko bidaien historian amaiera erregistratuta dagoen. Bidaia oraindik irekita agertzen bada, ez hartu mapa itzulketaren frogatzat: kontsultatu BiZiren jarraibideak.' },
  },
};

const sourceLabels: Record<Locale, string> = {
  es: 'Consultar las instrucciones oficiales',
  en: 'Read the official instructions',
  ca: 'Consulta les instruccions oficials',
  gl: 'Consulta as instrucións oficiais',
  eu: 'Kontsultatu jarraibide ofizialak',
};

export function getCityTripTip(city: CityKey, locale: Locale) {
  if (city !== 'madrid' && city !== 'barcelona' && city !== 'zaragoza') return undefined;
  const href = city === 'madrid' ? 'https://www.bicimad.com/bicimad'
    : city === 'zaragoza' ? 'https://bizi.zaragoza.es/es/preguntas-frecuentes'
    : locale === 'ca' ? 'https://www.bicing.barcelona/smou-app'
    : 'https://www.bicing.barcelona/es/smou-app';
  return { ...tips[city][locale], href, sourceLabel: sourceLabels[locale] };
}
