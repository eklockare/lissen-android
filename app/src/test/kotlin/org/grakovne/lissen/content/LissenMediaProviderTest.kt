package org.grakovne.lissen.content

import android.net.Uri
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.grakovne.lissen.channel.audiobookshelf.AudiobookshelfChannelProvider
import org.grakovne.lissen.channel.common.ChannelAuthService
import org.grakovne.lissen.channel.common.MediaChannel
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.common.LibraryGrouping
import org.grakovne.lissen.common.LibraryOrderingConfiguration
import org.grakovne.lissen.common.NetworkService
import org.grakovne.lissen.content.cache.persistent.LocalCacheRepository
import org.grakovne.lissen.content.cache.temporary.CachedBookmarkProvider
import org.grakovne.lissen.content.cache.temporary.CachedCoverProvider
import org.grakovne.lissen.content.catalog.LibraryCatalogRepository
import org.grakovne.lissen.content.folder.FolderRepository
import org.grakovne.lissen.domain.Book
import org.grakovne.lissen.domain.BookAuthor
import org.grakovne.lissen.domain.BookSeries
import org.grakovne.lissen.domain.Bookmark
import org.grakovne.lissen.domain.CatalogBook
import org.grakovne.lissen.domain.CatalogSeries
import org.grakovne.lissen.domain.DetailedItem
import org.grakovne.lissen.domain.Library
import org.grakovne.lissen.domain.LibraryCatalog
import org.grakovne.lissen.domain.LibraryEntry
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.MediaProgress
import org.grakovne.lissen.domain.PagedItems
import org.grakovne.lissen.domain.PlaybackProgress
import org.grakovne.lissen.domain.PlaybackSession
import org.grakovne.lissen.domain.PlaybackSessionSource
import org.grakovne.lissen.domain.PlayingChapter
import org.grakovne.lissen.domain.RecentBook
import org.grakovne.lissen.domain.UserAccount
import org.grakovne.lissen.persistence.preferences.LissenSharedPreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class LissenMediaProviderTest {
  private val preferences = mockk<LissenSharedPreferences>(relaxed = true)
  private val channelProvider = mockk<AudiobookshelfChannelProvider>(relaxed = true)
  private val localCacheRepository = mockk<LocalCacheRepository>(relaxed = true)
  private val cachedCoverProvider = mockk<CachedCoverProvider>(relaxed = true)
  private val cachedBookmarkProvider = mockk<CachedBookmarkProvider>(relaxed = true)
  private val folderRepository = mockk<FolderRepository>(relaxed = true)
  private val mediaChannel = mockk<MediaChannel>(relaxed = true)
  private val authService = mockk<ChannelAuthService>(relaxed = true)
  private val networkService = mockk<NetworkService>(relaxed = true)
  private val catalogRepository = mockk<LibraryCatalogRepository>(relaxed = true)
  private val offline = MutableStateFlow(false)

  private lateinit var provider: LissenMediaProvider

  @BeforeEach
  fun setup() {
    every { channelProvider.provideMediaChannel() } returns mediaChannel
    every { channelProvider.provideChannelAuth() } returns authService
    offline.value = false
    every { networkService.offline } returns offline
    coEvery { catalogRepository.cached(any()) } returns null
    every { preferences.getLibraryOrdering() } returns LibraryOrderingConfiguration.default
    provider =
      LissenMediaProvider(
        preferences,
        channelProvider,
        localCacheRepository,
        cachedCoverProvider,
        cachedBookmarkProvider,
        folderRepository,
        networkService,
        catalogRepository,
      )
  }

  @Nested
  inner class FetchBook {
    @Test
    fun `returns from local cache when force cache enabled and cache hit`() =
      runBlocking {
        val item = detailedItem("book-1")
        every { preferences.isForceCache() } returns true
        coEvery { localCacheRepository.fetchBook("book-1") } returns item

        val result = provider.fetchBook("book-1")

        assertInstanceOf(OperationResult.Success::class.java, result)
        assertEquals("book-1", (result as OperationResult.Success).data.id)
      }

    @Test
    fun `returns Error when force cache enabled and cache miss`() =
      runBlocking {
        every { preferences.isForceCache() } returns true
        coEvery { localCacheRepository.fetchBook("book-1") } returns null

        val result = provider.fetchBook("book-1")

        assertInstanceOf(OperationResult.Error::class.java, result)
        assertEquals(OperationError.InternalError, (result as OperationResult.Error).code)
      }

    @Test
    fun `does not call channel when force cache enabled`() =
      runBlocking {
        every { preferences.isForceCache() } returns true
        coEvery { localCacheRepository.fetchBook(any()) } returns null

        provider.fetchBook("book-1")

        coVerify(exactly = 0) { mediaChannel.fetchBook(any()) }
      }

    @Test
    fun `uses channel when force cache disabled`() =
      runBlocking {
        val item = detailedItem("book-1")
        every { preferences.isForceCache() } returns false
        coEvery { mediaChannel.fetchBook("book-1") } returns OperationResult.Success(item)
        coEvery { localCacheRepository.fetchPlayingItemProgress("book-1") } returns null

        val result = provider.fetchBook("book-1")

        assertInstanceOf(OperationResult.Success::class.java, result)
        coVerify { mediaChannel.fetchBook("book-1") }
      }

    @Test
    fun `returns Error when channel call fails and the book is not downloaded`() =
      runBlocking<Unit> {
        every { preferences.isForceCache() } returns false
        coEvery { mediaChannel.fetchBook(any()) } returns
          OperationResult.Error(OperationError.NetworkError)
        coEvery { localCacheRepository.fetchBook("book-1") } returns null

        val result = provider.fetchBook("book-1")

        assertInstanceOf(OperationResult.Error::class.java, result)
      }

    @Test
    fun `falls back to a downloaded book when the server becomes unreachable`() =
      runBlocking {
        val item = detailedItem("book-1")
        every { preferences.isForceCache() } returns false
        coEvery { mediaChannel.fetchBook("book-1") } returns OperationResult.Error(OperationError.NetworkError)
        coEvery { localCacheRepository.fetchBook("book-1") } returns item

        val result = provider.fetchBook("book-1")

        assertEquals("book-1", (result as OperationResult.Success).data.id)
        verify { networkService.reportServerUnreachable() }
      }
  }

  @Nested
  inner class OnPostLoginFolderWipe {
    @BeforeEach
    fun stubLogin() {
      every { preferences.isForceCache() } returns false
      coEvery { mediaChannel.fetchLibraries() } returns OperationResult.Success(emptyList())
    }

    @Test
    fun `wipes folders when logging into a different host with existing folders`() =
      runBlocking {
        every { preferences.getFoldersHost() } returns "https://server-a.example"
        coEvery { folderRepository.folderCount() } returns 2

        provider.onPostLogin("https://server-b.example", account())

        coVerify(exactly = 1) { folderRepository.clear() }
        verify(exactly = 1) { preferences.saveFoldersHost("https://server-b.example") }
      }

    @Test
    fun `does not wipe folders when re-logging into the same host`() =
      runBlocking {
        every { preferences.getFoldersHost() } returns "https://server-a.example"
        coEvery { folderRepository.folderCount() } returns 2

        provider.onPostLogin("https://server-a.example", account())

        coVerify(exactly = 0) { folderRepository.clear() }
        verify(exactly = 0) { preferences.saveFoldersHost(any()) }
      }

    @Test
    fun `does not wipe when host differs but no folders exist`() =
      runBlocking {
        every { preferences.getFoldersHost() } returns "https://server-a.example"
        coEvery { folderRepository.folderCount() } returns 0

        provider.onPostLogin("https://server-b.example", account())

        coVerify(exactly = 0) { folderRepository.clear() }
        verify(exactly = 0) { preferences.saveFoldersHost(any()) }
      }

    private fun account() =
      UserAccount(
        token = "token",
        accessToken = null,
        refreshToken = null,
        username = "user",
        preferredLibraryId = null,
      )
  }

  @Nested
  inner class LatestProgress {
    private val item =
      detailedItem(
        chapters =
          listOf(
            PlayingChapter(available = true, duration = 100.0, start = 0.0, end = 100.0, title = "One", id = "c0"),
            PlayingChapter(available = true, duration = 100.0, start = 100.0, end = 200.0, title = "Two", id = "c1"),
          ),
      )

    @Test
    fun `a fresher cached progress replaces the stored one`() =
      runBlocking {
        val stored = item.copy(progress = MediaProgress(currentTime = 30.0, isFinished = false, lastUpdate = 1_000L))
        coEvery { localCacheRepository.fetchPlayingItemProgress("book-1") } returns
          MediaProgress(currentTime = 150.0, isFinished = false, lastUpdate = 2_000L)

        val result = provider.withLatestProgress(stored)

        assertEquals(150.0, result.progress?.currentTime)
      }

    @Test
    fun `an older cached progress is ignored`() =
      runBlocking {
        val stored = item.copy(progress = MediaProgress(currentTime = 30.0, isFinished = false, lastUpdate = 2_000L))
        coEvery { localCacheRepository.fetchPlayingItemProgress("book-1") } returns
          MediaProgress(currentTime = 150.0, isFinished = false, lastUpdate = 1_000L)

        val result = provider.withLatestProgress(stored)

        assertEquals(30.0, result.progress?.currentTime)
      }

    @Test
    fun `without a cached progress the stored one stays`() =
      runBlocking {
        val stored = item.copy(progress = MediaProgress(currentTime = 30.0, isFinished = false, lastUpdate = 1_000L))
        coEvery { localCacheRepository.fetchPlayingItemProgress("book-1") } returns null

        val result = provider.withLatestProgress(stored)

        assertEquals(30.0, result.progress?.currentTime)
      }

    @Test
    fun `a cached progress at the very end is trimmed like a fetched one`() =
      runBlocking {
        val stored = item.copy(progress = MediaProgress(currentTime = 30.0, isFinished = false, lastUpdate = 1_000L))
        coEvery { localCacheRepository.fetchPlayingItemProgress("book-1") } returns
          MediaProgress(currentTime = 200.0, isFinished = true, lastUpdate = 2_000L)

        val result = provider.withLatestProgress(stored)

        assertEquals(null, result.progress)
      }
  }

  @Nested
  inner class FetchLibraries {
    @Test
    fun `uses local cache when force cache enabled`() =
      runBlocking {
        val libs = listOf(Library("l1", "Books", LibraryType.LIBRARY))
        every { preferences.isForceCache() } returns true
        coEvery { localCacheRepository.fetchLibraries() } returns OperationResult.Success(libs)

        val result = provider.fetchLibraries()

        assertInstanceOf(OperationResult.Success::class.java, result)
        coVerify { localCacheRepository.fetchLibraries() }
        coVerify(exactly = 0) { mediaChannel.fetchLibraries() }
      }

    @Test
    fun `uses channel and updates local cache when force cache disabled`() =
      runBlocking {
        val libs = listOf(Library("l1", "Books", LibraryType.LIBRARY))
        every { preferences.isForceCache() } returns false
        coEvery { mediaChannel.fetchLibraries() } returns OperationResult.Success(libs)

        val result = provider.fetchLibraries()

        assertInstanceOf(OperationResult.Success::class.java, result)
        coVerify { mediaChannel.fetchLibraries() }
        coVerify { localCacheRepository.updateLibraries(libs) }
      }

    @Test
    fun `does not update local cache on channel failure`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery { mediaChannel.fetchLibraries() } returns
          OperationResult.Error(OperationError.NetworkError)

        provider.fetchLibraries()

        coVerify(exactly = 0) { localCacheRepository.updateLibraries(any()) }
      }
  }

  @Nested
  inner class FetchBooks {
    @Test
    fun `uses local cache when force cache enabled`() =
      runBlocking {
        val paged = PagedItems(items = listOf<Book>(), currentPage = 0, totalItems = 0)
        every { preferences.isForceCache() } returns true
        coEvery {
          localCacheRepository.fetchBooks(libraryId = "l1", pageSize = 10, pageNumber = 0)
        } returns OperationResult.Success(paged)

        provider.fetchBooks("l1", 10, 0)

        coVerify { localCacheRepository.fetchBooks("l1", 10, 0) }
        coVerify(exactly = 0) { mediaChannel.fetchBooks(any(), any(), any()) }
      }

    @Test
    fun `uses the catalog when force cache disabled`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery { folderRepository.foldedBookIds() } returns emptySet()
        coEvery { catalogRepository.get("l1") } returns OperationResult.Success(catalog("b1", "b2", "b3"))

        val page = (provider.fetchBooks("l1", 2, 1) as OperationResult.Success).data

        assertEquals(listOf("b3"), page.items.map { it.id })
        assertEquals(3, page.totalItems)
        coVerify(exactly = 0) { mediaChannel.fetchBooks(any(), any(), any()) }
      }
  }

  @Nested
  inner class FetchLibrary {
    @Test
    fun `force cache flat library includes books folded into folders`() =
      runBlocking {
        val folderedBook = LibraryEntry.BookEntry(book("foldered-1"))
        val cached =
          PagedItems<LibraryEntry>(
            items = listOf(folderedBook),
            currentPage = 0,
            totalItems = 1,
          )

        every { preferences.isForceCache() } returns true
        every { preferences.getLibraryGrouping() } returns LibraryGrouping.NONE
        coEvery { folderRepository.foldedBookIds() } returns setOf("foldered-1")
        coEvery {
          localCacheRepository.fetchLibrary("l1", 10, 0, LibraryGrouping.NONE)
        } returns OperationResult.Success(cached)

        val result = provider.fetchLibrary("l1", pageSize = 10, pageNumber = 0)
        val data = (result as OperationResult.Success).data

        assertEquals(cached, data)
        assertEquals(listOf("foldered-1"), data.items.bookIds())
        coVerify(exactly = 1) { localCacheRepository.fetchLibrary("l1", 10, 0, LibraryGrouping.NONE) }
        coVerify(exactly = 0) { catalogRepository.get(any()) }
        coVerify(exactly = 0) { folderRepository.foldedBookIds() }
      }

    @Test
    fun `force cache delegates grouped library unchanged`() =
      runBlocking {
        val grouped =
          PagedItems<LibraryEntry>(
            items =
              listOf(
                LibraryEntry.AuthorEntry(
                  id = "author-1",
                  name = "Author One",
                  bookCount = 2,
                ),
              ),
            currentPage = 0,
            totalItems = 1,
          )

        every { preferences.isForceCache() } returns true
        every { preferences.getLibraryGrouping() } returns LibraryGrouping.AUTHOR
        coEvery {
          localCacheRepository.fetchLibrary("l1", 10, 0, LibraryGrouping.AUTHOR)
        } returns OperationResult.Success(grouped)

        val result = provider.fetchLibrary("l1", pageSize = 10, pageNumber = 0)

        assertEquals(grouped, (result as OperationResult.Success).data)
        coVerify(exactly = 1) { localCacheRepository.fetchLibrary("l1", 10, 0, LibraryGrouping.AUTHOR) }
        coVerify(exactly = 0) { catalogRepository.get(any()) }
      }

    @Test
    fun `online library is sliced from the catalog with folded books hidden`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        every { preferences.getLibraryGrouping() } returns LibraryGrouping.NONE
        coEvery { folderRepository.foldedBookIds() } returns setOf("b2")
        coEvery { catalogRepository.get("l1") } returns
          OperationResult.Success(catalog("b1", "b2", "b3", "b4"))

        val first = (provider.fetchLibrary("l1", pageSize = 2, pageNumber = 0) as OperationResult.Success).data
        val second = (provider.fetchLibrary("l1", pageSize = 2, pageNumber = 1) as OperationResult.Success).data

        assertEquals(listOf("b1", "b3"), first.items.bookIds())
        assertEquals(listOf("b4"), second.items.bookIds())
        assertEquals(3, first.totalItems)
        coVerify(exactly = 0) { mediaChannel.fetchBooks(any(), any(), any()) }
      }

    @Test
    fun `online library puts downloaded books first when enabled`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        every { preferences.getLibraryGrouping() } returns LibraryGrouping.NONE
        every { preferences.getDownloadedFirst() } returns true
        coEvery { folderRepository.foldedBookIds() } returns emptySet()
        coEvery { localCacheRepository.fetchCachedBookIds() } returns setOf("b3")
        coEvery { catalogRepository.get("l1") } returns OperationResult.Success(catalog("b1", "b2", "b3"))

        val page = (provider.fetchLibrary("l1", pageSize = 10, pageNumber = 0) as OperationResult.Success).data

        assertEquals(listOf("b3", "b1", "b2"), page.items.bookIds())
      }

    @Test
    fun `falls back to downloaded books when the catalog cannot be fetched`() =
      runBlocking {
        val cached = PagedItems<LibraryEntry>(listOf(LibraryEntry.BookEntry(book("d1"))), 0, 1)
        every { preferences.isForceCache() } returns false
        every { preferences.getLibraryGrouping() } returns LibraryGrouping.NONE
        coEvery { catalogRepository.get("l1") } returns OperationResult.Error(OperationError.NetworkError)
        coEvery { localCacheRepository.fetchLibrary("l1", 10, 0, LibraryGrouping.NONE) } returns
          OperationResult.Success(cached)

        val result = provider.fetchLibrary("l1", pageSize = 10, pageNumber = 0)

        assertEquals(cached, (result as OperationResult.Success).data)
      }

    @Test
    fun `series expansion reads the catalog when one is cached`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery { folderRepository.foldedBookIds() } returns setOf("b2")
        coEvery { catalogRepository.cached("l1") } returns
          catalog("b1", "b2", "b3").copy(series = listOf(CatalogSeries("s1", "Saga", "Saga", listOf("b3", "b2", "b1"))))

        val result = provider.fetchSeriesItems("l1", "s1")

        assertEquals(listOf("b3", "b1"), (result as OperationResult.Success).data.map { it.id })
        coVerify(exactly = 0) { mediaChannel.fetchSeriesItems(any(), any()) }
      }

    @Test
    fun `series expansion hides books that belong to local folders without a catalog`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery { folderRepository.foldedBookIds() } returns setOf("foldered-1")
        coEvery { mediaChannel.fetchSeriesItems("l1", "series-1") } returns
          OperationResult.Success(listOf(book("foldered-1"), book("visible-1")))

        val result = provider.fetchSeriesItems("l1", "series-1")

        assertEquals(listOf("visible-1"), (result as OperationResult.Success).data.map { it.id })
      }

    @Test
    fun `author expansion hides books that belong to local folders without a catalog`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery { folderRepository.foldedBookIds() } returns setOf("foldered-1")
        coEvery { mediaChannel.fetchAuthorBooks("l1", "author-1") } returns
          OperationResult.Success(listOf(book("foldered-1"), book("visible-1")))

        val result = provider.fetchAuthorBooks("l1", "author-1")

        assertEquals(listOf("visible-1"), (result as OperationResult.Success).data.map { it.id })
      }
  }

  @Nested
  inner class SearchBooks {
    @Test
    fun `uses local cache when force cache enabled`() =
      runBlocking {
        every { preferences.isForceCache() } returns true
        coEvery {
          localCacheRepository.searchBooks(libraryId = "l1", query = "test")
        } returns OperationResult.Success(emptyList())

        provider.searchBooks("l1", "test", 10)

        coVerify { localCacheRepository.searchBooks("l1", "test") }
        coVerify(exactly = 0) { mediaChannel.searchBooks(any(), any(), any()) }
      }

    @Test
    fun `searches the catalog locally when one is cached`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery { folderRepository.foldedBookIds() } returns setOf("b2")
        coEvery { catalogRepository.cached("l1") } returns catalog("b1", "b2", "b3")

        val result = provider.searchBooks("l1", "book b", 10)

        assertEquals(listOf("b1", "b3"), (result as OperationResult.Success).data.map { it.id })
        coVerify(exactly = 0) { mediaChannel.searchBooks(any(), any(), any()) }
      }

    @Test
    fun `uses channel when no catalog is cached`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery { folderRepository.foldedBookIds() } returns emptySet()
        coEvery {
          mediaChannel.searchBooks(libraryId = "l1", query = "test", limit = 10)
        } returns OperationResult.Success(emptyList())

        provider.searchBooks("l1", "test", 10)

        coVerify { mediaChannel.searchBooks("l1", "test", 10) }
      }

    @Test
    fun `channel search hides books that belong to local folders`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery { folderRepository.foldedBookIds() } returns setOf("foldered-1")
        coEvery { mediaChannel.searchBooks("l1", "test", 10) } returns
          OperationResult.Success(listOf(book("foldered-1"), book("visible-1")))

        val result = provider.searchBooks("l1", "test", 10)

        assertEquals(listOf("visible-1"), (result as OperationResult.Success).data.map { it.id })
      }
  }

  @Nested
  inner class FetchRecentListenedBooks {
    @Test
    fun `uses local cache when force cache enabled`() =
      runBlocking {
        every { preferences.isForceCache() } returns true
        coEvery {
          localCacheRepository.fetchRecentListenedBooks("l1")
        } returns OperationResult.Success(emptyList())

        provider.fetchRecentListenedBooks("l1")

        coVerify { localCacheRepository.fetchRecentListenedBooks("l1") }
        coVerify(exactly = 0) { mediaChannel.fetchRecentListenedBooks(any()) }
      }

    @Test
    fun `uses channel when force cache disabled`() =
      runBlocking {
        val books = listOf(recentBook("book-1"))
        every { preferences.isForceCache() } returns false
        coEvery { folderRepository.foldedBookIds() } returns emptySet()
        coEvery { mediaChannel.fetchRecentListenedBooks("l1") } returns
          OperationResult.Success(books)
        coEvery { localCacheRepository.fetchRecentListenedBooks("l1") } returns
          OperationResult.Success(emptyList())

        val result = provider.fetchRecentListenedBooks("l1")

        assertInstanceOf(OperationResult.Success::class.java, result)
        coVerify { mediaChannel.fetchRecentListenedBooks("l1") }
      }

    @Test
    fun `online recent listening hides books that belong to local folders`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery { folderRepository.foldedBookIds() } returns setOf("foldered-1")
        coEvery { mediaChannel.fetchRecentListenedBooks("l1") } returns
          OperationResult.Success(listOf(recentBook("foldered-1"), recentBook("visible-1")))
        coEvery { localCacheRepository.fetchRecentListenedBooks("l1") } returns
          OperationResult.Success(emptyList())

        val result = provider.fetchRecentListenedBooks("l1")

        assertEquals(listOf("visible-1"), (result as OperationResult.Success).data.map { it.id })
      }
  }

  @Nested
  inner class StartPlayback {
    @Test
    fun `uses a local session without contacting ABS while automatically offline`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        offline.value = true

        val result = provider.startPlayback("book-1", "ep-1", listOf("audio/mp4"), "device-1")

        assertEquals(PlaybackSessionSource.LOCAL, (result as OperationResult.Success).data.sessionSource)
        coVerify(exactly = 0) { mediaChannel.startPlayback(any(), any(), any(), any(), any()) }
      }

    @Test
    fun `opens a sync-only remote session in Downloads mode`() =
      runBlocking<Unit> {
        val track = mockk<org.grakovne.lissen.domain.PlaybackTrack>(relaxed = true)
        every { preferences.isForceCache() } returns true
        coEvery { mediaChannel.startPlayback(any(), any(), any(), any(), any()) } returns
          OperationResult.Success(PlaybackSession.remote("session-1", "book-1", listOf(track)))

        val result = provider.startPlayback("book-1", "ep-1", listOf("audio/mp4"), "device-1", forceTranscode = true)

        val session = (result as OperationResult.Success).data
        assertEquals(PlaybackSessionSource.REMOTE, session.sessionSource)
        assertEquals("session-1", session.sessionId)
        assertEquals(emptyList<Any>(), session.tracks)
        coVerify(exactly = 1) { mediaChannel.startPlayback("book-1", "ep-1", any(), any(), forceTranscode = false) }
      }

    @Test
    fun `returns remote session on channel success`() =
      runBlocking {
        val session = PlaybackSession.remote("session-1", "book-1")
        coEvery {
          mediaChannel.startPlayback(
            bookId = "book-1",
            episodeId = "ep-1",
            supportedMimeTypes = any(),
            deviceId = any(),
          )
        } returns OperationResult.Success(session)

        val result = provider.startPlayback("book-1", "ep-1", listOf("audio/mp3"), "device-1")

        assertInstanceOf(OperationResult.Success::class.java, result)
        assertEquals("session-1", (result as OperationResult.Success).data.sessionId)
      }

    @Test
    fun `returns local session on channel failure`() =
      runBlocking {
        coEvery {
          mediaChannel.startPlayback(any(), any(), any(), any())
        } returns OperationResult.Error(OperationError.NetworkError)

        val result = provider.startPlayback("book-1", "ep-1", listOf("audio/mp3"), "device-1")

        assertInstanceOf(OperationResult.Success::class.java, result)
        val session = (result as OperationResult.Success).data
        assertEquals("book-1", session.itemId)
        assertEquals(org.grakovne.lissen.domain.PlaybackSessionSource.LOCAL, session.sessionSource)
      }
  }

  @Nested
  inner class SyncProgress {
    @Test
    fun `syncs to ABS in Downloads mode and reports the channel result`() =
      runBlocking<Unit> {
        val item = detailedItem("book-1")
        val progress = PlaybackProgress(currentChapterTime = 10.0, currentTotalTime = 100.0)
        every { preferences.isForceCache() } returns true
        coEvery { mediaChannel.syncProgress("session-1", progress, 42.0) } returns
          OperationResult.Error(OperationError.NetworkError)

        val result = provider.syncProgress("session-1", item, progress, 42.0)

        assertEquals(OperationError.NetworkError, (result as OperationResult.Error).code)
        coVerify { localCacheRepository.syncProgress(item, progress) }
        coVerify(exactly = 1) { mediaChannel.syncProgress("session-1", progress, 42.0) }
      }

    @Test
    fun `keeps progress local and reports undelivered while automatically offline`() =
      runBlocking<Unit> {
        val item = detailedItem("book-1")
        val progress = PlaybackProgress(currentChapterTime = 10.0, currentTotalTime = 100.0)
        offline.value = true

        val result = provider.syncProgress("session-1", item, progress, 42.0)

        // Not delivered, so the listened time stays queued for the next reachable sync.
        assertEquals(OperationError.NetworkError, (result as OperationResult.Error).code)
        coVerify { localCacheRepository.syncProgress(item, progress) }
        coVerify(exactly = 0) { mediaChannel.syncProgress(any(), any(), any()) }
      }

    @Test
    fun `uses channel result when force cache disabled`() =
      runBlocking<Unit> {
        val item = detailedItem("book-1")
        val progress = PlaybackProgress(currentChapterTime = 10.0, currentTotalTime = 100.0)
        every { preferences.isForceCache() } returns false
        coEvery {
          mediaChannel.syncProgress("session-1", progress, 42.0)
        } returns OperationResult.Error(OperationError.NetworkError)

        val result = provider.syncProgress("session-1", item, progress, 42.0)

        assertInstanceOf(OperationResult.Error::class.java, result)
      }
  }

  @Nested
  inner class MarkAsListened {
    @Test
    fun `always updates local cache regardless of force cache flag`() =
      runBlocking {
        every { preferences.isForceCache() } returns true

        provider.markAsListened("book-1", true)

        coVerify { localCacheRepository.updateFinishedState("book-1", true) }
      }

    @Test
    fun `returns Success without calling channel when force cache enabled`() =
      runBlocking {
        every { preferences.isForceCache() } returns true

        val result = provider.markAsListened("book-1", true)

        assertInstanceOf(OperationResult.Success::class.java, result)
        coVerify(exactly = 0) { mediaChannel.updateListenedState(any(), any()) }
      }

    @Test
    fun `calls channel and returns its result when force cache disabled`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery {
          mediaChannel.updateListenedState("book-1", true)
        } returns OperationResult.Success(Unit)

        val result = provider.markAsListened("book-1", true)

        assertInstanceOf(OperationResult.Success::class.java, result)
        coVerify { mediaChannel.updateListenedState("book-1", true) }
      }

    @Test
    fun `keeps local listened state when channel is unreachable`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery {
          mediaChannel.updateListenedState(any(), any())
        } returns OperationResult.Error(OperationError.NetworkError)

        val result = provider.markAsListened("book-1", false)

        assertInstanceOf(OperationResult.Success::class.java, result)
        verify { networkService.reportServerUnreachable() }
      }

    @Test
    fun `passes isFinished through to local cache and channel unchanged`() =
      runBlocking {
        every { preferences.isForceCache() } returns false
        coEvery {
          mediaChannel.updateListenedState("book-1", false)
        } returns OperationResult.Success(Unit)

        provider.markAsListened("book-1", false)

        coVerify { localCacheRepository.updateFinishedState("book-1", false) }
        coVerify { mediaChannel.updateListenedState("book-1", false) }
      }
  }

  @Nested
  inner class ProvideFileUri {
    @Test
    fun `returns cached URI when local cache has it`() {
      val uri = mockk<Uri>()
      every { preferences.isForceCache() } returns false
      every { localCacheRepository.provideFileUri("book-1", "chapter-1") } returns uri

      val result = provider.provideFileUri("book-1", "chapter-1")

      assertInstanceOf(OperationResult.Success::class.java, result)
      assertEquals(uri, (result as OperationResult.Success).data)
    }

    @Test
    fun `returns Error when force cache enabled and no local URI`() {
      every { preferences.isForceCache() } returns true
      every { localCacheRepository.provideFileUri(any(), any()) } returns null

      val result = provider.provideFileUri("book-1", "chapter-1")

      assertInstanceOf(OperationResult.Error::class.java, result)
      assertEquals(OperationError.InternalError, (result as OperationResult.Error).code)
    }

    @Test
    fun `falls back to channel URI when force cache disabled and no local URI`() {
      val channelUri = mockk<Uri>()
      every { preferences.isForceCache() } returns false
      every { localCacheRepository.provideFileUri(any(), any()) } returns null
      every { mediaChannel.provideFileUri("book-1", "chapter-1") } returns channelUri

      val result = provider.provideFileUri("book-1", "chapter-1")

      assertInstanceOf(OperationResult.Success::class.java, result)
      assertEquals(channelUri, (result as OperationResult.Success).data)
    }

    @Test
    fun `prefers local cache URI over channel URI when both available`() {
      val localUri = mockk<Uri>()
      val channelUri = mockk<Uri>()
      every { preferences.isForceCache() } returns false
      every { localCacheRepository.provideFileUri("book-1", "file-1") } returns localUri
      every { mediaChannel.provideFileUri("book-1", "file-1") } returns channelUri

      val result = provider.provideFileUri("book-1", "file-1")

      assertInstanceOf(OperationResult.Success::class.java, result)
      assertEquals(localUri, (result as OperationResult.Success).data)
    }

    @Test
    fun `prefers negotiated HLS stream over local container while online`() {
      val localUri = mockk<Uri>()
      val hlsUri = mockk<Uri>()
      every { preferences.isForceCache() } returns false
      every { localCacheRepository.provideFileUri("book-1", "file-1") } returns localUri

      val result =
        provider.provideFileUri(
          "book-1",
          "file-1",
          hlsUri,
          "application/vnd.apple.mpegurl",
        )

      assertInstanceOf(OperationResult.Success::class.java, result)
      assertEquals(hlsUri, (result as OperationResult.Success).data)
    }

    @Test
    fun `force cache returns cached URI when available`() {
      val localUri = mockk<Uri>()
      every { preferences.isForceCache() } returns true
      every { localCacheRepository.provideFileUri("book-1", "file-1") } returns localUri

      val result = provider.provideFileUri("book-1", "file-1")

      assertInstanceOf(OperationResult.Success::class.java, result)
      assertEquals(localUri, (result as OperationResult.Success).data)
    }

    @Test
    fun `channel fallback always succeeds when force cache disabled`() {
      val channelUri = mockk<Uri>()
      every { preferences.isForceCache() } returns false
      every { localCacheRepository.provideFileUri(any(), any()) } returns null
      every { mediaChannel.provideFileUri("book-1", "file-1") } returns channelUri

      val result = provider.provideFileUri("book-1", "file-1")

      assertInstanceOf(OperationResult.Success::class.java, result)
    }

    @Test
    fun `does not call channel when force cache enabled`() {
      every { preferences.isForceCache() } returns true
      every { localCacheRepository.provideFileUri(any(), any()) } returns null

      provider.provideFileUri("book-1", "file-1")

      io.mockk.verify(exactly = 0) { mediaChannel.provideFileUri(any(), any()) }
    }

    @Test
    fun `does not call channel when local cache has URI and force cache disabled`() {
      val localUri = mockk<Uri>()
      every { preferences.isForceCache() } returns false
      every { localCacheRepository.provideFileUri("book-1", "file-1") } returns localUri

      provider.provideFileUri("book-1", "file-1")

      io.mockk.verify(exactly = 0) { mediaChannel.provideFileUri(any(), any()) }
    }
  }

  @Nested
  inner class Bookmarks {
    @Test
    fun `provideBookmarks deduplicates bookmarks with same libraryItemId and totalPosition`() =
      runBlocking {
        val bm1 = bookmark(libraryItemId = "book-1", totalPosition = 100.0, createdAt = 1L)
        val bm2 = bookmark(libraryItemId = "book-1", totalPosition = 100.0, createdAt = 2L)
        coEvery { cachedBookmarkProvider.provideBookmarks("book-1") } returns listOf(bm1, bm2)

        val result = provider.provideBookmarks("book-1")

        assertEquals(1, result.size)
      }

    @Test
    fun `provideBookmarks sorts by createdAt descending`() =
      runBlocking {
        val bm1 = bookmark(libraryItemId = "book-1", totalPosition = 100.0, createdAt = 1L)
        val bm2 = bookmark(libraryItemId = "book-1", totalPosition = 200.0, createdAt = 5L)
        val bm3 = bookmark(libraryItemId = "book-1", totalPosition = 300.0, createdAt = 3L)
        coEvery { cachedBookmarkProvider.provideBookmarks("book-1") } returns listOf(bm1, bm2, bm3)

        val result = provider.provideBookmarks("book-1")

        assertEquals(listOf(200.0, 300.0, 100.0), result.map { it.totalPosition })
      }
  }

  private fun detailedItem(
    id: String = "book-1",
    chapters: List<PlayingChapter> = emptyList(),
  ) = DetailedItem(
    id = id,
    title = "Test Book",
    subtitle = null,
    author = "Author",
    narrator = null,
    publisher = null,
    series = emptyList(),
    year = null,
    abstract = null,
    files = emptyList(),
    chapters = chapters,
    progress = null,
    libraryId = "lib-1",
    localProvided = false,
    createdAt = 0L,
    updatedAt = 0L,
  )

  private fun recentBook(id: String) =
    RecentBook(
      id = id,
      title = "Book $id",
      subtitle = null,
      author = "Author",
      listenedPercentage = null,
      listenedLastUpdate = null,
    )

  private fun book(id: String) =
    Book(
      id = id,
      title = "Book $id",
      subtitle = null,
      series = null,
      author = "Author",
    )

  private fun catalog(vararg ids: String) =
    LibraryCatalog(
      libraryId = "l1",
      books =
        ids.map { id ->
          CatalogBook(
            id = id,
            title = "Book $id",
            titleSort = "Book $id",
            subtitle = null,
            author = "Author",
            authorSort = "Author",
            series = null,
            narrator = null,
            publishedYear = null,
            duration = 0.0,
            addedAt = 0L,
            updatedAt = 0L,
          )
        },
      series = emptyList(),
      authors = emptyList(),
      finishedBookIds = emptySet(),
      fetchedAt = 0L,
    )

  private fun List<LibraryEntry>.bookIds(): List<String> =
    mapNotNull {
      when (it) {
        is LibraryEntry.BookEntry -> it.book.id
        else -> null
      }
    }

  private fun bookmark(
    libraryItemId: String,
    totalPosition: Double,
    createdAt: Long,
  ) = Bookmark(
    libraryItemId = libraryItemId,
    title = "Bookmark",
    totalPosition = totalPosition,
    createdAt = createdAt,
    syncState = org.grakovne.lissen.domain.BookmarkSyncState.SYNCED,
  )
}
