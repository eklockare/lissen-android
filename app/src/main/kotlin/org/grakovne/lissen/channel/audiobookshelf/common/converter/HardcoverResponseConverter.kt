package org.grakovne.lissen.channel.audiobookshelf.common.converter

import org.grakovne.lissen.channel.audiobookshelf.common.model.hardcover.HardcoverListResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.hardcover.HardcoverReadDateResponse
import org.grakovne.lissen.channel.audiobookshelf.common.model.hardcover.HardcoverUserBookResponse
import org.grakovne.lissen.domain.HardcoverBookState
import org.grakovne.lissen.domain.HardcoverList
import org.grakovne.lissen.domain.HardcoverPrivacy
import org.grakovne.lissen.domain.HardcoverReadDate
import org.grakovne.lissen.domain.HardcoverStatus
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HardcoverResponseConverter
  @Inject
  constructor() {
    fun apply(response: HardcoverUserBookResponse): HardcoverBookState =
      HardcoverBookState(
        hcId = response.hcId,
        title = response.title,
        author = response.author,
        cover = response.cover,
        status = HardcoverStatus.fromWire(response.status),
        rating = response.rating?.coerceIn(1, 5),
        hcRating = response.hcRating?.coerceIn(0f, 5f),
        hcRatingsCount = response.hcRatingsCount ?: 0,
        review = response.review,
        privacy = HardcoverPrivacy.fromWire(response.privacy),
        datesRead = response.datesRead.orEmpty().map { it.toDomain() },
        lists = response.lists.orEmpty().map { it.toDomain() },
        userTags = response.userTags.orEmpty(),
      )

    fun applyLists(response: List<HardcoverListResponse>): List<HardcoverList> = response.map { it.toDomain() }

    private fun HardcoverReadDateResponse.toDomain() =
      HardcoverReadDate(
        id = id,
        startedAt = startedAt,
        finishedAt = finishedAt,
      )

    private fun HardcoverListResponse.toDomain() =
      HardcoverList(
        id = id,
        name = name,
      )
  }
