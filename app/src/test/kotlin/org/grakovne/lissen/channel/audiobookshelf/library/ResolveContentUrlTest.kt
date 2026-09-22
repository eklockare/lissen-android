package org.grakovne.lissen.channel.audiobookshelf.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ResolveContentUrlTest {
  @Test
  fun `keeps an absolute playback url`() {
    assertEquals(
      "https://cdn.example/track.m4b",
      resolveContentUrl("https://abs.example", "https://cdn.example/track.m4b"),
    )
  }

  @Test
  fun `resolves a server-root playback url`() {
    assertEquals(
      "https://abs.example/s/item/book/track.m4b",
      resolveContentUrl("https://abs.example/base", "/s/item/book/track.m4b"),
    )
  }
}
