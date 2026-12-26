package org.grakovne.lissen.domain

import androidx.annotation.Keep

/** Reading status on Hardcover, as sent on the wire by `/api/hc/…`. */
@Keep
enum class HardcoverStatus(
  val wire: String,
) {
  WANT_TO_READ("want_to_read"),
  CURRENTLY_READING("currently_reading"),
  READ("read"),
  PAUSED("paused"),
  DID_NOT_FINISH("did_not_finish"),
  ;

  companion object {
    fun fromWire(value: String?): HardcoverStatus? = entries.firstOrNull { it.wire == value }
  }
}

/** Shelf privacy on Hardcover, as sent on the wire by `/api/hc/…`. */
@Keep
enum class HardcoverPrivacy(
  val wire: String,
) {
  PUBLIC("public"),
  FOLLOWS("follows"),
  PRIVATE("private"),
  ;

  companion object {
    fun fromWire(value: String?): HardcoverPrivacy? = entries.firstOrNull { it.wire == value }
  }
}

@Keep
data class HardcoverReadDate(
  val id: String?,
  val startedAt: String?,
  val finishedAt: String?,
)

@Keep
data class HardcoverList(
  val id: String,
  val name: String,
)

/** The user's Hardcover state for one book, as returned by GET/POST `/api/hc/user_book`. */
@Keep
data class HardcoverBookState(
  val hcId: String,
  val title: String?,
  val author: String?,
  val cover: String?,
  val status: HardcoverStatus?,
  val rating: Int?,
  /** Hardcover community average for the book (0-5), null when the book has no ratings. */
  val hcRating: Float?,
  /** Number of Hardcover ratings behind [hcRating]; 0 when unknown. */
  val hcRatingsCount: Int,
  val review: String?,
  val privacy: HardcoverPrivacy?,
  val datesRead: List<HardcoverReadDate>,
  val lists: List<HardcoverList>,
  val userTags: List<String>,
)

/**
 * One mutation against POST `/api/hc/user_book`. [name] is the `action` field, [params] the
 * optional `params` object.
 */
@Keep
sealed class HardcoverAction(
  val name: String,
  val params: Map<String, Any?> = emptyMap(),
) {
  data class SetStatus(
    val status: HardcoverStatus,
  ) : HardcoverAction("set_status", mapOf("status" to status.wire))

  object Remove : HardcoverAction("remove")

  data class SetRating(
    val rating: Int,
  ) : HardcoverAction("set_rating", mapOf("rating" to rating))

  object ClearRating : HardcoverAction("clear_rating")

  data class SetReview(
    val text: String,
  ) : HardcoverAction("set_review", mapOf("text" to text))

  data class SetPrivacy(
    val privacy: HardcoverPrivacy,
  ) : HardcoverAction("set_privacy", mapOf("privacy" to privacy.wire))

  data class AddReadDate(
    val startedAt: String?,
    val finishedAt: String?,
  ) : HardcoverAction(
      "add_read_date",
      buildMap {
        startedAt?.let { put("started_at", it) }
        finishedAt?.let { put("finished_at", it) }
      },
    )

  data class RemoveReadDate(
    val id: String,
  ) : HardcoverAction("remove_read_date", mapOf("id" to id))

  data class AddToList(
    val listId: String,
  ) : HardcoverAction("add_to_list", mapOf("list_id" to listId))

  data class RemoveFromList(
    val listId: String,
  ) : HardcoverAction("remove_from_list", mapOf("list_id" to listId))

  data class SetUserTags(
    val tags: List<String>,
  ) : HardcoverAction("set_user_tags", mapOf("tags" to tags))
}
