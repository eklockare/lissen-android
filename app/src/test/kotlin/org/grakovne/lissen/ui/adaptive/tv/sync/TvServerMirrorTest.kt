package org.grakovne.lissen.ui.adaptive.tv.sync

import org.grakovne.lissen.channel.audiobookshelf.common.model.MediaProgressResponse
import org.grakovne.lissen.content.cache.persistent.entity.MediaProgressEntity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TvServerMirrorTest {
  private fun server(
    id: String,
    time: Double,
    episode: String? = null,
    finished: Boolean = false,
  ) = MediaProgressResponse(
    libraryItemId = id,
    episodeId = episode,
    currentTime = time,
    isFinished = finished,
    lastUpdate = 1_000L,
    progress = 0.5,
  )

  @Test
  fun `local books take the server progress, even when the local one is newer`() {
    val plan = planProgressMirror(setOf("a"), listOf(server("a", 10.0, finished = true)), loadedId = null)

    assertEquals(listOf(MediaProgressEntity("a", 10.0, true, 1_000L)), plan.upserts)
    assertEquals(emptyList<String>(), plan.deletes)
  }

  @Test
  fun `local books without server progress are cleared`() {
    val plan = planProgressMirror(setOf("a", "b"), listOf(server("a", 10.0)), loadedId = null)

    assertEquals(listOf("b"), plan.deletes)
  }

  @Test
  fun `server books that are not local are not written`() {
    val plan = planProgressMirror(emptySet(), listOf(server("x", 10.0)), loadedId = null)

    assertEquals(emptyList<MediaProgressEntity>(), plan.upserts)
  }

  @Test
  fun `the loaded book takes the server progress without a local row`() {
    val plan = planProgressMirror(emptySet(), listOf(server("x", 10.0)), loadedId = "x")

    assertEquals(listOf("x"), plan.upserts.map { it.bookId })
  }

  @Test
  fun `a podcast keeps its local row`() {
    val plan = planProgressMirror(setOf("pod"), listOf(server("pod", 5.0, episode = "ep")), loadedId = null)

    assertEquals(emptyList<String>(), plan.deletes)
    assertEquals(emptyList<MediaProgressEntity>(), plan.upserts)
  }

  @Test
  fun `the loaded book moves to the server position, or to the start without one`() {
    val plan = planProgressMirror(setOf("a"), listOf(server("a", 42.0)), loadedId = "a")

    assertEquals(42.0, mirroredPosition(plan, "a", duration = 100.0))
    assertEquals(0.0, mirroredPosition(plan, "b", duration = 100.0))
    assertEquals(30.0, mirroredPosition(plan, "a", duration = 30.0))
  }

  @Test
  fun `progress uploads are recognised, other calls are not`() {
    assertEquals(true, isProgressUpload("/api/session/local-all"))
    assertEquals(true, isProgressUpload("/abs/api/session/abc-123/sync"))
    assertEquals(false, isProgressUpload("/api/me"))
    assertEquals(false, isProgressUpload("/api/me/progress/li_1"))
    assertEquals(false, isProgressUpload("/api/items/li_1/play"))
  }
}
