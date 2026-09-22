package org.grakovne.lissen.playback.service

import android.net.Uri

data class LissenMediaRequest(
  val mediaItemId: String,
  val fileId: String,
  val remoteUri: Uri? = null,
  val remoteMimeType: String? = null,
)

fun apply(
  mediaItemId: String,
  fileId: String,
  remoteUri: String? = null,
  remoteMimeType: String? = null,
): Uri =
  Uri
    .Builder()
    .scheme("lissen")
    .appendPath(mediaItemId)
    .appendPath(fileId)
    .apply { remoteUri?.let { appendQueryParameter("remote", it) } }
    .apply { remoteMimeType?.let { appendQueryParameter("mime", it) } }
    .build()

fun unapply(uri: Uri): LissenMediaRequest? {
  if (uri.scheme != "lissen") return null

  val segments = uri.pathSegments
  if (segments.size != 2) return null

  val mediaItemId = segments[0].takeIf { it.isNotEmpty() } ?: return null
  val fileId = segments[1].takeIf { it.isNotEmpty() } ?: return null

  return LissenMediaRequest(
    mediaItemId = mediaItemId,
    fileId = fileId,
    remoteUri = uri.getQueryParameter("remote")?.let(Uri::parse),
    remoteMimeType = uri.getQueryParameter("mime"),
  )
}
