package com.gcaguilar.biciradar.mobileui.experience

import com.gcaguilar.biciradar.core.OnboardingChecklistSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals

class GuidedOnboardingFlowTest {
  @Test
  fun `guided onboarding starts with location right after city selection`() {
    val checklist = OnboardingChecklistSnapshot(cityConfirmed = true)

    assertEquals(GuidedOnboardingStep.LocationPermission, checklist.guidedOnboardingStep())
  }

  @Test
  fun `guided onboarding ignores the removed highlights flag`() {
    val checklist = OnboardingChecklistSnapshot(cityConfirmed = true, featureHighlightsSeen = true)

    assertEquals(GuidedOnboardingStep.LocationPermission, checklist.guidedOnboardingStep())
  }

  @Test
  fun `guided onboarding is done once the location decision is made without asking for notifications`() {
    val checklist = OnboardingChecklistSnapshot(cityConfirmed = true, locationDecisionMade = true)

    assertEquals(GuidedOnboardingStep.Completed, checklist.guidedOnboardingStep())
  }
}
