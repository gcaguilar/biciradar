# Android - Google Assistant

Actions and shortcuts are implemented in:

- `androidApp/src/androidMain/res/xml/shortcuts.xml`
- `androidApp/src/androidMain/kotlin/com/gcaguilar/biciradar/AndroidLaunchRequestParser.kt`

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

## Example phrases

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

## Notes

- On Android emulator, the most reliable validation method is launching intents directly.
- Natural station-name recognition still depends on Google Assistant matching on the device.
