package org.grakovne.lissen.channel.audiobookshelf.common.converter

import org.grakovne.lissen.channel.audiobookshelf.common.model.discover.DiscoverSearchResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.discover.DiscoverSimilarResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.discover.SimilarBookResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.discover.SimilarItemsResponse
import org.grakovne.lissen.common.moshi
import org.grakovne.lissen.domain.inLibraryBadge
import org.grakovne.lissen.domain.onWtrBadge
import org.grakovne.lissen.domain.wantButtonVisible
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SimilarBooksResponseConverterTest {
  private val converter = SimilarBooksResponseConverter()

  private val similarItemsJson =
    """
    {
      "source": { "hc_id": "42", "title": "Dune" },
      "similar": [
        {
          "hc_id": "101",
          "title": "Dune Messiah",
          "author": "Frank Herbert",
          "cover_url": "https://hardcover.app/images/101.jpg",
          "cached_image": "https://proxy.local/cache/101.webp",
          "rating": 4.21,
          "ratings_count": 1234,
          "users_count": 5678,
          "release_year": 1969,
          "in_library": true
        },
        {
          "hc_id": "102",
          "title": "Hyperion",
          "author": "Dan Simmons",
          "cover_url": "https://hardcover.app/images/102.jpg",
          "rating": 4.5,
          "ratings_count": 999,
          "users_count": 888,
          "release_year": 1989,
          "in_library": false,
          "on_wtr": true
        },
        {
          "hc_id": "103",
          "title": "Neuromancer",
          "author": "William Gibson",
          "rating": 4.3,
          "in_library": false,
          "on_wtr": false
        }
      ]
    }
    """.trimIndent()

  @Test
  fun `similar items payload parses and maps to domain books`() {
    val response = moshi.adapter(SimilarItemsResponse::class.java).fromJson(similarItemsJson)!!

    assertEquals("42", response.source?.hcId)
    assertEquals("Dune", response.source?.title)
    assertEquals(3, response.similar.size)

    val books = converter.apply(response.similar)

    val first = books[0]
    assertEquals("101", first.hcId)
    assertEquals("Dune Messiah", first.title)
    assertEquals("Frank Herbert", first.author)
    assertEquals(4.21, first.rating)
    assertEquals(1234, first.ratingsCount)
    assertEquals(5678, first.usersCount)
    assertEquals(1969, first.releaseYear)
    assertTrue(first.inLibrary)
    assertFalse(first.onWtr)

    assertTrue(books[1].onWtr)
    assertFalse(books[2].onWtr)
  }

  @Test
  fun `numeric hc_id from the server coerces to string`() {
    val json = """{ "hc_id": 12345, "title": "Numeric" }"""
    val response = moshi.adapter(SimilarBookResponse::class.java).fromJson(json)!!

    assertEquals("12345", converter.apply(response).hcId)
  }

  @Test
  fun `cached_image string is preferred over cover_url`() {
    val response = moshi.adapter(SimilarItemsResponse::class.java).fromJson(similarItemsJson)!!

    val first = converter.apply(response.similar)[0]

    assertEquals("https://proxy.local/cache/101.webp", first.coverUrl)
  }

  @Test
  fun `cover_url is the fallback when cached_image is absent`() {
    val response = moshi.adapter(SimilarItemsResponse::class.java).fromJson(similarItemsJson)!!

    val second = converter.apply(response.similar)[1]

    assertEquals("https://hardcover.app/images/102.jpg", second.coverUrl)
    assertNull(response.similar[1].cachedImage)
  }

  @Test
  fun `cover is null when neither cached_image nor cover_url is present`() {
    val json = """{ "hc_id": "7", "title": "Bare" }"""
    val response = moshi.adapter(SimilarBookResponse::class.java).fromJson(json)!!

    val book = converter.apply(response)

    assertNull(book.coverUrl)
    assertNull(book.rating)
    assertNull(book.ratingsCount)
    assertNull(book.usersCount)
    assertNull(book.releaseYear)
    assertFalse(book.inLibrary)
  }

  @Test
  fun `in_library true shows the badge and hides the want button`() {
    val response = moshi.adapter(SimilarItemsResponse::class.java).fromJson(similarItemsJson)!!
    val inLibrary = converter.apply(response.similar)[0]

    assertTrue(inLibrary.inLibraryBadge)
    assertFalse(inLibrary.onWtrBadge)
    assertFalse(inLibrary.wantButtonVisible)
  }

  @Test
  fun `on_wtr true shows the want-to-read badge and hides the want button`() {
    val response = moshi.adapter(SimilarItemsResponse::class.java).fromJson(similarItemsJson)!!
    val onWtr = converter.apply(response.similar)[1]

    assertFalse(onWtr.inLibraryBadge)
    assertTrue(onWtr.onWtrBadge)
    assertFalse(onWtr.wantButtonVisible)
  }

  @Test
  fun `no flags shows the want button and no badge`() {
    val response = moshi.adapter(SimilarItemsResponse::class.java).fromJson(similarItemsJson)!!
    val plain = converter.apply(response.similar)[2]

    assertFalse(plain.inLibraryBadge)
    assertFalse(plain.onWtrBadge)
    assertTrue(plain.wantButtonVisible)
  }

  @Test
  fun `list conversion deduplicates by hc_id`() {
    val response = moshi.adapter(SimilarItemsResponse::class.java).fromJson(similarItemsJson)!!
    val duplicated = response.similar + response.similar

    val books = converter.apply(duplicated)

    assertEquals(3, books.size)
  }

  @Test
  fun `discover search payload parses results`() {
    val json =
      """
      { "results": [ { "hc_id": "55", "title": "The Left Hand of Darkness", "author": "Ursula K. Le Guin", "rating": 4.1, "in_library": false } ] }
      """.trimIndent()

    val response = moshi.adapter(DiscoverSearchResponse::class.java).fromJson(json)!!
    val books = converter.apply(response.results)

    assertEquals(1, books.size)
    assertEquals("55", books[0].hcId)
    assertEquals("The Left Hand of Darkness", books[0].title)
    assertEquals(4.1, books[0].rating)
  }

  @Test
  fun `discover similar payload parses similar list`() {
    val json =
      """
      { "similar": [ { "hc_id": "77", "title": "A Wizard of Earthsea", "cached_image": "https://proxy.local/cache/77.webp", "in_library": true } ] }
      """.trimIndent()

    val response = moshi.adapter(DiscoverSimilarResponse::class.java).fromJson(json)!!
    val books = converter.apply(response.similar)

    assertEquals(1, books.size)
    assertEquals("77", books[0].hcId)
    assertEquals("https://proxy.local/cache/77.webp", books[0].coverUrl)
    assertTrue(books[0].inLibrary)
  }
}
