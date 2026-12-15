package com.gcaguilar.biciradar.mobileui

import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SavedPlaceAlertsUiLogicTest {
  private fun ruleFor(condition: SavedPlaceAlertCondition): SavedPlaceAlertRule {
    val target = SavedPlaceAlertTarget.Home("station-1", "zaragoza", "Casa")
    return SavedPlaceAlertRule(
      id = target.identityKey(),
      target = target,
      condition = condition,
      isEnabled = true,
    )
  }

  @Test
  fun `editor threshold reopens from existing bike and dock rules`() {
    val bikeState = initialSavedPlaceAlertThresholdState(ruleFor(SavedPlaceAlertCondition.BikesAtLeast(3)))
    assertEquals(
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Bikes,
        count = 3,
      ),
      bikeState,
    )
    assertEquals(SavedPlaceAlertCondition.BikesAtLeast(3), bikeState.toCondition())

    val dockState = initialSavedPlaceAlertThresholdState(ruleFor(SavedPlaceAlertCondition.DocksAtLeast(5)))
    assertEquals(
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Docks,
        count = 5,
      ),
      dockState,
    )
    assertEquals(SavedPlaceAlertCondition.DocksAtLeast(5), dockState.toCondition())
  }

  @Test
  fun `editor threshold defaults to one when there is no threshold rule`() {
    val expected =
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Bikes,
        count = 1,
      )
    assertEquals(expected, initialSavedPlaceAlertThresholdState(null))
    assertEquals(expected, initialSavedPlaceAlertThresholdState(ruleFor(SavedPlaceAlertCondition.BikesEqualsZero)))
    assertEquals(expected, initialSavedPlaceAlertThresholdState(ruleFor(SavedPlaceAlertCondition.DocksEqualsZero)))
  }

  @Test
  fun `editor threshold never goes below one or above maximum`() {
    val minimum =
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Bikes,
        count = SAVED_PLACE_ALERT_THRESHOLD_MIN,
      )
    assertEquals(minimum, minimum.decrease())
    assertEquals(SavedPlaceAlertCondition.BikesAtLeast(1), minimum.toCondition())

    val maximum =
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Docks,
        count = SAVED_PLACE_ALERT_THRESHOLD_MAX,
      )
    assertEquals(maximum, maximum.increase())
    assertEquals(SavedPlaceAlertCondition.DocksAtLeast(SAVED_PLACE_ALERT_THRESHOLD_MAX), maximum.toCondition())

    assertFailsWith<IllegalArgumentException> {
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Bikes,
        count = 0,
      )
    }
    assertFailsWith<IllegalArgumentException> {
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Docks,
        count = -3,
      )
    }
    assertFailsWith<IllegalArgumentException> {
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Docks,
        count = SAVED_PLACE_ALERT_THRESHOLD_MAX + 1,
      )
    }
  }

  @Test
  fun `condition labels use singular for one and plural with the configured count`() {
    assertEquals(
      SavedPlaceAlertConditionLabelSpec.BikesSingular,
      savedPlaceAlertConditionLabelSpec(SavedPlaceAlertCondition.BikesAtLeast(1)),
    )
    assertEquals(
      SavedPlaceAlertConditionLabelSpec.BikesPlural(3),
      savedPlaceAlertConditionLabelSpec(SavedPlaceAlertCondition.BikesAtLeast(3)),
    )
    assertEquals(
      SavedPlaceAlertConditionLabelSpec.DocksSingular,
      savedPlaceAlertConditionLabelSpec(SavedPlaceAlertCondition.DocksAtLeast(1)),
    )
    assertEquals(
      SavedPlaceAlertConditionLabelSpec.DocksPlural(5),
      savedPlaceAlertConditionLabelSpec(SavedPlaceAlertCondition.DocksAtLeast(5)),
    )
    assertEquals(
      SavedPlaceAlertConditionLabelSpec.BikesZero,
      savedPlaceAlertConditionLabelSpec(SavedPlaceAlertCondition.BikesEqualsZero),
    )
    assertEquals(
      SavedPlaceAlertConditionLabelSpec.DocksZero,
      savedPlaceAlertConditionLabelSpec(SavedPlaceAlertCondition.DocksEqualsZero),
    )
  }
}
