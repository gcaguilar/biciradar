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
  fun `guided onboarding moves to the optional notifications step after location`() {
    val checklist = OnboardingChecklistSnapshot(cityConfirmed = true, locationDecisionMade = true)

    assertEquals(GuidedOnboardingStep.NotificationsPermission, checklist.guidedOnboardingStep())
  }

  @Test
  fun `guided onboarding is done once both permission decisions are made`() {
    val checklist =
      OnboardingChecklistSnapshot(
        cityConfirmed = true,
        locationDecisionMade = true,
        notificationsDecisionMade = true,
      )

    assertEquals(GuidedOnboardingStep.Completed, checklist.guidedOnboardingStep())
  }
}
