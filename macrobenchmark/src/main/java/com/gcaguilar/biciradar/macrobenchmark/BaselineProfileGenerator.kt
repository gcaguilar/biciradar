package com.gcaguilar.biciradar.macrobenchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import org.junit.Rule
import org.junit.Test

/**
 * Generates the Baseline Profile consumed by :androidApp. Start with cold startup
 * (startup profile); extend with deeper user journeys (Nearby, station detail, favorites,
 * map) once stable UI Automator selectors are available.
 */
class BaselineProfileGenerator {
  @get:Rule
  val baselineProfileRule = BaselineProfileRule()

  @Test
  fun startup() =
    baselineProfileRule.collect(
      packageName = TARGET_PACKAGE,
      includeInStartupProfile = true,
    ) {
      pressHome()
      startActivityAndWait()
    }
}
