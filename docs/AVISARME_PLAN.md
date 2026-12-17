# Plan: "Avisarme" y "Mis avisos"

Estado (2026-12-17): implementación parcial.

Hecho y verificado (`:shared:core:jvmTest`, `:shared:mobile-ui:jvmTest`,
`ktlintCheckAll`, compilación de Android, Wear e iOS simulator):

- Fase 1 en lo aditivo: `SavedPlaceAlertTarget.Station`, ids propios,
  `createRule` / `updateRuleCondition` / `rulesForStation`, rechazo de
  duplicados exactos. Los targets antiguos (Favorite, Home, Work, Category)
  siguen existiendo y se leen igual.
- Detalle de estación: tarjeta "Alertas de esta estación" siempre visible, con
  varias alertas por estación, sin exigir que esté guardada.
- Un único editor a pantalla completa (`RoutineEditorScreen`, "Nuevo aviso" /
  "Editar aviso") para alertas y rutinas: "¿Cuándo?" = Siempre (alerta en una
  estación, condición "se queda sin" / "hay al menos N") o Con horario (rutina,
  varias estaciones). Se entra con `Screen.RoutineEditor(alertRuleId,
  startAlways, prefill…)`; el aviso de cuenta es un banner dentro del editor.
  Sustituye a la hoja `SavedPlaceAlertEditorSheet` y a `StationRoutineViewModel`
  (eliminados). Verificado en el simulador de iOS: crear, guardar (badge en la
  campana) y editar con "Quitar alerta".
- Favoritos: Casa, Trabajo, categorías y filas de favoritas abren una hoja con
  la lista de alertas de la estación (`StationAlertsSheet`; solo lista y
  conmuta, añadir/editar abre el editor); ya no usan `CategoryStation`. La lista de Perfil edita por id.
- Marcador "N alertas" junto al nombre en la tarjeta del mapa. Al tocarlo abre
  el detalle de la estación (no un panel propio).
- Lista única de Alertas (`Screen.Routines(stationId?, stationName?)`) a la que
  llevan la campana con contador de Cerca (cabecera, junto al refresco), la de
  Favoritos y la fila "Gestionar alertas" de Ajustes. El contador cuenta las
  alertas activas (habilitadas y no pausadas); la campana siempre se muestra.
- Viaje sin alertas: se quitó la tarjeta "Alertas" y el botón "Crear alerta
  desde este viaje" y el enlace "Avisarme de esta estación". Viaje solo ofrece
  el aviso temporal "Avísame si se llena" (ver más abajo); las alertas
  permanentes se crean desde el detalle de la estación o las campanas.
- Textos en los cinco idiomas, wiki (`Core-Features.md`), flujo Maestro 11.

Pendiente (no implementado):

- Panel "Avisarme" con la rama "Los días que voy" (rutina). La rama "Ahora"
  (viaje) se descarta: Viaje conserva su aviso efímero "Avísame si se llena"
  (cuenta atrás, 5/10/15/20/30 min, con la pregunta "¿Cuánto tardas en
  llegar?") y no gestiona alertas. Si la estación se llena, el backend sugiere
  una alternativa cercana con huecos. El servidor admite hasta 24 h por ventana;
  los pasos de rutina siguen en 5-20 min.
- Pantalla unificada "Mis avisos" y la sección de Perfil.
- Borrar los targets antiguos del modelo (`FavoriteStation`, `Home`, `Work`,
  `CategoryStation`): ya no los crea ninguna pantalla, pero siguen existiendo
  para leer datos guardados y en tests.
- Aviso al cambiar de ciudad con el recuento de alertas que se borran.
- Acciones del push ("Pausar este aviso") y reloj.
- Smoke en simulador/dispositivo. Maestro 03 y 12 (Android e iOS) hay que
  adaptarlos: el chip de alerta de Favoritos abre ahora la lista de la estación
  y hay que pulsar `station_alert_add`, que lleva al editor a pantalla
  completa. El 14 sin revisar.

Backend (`biciradar-back`, revisado 2026-12-17): `PUT /subscriptions` reemplaza
las suscripciones **por usuario** (`replaceAll(userId, …)`), no por dispositivo.
Solo rechaza ids duplicados; varias alertas por estación son válidas.


## Objetivo

Unificar la creación y gestión de los tres tipos de aviso que ya existen, sin
quitarles capacidades:

| Tipo actual | Modelo | Cuándo vigila |
| --- | --- | --- |
| Alerta | `SavedPlaceAlertRule` | Siempre, mientras esté activa |
| Rutina | `Routine` + `RoutineStep` | Días y hora, varias estaciones |
| Viaje | `TripRepository` / ventana de monitorización | Ahora, 5–20 min |

El usuario entra por un único botón **Avisarme**, responde *qué necesita* y
*cuándo*, y gestiona todo desde un único listado **Mis avisos**.

## Decisiones tomadas

1. **Las alertas pertenecen a la estación**, no al sitio guardado. Se pueden
   crear sobre cualquier estación, guardada o no. Guardar o quitar un favorito
   nunca crea, convierte ni borra un aviso.
2. **Identidad unificada**: el id de una alerta deja de derivarse del objetivo
   (`target.identityKey()`); cada alerta tiene un id propio.
3. **Varias alertas por estación**. Solo se rechazan duplicados exactos (misma
   estación, misma condición, mismo umbral).
4. **Marcador de aviso** en la tarjeta de detalle de estación del mapa
   (`StationDetailBottomSheet`) desde la primera versión.
5. El reloj solo muestra "Ahora" y "Próximos" en la primera versión.
6. Sin cambios de backend: la suscripción ya viaja como `kind = "ALERT"` con
   `stationId`, `cityId`, condición y umbral (`buildSubscriptions` en
   `SubscriptionSyncService.kt`), y su id es `rule.id`.

## Fase 1 — Modelo en `shared/core`

### 1.1 Objetivo de alerta = estación

- Sustituir la jerarquía `SavedPlaceAlertTarget` (Favorite/Home/Work/Category)
  por un objetivo único de estación: `stationId`, `cityId`, `stationName`.
- Lectura de datos existentes: en el mapeo de filas
  (`SavedPlaceAlertsRepository.kt`, hoy `SavedPlaceKind.valueOf(target_kind)`)
  cualquier `target_kind` antiguo (`Favorite`, `Home`, `Work`, `Category`) se
  lee como estación. `target_category_id` y `target_category_label` se ignoran.
- Escritura: `target_kind = "Station"`. La columna es `TEXT`, no hace falta
  cambiar el esquema; las columnas de categoría quedan sin uso (limpieza
  opcional en una migración `9.sqm` posterior).
- Revisar los ~26 usos de `SavedPlaceAlertTarget` en core, mobile-ui, Android y
  Wear (el compilador los señala).

### 1.2 Ids propios y varias alertas por estación

- `UpsertSavedPlaceAlertRule` y `SavedPlaceAlertsRepositoryImpl.upsertRule`:
  - crear → id nuevo (UUID); editar → se pasa el id de la regla existente.
  - quitar el `filterNot { identityKey == ... }` que hoy sustituye la regla.
  - rechazar duplicado exacto (estación + condición + umbral) con un resultado
    tipado, no una excepción.
- **Los ids actuales se conservan tal cual** (`favorite:X:city`, etc.): pasan a
  ser ids opacos. No hay que reescribir filas ni re-sincronizar suscripciones,
  porque el backend ya usa `rule.id` como id de suscripción.
- API de repositorio:
  - `rulesForStation(stationId, cityId): List<SavedPlaceAlertRule>` sustituye a
    `ruleForTarget` / `findSavedPlaceAlertRule`.
  - `removeRule(id)` se mantiene; `removeRuleForTarget` desaparece.
  - `removeRulesForCity` se mantiene.
- Avisos agregados por estación para la UI:
  `StationAlertSummary(alerts, activeRoutineSteps, activeTrip)` en core, para que
  campana, marcador y panel usen la misma fuente.

### 1.3 Tests (`:shared:core:jvmTest`)

- Dos alertas distintas sobre la misma estación coexisten y se sincronizan como
  dos suscripciones.
- Duplicado exacto rechazado.
- Fila antigua `Favorite`/`Home`/`Work`/`Category` se lee como estación y
  conserva su id.
- Quitar un favorito no toca las alertas de esa estación.
- Cambio de ciudad borra las alertas de la ciudad anterior (comportamiento
  actual) y expone el recuento para avisar antes.
- `buildSubscriptions`: ids y payload sin cambios para reglas existentes.

## Fase 2 — Panel "Avisarme" en `shared/mobile-ui`

Un único `BiziBottomSheet` con la estación ya elegida.

### Entradas y valores por defecto

| Desde | Por defecto |
| --- | --- |
| Detalle de estación (campana) | Último tipo usado |
| Tarjeta de estación del mapa | Último tipo usado |
| Tarjetas Casa/Trabajo | "Los días que voy" |
| Pestaña Viaje con destino | "Ahora", huecos |
| "Crear rutina desde este viaje" | "Los días que voy", huecos |

### Contenido

1. **Avisos existentes de la estación** (alertas, rutinas que la incluyen,
   viaje activo), cada uno con editar / pausar. Debajo, **+ Añadir aviso**.
2. **¿Qué necesitas?** Bici / Hueco (por defecto, el modo a pie / en bici).
3. **¿Cuándo?**
   - **Ahora, mientras voy** → viaje: duración 5/10/15/20.
   - **Los días que voy** → rutina: días y hora; *nueva rutina* o *añadir a una
     existente*; en **Más opciones**, duración, umbral, alternativa y radio.
   - **Siempre que pase** → alerta: "se quede sin…" / "haya al menos N…".
4. **Activar**:
   1. sin sesión → login, se conserva la configuración y se activa al volver;
   2. sin permiso de notificaciones → pedirlo; si se deniega, se guarda en pausa
      con el motivo visible;
   3. confirmación en una frase ("Te avisaremos de lunes a viernes a las 8:20 si
      Plaza España se queda sin bicis").
- Modo local (sin backend): el panel explica que los avisos necesitan conexión
  con BiciRadar y no ofrece opciones que no funcionan.

### Implementación

- `AvisarmeViewModel` que delega en los repositorios actuales (alertas, rutinas,
  viaje); no hay modelo nuevo de "aviso" persistido.
- El editor de rutina actual (`RoutineEditorScreen`) y las pantallas de alertas
  se reutilizan como "Más opciones", no se reescriben.
- La pestaña Viaje conserva su planificador y su aviso efímero tal cual
  (decisión: la rama "Ahora" del panel se descarta).

## Fase 3 — "Mis avisos"

Sustituye a "Alertas y rutinas" en Perfil (`Screen.SavedPlaceAlerts` y la
pantalla de rutinas pasan a ser una sola pantalla con secciones).

- **Ahora**: viaje en curso, cuenta atrás, parar.
- **Próximos**: rutinas ordenadas por siguiente disparo.
- **Siempre**: alertas, agrupadas por estación cuando haya varias.
- **En pausa**: motivo y acción (`Sin notificaciones · Activar`,
  `Sesión caducada · Entrar`).
- Tocar un elemento abre el panel en modo edición.
- Deep links (`MobileLaunchRequest.SavedPlaceAlerts`, `AppleDeepLinkParser`)
  apuntan a la nueva pantalla; mantener el mismo destino lógico para no romper
  enlaces y atajos existentes.

## Fase 4 — Superficies

| Superficie | Cambio |
| --- | --- |
| Campana del detalle (`StationDetailAlertBell`) | Rellena si `StationAlertSummary` no está vacío; abre el panel |
| **Tarjeta del mapa** (`StationDetailBottomSheet`) | **Marcador pequeño** (icono de campana + "N avisos") junto al nombre; tocarlo abre el panel. Hoy esta tarjeta no muestra avisos |
| Marcador del pin en el mapa (`StationMapMarker`) | Sin cambios en v1 |
| Favoritos, Casa/Trabajo | Campana por estación; las tarjetas muestran los avisos de su estación sea cual sea su origen |
| Filtro "Solo favoritos", widgets, atajos y voz | Sin cambios: siguen leyendo favoritos, no alertas |
| Push | Abre el detalle de la estación con la alternativa y "Pausar este aviso" (`ruleId` ya llega en `BiziNotificationService.postSavedPlaceAlert`) |
| Wear / watchOS | Solo "Ahora" y "Próximos", lectura; sin editor |
| Cambio de ciudad | Confirmación indica "Se borrarán N avisos" |

Requisito: el marcador y la campana deben tener descripción para TalkBack /
VoiceOver ("Plaza España, 2 avisos activos").

## Fase 5 — Textos, docs y pruebas

- Strings en `values`, `values-en`, `values-ca`, `values-eu`, `values-gl`.
- Wiki: `Core-Features.md` (sección de alertas y rutinas), `Getting-Started.md`,
  `FAQ.md` (varias alertas por estación, avisos sin favorito).
- Changelog (`ChangelogCatalog`).
- Maestro a adaptar: `03-favorites-alerts`, `06-trip-logged-in`, `07-routines`,
  `11-alerts-need-account-station`, `12-alerts-need-account-favorites`,
  `13-trip-without-account`, `14-profile-alerts-routines`. Nuevo flujo: alerta
  desde el mapa sobre estación no guardada + marcador visible.

## Validación

```bash
./gradlew :shared:core:jvmTest
./gradlew :shared:mobile-ui:compileKotlinIosSimulatorArm64
./gradlew :androidApp:testPlaystoreDebugUnitTest
./gradlew :wearApp:compilePlaystoreDebugKotlin
./gradlew ktlintCheckAll
./tooling/project/run_smoke.sh ios
./tooling/project/run_smoke.sh watchos
```

## Riesgos y preguntas abiertas

1. **Reemplazo de suscripciones con varios dispositivos.**
   `ReplaceSubscriptionsRequest` envía la lista completa. Confirmar en el
   repositorio del backend si el reemplazo es por dispositivo o por cuenta. Si es
   por cuenta, un dispositivo con versión antigua podría borrar alertas creadas
   en otro. Riesgo ya existente que este cambio amplía.
2. **Backend con varias alertas por estación.** Confirmar que el servidor no
   deduplica suscripciones `ALERT` por estación.
3. **Alertas de categoría.** Al leerse como estación se pierde la etiqueta de
   categoría en la UI de avisos. Confirmar que no hay ninguna superficie que la
   necesite.
4. **Versiones antiguas tras bajar de versión.** Leerían `target_kind =
   "Station"` como inválido y lo ignorarían (`getOrNull() ?: return null`). No se
   puede bajar de versión desde las tiendas; aceptable.

## Fuera de alcance

- Indicador de aviso en el pin del mapa, widgets y complicaciones.
- Editor de avisos en el reloj.
- Cambios de backend.
