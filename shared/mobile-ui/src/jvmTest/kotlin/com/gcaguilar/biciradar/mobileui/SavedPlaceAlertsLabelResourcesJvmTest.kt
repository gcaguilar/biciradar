package com.gcaguilar.biciradar.mobileui

import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class SavedPlaceAlertsLabelResourcesJvmTest {
  private fun resourceStrings(localeDir: String): Map<String, String> {
    var dir = File(System.getProperty("user.dir")).absoluteFile
    while (!File(dir, "shared/mobile-ui/src/commonMain/composeResources").isDirectory) {
      dir = dir.parentFile ?: error("Could not locate composeResources from ${System.getProperty("user.dir")}")
    }
    val file = File(dir, "shared/mobile-ui/src/commonMain/composeResources/$localeDir/strings.xml")
    val content = file.readText()
    val regex = Regex("""<string name="([^"]+)">(.*?)</string>""", setOf(RegexOption.DOT_MATCHES_ALL))
    return regex.findAll(content).associate { match ->
      match.groupValues[1] to match.groupValues[2].replace("\\'", "'")
    }
  }

  private fun render(
    condition: SavedPlaceAlertCondition,
    strings: Map<String, String>,
  ): String =
    when (val spec = savedPlaceAlertConditionLabelSpec(condition)) {
      SavedPlaceAlertConditionLabelSpec.BikesSingular -> {
        strings.getValue("favoritesAlertConditionBikesSingular")
      }

      is SavedPlaceAlertConditionLabelSpec.BikesPlural -> {
        strings.getValue("favoritesAlertConditionBikesPlural").replace("%1\$d", spec.count.toString())
      }

      SavedPlaceAlertConditionLabelSpec.DocksSingular -> {
        strings.getValue("favoritesAlertConditionSlotsSingular")
      }

      is SavedPlaceAlertConditionLabelSpec.DocksPlural -> {
        strings.getValue("favoritesAlertConditionSlotsPlural").replace("%1\$d", spec.count.toString())
      }

      SavedPlaceAlertConditionLabelSpec.BikesZero -> {
        strings.getValue("favoritesAlertConditionNoBikes")
      }

      SavedPlaceAlertConditionLabelSpec.DocksZero -> {
        strings.getValue("favoritesAlertConditionNoSlots")
      }
    }

  @Test
  fun `condition label formatting uses the existing plural resources in Spanish and English`() {
    val es = resourceStrings("values")
    val en = resourceStrings("values-en")

    assertEquals("3+ bicis", render(SavedPlaceAlertCondition.BikesAtLeast(3), es))
    assertEquals("Alerta por bici", render(SavedPlaceAlertCondition.BikesAtLeast(1), es))
    assertEquals("5+ huecos", render(SavedPlaceAlertCondition.DocksAtLeast(5), es))
    assertEquals("Alerta por hueco", render(SavedPlaceAlertCondition.DocksAtLeast(1), es))

    assertEquals("3+ bikes", render(SavedPlaceAlertCondition.BikesAtLeast(3), en))
    assertEquals("Bike alert", render(SavedPlaceAlertCondition.BikesAtLeast(1), en))
    assertEquals("5+ slots", render(SavedPlaceAlertCondition.DocksAtLeast(5), en))
    assertEquals("Slot alert", render(SavedPlaceAlertCondition.DocksAtLeast(1), en))
  }
}
