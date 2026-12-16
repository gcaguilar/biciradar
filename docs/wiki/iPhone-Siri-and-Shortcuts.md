# iPhone - Siri and Shortcuts

Shortcuts are defined in `apple/iosApp/BiziShortcuts.swift`. Station and alias matching comes from the shared
Kotlin code (`Core`).

> **Language:** Siri phrases are currently available in **Spanish only**. The app UI is translated, but the voice
> phrases are not yet recognized in Catalan, English, Basque, or Galician.

## Example phrases

Say "Oye Siri" (or use the Shortcuts app) followed by one of these. Siri needs the app name, either as "en BiciRadar"
or "con BiciRadar".

- "Estacion mas cercana en BiciRadar"
- "Donde puedo coger una bici con BiciRadar"
- "Hay bicis cerca en BiciRadar"
- "Donde dejo la bici con BiciRadar"
- "Hay huecos cerca en BiciRadar"
- "Como esta <estacion> en BiciRadar"
- "Llevame a <estacion> con BiciRadar"
- "Como esta casa en BiciRadar"
- "Cuantas bicis hay en casa con BiciRadar"
- "Cuantos huecos hay en el trabajo con BiciRadar"
- "Abre mis favoritas con BiciRadar"

`<estacion>` can be a station name, a number, or the Casa / Trabajo aliases (configure them in the app first).

## Current behavior

- Nearest station, bike availability, free docks, favorites, and routing requests open the app in the corresponding state.
- Status, bike count, and dock count requests can respond directly in Siri/Shortcuts without opening the app.
- The in-app guide (Profile > Shortcuts) lists the same phrases.

## Notes

- The exact phrases Siri offers depend on the iOS version and the system language; verify them on a real device.
