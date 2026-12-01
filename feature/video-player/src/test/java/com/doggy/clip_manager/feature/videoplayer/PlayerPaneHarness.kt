package com.doggy.clip_manager.feature.videoplayer

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import com.doggy.clip_manager.core.designsystem.theme.ClipTheme
import com.doggy.clip_manager.core.model.Bookmark
import com.doggy.clip_manager.core.model.MediaKind

internal object Desc {
    const val BOOKMARK = "북마크 추가"
    const val FAVORITE = "좋아요"
    const val EDIT = "편집"
    const val MORE = "퀵 메뉴"
    const val SEEK_BACK = "이전 탐색 위치로"
    const val SEEK_FORWARD = "다음 탐색 위치로"
    const val PREVIOUS = "이전 파일"
    const val NEXT = "다음 파일"
    const val DELETE = "북마크 삭제"
    const val MARKER_TAG = "bookmarkMarker"
}

internal fun desc(d: String): SemanticsMatcher = hasContentDescription(d)

internal class Calls {
    val added = mutableListOf<Long>()
    val sought = mutableListOf<Long>()
    val removed = mutableListOf<Long>()
    var favoriteToggles = 0
    var backs = 0
    var forwards = 0
    var previous = 0
    var next = 0
    val skips = mutableListOf<Long>()
    var controlToggles = 0
    var playbackToggles = 0
    val repeatModes = mutableListOf<RepeatMode>()
    val subtitleToggles = mutableListOf<Boolean>()
    val aspectModes = mutableListOf<AspectMode>()
    val speeds = mutableListOf<Float>()
}

internal val harnessBaseState = PlayerUiState(
    title = "Test Video",
    opened = true,
    videoAspectRatio = 16f / 9f,
    positionMs = 65_000,
    durationMs = 185_000,
    isPlaying = false,
    controlsVisible = true,
    sizeBytes = 1_610_612_736L,
    isFavorite = false,
    bookmarks = emptyList(),
    metadataEnabled = true,
    canSeekBack = false,
    canSeekForward = false,
    info = VideoInfo("/sdcard/test/video/Test Video.mp4", 1920, 1080),
)

internal fun bookmark(id: Long, positionMs: Long) =
    Bookmark(id = id, fingerprint = "fp", kind = MediaKind.VIDEO, position = positionMs)

internal fun AndroidComposeTestRule<*, ComponentActivity>.setPlayer(
    state: PlayerUiState,
    calls: Calls,
    withEdit: Boolean = true,
) {
    setContent {
        ClipTheme(dynamicColor = false) {
            Surface {
                PlayerPaneLayout(
                    uiState = state,
                    onToggleControls = { calls.controlToggles++ },
                    onTogglePlayback = { calls.playbackToggles++ },
                    onSkip = { calls.skips += it },
                    onSeekChange = {},
                    onSeekFinished = {},
                    videoContent = { modifier -> Box(modifier.fillMaxSize().background(Color.DarkGray)) },
                    isFullscreen = false,
                    onToggleFullscreen = {},
                    onStartEdit = if (withEdit) ({}) else null,
                    onToggleFavorite = { calls.favoriteToggles++ },
                    onAddBookmark = { calls.added += it },
                    onRemoveBookmark = { calls.removed += it },
                    onSeekTo = { calls.sought += it },
                    onSeekBack = { calls.backs++ },
                    onSeekForward = { calls.forwards++ },
                    onPrevious = { calls.previous++ },
                    onNext = { calls.next++ },
                    onRepeatModeChange = { calls.repeatModes += it },
                    onSubtitlesEnabledChange = { calls.subtitleToggles += it },
                    onAspectModeChange = { calls.aspectModes += it },
                    onSpeedChange = { calls.speeds += it },
                )
            }
        }
    }
}
