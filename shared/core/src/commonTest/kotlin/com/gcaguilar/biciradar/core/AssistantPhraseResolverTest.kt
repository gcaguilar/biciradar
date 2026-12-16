package com.gcaguilar.biciradar.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AssistantPhraseResolverTest {
  private val resolver = DefaultAssistantPhraseResolver()

  private fun assertAction(
    phrase: String,
    action: String,
  ) {
    assertEquals(PhraseResolution(action = action), resolver.resolvePhrase(phrase), phrase)
  }

  private fun assertStation(
    phrase: String,
    action: String,
    query: String,
  ) {
    assertEquals(PhraseResolution(action = action, stationQuery = query), resolver.resolvePhrase(phrase), phrase)
  }

  @Test
  fun `nearest bike and slot phrases ignore accents case and app name`() {
    assertAction("Dónde puedo coger una bici con BiciRadar", ActionIds.NEAREST_STATION_WITH_BIKES_ACTION)
    assertAction("¿Hay bicis cerca en Bici Radar?", ActionIds.NEAREST_STATION_WITH_BIKES_ACTION)
    assertAction("hay bicis cerca usando biciradar", ActionIds.NEAREST_STATION_WITH_BIKES_ACTION)
    assertAction("Dónde dejo la bici", ActionIds.NEAREST_STATION_WITH_SLOTS_ACTION)
    assertAction("dónde puedo aparcar la bici", ActionIds.NEAREST_STATION_WITH_SLOTS_ACTION)
    assertAction("Hay huecos cerca en BiciRadar", ActionIds.NEAREST_STATION_WITH_SLOTS_ACTION)
    assertAction("Hay sitio cerca", ActionIds.NEAREST_STATION_WITH_SLOTS_ACTION)
    assertAction("Estación más cercana en BiciRadar", ActionIds.NEAREST_STATION_ACTION)
  }

  @Test
  fun `slot count phrases with hay sitio`() {
    assertStation("hay sitio en Plaza España", ActionIds.STATION_SLOT_COUNT_ACTION, "plaza espana")
    assertStation("Cuántos huecos hay en el trabajo con BiciRadar", ActionIds.STATION_SLOT_COUNT_ACTION, "trabajo")
  }

  @Test
  fun `bike count phrases accept home work aliases`() {
    assertStation("hay bicis en la de casa", ActionIds.STATION_BIKE_COUNT_ACTION, "casa")
    assertStation("Cuántas bicis hay en casa con BiciRadar", ActionIds.STATION_BIKE_COUNT_ACTION, "casa")
  }

  @Test
  fun `status phrases resolve station aliases`() {
    assertStation("cómo está mi estación de casa", ActionIds.STATION_STATUS_ACTION, "casa")
    assertStation("qué tal la de trabajo", ActionIds.STATION_STATUS_ACTION, "trabajo")
    assertStation("estado de mi estación de casa", ActionIds.STATION_STATUS_ACTION, "casa")
    assertStation("Cómo está casa en BiciRadar", ActionIds.STATION_STATUS_ACTION, "casa")
    assertStation("Cómo está la estación Plaza Aragón", ActionIds.STATION_STATUS_ACTION, "plaza aragon")
  }

  @Test
  fun `route phrases resolve home work and office`() {
    assertStation("llévame a casa", ActionIds.ROUTE_TO_STATION_ACTION, "casa")
    assertStation("llévame al trabajo", ActionIds.ROUTE_TO_STATION_ACTION, "trabajo")
    assertStation("Llévame a la oficina con BiciRadar", ActionIds.ROUTE_TO_STATION_ACTION, "oficina")
    assertStation("Llévame a Plaza del Pilar con Bici Radar", ActionIds.ROUTE_TO_STATION_ACTION, "plaza del pilar")
  }

  @Test
  fun `generic or empty station placeholders do not resolve`() {
    assertNull(resolver.resolvePhrase("cómo está mi estación"))
    assertNull(resolver.resolvePhrase("abre BiciRadar"))
    assertNull(resolver.resolvePhrase("   "))
    assertNull(resolver.resolvePhrase(null))
  }

  @Test
  fun `existing canonical phrases keep working`() {
    assertAction("mis favoritas", ActionIds.FAVORITE_STATIONS_ACTION)
    assertAction("Mis favoritas en BiciRadar", ActionIds.FAVORITE_STATIONS_ACTION)
    assertAction("Abre mis favoritas con BiciRadar", ActionIds.FAVORITE_STATIONS_ACTION)
    assertAction("estacion cercana", ActionIds.NEAREST_STATION_ACTION)
    assertAction("cambiar ciudad", ActionIds.SELECT_CITY_ACTION)
    assertEquals(ActionIds.MAP_ACTION, resolver.canonicalAction("Mapa con BiciRadar"))
  }
}
