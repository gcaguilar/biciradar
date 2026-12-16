# Android - Google Assistant

BiciRadar answers Assistant requests by opening the right screen. It does not run its own voice assistant, and it
does not expose functions to Gemini or any other agent: what Google Assistant or Gemini does with a spoken phrase
is decided by Google. The app only reacts to the intents, shortcuts, and deep links listed below.

> **Language:** voice phrases are currently understood in **Spanish only**. Catalan, English, Basque, and Galician
> phrases are not recognized yet, even though the app UI is translated.

## Where it is implemented

- `androidApp/src/main/res/xml/shortcuts.xml`: static launcher/Assistant shortcuts (one per action id below).
- `androidApp/src/main/kotlin/com/gcaguilar/biciradar/AndroidLaunchRequestParser.kt`: turns intents and deep
  links into a launch request.
- `androidApp/src/main/kotlin/com/gcaguilar/biciradar/AndroidDynamicShortcutSpec.kt`: dynamic shortcuts
  (nearby, Casa, Trabajo, favorite, watch favorite, favorites). Their labels live in the app `strings.xml`
  files and follow the device language.
- `shared/core/.../AssistantPhraseResolver.kt`: the phrase-to-action resolver shared with iOS and watchOS.

## Supported actions

- `nearest_station`
- `nearest_station_with_bikes`
- `nearest_station_with_slots`
- `favorite_stations`
- `station_status`
- `station_bike_count`
- `station_slot_count`
- `route_to_station`
- `show_station`

## Saved place aliases

- `casa`, `mi casa`, `home`
- `trabajo`, `mi trabajo`, `work`
- `oficina`, `mi oficina`

Phrases such as "mi estacion de casa", "la de casa", or "la oficina" resolve to the same aliases. Casa and Trabajo
must be configured in the app first.

## Example phrases (Spanish)

Matching ignores case, accents, and punctuation. Ending with "con BiciRadar", "en BiciRadar", or "usando BiciRadar"
is optional; "Bici Radar" is accepted as well.

| Intent | Phrases |
| --- | --- |
| Nearest station | "Estacion mas cercana", "Cual es la estacion mas cercana", "Que estacion tengo mas cerca" |
| Bikes nearby | "Hay bicis cerca", "Donde puedo coger una bici", "Donde hay bicis cerca" |
| Free docks nearby | "Donde dejo la bici", "Donde puedo aparcar la bici", "Hay huecos cerca", "Hay sitio cerca" |
| Favorites | "Abre mis favoritas", "Mis favoritas" |
| Station status | "Como esta casa", "Como esta mi estacion de casa", "Que tal la de trabajo", "Estado de mi estacion de casa" |
| Bike count | "Cuantas bicis hay en casa", "Hay bicis en la de casa" |
| Dock count | "Cuantos huecos hay en el trabajo", "Hay sitio en Plaza Espana" |
| Route | "Llevame a casa", "Llevame al trabajo", "Llevame a la oficina", "Llevame a Plaza Espana" |

## Wear OS

The Wear OS app has its own static shortcuts (`wearApp/src/main/res/xml/shortcuts.xml`: nearest station and
favorite station), a `VOICE_COMMAND` entry point, and tiles. It does not use the Spanish phrase resolver above.

## Notes

- On the Android emulator, the most reliable validation method is launching intents or deep links directly
  (for example `biciradar://favorites`, `biciradar://station/<id>`).
- Whether Google Assistant or Gemini routes a spoken phrase to BiciRadar depends on the device and on Google; it
  can only be verified on a real device.
