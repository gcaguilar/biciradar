package com.gcaguilar.biciradar.mobileui

import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationHourlyPattern
import kotlin.math.roundToInt

/**
 * Disponibilidad habitual de una estación a la hora actual, derivada del patrón de uso.
 *
 * [docks] es `null` cuando el operador no publica huecos libres, de modo que nunca se muestra
 * un valor inventado.
 */
internal data class StationExpectation(
  val bikes: Int,
  val docks: Int?,
)

/**
 * Calcula la expectativa para [station] a la hora [hour] / [isWeekend] usando exactamente esa hora
 * del patrón. Devuelve `null` si no hay datos para esa hora y tipo de día.
 */
internal fun stationExpectation(
  station: Station,
  patterns: List<StationHourlyPattern>,
  hour: Int,
  isWeekend: Boolean,
): StationExpectation? {
  val pattern = patterns.exactPatternFor(hour, isWeekend) ?: return null
  if (pattern.sampleCount <= 0 || !pattern.bikesAvg.isFinite() || pattern.bikesAvg < 0.0) return null
  // Sin huecos publicados (negativos, o 0 constante en el patrón y en vivo) no se afirma nada.
  val docksPublished =
    station.slotsFree >= 0 &&
      pattern.anchorsAvg.isFinite() &&
      pattern.anchorsAvg >= 0.0 &&
      !(station.slotsFree == 0 && pattern.anchorsAvg <= 0.0)
  return StationExpectation(
    bikes = pattern.bikesAvg.roundToInt(),
    docks = if (docksPublished) pattern.anchorsAvg.roundToInt() else null,
  )
}
