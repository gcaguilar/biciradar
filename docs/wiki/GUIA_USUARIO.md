# BiciRadar User Guide

This guide is intended for end users of the app (not for development).

## What you can do with BiciRadar

- See the nearest station.
- Find stations with available bikes.
- Find stations with free docks.
- Open favorites.
- Check station status by name or number.
- Get directions to a station.

## iPhone: Siri and Shortcuts

Shortcuts are defined in `apple/iosApp/BiziShortcuts.swift`.

Example phrases:

- "Cual es la estacion mas cercana con BiciRadar"
- "Donde hay bicis cerca con BiciRadar"
- "Donde puedo dejar la bici con BiciRadar"
- "Abre mis favoritas con BiciRadar"
- "Como esta una estacion con BiciRadar"
- "Cuantas bicis hay en una estacion con BiciRadar"
- "Cuantos huecos hay en una estacion con BiciRadar"
- "Llevame a una estacion con BiciRadar"
- "Como esta casa con BiciRadar"
- "Como esta trabajo con BiciRadar"
- "Llevame a casa con BiciRadar"
- "Llevame a trabajo con BiciRadar"

Current behavior:

- Nearest station, bike availability, free docks, favorites, and routing requests open the app in the corresponding state.
- Status, bike count, and dock count requests can respond directly in Siri/Shortcuts without opening the app.

## Apple Watch: Siri and Shortcuts

Shortcuts are defined in `apple/watchApp/BiziWatchShortcuts.swift`.

Example phrases:

- "Cual es la estacion mas cercana con BiciRadar"
- "Donde hay bicis cerca con BiciRadar"
- "Donde puedo dejar la bici con BiciRadar"
- "Abre mis favoritas con BiciRadar"
- "Cuantas bicis hay en una estacion con BiciRadar"
- "Cuantos huecos hay en una estacion con BiciRadar"
- "Llevame a una estacion con BiciRadar"
- "Como esta casa con BiciRadar"
- "Como esta trabajo con BiciRadar"
- "Llevame a casa con BiciRadar"
- "Llevame a trabajo con BiciRadar"

Current behavior:

- The watch replies by voice for nearest station, bikes, docks, and favorites queries.
- The route action asks the paired iPhone to open navigation.

## Android: Google Assistant

Actions and shortcuts are implemented in:

- `androidApp/src/androidMain/res/xml/shortcuts.xml`
- `androidApp/src/androidMain/kotlin/com/gcaguilar/biciradar/AndroidLaunchRequestParser.kt`

Supported actions:

- `nearest_station`
- `nearest_station_with_bikes`
- `nearest_station_with_slots`
- `favorite_stations`
- `station_status`
- `station_bike_count`
- `station_slot_count`
- `route_to_station`
- `show_station`

Supported saved place aliases:

- `casa`, `mi casa`, `home`
- `trabajo`, `mi trabajo`, `work`
- `oficina`, `mi oficina`

Example phrases:

- "cual es la estacion mas cercana con BiciRadar"
- "donde hay bicis cerca con BiciRadar"
- "donde puedo dejar la bici con BiciRadar"
- "abre mis favoritas con BiciRadar"
- "como esta una estacion con BiciRadar"
- "cuantas bicis hay en una estacion con BiciRadar"
- "cuantos huecos hay en una estacion con BiciRadar"
- "llevame a una estacion con BiciRadar"
- "como esta casa con BiciRadar"
- "como esta trabajo con BiciRadar"
- "llevame a casa con BiciRadar"
- "llevame al trabajo con BiciRadar"

Notes:

- On Android emulator, the most reliable validation method is launching intents directly.
- Natural station-name recognition still depends on Google Assistant matching on the device.
