package io.github.rosgardius.qolissen.backup

import android.content.Context
import androidx.annotation.Keep
import com.squareup.moshi.JsonClass
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.rosgardius.qolissen.autoplay.SeriesAutoplaySetting
import io.github.rosgardius.qolissen.covers.CoverSetting
import io.github.rosgardius.qolissen.downloads.SeriesDownloadSetting
import io.github.rosgardius.qolissen.groups.GroupScreenSetting
import io.github.rosgardius.qolissen.player.PlayerChaptersSetting
import io.github.rosgardius.qolissen.player.PlayerProgressLine
import io.github.rosgardius.qolissen.player.PlayerProgressSetting
import io.github.rosgardius.qolissen.stream.StreamReserveSetting
import io.github.rosgardius.qolissen.tempo.SmoothSpeedSetting
import io.github.rosgardius.qolissen.update.UpdateManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The fork's part of the settings file, one object under its own key: Lissen skips the key it does not know. A value
 * missing from the file (Lissen's, or an older QoLissen's) leaves the setting as it is.
 */
@Keep
@JsonClass(generateAdapter = true)
data class ForkSettingsBackup(
  val covers: Boolean? = null,
  val groupScreens: Boolean? = null,
  val playerBookProgress: Boolean? = null,
  val playerSeriesProgress: Boolean? = null,
  val playerChapters: Boolean? = null,
  val smoothSpeed: Boolean? = null,
  val seriesAutoplay: Boolean? = null,
  val streamReserveMinutes: Int? = null,
  val seriesDownloadWithFinished: Boolean? = null,
  val updatesAutoCheck: Boolean? = null,
  val updatesAutoInstall: Boolean? = null,
)

/** Collects the fork's settings for the settings file and applies them from it. A new setting goes here too. */
@Singleton
class ForkSettings
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
    private val updates: UpdateManager,
  ) {
    fun export(): ForkSettingsBackup =
      ForkSettingsBackup(
        covers = CoverSetting.enabled(context).value,
        groupScreens = GroupScreenSetting.enabled(context).value,
        playerBookProgress = PlayerProgressSetting.enabled(context, PlayerProgressLine.BOOK).value,
        playerSeriesProgress = PlayerProgressSetting.enabled(context, PlayerProgressLine.SERIES).value,
        playerChapters = PlayerChaptersSetting.enabled(context).value,
        smoothSpeed = SmoothSpeedSetting.isEnabled(context),
        seriesAutoplay = SeriesAutoplaySetting.isEnabled(context),
        streamReserveMinutes = StreamReserveSetting.minutes(context).value,
        seriesDownloadWithFinished = SeriesDownloadSetting.isWithFinished(context),
        updatesAutoCheck = updates.state.value.autoCheck,
        updatesAutoInstall = updates.state.value.autoInstall,
      )

    fun import(backup: ForkSettingsBackup) {
      backup.covers?.let { CoverSetting.set(context, it) }
      backup.groupScreens?.let { GroupScreenSetting.set(context, it) }
      backup.playerBookProgress?.let { PlayerProgressSetting.set(context, PlayerProgressLine.BOOK, it) }
      backup.playerSeriesProgress?.let { PlayerProgressSetting.set(context, PlayerProgressLine.SERIES, it) }
      backup.playerChapters?.let { PlayerChaptersSetting.set(context, it) }
      backup.smoothSpeed?.let { SmoothSpeedSetting.set(context, it) }
      backup.seriesAutoplay?.let { SeriesAutoplaySetting.set(context, it) }
      backup.streamReserveMinutes?.let { StreamReserveSetting.set(context, it) }
      backup.seriesDownloadWithFinished?.let { SeriesDownloadSetting.set(context, it) }
      backup.updatesAutoCheck?.let { updates.setAutoCheck(it) }
      backup.updatesAutoInstall?.let { updates.setAutoInstall(it) }
    }
  }
