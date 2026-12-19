package com.gcaguilar.biciradar.macrobenchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Measures cold/warm startup against a profileable release-like build.
 *
 * Results on emulators are not representative of physical devices; run these on
 * hardware for release decisions.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmarks {
  @get:Rule
  val benchmarkRule = MacrobenchmarkRule()

  @Test
  fun coldStartup() =
    benchmarkRule.measureRepeated(
      packageName = TARGET_PACKAGE,
      metrics = listOf(StartupTimingMetric()),
      iterations = 5,
      startupMode = StartupMode.COLD,
      compilationMode = CompilationMode.DEFAULT,
    ) {
      pressHome()
      startActivityAndWait()
    }

  @Test
  fun warmStartup() =
    benchmarkRule.measureRepeated(
      packageName = TARGET_PACKAGE,
      metrics = listOf(StartupTimingMetric()),
      iterations = 5,
      startupMode = StartupMode.WARM,
      compilationMode = CompilationMode.DEFAULT,
    ) {
      pressHome()
      startActivityAndWait()
    }
}
