package com.doggy.clip_manager.feature.cleanup

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.ui.graphics.vector.ImageVector
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.model.ViewerKind

private val OFFICE_EXTENSIONS =
    setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "hwp", "hwpx", "rtf", "odt", "ods", "odp", "epub")

internal enum class StorageType(
    @param:StringRes val label: Int,
    val icon: ImageVector,
    @param:ColorRes val lightColor: Int,
    @param:ColorRes val darkColor: Int,
) {
    VIDEO(R.string.feature_cleanup_videos, ClipIcons.Video, R.color.feature_cleanup_blue_light, R.color.feature_cleanup_blue_dark),
    IMAGE(R.string.feature_cleanup_images, ClipIcons.Image, R.color.feature_cleanup_orange_light, R.color.feature_cleanup_orange_dark),
    AUDIO(R.string.feature_cleanup_audio, ClipIcons.Audio, R.color.feature_cleanup_aqua_light, R.color.feature_cleanup_aqua_dark),
    COMIC(R.string.feature_cleanup_comics, Icons.AutoMirrored.Rounded.MenuBook, R.color.feature_cleanup_yellow_light, R.color.feature_cleanup_yellow_dark),
    DOCUMENT(R.string.feature_cleanup_documents, ClipIcons.File, R.color.feature_cleanup_magenta_light, R.color.feature_cleanup_magenta_dark),
    OTHER(R.string.feature_cleanup_others, Icons.AutoMirrored.Rounded.InsertDriveFile, R.color.feature_cleanup_grey_light, R.color.feature_cleanup_grey_dark),
    ;

    companion object {
        fun of(name: String): StorageType = when (ViewerKind.of(name)) {
            ViewerKind.VIDEO -> VIDEO
            ViewerKind.IMAGE -> IMAGE
            ViewerKind.AUDIO -> AUDIO
            ViewerKind.CBZ -> COMIC
            ViewerKind.PDF, ViewerKind.TEXT -> DOCUMENT
            ViewerKind.UNSUPPORTED -> if (name.substringAfterLast('.', "").lowercase() in OFFICE_EXTENSIONS) DOCUMENT else OTHER
        }
    }
}
