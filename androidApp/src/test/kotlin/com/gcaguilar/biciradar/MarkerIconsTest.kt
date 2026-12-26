package com.gcaguilar.biciradar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class MarkerIconsTest {
  @Test
  fun `reuse icons across refreshes and selection changes within a map`() {
    var requests = 0
    val icons = MarkerIcons { hue -> ++requests to hue }
    val colors = listOf(120f, 0f, 30f)
    repeat(600) { icons[colors[it % colors.size]] }
    assertEquals(3, requests)
    val selected = icons[130f]
    repeat(600) { icons[colors[it % colors.size]] }
    assertSame(selected, icons[130f])
    assertEquals(4, requests)
  }
}
