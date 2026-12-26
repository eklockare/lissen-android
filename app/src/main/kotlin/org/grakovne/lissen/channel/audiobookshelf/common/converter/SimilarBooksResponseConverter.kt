package org.grakovne.lissen.channel.audiobookshelf.common.converter

import org.grakovne.lissen.channel.audiobookshelf.common.model.discover.SimilarBookResponse
import org.grakovne.lissen.domain.SimilarBook
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SimilarBooksResponseConverter
  @Inject
  constructor() {
    fun apply(response: SimilarBookResponse): SimilarBook =
      SimilarBook(
        hcId = response.hcId,
        title = response.title,
        author = response.author,
        // The proxy-cached cover is preferred; the raw Hardcover URL is the fallback.
        coverUrl = response.cachedImage ?: response.coverUrl,
        rating = response.rating,
        ratingsCount = response.ratingsCount,
        usersCount = response.usersCount,
        releaseYear = response.releaseYear,
        inLibrary = response.inLibrary,
        onWtr = response.onWtr,
      )

    fun apply(responses: List<SimilarBookResponse>): List<SimilarBook> =
      responses
        .distinctBy { it.hcId }
        .map { apply(it) }
  }
