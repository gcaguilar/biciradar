# Changelog

Notas de cada versión publicada. Las secciones **App** resumen lo que ve el
usuario (también se refleja en `ChangelogCatalog`, en las notas de Play y en las
notas de la App Store). Las secciones **Release** y **CI** documentan los cambios
internos de empaquetado, versionado y automatización que acompañan a la versión.

## 0.26.1

`versionName` 0.26.1 · Android `29570240` · Apple `29570240` · Wear OS `29570239`
(0.26.0, sin cambios) · `BUILD_NUMBER` 2166.

### App

- **Diseño Material 3 Expressive**: chips, desplegables, listas, tarjetas y
  badges usan componentes Material 3 Expressive con animaciones al seleccionar y
  al abrir menús. Se unifican márgenes, tipografía, iconos y áreas táctiles en
  toda la app, con mejor contraste y accesibilidad.
- **Mapa, estaciones y viaje**: tarjetas de estación y selector de destino
  rediseñados, animaciones con `MotionScheme`, acciones que se ajustan sin
  cortarse y mejor contraste en la tarjeta del mapa. El selector de favorito, los
  filtros y los desplegables de Ajustes abren con el ancho correcto y exponen su
  estado seleccionado.
- **Ciudad y favoritas**: al cambiar de ciudad se cancelan vigilancia y viajes
  anteriores, se limpian alertas y favoritas de la ciudad anterior y la
  sincronización entre dispositivos ignora datos de otra ciudad.
- **Estabilidad y rendimiento**: cargas de estaciones y búsquedas deduplicadas,
  actualizaciones de estado atómicas para favoritas, alertas, rutinas y
  vigilancia, marcadores de mapa reutilizados y actualizaciones flexibles de Play
  sin bloquear la interfaz.

### Release

- Android y Apple suben a `29570240` (`versionName` 0.26.1) tomando como base el
  último código usado, `29570239` de la reedición Wear OS; Wear OS permanece en
  `29570239` / 0.26.0. `BUILD_NUMBER` = `29570240 - 29568074` = 2166.
- Notas de Play para `29570240` en es y en, y notas de App Store 0.26.1 en es y
  en. Entrada `0.26.1` en `ChangelogCatalog` con textos en es, en, ca, gl y eu y
  prueba de orden actualizada.

## 0.26.0 · reedición solo Wear OS

`versionName` 0.26.0 · Wear OS `29570239`. Android `29570237`, Apple `29570237`
y `BUILD_NUMBER` 2163 no cambian.

Reedición de la app del reloj tras el rechazo de Play por la guía de calidad
«Watch shapes»: el contenido se cortaba en pantallas redondas.

### App

- **Wear OS, pantallas redondas**: panel, ficha de estación, vigilancia, error
  y capturas usan `TransformingLazyColumn`, padding responsivo y
  transformaciones de escala/alpha en el borde; las tarjetas dejan de duplicar
  padding interno y caben dentro del círculo.
- **Wear OS, smoke**: la lista se desplaza hasta pestañas, estaciones y
  favorita antes de comprobarlas en pantallas pequeñas.

### Release

- `tooling/project/bump_version.sh --wear-only` sube solo Wear OS a `29570239`
  (Play no deja reutilizar `29570238`); `VERSION` 0.26.0, `BUILD_NUMBER` 2163,
  Android y Apple no cambian.
- Notas de Play para `29570239` en es y en.

## 0.26.0

`versionName` 0.26.0 · Android `29570237` · Wear OS `29570238` · Apple
`29570237`.

### App

- **Widgets y vigilancia por push**: en iOS 26 los widgets registran su token
  push y se actualizan desde el servidor; la Live Activity de vigilancia recibe
  por push el resultado final y la alternativa, y conserva las sesiones
  terminales al refrescar. La Live Activity envía al backend su entorno APNs
  (`sandbox`/`production`) e idioma para acertar el host y el texto aunque haya
  varios iPhone. En Android 16 la notificación de vigilancia usa el estilo de
  progreso de Live Updates.
- **Arranque y rendimiento**: Android e iOS pintan antes la pantalla inicial,
  cargan los datos locales en segundo plano y Android añade Baseline/Startup
  Profiles; menos recomposiciones y animaciones de tarjetas más suaves.
  Crashlytics clasifica los fallos de red inesperados y 5xx como no fatales.
- **Wear OS**: carga inicial con indicador y timeouts en el puente Wearable,
  permiso de notificaciones al iniciar vigilancia, atajos que abren Cercanas o
  Favoritas, `taskAffinity` y errores de red localizados. Se corrige la carga de
  estaciones GBFS 3.0 (como Madrid) y de las 19 redes recuperadas, causa del
  rechazo de Play, y el servicio de vigilancia del móvil sobrevive a su ciclo de
  vida.
- **iOS**: el splash se pinta antes de cargar y migrar los datos locales, con
  creación de bases de datos serializada en iOS y watchOS.

### Release

- `bump_version.sh --minor`: Android/iOS `29570237`, Wear OS `29570238`,
  `BUILD_NUMBER` 2163 (`VERSION` 0.26.0).
- Notas de Play para `29570237` (móvil) y `29570238` (Wear OS) y de App Store
  en es y en; entrada en `ChangelogCatalog` con textos en es, en, ca, gl y eu.
- Flujo Maestro de Wear OS en `maestro/wear/smoke.yaml` y
  `./tooling/project/run_smoke.sh wear`: instala el build debug, siembra Madrid
  (GBFS 3.0) y verifica estaciones, ficha, favorita y vigilancia sin teléfono.
- Prerrequisito: desplegar `biciradar-back` con el soporte de APNs para
  WidgetKit/Live Activity y los overrides de entorno/idioma antes de publicar
  esta versión iOS.

## 0.25.2

`versionName` 0.25.2 · Android `29570235` · Wear OS `29570236` · Apple
`29570235`.

### App

- **Estaciones**: se corrigen las redes GBFS 3.0 que publican `last_reported`
  como fecha ISO-8601 (Madrid, Barcelona, Valencia, Sevilla, Bilbao, Valladolid,
  A Coruña, Rivas, Donostia, Reus y el respaldo de Zaragoza). El refresco de
  disponibilidad usa el mismo parser.
- **Ciudades**: vuelven 19 redes activas que se habían retirado: Albacete,
  Alcázar de San Juan, Aller, Avilés, Badajoz, Burgos, Castro-Urdiales,
  Cenicientos, Elx, Ferrol, Fuerteventura, Gijón, Girona, Gran Canaria, A Illa
  de Arousa, Lanzarote, Pamplona, Vilagarcía de Arousa y Villarcayo.
- **Primer arranque iOS**: ya no se piden notificaciones ni ubicación para
  widgets al abrir la app; los permisos se solicitan en contexto y los widgets
  usan la ubicación guardada en el snapshot compartido.

### Release

- `bump_version.sh --patch`: Android/iOS `29570235`, Wear OS `29570236`,
  `BUILD_NUMBER` 2161.
- Notas de Play para `29570235` y `29570236` y de App Store en es y en; entrada
  en `ChangelogCatalog` con textos en es, en, ca, gl y eu.
- Flujos Maestro de primer arranque alineados con el onboarding sin permisos.

## 0.25.1

`versionName` 0.25.1 · Android `29570233` · Wear OS `29570234` · Apple
`29570233`.

### App

- **Aspecto**: tema oscuro en tonos azules (en lugar de grises neutros),
  tipografía propia y tarjetas que se encogen y ajustan las esquinas al pulsarlas
  (Material 3 Expressive). Las pantallas y componentes adoptan los nuevos
  tokens del tema.

### Release

- `bump_version.sh --patch`: 0.25.0 queda sin publicar como versión propia, así
  que 0.25.1 continúa desde los códigos usados (Android e iOS `29570233`,
  Wear OS `29570234`, `BUILD_NUMBER` 2159) e incluye todo lo de 0.25.0.
- Los cambios de aspecto se commitearon sin compilar ni probar de forma
  aislada: validar antes de publicar.

## 0.25.0

`versionName` 0.25.0 · Android `29570231` · Wear OS `29570232` · Apple
`29570231`.

### App

- **Alertas**: alertas y rutinas se crean en un único editor («Siempre» o «Con
  horario»); una estación puede tener varias y todas aparecen en la lista
  Alertas, accesible desde Favoritos, Cerca, la ficha de estación y Ajustes.
  Viaje conserva una única alerta temporal «Avísame si se llena».
- **Mapa**: filtros «Con bicis» y «Con huecos» fijos; el chip «Otros» abre el
  resto en una hoja inferior.
- **Primer arranque**: solo se pide la ubicación; las notificaciones se piden al
  guardar una alerta o rutina (se guarda aunque se rechacen).

### Release

- `bump_version.sh --minor`: 0.24.0 ya estaba subido, así que Android e iOS
  pasan a `29570231`, Wear OS a `29570232` y `BUILD_NUMBER` a 2157.
- Notas de Play para ambos códigos y de App Store en es y en; entrada en
  `ChangelogCatalog` con textos en es, en, ca, gl y eu.
- iOS registra el dispositivo con el Firebase Installation ID (`fid`) en lugar
  del token FCM (`Messaging.register`). Requiere un backend con soporte de `fid`
  desplegado antes de publicar esta versión.

## 0.24.0

`versionName` 0.24.0 · Android `29570229` · Wear OS `29570230` · Apple
`29570229`.

### App

- **Alertas y rutinas**: Perfil reúne alertas y rutinas en un solo sitio. Crear
  alertas requiere cuenta; las que no tienen cuenta quedan en pausa. En modo
  local se ocultan rutinas y vigilancia de viaje.
- **Viajes**: se puede planificar un viaje sin cuenta; solo hace falta para
  empezar a vigilarlo. Primer arranque más corto (ciudad, ubicación y avisos
  opcionales).
- **Estaciones**: la ficha y las tarjetas Casa/Trabajo muestran qué suele haber
  a esta hora, y se sugieren Casa y Trabajo según las estaciones habituales.
- **Asistente**: respuestas de Siri, reloj y asistente de Android más naturales
  y localizadas.
- **Widgets y tiles**: tocar uno desactualizado lo refresca.
- **Ajustes**: Perfil con menos secciones, distancias mejor explicadas, «Valorar
  la app» abre la tienda, se retiran las capas de calidad del aire y polen,
  nombre «BiciRadar» unificado y textos corregidos en todos los idiomas.
- **Accesibilidad**: los días de las rutinas se anuncian completos.
- **Apple Watch / Wear OS**: textos de vigilancia alineados con el móvil.

### Release

- `VERSION` y `BUILD_NUMBER` suben a 0.24.0 y 2155 con `bump_version.sh --minor`:
  Android e iOS `29570229`, Wear OS `29570230`.
- Notas de Play para ambos códigos y de App Store en es y en; entrada en
  `ChangelogCatalog` con textos en es, en, ca, gl y eu.
- Se elimina AppFunctions hasta que la API sea pública; dependencias y Swift
  export actualizados.

## 0.23.4 · reedición solo Wear OS

`versionName` 0.23.4 · Wear OS `29570228`. Android `29570226` y Apple
`29570226` no cambian.

Reedición de la app del reloj tras el rechazo de Play («Wear app functionality
not working as described»): la ficha anuncia la ruta en el reloj, los avisos
desde la muñeca y las estaciones de tu ciudad, y no se podían ver en un reloj
real.

### App

- **Wear OS, ruta en el reloj**: el manifest no declaraba `<queries>` para Google
  Maps ni para `geo:`, así que con el filtrado de visibilidad de paquetes
  (Android 11+) el botón nunca aparecía. Ahora se declaran y el botón, renombrado
  a «Ruta en el reloj», abre Google Maps o cualquier app que atienda `geo:`.
- **Wear OS, ruta en el móvil**: «Ruta en teléfono» solo se ofrece si el móvil
  está cerca; antes aparecía con un móvil solo accesible por la nube y fallaba
  siempre.
- **Wear OS, ciudad**: el reloj adopta la ciudad elegida en el móvil (publicada en
  `/bizi/city`). Antes mostraba siempre Zaragoza y las favoritas del móvil no
  coincidían con sus estaciones. Sin móvil emparejado sigue en Zaragoza.
- **Wear OS, vigilar una estación**: sin un móvil cercano que reciba la petición,
  el reloj ya no deja una cuenta atrás falsa: deshace la sesión y avisa de que los
  avisos necesitan el móvil emparejado.

### Release

- `tooling/project/bump_version.sh --wear-only` sube Wear OS a `29570228`
  (Play no deja reutilizar `29570227`); `VERSION`, `BUILD_NUMBER`, Android y
  Apple no cambian.
- Notas de Play para `29570228` en es y en.

## 0.23.4

`versionName` 0.23.4 · Android `29570226` · Wear OS `29570227` · Apple
`29570226`.

### App

- **Apple Watch**: nuevo widget de estaciones cercanas (inline, circular y
  rectangular) junto a la complication de favorita.
- **Rutas del reloj**: la ruta a pie del Apple Watch se abre con MapKit en el
  hilo principal y usa la ubicación actual como origen; el nombre de la estación
  ya se codifica en la URL. «Ruta en iPhone» viaja como mensaje en vez de en el
  contexto persistente: si el iPhone no está accesible el reloj lo dice, y con el
  iPhone abierto la ruta se aplica al instante o llega una notificación local.
- **Wear OS**: el botón inferior del detalle y las tarjetas de Casa y Trabajo ya
  no lanzan una ruta con un solo toque; las rutas son botones de la lista.
- **Móvil**: una petición de ruta con un id de estación desconocido ya no cae en
  la primera estación; los filtros activos del mapa tienen fondo opaco y texto
  con más contraste.

### Release

- `VERSION` y `BUILD_NUMBER` suben a 0.23.4 y 2152. `tooling/project/bump_version.sh`
  deja Android e iOS en `29570226` y Wear OS en `29570227`.
- Notas de Play para `29570226` (móvil) y `29570227` (Wear OS) y notas de la App
  Store en es y en.
- Dependencias: Kotlin 2.5.0-RC, AGP 9.5.1, KSP 2.3.14, Metro 1.5.2, Compose
  Multiplatform y Material 3 1.13.0-beta02, kotlinx.serialization 1.13.0,
  AppFunctions 1.0.0-rc01, Auth0 4.3.1, Bouncy Castle 1.87, Firebase BoM 35.2.0 y
  plugin de Google Services 4.6.0; en Apple, Firebase 13.2.0, Google Maps 11.3.0
  y Auth0.swift 3.3.1. Navigation Compose se queda en 2.9.2.
- Se elimina `WearRouteMessageService` (sin emisor desde que la ruta del reloj usa
  RemoteIntents).

## 0.23.3 (Wear OS 29570225)

Reedición solo del reloj tras el rechazo de Google Play («Wear app
functionality not working as described»). `versionName` 0.23.3 · Wear OS
`29570225`; Android y Apple siguen en `29570223`.

- **Reloj**: el tile de favorita y la complication muestran la estación más
  cercana cuando todavía no hay favorita (por ejemplo, un reloj sin móvil
  emparejado), y todos los textos de la app del reloj salen de recursos en
  es, en, ca, eu y gl.
- **Release**: `bump_version.sh --wear-only` sube solo el `versionCode` de Wear OS
  (el `29570224` ya se subió a Play y no se puede reutilizar).

## 0.23.3 (móvil)

`versionName` 0.23.3 · Android `29570223` · Wear OS `29570224` · Apple
`29570223`.

### App

- **Vigilancia desde el reloj**: vigilar una estación desde el reloj (ficha o
  favorita) ahora la vigila de verdad el teléfono, que es quien recibe los
  avisos. La cuenta atrás del reloj se detiene cuando la ventana termina y, si
  el teléfono no puede vigilar, el reloj lo explica en vez de fingir.
- **Avisos de estación fiables**: la sesión se restaura al abrir la app, así que
  la monitorización no pide login tras cada reinicio; los atajos, el widget y el
  deep link de vigilancia abren una ventana real de avisos, y detener desde la
  notificación solo termina esa estación, sin cortar las rutinas de otras.
- **Reloj**: la ficha de una estación permite abrir la ruta en el teléfono. Maps
  arranca en el móvil con el destino listo y el reloj muestra el progreso.
- **Favoritas**: la sincronización entre móvil y reloj se aplica al instante,
  también al quitar una estación o cambiar Casa y Trabajo, y despierta el proceso
  del otro dispositivo aunque la app esté cerrada.

### Release

- `VERSION` y `BUILD_NUMBER` suben a 0.23.3 y 2149. `tooling/project/bump_version.sh`
  deja Android e iOS en `29570223` y Wear OS en `29570224`.
- Notas de Play para `29570223` (móvil) y `29570224` (Wear OS).
- Integración interna: los bridges de DataLayer dejan de bloquear el hilo
  principal, el snapshot de favoritas viaja como JSON completo con `updatedAt` y
  merge last-writer-wins, y ambas apps reaccionan a los cambios mediante
  `DATA_CHANGED`. La ruta del reloj al móvil usa RemoteIntents, por lo que ya no
  depende de lanzar una actividad desde segundo plano.

### CI

- Los jobs de Apple pasan a la imagen `xcode-27`: iOS, watchOS y la publicación
  en App Store compilan y prueban contra el SDK de iOS 27 usando el Xcode que
  trae la imagen por defecto (hoy 27.1), sin forzar una versión concreta. Las
  cachés de DerivedData llevan la versión de Xcode en la clave para no reutilizar
  artefactos de Xcode 26.
- Los jobs ligeros (`Detect changed areas`, build y deploy de la landing y la
  validación previa de Play) corren en `ubuntu-slim`; las compilaciones que
  necesitan toolchain Android o más de 15 minutos siguen en `ubuntu-24.04`.

## 0.23.1

`versionName` 0.23.1 · Android `29570217` · Wear OS `29570218` · Apple
`29570217`.

### App

- **Cuenta**: Perfil permite eliminar la cuenta y sus datos (rutinas, avisos y
  dispositivos) y cierra la sesión, tal como exigen App Store y Google Play.

### Release

- `VERSION` y `BUILD_NUMBER` suben a 0.23.1 y 2143.
- Notas de Play para `29570217` (móvil) y `29570218` (Wear OS) y notas de la
  App Store para iPhone y Apple Watch.

## 0.23.0

`versionName` 0.23.0 · Android `29570215` · Wear OS `29570216` · Apple
`29570215`.

### App

- **Modo viaje**: elegir una estación en el mapa también entra en modo viaje. Las
  rutinas y el bloque para elegir destino dejan de aparecer y una X en la tarjeta
  de estación permite volver a planificar. "Crear rutina desde este viaje" pasa a
  la tarjeta de estación, donde la estación ya está elegida.
- **Viaje**: la estación elegida se actualiza con cada refresco de disponibilidad,
  se puede cambiar la estación aunque ya haya destino, el selector de destino en
  el mapa es accesible desde el buscador y el aviso distingue una estación no
  disponible de una estación llena.
- **Rutinas**: se pueden gestionar también desde Perfil, sin tener que limpiar el
  viaje activo.
- **Buscador de destino**: limpiar el viaje reinicia la búsqueda, y borrar y
  volver a escribir el mismo texto lanza la búsqueda otra vez.
- **Vigilancia**: los avisos push cierran la sesión también en el reloj y los
  widgets; detener o limpiar un viaje solo termina la sesión de esa estación, sin
  cortar las rutinas que vigilan otras. Si se deniegan las notificaciones, se
  muestra el motivo en lugar de no hacer nada.

### Release

- Se elimina la variante `fdroid` de `androidApp` y `wearApp`, junto con su
  implementación de mapas OpenStreetMap (`osmdroid`), el workflow de
  publicación, los metadatos de F-Droid y las notas de envío. El flavor
  `playstore` se mantiene sin cambios.
- `VERSION` y `BUILD_NUMBER` suben a 0.23.0 y 2141. `tooling/project/bump_version.sh`
  deja Android e iOS en `29570215` y Wear OS en `29570216`.
- Notas de Play para `29570215` (móvil) y `29570216` (Wear OS) y notas de la
  App Store para iPhone y Apple Watch.

### CI

- Los jobs de Apple pasan a la imagen `xcode-27`: iOS, watchOS y la publicación
  en App Store compilan y prueban contra el SDK de iOS 27 usando el Xcode que
  trae la imagen por defecto (hoy 27.1), sin forzar una versión concreta. Las
  cachés de DerivedData llevan la versión de Xcode en la clave para no reutilizar
  artefactos de Xcode 26.
- Los jobs ligeros (`Detect changed areas`, build y deploy de la landing y la
  validación previa de Play) corren en `ubuntu-slim`; las compilaciones que
  necesitan toolchain Android o más de 15 minutos siguen en `ubuntu-24.04`.

## 0.22.21

`versionName` 0.22.21 · Android `29570213` · Wear OS `29570214` · Apple
`29570213`.

### App

- **Inicio de sesión corregido en producción**: el AAB de Play apunta otra vez
  al tenant de Auth0 correcto (`dev-8nf57og7xa3urr1i`), que ya tiene
  registradas las callback URLs de Android e iOS.

### Release

- `VERSION` y `BUILD_NUMBER` suben a 0.22.21 y 2139.
- Los secretos `BICI_AUTH0_DOMAIN` y `BICI_AUTH0_CLIENT_ID_ANDROID` dejan de
  apuntar al tenant `dev-tbwmrj5wi0ecsgfy`; `BICI_AUTH0_AUDIENCE` vuelve a
  `https://api.datosbizi.com`.
- `publish-ios-store.yml` escribe backend, Auth0 y esquema en
  `apple/Config/LocalSecrets.xcconfig` y falla si faltan, en lugar de generar un
  archive sin login.

## 0.22.20

`versionName` 0.22.20 · Android `29570211` · Wear OS `29570212` · Apple
`29570211`.

### App

- **Inicio de sesión corregido**: el AAB de Play vuelve a incluir la
  configuración del backend y de Auth0, por lo que el login y la sincronización
  de rutinas y avisos funcionan en la versión publicada.

### Release

- `VERSION` y `BUILD_NUMBER` suben a 0.22.20 y 2137.
- El workflow de Play pasa `BICI_BACKEND_URL`, `BICI_AUTH0_DOMAIN`,
  `BICI_AUTH0_AUDIENCE` y `BICI_AUTH0_CLIENT_ID_ANDROID`, y falla antes de
  construir si alguno falta. `bundlePlaystoreRelease` también rechaza un AAB
  sin esa configuración. Corrige el build 0.22.19, que llegó a Play sin Auth0.

## 0.22.19

`versionName` 0.22.19 · Android `29570209` · Wear OS `29570210` · Apple
`29570209`.

### App

- **Cuenta y rutinas de vigilancia**: la vigilancia de estaciones pasa a
  requerir cuenta y admite rutinas programadas (días, hora y estaciones). La
  vigilancia arranca 10 minutos antes de la hora indicada y las rutinas se
  sincronizan con el backend, con estado `Sincronizado` o `Solo en este
  dispositivo` según haya sesión.
- **Inicio de sesión con Auth0** en Android, iPhone, Wear OS y Apple Watch,
  compartido con el backend de rutinas y avisos.
- **Avisos push**: las alertas de estaciones favoritas y de rutinas llegan como
  notificaciones push del backend, no solo como avisos locales, también con la
  app cerrada. Android crea el canal `biciradar_alerts` que esperan los
  mensajes FCM.
- **Modo viaje**: los favoritos se ofrecen como destino rápido, los bloques de
  destino y rutinas se ocultan una vez elegido el destino y, si la vigilancia no
  puede arrancar, se muestra el error en lugar de una cuenta atrás falsa.
- **Apple sobre Kotlin Swift export**: iPhone y Apple Watch consumen `Core` y
  `MobileUi` mediante Swift export, con `CURRENT_PROJECT_VERSION` y
  `MARKETING_VERSION` alineados con Android.
- **Android 17 (API 37/37.1)** en móvil y reloj, con Compose Multiplatform
  1.13.0-beta01, Kotlin 2.5.0-Beta2, Metro 1.5.0, Firebase 13.1.1 y el resto de
  dependencias actualizadas.
- **Correcciones**: los deep links de Android solo se resuelven para los hosts
  propios de la app, y la hora local en Apple se lee con `NSDateFormatter`.

### Release

- `tooling/project/bump_version.sh` calcula los `versionCode` a partir del mayor
  código ya presente en `androidApp`, `wearApp` y el proyecto Xcode (más uno),
  en lugar de confiar en `BUILD_NUMBER`, para no reutilizar nunca un código que
  Play ya haya aceptado. `BUILD_NUMBER` se recalcula desde el código resultante.
- El script usa `sed -i` portable (GNU y BSD) y actualiza también
  `apple/BiciRadar.xcodeproj/project.pbxproj`, que antes solo se sincronizaba a
  mano.
- `VERSION` y `BUILD_NUMBER` suben a 0.22.19 y 2135.

### CI

- `build.yml` se reorganiza: `paths-ignore` para documentación, metadatos de
  Play, Fastlane, landing y Garmin; `concurrency` que cancela ejecuciones
  antiguas solo en PRs; job `lint` con `ktlintCheckAll`; job `changes` que
  decide si hace falta validar watchOS; artefactos solo cuando falla un job y
  con retención de 14 días.
- El aprovisionamiento de JDK, Android SDK, Gradle y permisos de scripts se
  extrae a la acción compuesta `.github/actions/setup-build`, reutilizada por
  los workflows de build y publicación.
- Los bundles de Play solo se ensamblan en `main`; en PRs se validan tests de
  Android, Wear y shared.
- `publish-play.yml` añade el input `target` (`all`, `android`, `wear`), separa
  `closed_testing` de `production`, soporta `release_status`
  (`completed`/`draft`/`staged`) y valida la combinación de entradas en un job
  `prepare` que publica la matriz y escribe las pistas resueltas en el resumen.
- `publish-ios-store.yml` y `publish-fdroid.yml` adoptan la acción compartida y
  Xcode 26.6 queda fijado en los jobs de Apple.

## 0.22.18

Ver `git show f4867892` y las notas publicadas en `fastlane/metadata`.
