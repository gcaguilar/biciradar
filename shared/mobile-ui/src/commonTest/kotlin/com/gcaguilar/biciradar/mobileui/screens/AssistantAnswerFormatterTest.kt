package com.gcaguilar.biciradar.mobileui.screens

import com.gcaguilar.biciradar.core.AssistantAnswer
import com.gcaguilar.biciradar.core.AssistantAvailability
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AssistantAnswerFormatterTest {
  private val formatter =
    AssistantAnswerFormatter {
      key,
      args,
      ->
      if (args.isEmpty()) key else "$key(${args.joinToString("|")})"
    }

  private fun availability(
    bikes: Int = 5,
    slots: Int = 3,
    distance: Int = 300,
    offline: Boolean = false,
    stale: Boolean = false,
    age: Int? = null,
  ) = AssistantAvailability(
    stationId = "s1",
    stationName = "Plaza España",
    bikesAvailable = bikes,
    slotsFree = slots,
    distanceMeters = distance,
    isOffline = offline,
    isStale = stale,
    ageKnown = age != null,
    ageMinutes = age ?: 0,
  )

  @Test
  fun `status picks plural form per count`() =
    runTest {
      assertEquals("speech.status.bnsn(Plaza España|5|3)", formatter.format(AssistantAnswer.Status(availability())))
      assertEquals(
        "speech.status.b1sn(Plaza España|1|4)",
        formatter.format(AssistantAnswer.Status(availability(bikes = 1, slots = 4))),
      )
      assertEquals(
        "speech.status.b0sn(Plaza España|0|6)",
        formatter.format(AssistantAnswer.Status(availability(bikes = 0, slots = 6))),
      )
      assertEquals(
        "speech.status.bns1(Plaza España|5|1)",
        formatter.format(AssistantAnswer.Status(availability(slots = 1))),
      )
    }

  @Test
  fun `stale and offline never use the live templates`() =
    runTest {
      assertEquals(
        "speech.stale(Plaza España|speech.noun.bike.many(5)|speech.noun.slot.many(3)|speech.ago.minutes(12))",
        formatter.format(AssistantAnswer.Status(availability(stale = true, age = 12))),
      )
      assertEquals(
        "speech.offline(Plaza España|speech.noun.bike.many(5)|speech.noun.slot.many(3))",
        formatter.format(AssistantAnswer.Status(availability(offline = true, age = 12))),
      )
    }

  @Test
  fun `distance is spoken in tens of meters and kilometers`() =
    runTest {
      assertEquals("speech.length.m(300)", formatter.lengthPhrase(297))
      assertEquals("speech.length.km(1|2)", formatter.lengthPhrase(1200))
      assertEquals("speech.length.km1", formatter.lengthPhrase(1000))
      assertEquals("speech.length.kmN(2)", formatter.lengthPhrase(2000))
    }

  @Test
  fun `nearest outside radius uses the outside template and radius phrase`() =
    runTest {
      val answer =
        AssistantAnswer.Nearest(
          availability = availability(distance = 700),
          requiresBikes = true,
          requiresSlots = false,
          outsideRadius = true,
          radiusMeters = 500,
        )

      val text = formatter.format(answer)

      assertEquals(
        "speech.outside.bikes(speech.length.m(500)|Plaza España|speech.distance.at(speech.length.m(700))|" +
          "speech.noun.bike.many(5)|speech.noun.slot.many(3))",
        text,
      )
    }

  @Test
  fun `favorites choose one many or more`() =
    runTest {
      assertEquals(
        "speech.favorites.one(1|A)",
        formatter.format(AssistantAnswer.Favorites(1, listOf("A"))),
      )
      assertEquals(
        "speech.favorites.many(3|A, B speech.list.and C)",
        formatter.format(AssistantAnswer.Favorites(3, listOf("A", "B", "C"))),
      )
      assertEquals(
        "speech.favorites.more(5|A, B speech.list.and C)",
        formatter.format(AssistantAnswer.Favorites(5, listOf("A", "B", "C"))),
      )
    }
}
