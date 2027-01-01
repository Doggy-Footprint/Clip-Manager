package com.doggy.clip_manager.feature.videoplayer.export

import android.content.Context
import androidx.annotation.StringRes
import com.doggy.clip_manager.feature.videoplayer.R
import com.doggy.clip_manager.feature.videoplayer.engine.ExportStatus

@get:StringRes
internal val ExportFormat.runningTitle: Int
    get() = when (this) {
        ExportFormat.GIF -> R.string.feature_video_player_export_gif_running
        ExportFormat.MP3 -> R.string.feature_video_player_export_mp3_running
        ExportFormat.JPG -> R.string.feature_video_player_export_scene_running
    }

@StringRes
internal fun ExportStatus.failureText(@StringRes nothingToExport: Int): Int = when (this) {
    ExportStatus.NOTHING_TO_EXPORT -> nothingToExport
    ExportStatus.UNREADABLE -> R.string.feature_video_player_export_unreadable
    ExportStatus.NO_SPACE -> R.string.feature_video_player_export_no_space
    ExportStatus.DONE, ExportStatus.CANCELLED, ExportStatus.WRITE_FAILED -> R.string.feature_video_player_export_failed
}

@get:StringRes
private val ExportFormat.nothingToExport: Int
    get() = when (this) {
        ExportFormat.GIF, ExportFormat.JPG -> R.string.feature_video_player_export_no_picture
        ExportFormat.MP3 -> R.string.feature_video_player_export_no_sound
    }

internal fun Context.describe(summary: ExportSummary): String {
    val saved = summary.saved.size
    val failed = summary.failures.size
    if (saved + failed + summary.skipped == 0) {
        val nothing = if (summary.cancelled) R.string.feature_video_player_export_cancelled else R.string.feature_video_player_export_none
        return getString(nothing)
    }
    if (saved + failed + summary.skipped == 1 && !summary.cancelled) {
        summary.saved.firstOrNull()?.let { return getString(R.string.feature_video_player_export_saved, it.name) }
        summary.failures.firstOrNull()?.let { return getString(it.failureText(summary.format.nothingToExport)) }
    }
    return listOfNotNull(
        getString(R.string.feature_video_player_export_cancelled).takeIf { summary.cancelled },
        getString(R.string.feature_video_player_export_saved_count, summary.format.name, saved),
        getString(R.string.feature_video_player_export_skipped_count, summary.skipped).takeIf { summary.skipped > 0 },
        getString(R.string.feature_video_player_export_failed_count, failed).takeIf { failed > 0 },
    ).joinToString(", ")
}
