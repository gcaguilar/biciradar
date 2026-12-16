# Flujos Maestro para iOS (runner estándar)

Estos flujos usan Maestro normal sobre un simulador iOS. No dependen de
`droidsim` ni de APIs de Android (`back`, intents, GMS).

## Requisitos

- App instalada en el simulador con bundle `com.gcaguilar.biciradar.ios`.
- Para flujos con `tags: [auth]`: build Debug con backend/Auth0 de pruebas y
  usuario de test. Las credenciales se pasan por entorno:
  `AUTH_EMAIL`, `AUTH_PASSWORD` (nunca en YAML).
- Tokens de textos generados desde los recursos para el locale activo:

```bash
python3 tooling/project/maestro_i18n.py --locale es --out build/maestro/params-es.env
python3 tooling/project/maestro_i18n.py --check maestro/ios
```

## Ejecutar

El runner debe convertir el `.env` compartido generado en argumentos
`-e KEY=VALUE` y añadir las credenciales `AUTH_EMAIL`/`AUTH_PASSWORD` solo si
ejecuta flujos `auth`:

```bash
env_args=()
while IFS= read -r line; do
  [[ -z "$line" || "$line" == \#* ]] && continue
  env_args+=(-e "$line")
done < build/maestro/params-es.env

maestro --device "$IOS_SIMULATOR_UDID" test maestro/ios/01-onboarding.yaml \
  "${env_args[@]}"
```

Variables usadas por los flujos:

| Variable | Uso |
| --- | --- |
| `CITY_SEARCH` / `CITY_NAME` | Búsqueda y selección de ciudad en primera apertura. |
| `TEST_STATION_NAME` | Estación visible en la ciudad para abrir/guardar. El feed en vivo cambia: sobrescribir con una estación visible del feed actual. Los flujos la buscan en Cerca, así que el orden de la lista ya no importa. |
| `TEST_STATION_QUERY` | Subcadena o número de estación URL-safe usada por `assistant-smoke.yaml` (solo Android); sobrescribir junto con `TEST_STATION_NAME` si el feed cambia. |
| `TEST_SEARCH_QUERY` | Texto de búsqueda en el mapa. |
| `SYS_ALLOW` / `SYS_ALLOW_LOCATION` / `SYS_AUTH_CONTINUE` | Botones de diálogos de sistema iOS en el idioma del simulador. |
| `AUTH_EMAIL_FIELD` / `AUTH_PASSWORD_FIELD` / `AUTH_SUBMIT` | Selectores por texto de la pantalla de login Auth0 del tenant de pruebas. |
| `AUTH_EMAIL` / `AUTH_PASSWORD` | Credenciales del usuario de pruebas. |
| `RUN_AUTH` | `false` por defecto; con `true` ejecuta el login/logout Auth0 de `10-profile-account.yaml`. |
| `${L_settings}` | Etiqueta localizada del tab Ajustes, equivalente a la de Compose; se usa junto con `id: "tab_settings"`. |
| `id: "tab_*"` | Identificadores estables de tabs (`tab_nearby`, `tab_map`, `tab_favorites`, `tab_trip`, `tab_settings`), definidos en `UITabBarItem.accessibilityIdentifier` y en los `testTag` de Compose. |

`maestro_i18n.py --check` también comprueba que las 5 claves `tab_*` existen en
los 5 `apple/iosApp/*.lproj/Localizable.strings` y coinciden con los labels de
`nearby`/`map`/`favorites`/`trip`/`settings` de Compose.

## Flujos

- `shared/start_ready.yaml`: instalación limpia -> ciudad -> saltar onboarding ->
  Cerca.
- `shared/login.yaml`: login Auth0 desde el gate de Viaje.
- `shared/save_favorite.yaml`: abrir estación visible y guardarla.
- `01-onboarding.yaml`: onboarding completo con permisos.
- `02-nearby-station-favorite.yaml`: Cerca, modo bici, detalle y favorita.
- `03-favorites-alerts.yaml`: búsqueda, asignar Casa y alerta.
- `04-map-search.yaml`: búsqueda en mapa y filtros.
- `06-trip-logged-in.yaml`: login, destino favorito y picker de estación.
- `07-routines.yaml`: abrir editor de rutina desde Ajustes.
- `08-settings.yaml`: Atajos, Novedades y fuentes de datos.
- `09-nearby-location-permissions.yaml`: banner compacto de ubicación y salida a Ajustes.
- `10-profile-account.yaml`: cuenta en Ajustes y login/logout opcional con `RUN_AUTH=true`.
- `11-alerts-need-account-station.yaml`: la campana de alertas sin sesión muestra el aviso de cuenta (o 'Alertas no disponibles' en modo local).
- `12-alerts-need-account-favorites.yaml`: el mismo aviso desde el chip de alertas de Favoritas.
- `13-trip-without-account.yaml`: Viaje sin sesión permite elegir destino y muestra la nota de cuenta.
- `14-profile-alerts-routines.yaml`: sección 'Alertas y rutinas' de Ajustes.
- `15-profile-clear-usage.yaml`: 'Borrar datos de uso' con confirmación.

`maestro/android/assistant-smoke.yaml` es solo Android: iOS no parsea el host
`assistant` en `AppleDeepLinkParser`; las acciones de Assistant se cubren con
Siri/App Intents, tests Swift o manual.
