import type { Locale } from './types';

interface DiscoveryCopy {
  findCity: string;
  filterLabel: string;
  filterPlaceholder: string;
  noResults: string;
  results: string;
  exampleCaption: string;
  officialAppNote: string;
}

export const discoveryCopy: Record<Locale, DiscoveryCopy> = {
  es: {
    findCity: 'Busca tu ciudad',
    filterLabel: 'Filtrar por ciudad o red de bici pública',
    filterPlaceholder: 'Por ejemplo, Zaragoza o Bizi',
    noResults: 'No hay páginas que coincidan. Prueba otro nombre o consulta las demás redes en la app.',
    results: 'Páginas encontradas: {count}',
    exampleCaption: 'Ejemplo ilustrativo. No son datos en directo.',
    officialAppNote: 'Usa BiciRadar para consultar bicis y huecos. Para desbloquear una bici, gestionar tu abono o pagar, usa el servicio oficial.',
  },
  en: {
    findCity: 'Find your city',
    filterLabel: 'Filter by city or bike share network',
    filterPlaceholder: 'For example, Zaragoza or Bizi',
    noResults: 'No pages match. Try another name or see more networks in the app.',
    results: 'Pages found: {count}',
    exampleCaption: 'Example only. These figures are not live.',
    officialAppNote: 'Use BiciRadar to check bikes and docks. Use the official service to unlock a bike, manage your pass or pay.',
  },
  ca: {
    findCity: 'Cerca la teva ciutat',
    filterLabel: 'Filtra per ciutat o xarxa de bici pública',
    filterPlaceholder: 'Per exemple, Barcelona o Bicing',
    noResults: 'No hi ha cap pàgina que hi coincideixi. Prova un altre nom o consulta més xarxes a l’app.',
    results: 'Pàgines trobades: {count}',
    exampleCaption: 'Exemple il·lustratiu. No són dades en directe.',
    officialAppNote: 'Fes servir BiciRadar per consultar bicis i places lliures. Per desbloquejar una bici, gestionar l’abonament o pagar, utilitza el servei oficial.',
  },
  gl: {
    findCity: 'Busca a túa cidade',
    filterLabel: 'Filtra por cidade ou rede de bici pública',
    filterPlaceholder: 'Por exemplo, A Coruña ou Bicicoruña',
    noResults: 'Non hai páxinas que coincidan. Proba outro nome ou consulta máis redes na aplicación.',
    results: 'Páxinas atopadas: {count}',
    exampleCaption: 'Exemplo ilustrativo. Non son datos en directo.',
    officialAppNote: 'Usa BiciRadar para consultar bicis e prazas libres. Para desbloquear unha bici, xestionar o abono ou pagar, usa o servizo oficial.',
  },
  eu: {
    findCity: 'Bilatu zure hiria',
    filterLabel: 'Iragazi hiriaren edo bizikleta publikoaren sarearen arabera',
    filterPlaceholder: 'Adibidez, Bilbo edo Bilbao',
    noResults: 'Ez dago bat datorren orririk. Saiatu beste izen batekin edo begiratu sare gehiago aplikazioan.',
    results: 'Aurkitutako orriak: {count}',
    exampleCaption: 'Adibidea. Ez dira unean uneko datuak.',
    officialAppNote: 'Erabili BiciRadar bizikletak eta leku libreak kontsultatzeko. Bizikleta desblokeatzeko, abonua kudeatzeko edo ordaintzeko, erabili zerbitzu ofiziala.',
  },
};
