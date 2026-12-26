package org.grakovne.lissen.viewmodel

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.domain.SimilarBook
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SimilarBooksViewModelTest {
  private val testDispatcher = UnconfinedTestDispatcher()

  private val mediaChannel = mockk<LissenMediaProvider>(relaxed = true)

  private lateinit var viewModel: SimilarBooksViewModel

  @BeforeEach
  fun setup() {
    Dispatchers.setMain(testDispatcher)
    viewModel = SimilarBooksViewModel(mediaChannel)
    viewModel.discoverDebounceMillis = 0
  }

  @AfterEach
  fun teardown() {
    Dispatchers.resetMain()
  }

  private fun similarBook(
    hcId: String,
    title: String = "Book $hcId",
    inLibrary: Boolean = false,
  ) = SimilarBook(
    hcId = hcId,
    title = title,
    author = "Author $hcId",
    coverUrl = "https://proxy.local/cache/$hcId.webp",
    rating = 4.0,
    inLibrary = inLibrary,
  )

  // --- similar for item ---

  @Test
  fun `loadSimilarForItem loads books into Loaded state`() =
    runTest {
      coEvery { mediaChannel.fetchSimilarBooks(any(), any()) } returns
        OperationResult.Success(listOf(similarBook("1"), similarBook("2", inLibrary = true)))

      viewModel.loadSimilarForItem("item-1")

      val state = viewModel.similarForItem.value
      assertTrue(state is SimilarBooksUiState.Loaded)
      assertEquals(2, (state as SimilarBooksUiState.Loaded).books.size)
      coVerify(exactly = 1) { mediaChannel.fetchSimilarBooks("item-1", any()) }
    }

  @Test
  fun `loadSimilarForItem maps an empty response to Empty`() =
    runTest {
      coEvery { mediaChannel.fetchSimilarBooks(any(), any()) } returns OperationResult.Success(emptyList())

      viewModel.loadSimilarForItem("item-2")

      assertEquals(SimilarBooksUiState.Empty, viewModel.similarForItem.value)
    }

  @Test
  fun `loadSimilarForItem maps failure to Error`() =
    runTest {
      coEvery { mediaChannel.fetchSimilarBooks(any(), any()) } returns
        OperationResult.Error(OperationError.NetworkError)

      viewModel.loadSimilarForItem("item-3")

      val state = viewModel.similarForItem.value
      assertTrue(state is SimilarBooksUiState.Error)
      assertEquals(OperationError.NetworkError, (state as SimilarBooksUiState.Error).code)
    }

  @Test
  fun `loadSimilarForItem does not refetch the same item`() =
    runTest {
      coEvery { mediaChannel.fetchSimilarBooks(any(), any()) } returns
        OperationResult.Success(listOf(similarBook("1")))

      viewModel.loadSimilarForItem("item-4")
      viewModel.loadSimilarForItem("item-4")

      coVerify(exactly = 1) { mediaChannel.fetchSimilarBooks("item-4", any()) }
    }

  // --- discover search flow ---

  @Test
  fun `discover search returns results and picking one loads its similar row`() =
    runTest {
      coEvery { mediaChannel.discoverSearch(any(), any()) } returns
        OperationResult.Success(listOf(similarBook("hc-1"), similarBook("hc-2")))
      coEvery { mediaChannel.fetchDiscoverSimilar(any(), any()) } returns
        OperationResult.Success(listOf(similarBook("hc-3")))

      viewModel.setDiscoverMode(true)
      viewModel.updateDiscoverQuery("dune")

      val results = viewModel.discoverResults.value
      assertTrue(results is DiscoverSearchUiState.Loaded)
      assertEquals(listOf("hc-1", "hc-2"), (results as DiscoverSearchUiState.Loaded).results.map { it.hcId })

      viewModel.selectDiscoverResult(similarBook("hc-1", title = "Dune"))

      assertEquals("hc-1", viewModel.selectedDiscoverResult.value?.hcId)
      coVerify(exactly = 1) { mediaChannel.fetchDiscoverSimilar("hc-1", any()) }
      val similar = viewModel.discoverSimilar.value
      assertTrue(similar is SimilarBooksUiState.Loaded)
      assertEquals(listOf("hc-3"), (similar as SimilarBooksUiState.Loaded).books.map { it.hcId })
    }

  @Test
  fun `blank discover query resets results to idle without a request`() =
    runTest {
      viewModel.setDiscoverMode(true)
      viewModel.updateDiscoverQuery("dune")
      viewModel.updateDiscoverQuery("")

      assertEquals(DiscoverSearchUiState.Idle, viewModel.discoverResults.value)
      coVerify(exactly = 1) { mediaChannel.discoverSearch("dune", any()) }
    }

  @Test
  fun `discover search failure lands in Error state`() =
    runTest {
      coEvery { mediaChannel.discoverSearch(any(), any()) } returns
        OperationResult.Error(OperationError.InternalError)

      viewModel.setDiscoverMode(true)
      viewModel.updateDiscoverQuery("dune")

      val state = viewModel.discoverResults.value
      assertTrue(state is DiscoverSearchUiState.Error)
      assertEquals(OperationError.InternalError, (state as DiscoverSearchUiState.Error).code)
    }

  @Test
  fun `leaving discover mode resets the discover state`() =
    runTest {
      coEvery { mediaChannel.discoverSearch(any(), any()) } returns
        OperationResult.Success(listOf(similarBook("hc-1")))

      viewModel.setDiscoverMode(true)
      viewModel.updateDiscoverQuery("dune")
      viewModel.setDiscoverMode(false)

      assertEquals(false, viewModel.discoverMode.value)
      assertEquals("", viewModel.discoverQuery.value)
      assertEquals(DiscoverSearchUiState.Idle, viewModel.discoverResults.value)
      assertNull(viewModel.selectedDiscoverResult.value)
      assertEquals(SimilarBooksUiState.Idle, viewModel.discoverSimilar.value)
    }

  // --- want-to-read button states ---

  @Test
  fun `want button is idle before any action`() {
    assertEquals(WantState.IDLE, viewModel.wantStateOf("hc-9"))
  }

  @Test
  fun `want button goes ADDING while the request is in flight`() =
    runTest {
      val gate = CompletableDeferred<OperationResult<Unit>>()
      coEvery { mediaChannel.wantToRead(any()) } coAnswers { gate.await() }

      viewModel.markWantToRead("hc-9")

      assertEquals(WantState.ADDING, viewModel.wantStateOf("hc-9"))

      gate.complete(OperationResult.Success(Unit))

      assertEquals(WantState.ADDED, viewModel.wantStateOf("hc-9"))
    }

  @Test
  fun `want button reaches ADDED on success and does not repost`() =
    runTest {
      coEvery { mediaChannel.wantToRead(any()) } returns OperationResult.Success(Unit)

      viewModel.markWantToRead("hc-10")
      viewModel.markWantToRead("hc-10")

      assertEquals(WantState.ADDED, viewModel.wantStateOf("hc-10"))
      coVerify(exactly = 1) { mediaChannel.wantToRead("hc-10") }
    }

  @Test
  fun `want button maps 503 to NO_WRITE_KEY and emits the toast event`() =
    runTest {
      coEvery { mediaChannel.wantToRead(any()) } returns
        OperationResult.Error(OperationError.ServiceUnavailable)

      val received = mutableListOf<SimilarBooksEvent>()
      // UNDISPATCHED: subscribed before the emit, so the buffered event is delivered
      val job = launch(start = CoroutineStart.UNDISPATCHED) { viewModel.events.collect { received += it } }

      viewModel.markWantToRead("hc-11")
      runCurrent()

      assertEquals(WantState.NO_WRITE_KEY, viewModel.wantStateOf("hc-11"))
      assertEquals(listOf(SimilarBooksEvent.NoWriteKey), received)
      job.cancel()
    }

  @Test
  fun `want button maps other failures to ERROR and allows retry`() =
    runTest {
      coEvery { mediaChannel.wantToRead("hc-12") } returns
        OperationResult.Error(OperationError.NetworkError)
      coEvery { mediaChannel.wantToRead("hc-13") } returns OperationResult.Success(Unit)

      viewModel.markWantToRead("hc-12")

      assertEquals(WantState.ERROR, viewModel.wantStateOf("hc-12"))

      // an error state is not sticky: tapping again retries
      coEvery { mediaChannel.wantToRead("hc-12") } returns OperationResult.Success(Unit)
      viewModel.markWantToRead("hc-12")

      assertEquals(WantState.ADDED, viewModel.wantStateOf("hc-12"))
      coVerify(exactly = 2) { mediaChannel.wantToRead("hc-12") }
    }

  @Test
  fun `want states are tracked per book`() =
    runTest {
      coEvery { mediaChannel.wantToRead("hc-a") } returns OperationResult.Success(Unit)
      coEvery { mediaChannel.wantToRead("hc-b") } returns
        OperationResult.Error(OperationError.ServiceUnavailable)

      viewModel.markWantToRead("hc-a")
      viewModel.markWantToRead("hc-b")

      assertEquals(WantState.ADDED, viewModel.wantStateOf("hc-a"))
      assertEquals(WantState.NO_WRITE_KEY, viewModel.wantStateOf("hc-b"))
      assertEquals(WantState.IDLE, viewModel.wantStateOf("hc-c"))
    }

  @Test
  fun `events flow carries no event on success`() =
    runTest {
      coEvery { mediaChannel.wantToRead(any()) } returns OperationResult.Success(Unit)

      val received = mutableListOf<SimilarBooksEvent>()
      val job = launch(start = CoroutineStart.UNDISPATCHED) { viewModel.events.collect { received += it } }

      viewModel.markWantToRead("hc-14")
      advanceUntilIdle()

      assertEquals(emptyList<SimilarBooksEvent>(), received)
      job.cancel()
    }
}
