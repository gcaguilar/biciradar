package com.gcaguilar.biciradar.mobileui.usecases

import com.gcaguilar.biciradar.core.OnboardingChecklistSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals

class ResolveOnboardingPresentationUseCaseTest {
  private val useCase = ResolveOnboardingPresentationUseCase()

  @Test
  fun `requires city selection when city is not configured`() {
    val result =
      useCase.execute(
        OnboardingPresentationInput(
          checklist = OnboardingChecklistSnapshot(),
          cityConfigured = false,
          launchSource = OnboardingLaunchSource.Automatic,
        ),
      )

    assertEquals(true, result.isCitySelectionRequired)
    assertEquals(false, result.shouldShowGuidedOnboarding)
  }

  private fun resolve(
    checklist: OnboardingChecklistSnapshot,
    source: OnboardingLaunchSource = OnboardingLaunchSource.Automatic,
  ) = useCase.execute(
    OnboardingPresentationInput(checklist = checklist, cityConfigured = true, launchSource = source),
  )

  @Test
  fun `shows guided onboarding right after city selection`() {
    val result = resolve(OnboardingChecklistSnapshot(cityConfirmed = true))

    assertEquals(false, result.isCitySelectionRequired)
    assertEquals(true, result.shouldShowGuidedOnboarding)
  }

  @Test
  fun `keeps guided onboarding while notifications decision is pending`() {
    val result =
      resolve(OnboardingChecklistSnapshot(cityConfirmed = true, locationDecisionMade = true))

    assertEquals(true, result.shouldShowGuidedOnboarding)
  }

  @Test
  fun `favorites saved places and surfaces never block onboarding`() {
    val result =
      resolve(
        OnboardingChecklistSnapshot(
          cityConfirmed = true,
          locationDecisionMade = true,
          notificationsDecisionMade = true,
          firstStationSaved = false,
          savedPlacesConfigured = false,
          surfacesDiscovered = false,
        ),
      )

    assertEquals(false, result.shouldShowGuidedOnboarding)
  }

  @Test
  fun `hides guided onboarding when checklist is completed`() {
    val result =
      resolve(
        OnboardingChecklistSnapshot(
          cityConfirmed = true,
          locationDecisionMade = true,
          notificationsDecisionMade = true,
          completedAtEpoch = 123L,
        ),
      )

    assertEquals(false, result.shouldShowGuidedOnboarding)
  }

  @Test
  fun `completed onboarding is hidden on automatic launch even with undecided permissions`() {
    val result = resolve(OnboardingChecklistSnapshot(cityConfirmed = true, completedAtEpoch = 1L))

    assertEquals(false, result.shouldShowGuidedOnboarding)
  }

  @Test
  fun `settings launch reopens undecided permission steps after completion`() {
    val result =
      resolve(
        OnboardingChecklistSnapshot(
          cityConfirmed = true,
          locationDecisionMade = true,
          completedAtEpoch = 1L,
        ),
        OnboardingLaunchSource.Settings,
      )

    assertEquals(true, result.shouldShowGuidedOnboarding)
  }

  @Test
  fun `settings launch does nothing when every decision was already made`() {
    val result =
      resolve(
        OnboardingChecklistSnapshot(
          cityConfirmed = true,
          locationDecisionMade = true,
          notificationsDecisionMade = true,
          completedAtEpoch = 1L,
        ),
        OnboardingLaunchSource.Settings,
      )

    assertEquals(false, result.shouldShowGuidedOnboarding)
  }
}
