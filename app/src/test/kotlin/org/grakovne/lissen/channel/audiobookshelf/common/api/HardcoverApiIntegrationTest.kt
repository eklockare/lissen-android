package org.grakovne.lissen.channel.audiobookshelf.common.api

import android.content.Context
import com.squareup.moshi.Moshi
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.grakovne.lissen.channel.audiobookshelf.AudiobookshelfHostProvider
import org.grakovne.lissen.channel.audiobookshelf.Host
import org.grakovne.lissen.channel.audiobookshelf.common.client.AudiobookshelfApiClient
import org.grakovne.lissen.channel.audiobookshelf.common.converter.HardcoverResponseConverter
import org.grakovne.lissen.channel.audiobookshelf.common.converter.LoginResponseConverter
import org.grakovne.lissen.channel.common.OperationError
import org.grakovne.lissen.channel.common.OperationResult
import org.grakovne.lissen.domain.HardcoverAction
import org.grakovne.lissen.domain.HardcoverBookState
import org.grakovne.lissen.domain.HardcoverPrivacy
import org.grakovne.lissen.domain.HardcoverStatus
import org.grakovne.lissen.persistence.preferences.ConnectionPreferences
import org.grakovne.lissen.persistence.preferences.SessionPreferences
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File

/** The `/api/hc/…` endpoints of the abs-plus fork, through the real Retrofit/Moshi/OkHttp stack. */
class HardcoverApiIntegrationTest {
  private val server = MockWebServer()

  @TempDir
  lateinit var cacheDir: File

  private val context = mockk<Context>(relaxed = true)
  private val hostProvider = mockk<AudiobookshelfHostProvider>()
  private val session = mockk<SessionPreferences>(relaxed = true)
  private val connection = mockk<ConnectionPreferences>(relaxed = true)
  private val requestHeadersProvider = mockk<RequestHeadersProvider>()
  private val loginResponseConverter = mockk<LoginResponseConverter>(relaxed = true)

  private lateinit var repository: AudioBookshelfRepository

  @BeforeEach
  fun setUp() {
    server.start()

    every { context.cacheDir } returns this@HardcoverApiIntegrationTest.cacheDir
    coEvery { hostProvider.resolveHost() } returns Host.external(server.url("").toString())
    every { hostProvider.invalidateInternalHost() } just Runs
    every { session.getAccessToken() } returns "token"
    every { connection.getSslBypass() } returns false
    every { connection.getClientCertAlias() } returns null
    every { requestHeadersProvider.fetchRequestHeaders() } returns emptyList()

    val service =
      AudioBookShelfApiService(
        context = context,
        hostProvider = hostProvider,
        session = session,
        connection = connection,
        requestHeadersProvider = requestHeadersProvider,
        loginResponseConverter = loginResponseConverter,
        conditionalCache = ConditionalCache(),
      )

    val http = OkHttpClient.Builder().build()

    val api =
      Retrofit
        .Builder()
        .baseUrl(server.url(""))
        .client(http)
        .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().build()))
        .build()
        .create(AudiobookshelfApiClient::class.java)

    service.clientFactory = { _ -> AudioBookShelfApiService.ChannelClients(api = api, http = http) }

    repository = AudioBookshelfRepository(context, service, HardcoverResponseConverter())
  }

  @AfterEach
  fun tearDown() {
    runCatching { server.close() }
    unmockkAll()
  }

  @Test
  fun `fetchHardcoverUserBook queries by item_id and parses state`() =
    runBlocking {
      server.enqueue(
        json(
          """
          {"hc_id":"hc-1","title":"T","status":"read","rating":5,"privacy":"private",
           "dates_read":[{"id":"d1","started_at":"2026-01-01","finished_at":"2026-02-01"}],
           "lists":[{"id":"l1","name":"Favs"}],"user_tags":["sci-fi"]}
          """.trimIndent(),
        ),
      )

      val result = repository.fetchHardcoverUserBook("item-1")

      val request = server.takeRequest()
      assertEquals("/api/hc/user_book", request.url.encodedPath)
      assertEquals("item-1", request.url.queryParameter("item_id"))

      val success = result as OperationResult.Success<HardcoverBookState>
      assertEquals("hc-1", success.data.hcId)
      assertEquals(HardcoverStatus.READ, success.data.status)
      assertEquals(5, success.data.rating)
      assertEquals(HardcoverPrivacy.PRIVATE, success.data.privacy)
      assertEquals(1, success.data.datesRead.size)
      assertEquals(listOf("Favs"), success.data.lists.map { it.name })
      assertEquals(listOf("sci-fi"), success.data.userTags)
    }

  @Test
  fun `fetchHardcoverUserBook maps 404 to NotFoundError so the section hides`() =
    runBlocking {
      every { session.getRefreshToken() } returns null
      server.enqueue(MockResponse.Builder().code(404).build())

      val result = repository.fetchHardcoverUserBook("no-match")

      assertEquals(OperationResult.Error<HardcoverBookState>(OperationError.NotFoundError), result)
    }

  @Test
  fun `fetchHardcoverLists parses the lists payload`() =
    runBlocking {
      server.enqueue(json("""{"lists":[{"id":"1","name":"A"},{"id":"2","name":"B"}]}"""))

      val result = repository.fetchHardcoverLists()

      assertEquals("/api/hc/lists", server.takeRequest().url.encodedPath)
      val success = result as OperationResult.Success
      assertEquals(listOf("A", "B"), success.data.map { it.name })
    }

  @Test
  fun `performHardcoverAction posts action and params and returns the new state`() =
    runBlocking {
      server.enqueue(
        json(
          """
          {"ok":true,"action":"set_status",
           "state":{"hc_id":"hc-1","status":"paused","rating":null,"privacy":"follows",
                    "dates_read":[],"lists":[],"user_tags":[]}}
          """.trimIndent(),
        ),
      )

      val result = repository.performHardcoverAction("item-1", HardcoverAction.SetStatus(HardcoverStatus.PAUSED))

      val request = server.takeRequest()
      assertEquals("/api/hc/user_book", request.url.encodedPath)
      assertEquals("POST", request.method)
      val body = request.body?.utf8().orEmpty()
      assertTrue(body.contains("\"item_id\":\"item-1\""))
      assertTrue(body.contains("\"action\":\"set_status\""))
      assertTrue(body.contains("\"status\":\"paused\""))

      val success = result as OperationResult.Success<HardcoverBookState>
      assertEquals(HardcoverStatus.PAUSED, success.data.status)
      assertEquals(HardcoverPrivacy.FOLLOWS, success.data.privacy)
    }

  @Test
  fun `performHardcoverAction maps 501 to UnsupportedError and 502 to ServerActionFailed`() =
    runBlocking {
      every { session.getRefreshToken() } returns null
      server.enqueue(MockResponse.Builder().code(501).build())
      server.enqueue(MockResponse.Builder().code(502).build())

      val unsupported = repository.performHardcoverAction("item-1", HardcoverAction.ClearRating)
      val failed = repository.performHardcoverAction("item-1", HardcoverAction.SetReview("x"))

      assertEquals(OperationResult.Error<HardcoverBookState>(OperationError.UnsupportedError), unsupported)
      assertEquals(OperationResult.Error<HardcoverBookState>(OperationError.ServerActionFailed), failed)
    }

  private fun json(body: String) =
    MockResponse
      .Builder()
      .code(200)
      .body(body)
      .addHeader("Content-Type", "application/json")
      .build()
}
