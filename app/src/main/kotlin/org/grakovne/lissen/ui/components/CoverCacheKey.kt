package org.grakovne.lissen.ui.components

import coil3.request.Options
import org.grakovne.lissen.content.cache.common.CoverIdentity

/**
 * Coil memory/disk cache key for artwork.
 *
 * Entity ids are unique only within one ABS server, and downloaded artwork can differ from what the
 * server serves, so the key carries the source identity, the entity kind, the requested width, and
 * whether the image came from local storage. Switching server or account addresses different
 * entries instead of showing the previous owner's artwork.
 */
fun coverCacheKey(
  identity: CoverIdentity,
  kind: String,
  entityId: String,
  width: Int?,
  options: Options,
): String {
  val source = if (options.extras[ImageFetcher.LocalOnlyKey] == true) "local" else "remote"

  return "${identity.current()}:$kind:$entityId:${width ?: "original"}:$source"
}
