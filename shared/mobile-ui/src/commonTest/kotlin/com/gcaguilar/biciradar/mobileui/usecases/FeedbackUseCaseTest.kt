package com.gcaguilar.biciradar.mobileui.usecases

import com.gcaguilar.biciradar.core.AppUpdatePrompter
import com.gcaguilar.biciradar.core.NoOpReviewPrompter
import com.gcaguilar.biciradar.core.UpdateAvailabilityState
import com.gcaguilar.biciradar.testutils.FakeEngagementRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedbackUseCaseTest {
  @Test
  fun `complete update failure opens store listing`() =
    runTest {
      val updatePrompter = FakeUpdatePrompter(completeResult = false)
      val useCase = createUseCase(updatePrompter)

      useCase.completeFlexibleUpdateIfReady()

      assertEquals(1, updatePrompter.completeCount)
      assertEquals(1, updatePrompter.openStoreCount)
    }

  @Test
  fun `complete update success does not open store listing`() =
    runTest {
      val updatePrompter = FakeUpdatePrompter(completeResult = true)
      val useCase = createUseCase(updatePrompter)

      useCase.completeFlexibleUpdateIfReady()

      assertEquals(1, updatePrompter.completeCount)
      assertEquals(0, updatePrompter.openStoreCount)
    }

  @Test
  fun `complete update exception falls back to store listing`() =
    runTest {
      val updatePrompter =
        FakeUpdatePrompter(
          completeError = IllegalStateException("complete failed"),
        )
      val useCase = createUseCase(updatePrompter)

      useCase.completeFlexibleUpdateIfReady()

      assertEquals(1, updatePrompter.openStoreCount)
    }

  @Test
  fun `complete update preserves cancellation`() =
    runTest {
      val updatePrompter =
        FakeUpdatePrompter(
          completeError = CancellationException("cancelled"),
        )
      val useCase = createUseCase(updatePrompter)

      assertFailsWith<CancellationException> {
        useCase.completeFlexibleUpdateIfReady()
      }

      assertEquals(0, updatePrompter.openStoreCount)
    }

  @Test
  fun `dismissed update version does not suppress future versions`() =
    runTest {
      val engagementRepository = FakeEngagementRepository()
      val useCase =
        FeedbackUseCase(
          appUpdatePrompter = FakeUpdatePrompter(),
          reviewPrompter = NoOpReviewPrompter,
          engagementRepository = engagementRepository,
        )

      useCase.markUpdateBannerDismissed("1.2.0", 1L)

      assertTrue(useCase.isUpdateBannerDismissed("1.2.0"))
      assertFalse(useCase.isUpdateBannerDismissed("1.3.0"))
    }

  private fun createUseCase(updatePrompter: FakeUpdatePrompter): FeedbackUseCase =
    FeedbackUseCase(
      appUpdatePrompter = updatePrompter,
      reviewPrompter = NoOpReviewPrompter,
      engagementRepository = FakeEngagementRepository(),
    )
}

private class FakeUpdatePrompter(
  private val completeResult: Boolean = false,
  private val completeError: Throwable? = null,
) : AppUpdatePrompter {
  var completeCount = 0
  var openStoreCount = 0

  override suspend fun checkForUpdate(): UpdateAvailabilityState = UpdateAvailabilityState.Unknown

  override suspend fun startFlexibleUpdate(): Boolean = false

  override suspend fun completeFlexibleUpdateIfReady(): Boolean {
    completeCount++
    completeError?.let { throw it }
    return completeResult
  }

  override fun openStoreListing() {
    openStoreCount++
  }
}
