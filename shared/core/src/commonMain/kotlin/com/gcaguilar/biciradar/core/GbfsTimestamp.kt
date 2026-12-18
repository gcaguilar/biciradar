package com.gcaguilar.biciradar.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * Converts a GBFS `last_reported` value to epoch milliseconds.
 *
 * GBFS 2.x sends integer POSIX seconds, GBFS 3.0 sends RFC 3339 date-time
 * strings, and some operators send milliseconds. Unknown or non-positive values
 * return `null` instead of failing the whole feed.
 */
internal fun gbfsTimestampToEpochMillis(timestamp: JsonElement?): Long? {
  val primitive = timestamp as? JsonPrimitive ?: return null
  val raw = primitive.content.trim()
  if (raw.isEmpty()) return null
  val millis =
    if (primitive.isString) {
      parseIso8601EpochMillis(raw) ?: parseNumericEpochMillis(raw)
    } else {
      parseNumericEpochMillis(raw)
    }
  return millis?.takeIf { it > 0L }
}

private fun parseNumericEpochMillis(raw: String): Long? {
  val value = raw.toDoubleOrNull() ?: return null
  if (!value.isFinite() || value <= 0.0) return null
  val millis = if (value < 100_000_000_000.0) value * 1_000.0 else value
  return millis.toLong()
}

/**
 * Parses `YYYY-MM-DDTHH:MM:SS[.fraction][Z|±HH:MM]` to epoch milliseconds.
 * Missing timezone is treated as UTC. Returns `null` for malformed values.
 */
internal fun parseIso8601EpochMillis(raw: String): Long? {
  val value = raw.trim()
  if (value.length < 19) return null
  if (value[4] != '-' || value[7] != '-' || value[10] !in ISO_DATE_TIME_SEPARATORS) return null
  if (value[13] != ':' || value[16] != ':') return null

  val year = value.substring(0, 4).toIntOrNull() ?: return null
  val month = value.substring(5, 7).toIntOrNull() ?: return null
  val day = value.substring(8, 10).toIntOrNull() ?: return null
  val hour = value.substring(11, 13).toIntOrNull() ?: return null
  val minute = value.substring(14, 16).toIntOrNull() ?: return null
  val second = value.substring(17, 19).toIntOrNull() ?: return null
  if (month !in 1..12 || day !in 1..daysInMonth(year, month)) return null
  if (hour !in 0..23 || minute !in 0..59 || second !in 0..60) return null

  var index = 19
  var millis = 0
  if (index < value.length && (value[index] == '.' || value[index] == ',')) {
    val fractionStart = ++index
    while (index < value.length && value[index].isDigit()) index++
    if (index == fractionStart) return null
    val digits = value.substring(fractionStart, index)
    val padded = digits.take(3).padEnd(3, '0')
    millis = padded.toIntOrNull() ?: return null
  }

  var offsetSeconds = 0
  if (index < value.length) {
    when (val zone = value[index]) {
      'Z', 'z' -> {
        index++
        if (index != value.length) return null
      }

      '+', '-' -> {
        val sign = if (zone == '+') 1 else -1
        val zoneText = value.substring(index + 1)
        val offsetMinutes =
          when {
            zoneText.length == 5 && zoneText[2] == ':' -> {
              zoneText.substring(0, 2).toIntOrNull()?.let { h ->
                zoneText.substring(3, 5).toIntOrNull()?.let { m -> h * 60 + m }
              }
            }

            zoneText.length == 4 -> {
              zoneText.substring(0, 2).toIntOrNull()?.let { h ->
                zoneText.substring(2, 4).toIntOrNull()?.let { m -> h * 60 + m }
              }
            }

            zoneText.length == 2 -> {
              zoneText.toIntOrNull()?.let { it * 60 }
            }

            else -> {
              null
            }
          } ?: return null
        if (offsetMinutes / 60 !in 0..23 || offsetMinutes % 60 !in 0..59) return null
        offsetSeconds = sign * offsetMinutes * 60
        index = value.length
      }

      else -> {
        return null
      }
    }
  }
  if (index != value.length) return null

  val days = daysFromCivil(year, month, day)
  val localSeconds = days * SECONDS_PER_DAY + hour * 3600L + minute * 60L + second
  return (localSeconds - offsetSeconds) * 1_000L + millis
}

private fun daysInMonth(
  year: Int,
  month: Int,
): Int =
  when (month) {
    2 -> if (isLeapYear(year)) 29 else 28
    4, 6, 9, 11 -> 30
    else -> 31
  }

private fun isLeapYear(year: Int): Boolean = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

/** Days since 1970-01-01 for a proleptic Gregorian date (Howard Hinnant's algorithm). */
private fun daysFromCivil(
  year: Int,
  month: Int,
  day: Int,
): Long {
  val adjustedYear = (if (month <= 2) year - 1 else year).toLong()
  val era = (if (adjustedYear >= 0) adjustedYear else adjustedYear - 399) / 400
  val yearOfEra = adjustedYear - era * 400
  val monthPrime = (month + if (month > 2) -3 else 9).toLong()
  val dayOfYear = (153 * monthPrime + 2) / 5 + day - 1
  val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
  return era * 146_097 + dayOfEra - 719_468
}

private const val SECONDS_PER_DAY = 86_400L
private val ISO_DATE_TIME_SEPARATORS = setOf('T', 't', ' ')
