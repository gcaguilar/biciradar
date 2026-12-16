package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.gcaguilar.biciradar.core.AssistantAnswer
import com.gcaguilar.biciradar.core.AssistantAvailability
import com.gcaguilar.biciradar.core.spokenKilometerTenths
import com.gcaguilar.biciradar.core.spokenMetersRoundedToTens
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.allStringResources
import org.jetbrains.compose.resources.getString

/** Looks up a localised template by dotted key (`speech.status.b0s0`) and formats it. */
internal typealias SpeechLookup = suspend (key: String, args: List<Any>) -> String

private const val MINUTES_PER_HOUR = 60
private const val METERS_PER_KILOMETER = 1000
private const val TENTHS_PER_KILOMETER = 10
private const val MAX_LISTED_FAVORITES = 3

/**
 * Turns a language-neutral [AssistantAnswer] into the same spoken Spanish/English/... sentence that
 * Siri and the watch use (Swift side: `BiziSpeech`). Order: station, main fact, secondary fact,
 * freshness.
 */
internal class AssistantAnswerFormatter(
  private val lookup: SpeechLookup,
) {
  suspend fun format(answer: AssistantAnswer): String =
    when (answer) {
      is AssistantAnswer.Status -> {
        status(answer.availability)
      }

      is AssistantAnswer.Bikes -> {
        single(answer.availability, bikesNoun(answer.availability.bikesAvailable)) { liveBikes(answer.availability) }
      }

      is AssistantAnswer.Slots -> {
        single(answer.availability, slotsNoun(answer.availability.slotsFree)) { liveSlots(answer.availability) }
      }

      is AssistantAnswer.Nearest -> {
        nearest(answer)
      }

      is AssistantAnswer.NoNearest -> {
        val kind =
          if (answer.requiresBikes) {
            "bikes"
          } else if (answer.requiresSlots) {
            "slots"
          } else {
            "any"
          }
        lookup("speech.nearest.none.$kind", emptyList())
      }

      is AssistantAnswer.RouteOpening -> {
        lookup("speech.route.opening", listOf(answer.stationName))
      }

      is AssistantAnswer.Favorites -> {
        favorites(answer)
      }

      AssistantAnswer.NoFavorites -> {
        lookup("speech.favorites.none", emptyList())
      }

      AssistantAnswer.NoLocation -> {
        lookup("speech.error.location", emptyList())
      }

      AssistantAnswer.StationNotFound -> {
        lookup("speech.station.notFound", emptyList())
      }

      AssistantAnswer.DataUnavailable -> {
        lookup("speech.error.data", emptyList())
      }
    }

  private suspend fun bikesNoun(count: Int): String =
    if (count == 1) lookup("speech.noun.bike.one", emptyList()) else lookup("speech.noun.bike.many", listOf(count))

  private suspend fun slotsNoun(count: Int): String =
    if (count == 1) lookup("speech.noun.slot.one", emptyList()) else lookup("speech.noun.slot.many", listOf(count))

  /** "300 metros" (rounded to tens) or "1,2 kilómetros" from 1000 m on. */
  suspend fun lengthPhrase(meters: Int): String {
    val rounded = spokenMetersRoundedToTens(meters)
    if (rounded < METERS_PER_KILOMETER) return lookup("speech.length.m", listOf(rounded))
    val tenths = spokenKilometerTenths(meters)
    val whole = tenths / TENTHS_PER_KILOMETER
    val decimal = tenths % TENTHS_PER_KILOMETER
    return when {
      decimal != 0 -> lookup("speech.length.km", listOf(whole, decimal))
      whole == 1 -> lookup("speech.length.km1", emptyList())
      else -> lookup("speech.length.kmN", listOf(whole))
    }
  }

  private suspend fun agoPhrase(minutes: Int): String {
    val safe = maxOf(1, minutes)
    if (safe < MINUTES_PER_HOUR) {
      return if (safe == 1) lookup("speech.ago.minute", emptyList()) else lookup("speech.ago.minutes", listOf(safe))
    }
    val hours = safe / MINUTES_PER_HOUR
    return if (hours == 1) lookup("speech.ago.hour", emptyList()) else lookup("speech.ago.hours", listOf(hours))
  }

  private suspend fun status(a: AssistantAvailability): String {
    val bikes = bikesNoun(a.bikesAvailable)
    val slots = slotsNoun(a.slotsFree)
    return when {
      a.isOffline -> {
        lookup("speech.offline", listOf(a.stationName, bikes, slots))
      }

      a.isStale && a.ageKnown -> {
        lookup("speech.stale", listOf(a.stationName, bikes, slots, agoPhrase(a.ageMinutes)))
      }

      a.isStale -> {
        lookup("speech.staleUnknown", listOf(a.stationName, bikes, slots))
      }

      else -> {
        val bikeKey =
          if (a.bikesAvailable <= 0) {
            "b0"
          } else if (a.bikesAvailable == 1) {
            "b1"
          } else {
            "bn"
          }
        val slotKey =
          if (a.slotsFree <= 0) {
            "s0"
          } else if (a.slotsFree == 1) {
            "s1"
          } else {
            "sn"
          }
        lookup("speech.status.$bikeKey$slotKey", listOf(a.stationName, a.bikesAvailable, a.slotsFree))
      }
    }
  }

  private suspend fun single(
    a: AssistantAvailability,
    noun: String,
    live: suspend () -> String,
  ): String =
    when {
      a.isOffline -> lookup("speech.offlineOne", listOf(a.stationName, noun))
      a.isStale && a.ageKnown -> lookup("speech.staleOne", listOf(a.stationName, noun, agoPhrase(a.ageMinutes)))
      a.isStale -> lookup("speech.staleUnknownOne", listOf(a.stationName, noun))
      else -> live()
    }

  private suspend fun liveBikes(a: AssistantAvailability): String {
    val key =
      if (a.bikesAvailable <= 0) {
        "none"
      } else if (a.bikesAvailable == 1) {
        "one"
      } else {
        "many"
      }
    return lookup("speech.bikes.$key", listOf(a.stationName, a.bikesAvailable))
  }

  private suspend fun liveSlots(a: AssistantAvailability): String {
    val key =
      if (a.slotsFree <= 0) {
        "none"
      } else if (a.slotsFree == 1) {
        "one"
      } else {
        "many"
      }
    return lookup("speech.slots.$key", listOf(a.stationName, a.slotsFree))
  }

  private suspend fun nearest(answer: AssistantAnswer.Nearest): String {
    val a = answer.availability
    val kind =
      if (answer.requiresBikes) {
        "bikes"
      } else if (answer.requiresSlots) {
        "slots"
      } else {
        "any"
      }
    val distance = lookup("speech.distance.at", listOf(lengthPhrase(a.distanceMeters)))
    val bikes = bikesNoun(a.bikesAvailable)
    val slots = slotsNoun(a.slotsFree)
    var sentence =
      if (answer.outsideRadius) {
        lookup("speech.outside.$kind", listOf(lengthPhrase(answer.radiusMeters), a.stationName, distance, bikes, slots))
      } else {
        lookup("speech.nearest.$kind", listOf(a.stationName, distance, bikes, slots))
      }
    if (a.isOffline) {
      sentence += " " + lookup("speech.nearest.suffix.offline", emptyList())
    } else if (a.isStale && a.ageKnown) {
      sentence += " " + lookup("speech.nearest.suffix.stale", listOf(agoPhrase(a.ageMinutes)))
    }
    return sentence
  }

  private suspend fun favorites(answer: AssistantAnswer.Favorites): String {
    if (answer.totalCount <= 0 || answer.names.isEmpty()) return lookup("speech.favorites.none", emptyList())
    val listed = answer.names.take(MAX_LISTED_FAVORITES)
    val and = lookup("speech.list.and", emptyList())
    val names =
      if (listed.size == 1) {
        listed.first()
      } else {
        listed.dropLast(1).joinToString(", ") + " " + and + " " + listed.last()
      }
    val key =
      when {
        answer.totalCount == 1 -> "speech.favorites.one"
        answer.totalCount <= listed.size -> "speech.favorites.many"
        else -> "speech.favorites.more"
      }
    return lookup(key, listOf(answer.totalCount, names))
  }
}

private fun dottedKeyToResourceName(key: String): String {
  val parts = key.split('.')
  return parts.first() + parts.drop(1).joinToString("") { part -> part.replaceFirstChar { it.uppercase() } }
}

/** Formats [answer] with the Compose string resources of the current locale. */
@Composable
internal fun rememberAssistantAnswerText(answer: AssistantAnswer?): String? {
  val text by produceState<String?>(initialValue = null, answer) {
    value =
      answer?.let {
        AssistantAnswerFormatter { key, args ->
          val resource = Res.allStringResources.getValue(dottedKeyToResourceName(key))
          getString(resource, *args.toTypedArray())
        }.format(it)
      }
  }
  return text
}
