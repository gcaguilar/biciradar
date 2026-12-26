package com.gcaguilar.biciradar.core

fun findStationMatchingQuery(
  stations: List<Station>,
  query: String?,
): Station? {
  val normalizedQuery = normalizeStationSearchQuery(query)
  if (normalizedQuery.isEmpty()) return stations.firstOrNull()
  val numericQuery = query.orEmpty().filter(Char::isDigit)

  return matchingStations(stations, normalizedQuery, numericQuery).minWithOrNull(stationOrder)?.station
}

fun findStationMatchingQueryOrPinnedAlias(
  stations: List<Station>,
  query: String?,
  homeStationId: String?,
  workStationId: String?,
): Station? {
  val alias = pinnedAlias(query)
  if (alias != null) {
    // "casa" / "trabajo" mean the pinned station only: when it is not set there is no answer,
    // never a random station whose name happens to contain the word.
    val pinnedStationId = if (alias == PinnedAlias.Home) homeStationId else workStationId
    return pinnedStationId?.let { id -> stations.firstOrNull { station -> station.id == id } }
  }
  return findStationMatchingQuery(stations, query)
}

fun filterStationsByQuery(
  stations: List<Station>,
  query: String,
): List<Station> {
  val normalizedQuery = normalizeStationSearchQuery(query)
  if (normalizedQuery.isEmpty()) return stations
  val numericQuery = query.filter(Char::isDigit)
  return matchingStations(stations, normalizedQuery, numericQuery)
    .sortedWith(stationOrder)
    .map(RankedStation::station)
    .toList()
}

private fun normalizeStationSearchQuery(value: String?): String =
  SearchTextNormalizer.normalizeStationSearchQuery(value)

private enum class PinnedAlias { Home, Work }

private fun pinnedAlias(query: String?): PinnedAlias? =
  when (normalizeStationSearchQuery(query)) {
    "casa", "mi casa", "home" -> PinnedAlias.Home
    "trabajo", "mi trabajo", "work", "oficina", "mi oficina" -> PinnedAlias.Work
    else -> null
  }

private data class RankedStation(
  val station: Station,
  val score: Int,
)

private val stationOrder =
  compareByDescending<RankedStation> { it.score }
    .thenBy { it.station.distanceMeters }
    .thenBy { it.station.name }

private fun matchingStations(
  stations: List<Station>,
  normalizedQuery: String,
  numericQuery: String,
): Sequence<RankedStation> {
  val queryTokens = normalizedQuery.split(' ')
  return stations
    .asSequence()
    .mapNotNull { station ->
      stationSearchScore(station, normalizedQuery, numericQuery, queryTokens)?.let { score ->
        RankedStation(station = station, score = score)
      }
    }
}

private fun stationSearchScore(
  station: Station,
  normalizedQuery: String,
  numericQuery: String,
  queryTokens: List<String>,
): Int? {
  val normalizedName = normalizeStationSearchQuery(station.name)
  val normalizedAddress = normalizeStationSearchQuery(station.address)
  val normalizedId = normalizeStationSearchQuery(station.id)
  val stationNumericId = if (numericQuery.isEmpty()) "" else station.id.filter(Char::isDigit)

  if (normalizedName.isEmpty() && normalizedAddress.isEmpty() && normalizedId.isEmpty()) return null

  if (normalizedQuery == normalizedId) return 10_000
  if (numericQuery.isNotEmpty() && stationNumericId == numericQuery) return 9_500
  if (normalizedQuery == normalizedName) return 9_000
  if (normalizedQuery == normalizedAddress) return 8_500

  if (normalizedName.startsWith("$normalizedQuery ")) return 8_000
  if (normalizedAddress.startsWith("$normalizedQuery ")) return 7_700

  val nameTokens = normalizedName.split(' ')
  if (queryTokens.all(nameTokens::contains)) {
    return 7_200 + queryTokens.size
  }
  val addressTokens = normalizedAddress.split(' ')
  val overlappingNameTokens = queryTokens.count { it in nameTokens || it in addressTokens }
  if (overlappingNameTokens == queryTokens.size) {
    return 6_700 + queryTokens.size
  }

  if (normalizedName.contains(normalizedQuery)) return 6_200
  if (normalizedAddress.contains(normalizedQuery)) return 5_700
  if (normalizedId.contains(normalizedQuery)) return 5_200
  if (numericQuery.isNotEmpty() && stationNumericId.contains(numericQuery)) return 5_000

  if (overlappingNameTokens > 0) {
    return 4_000 + overlappingNameTokens
  }

  return null
}
