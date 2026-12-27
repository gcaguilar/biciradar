package com.gcaguilar.biciradar.mobileui.screens

import kotlin.test.Test
import kotlin.test.assertEquals

class NearbyFavoriteSwipeTest {
  @Test
  fun onlyLeftwardMovementRevealsTheAction() {
    assertEquals(0f, swipeProgress(0f, 90f, 100f))
    assertEquals(0.5f, swipeProgress(0f, -50f, 100f))
    assertEquals(1f, swipeProgress(0.5f, -120f, 100f))
  }

  @Test
  fun reversingBeforeReleaseClosesTheAction() {
    val open = swipeProgress(0f, -200f, 100f)
    assertEquals(0.5f, swipeProgress(open, 50f, 100f))
    assertEquals(0f, swipeProgress(open, 150f, 100f))
  }
}
