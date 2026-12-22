package io.github.rosgardius.qolissen.downloads

import android.content.Context
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.test.runTest
import org.grakovne.lissen.R
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.content.LissenMediaProvider
import org.grakovne.lissen.content.cache.persistent.CachingSessionRegistry
import org.grakovne.lissen.content.cache.persistent.LocalCacheRepository
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.ContentCachingTask
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class SeriesDownloadsTest {
  private val context = mockk<Context>(relaxed = true)
  private val mediaProvider = mockk<LissenMediaProvider>()
  private val localCache = mockk<LocalCacheRepository>()
  private val registry = mockk<CachingSessionRegistry>()
  private val control = mockk<DownloadControl>()
  private val started = mutableListOf<ContentCachingTask>()

  private val downloads = SeriesDownloads(context, mediaProvider, localCache, registry, control)

  @BeforeEach
  fun setUp() {
    mockkObject(SeriesDownloadSetting)
    coEvery { mediaProvider.fetchSeriesItems(any(), any(), any(), any()) } returns
      OperationResult.Success(listOf(book("b3", 3), book("b1", 1), book("b2", 2)))
    coEvery { localCache.fetchFinishedBookIds(any()) } returns setOf("b1")
    every { registry.isScheduled(any()) } returns false
    every { control.start(capture(started)) } returns true
  }

  @AfterEach
  fun tearDown() = unmockkObject(SeriesDownloadSetting)

  @Test
  fun `finished books are skipped with the setting off`() =
    runTest {
      setting(withFinished = false)

      assertEquals(SeriesDownloads.Outcome.Queued(2), download())
      assertEquals(listOf("b2", "b3"), started.map { it.itemId })
    }

  @Test
  fun `every book is queued in series order with the setting on`() =
    runTest {
      setting(withFinished = true)

      assertEquals(SeriesDownloads.Outcome.Queued(3), download())
      assertEquals(listOf("b1", "b2", "b3"), started.map { it.itemId })
    }

  @Test
  fun `the reason for an empty queue names finished books only when they are skipped`() =
    runTest {
      every { registry.isScheduled(any()) } returns true

      setting(withFinished = false)
      assertEquals(SeriesDownloads.Outcome.NothingToDo(R.string.qol_groups_download_nothing), download())

      setting(withFinished = true)
      assertEquals(SeriesDownloads.Outcome.NothingToDo(R.string.qol_series_download_nothing), download())
    }

  private fun setting(withFinished: Boolean) {
    every { SeriesDownloadSetting.isWithFinished(any()) } returns withFinished
  }

  private suspend fun download() = downloads.download("lib", "saga", "Saga")

  private fun book(
    id: String,
    sequence: Int,
  ) = Book(id = id, subtitle = null, series = "Saga #$sequence", title = id, author = null)
}
