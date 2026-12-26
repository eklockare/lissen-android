package org.grakovne.lissen.viewmodel

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.grakovne.lissen.channel.audiobookshelf.common.api.AudioBookshelfRepository
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.domain.HardcoverBookState
import org.grakovne.lissen.domain.HardcoverStatus
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HardcoverViewModelTest {
  private val testDispatcher = UnconfinedTestDispatcher()

  private val repository = mockk<AudioBookshelfRepository>()

  private lateinit var viewModel: HardcoverViewModel

  @BeforeEach
  fun setup() {
    Dispatchers.setMain(testDispatcher)
    viewModel = HardcoverViewModel(repository)
  }

  @AfterEach
  fun teardown() {
    Dispatchers.resetMain()
  }

  private fun state(
    hcId: String = "hc-1",
    hcRating: Float? = null,
    hcRatingsCount: Int = 0,
  ) = HardcoverBookState(
    hcId = hcId,
    title = "T",
    author = null,
    cover = null,
    status = HardcoverStatus.READ,
    rating = null,
    hcRating = hcRating,
    hcRatingsCount = hcRatingsCount,
    review = null,
    privacy = null,
    datesRead = emptyList(),
    lists = emptyList(),
    userTags = emptyList(),
  )

  @Test
  fun `load carries the community rating into the Ready state`() =
    runTest {
      coEvery { repository.fetchHardcoverUserBook("item-1") } returns
        OperationResult.Success(state(hcRating = 4.3f, hcRatingsCount = 2460))
      coEvery { repository.fetchHardcoverLists() } returns OperationResult.Success(emptyList())

      viewModel.load("item-1")

      val ready = viewModel.uiState.value as HardcoverViewModel.UiState.Ready
      assertEquals(4.3f, ready.state.hcRating)
      assertEquals(2460, ready.state.hcRatingsCount)
    }

  @Test
  fun `load keeps a null rating and zero count so the ui hides the row`() =
    runTest {
      coEvery { repository.fetchHardcoverUserBook("item-2") } returns
        OperationResult.Success(state(hcRating = null, hcRatingsCount = 0))
      coEvery { repository.fetchHardcoverLists() } returns OperationResult.Success(emptyList())

      viewModel.load("item-2")

      val ready = viewModel.uiState.value as HardcoverViewModel.UiState.Ready
      assertNull(ready.state.hcRating)
      assertEquals(0, ready.state.hcRatingsCount)
    }

  @Test
  fun `load maps 404 to NotMatched so the whole section hides`() =
    runTest {
      coEvery { repository.fetchHardcoverUserBook("item-3") } returns
        OperationResult.Error(OperationError.NotFoundError)

      viewModel.load("item-3")

      assertTrue(viewModel.uiState.value is HardcoverViewModel.UiState.NotMatched)
    }
}
