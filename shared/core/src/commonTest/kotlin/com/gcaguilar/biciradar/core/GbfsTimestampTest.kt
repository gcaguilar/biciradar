package com.gcaguilar.biciradar.core

import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GbfsTimestampTest {
  @Test
  fun `parses numeric seconds and milliseconds`() {
    assertEquals(1_710_000_000_000L, gbfsTimestampToEpochMillis(JsonPrimitive(1_710_000_000L)))
    assertEquals(1_710_000_000_123L, gbfsTimestampToEpochMillis(JsonPrimitive(1_710_000_000_123L)))
    assertEquals(1_710_000_000_000L, gbfsTimestampToEpochMillis(JsonPrimitive("1710000000")))
  }

  @Test
  fun `parses RFC 3339 strings from GBFS 3 feeds`() {
    assertEquals(1_797_593_180_361L, gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T11:26:20.361Z")))
    assertEquals(1_797_593_180_000L, gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T11:26:20Z")))
    assertEquals(1_797_593_180_200L, gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T11:26:20.2Z")))
    assertEquals(1_797_593_180_060L, gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T11:26:20.06Z")))
    assertEquals(1_797_593_180_123L, gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T11:26:20.123456Z")))
    assertEquals(1_797_559_890_000L, gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T02:11:30Z")))
  }

  @Test
  fun `applies timezone offsets`() {
    assertEquals(1_797_593_180_000L, gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T12:26:20+01:00")))
    assertEquals(1_797_593_180_000L, gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T12:26:20+0100")))
    assertEquals(1_797_593_180_000L, gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T06:26:20-05:00")))
  }

  @Test
  fun `returns null for missing, non-positive or malformed values`() {
    assertNull(gbfsTimestampToEpochMillis(null))
    assertNull(gbfsTimestampToEpochMillis(JsonPrimitive("")))
    assertNull(gbfsTimestampToEpochMillis(JsonPrimitive(0L)))
    assertNull(gbfsTimestampToEpochMillis(JsonPrimitive(-1L)))
    assertNull(gbfsTimestampToEpochMillis(JsonPrimitive("1970-01-01T00:00:00Z")))
    assertNull(gbfsTimestampToEpochMillis(JsonPrimitive("not-a-date")))
    assertNull(gbfsTimestampToEpochMillis(JsonPrimitive("2026-13-18T11:26:20Z")))
    assertNull(gbfsTimestampToEpochMillis(JsonPrimitive("2026-02-30T11:26:20Z")))
    assertNull(gbfsTimestampToEpochMillis(JsonPrimitive("2026-12-18T11:26:20.")))
  }
}
