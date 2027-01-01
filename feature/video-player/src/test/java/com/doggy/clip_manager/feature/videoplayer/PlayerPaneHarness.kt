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
import com.doggy.clip_manager.core.ui.ViewerFileActions
import com.doggy.clip_manager.feature.videoplayer.engine.MediaTrack
import com.doggy.clip_manager.feature.videoplayer.engine.TrackKind

internal object Desc {
    const val BOOKMARK = "북마크 추가"
    const val FAVORITE = "즐겨찾기"
    const val EDIT = "편집"
    const val MORE = "퀵 메뉴"
    const val REWIND = "5초 뒤로"
    const val FORWARD = "5초 앞으로"
    const val SEEK_BACK = "이전 탐색 위치로"
    const val SEEK_FORWARD = "다음 탐색 위치로"
    const val PREVIOUS = "이전 파일"
    const val NEXT = "다음 파일"
    const val DELETE = "북마크 삭제"
    const val MARKER_TAG = "bookmarkMarker"
    const val CLOSE = "뒤로"
    const val PLAY = "재생"
    const val PAUSE = "일시정지"
    const val PICTURE_IN_PICTURE = "화면 속 화면"
}

internal fun desc(d: String): SemanticsMatcher = hasContentDescription(d)

internal class Calls {
    val added = mutableListOf<Pair<Long, String>>()
    val renamed = mutableListOf<Pair<Long, String>>()
    val abRepeat = mutableListOf<String>()
    val shuffles = mutableListOf<Boolean>()
    val seekEnds = mutableListOf<Long>()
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
    val audioTracks = mutableListOf<Int>()
    val subtitleChoices = mutableListOf<SubtitleChoice>()
    var shares = 0
    var openWiths = 0
    var deletes = 0
    val fileActions = ViewerFileActions(onShare = { shares++ }, onOpenWith = { openWiths++ }, onDelete = { deletes++ })
    val aspectModes = mutableListOf<AspectMode>()
    val speeds = mutableListOf<Float>()
    val subtitleLooks = mutableListOf<SubtitleLook>()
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
    info = VideoInfo("/sdcard/test/video/Test Video.mp4", 1920, 1080, 185_000),
)

internal val fixtureTracks = TrackChoices(
    audio = listOf(
        MediaTrack(1, TrackKind.AUDIO, language = "eng", title = null, playable = true),
        MediaTrack(2, TrackKind.AUDIO, language = "kor", title = null, playable = true),
    ),
    selectedAudio = 1,
    subtitles = listOf(
        MediaTrack(3, TrackKind.SUBTITLE, language = null, title = null, playable = true),
        MediaTrack(4, TrackKind.SUBTITLE, language = "jpn", title = "PGS", playable = false),
    ),
    externalSubtitles = listOf(
        ExternalSubtitles(key = "Test Video.srt", label = "Test Video.srt", language = null, track = SubtitleTrack(emptyList())),
    ),
    subtitle = SubtitleChoice.Embedded(3),
)

internal fun bookmark(id: Long, positionMs: Long, name: String? = null) =
    Bookmark(id = id, fingerprint = "fp", kind = MediaKind.VIDEO, position = positionMs, name = name)

internal fun AndroidComposeTestRule<*, ComponentActivity>.setPlayer(
    state: PlayerUiState,
    calls: Calls,
    withEdit: Boolean = true,
    withFileActions: Boolean = false,
    fileMenu: FileMenu = FileMenu(),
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
                    onSeekFinished = { calls.seekEnds += it },
                    videoContent = { modifier -> Box(modifier.fillMaxSize().background(Color.DarkGray)) },
                    isFullscreen = false,
                    onToggleFullscreen = {},
                    onStartEdit = if (withEdit) ({}) else null,
                    onToggleFavorite = { calls.favoriteToggles++ },
                    bookmarkActions = BookmarkActions(
                        onAdd = { positionMs, name -> calls.added += positionMs to name },
                        onRename = { id, name -> calls.renamed += id to name },
                        onRemove = { calls.removed += it },
                    ),
                    abRepeatActions = AbRepeatActions(
                        onOpen = { calls.abRepeat += "open" },
                        onMarkA = { calls.abRepeat += "a" },
                        onMarkB = { calls.abRepeat += "b" },
                        onClose = { calls.abRepeat += "close" },
                    ),
                    onShuffleChange = { calls.shuffles += it },
                    onSeekTo = { calls.sought += it },
                    onSeekBack = { calls.backs++ },
                    onSeekForward = { calls.forwards++ },
                    onPrevious = { calls.previous++ },
                    onNext = { calls.next++ },
                    onRepeatModeChange = { calls.repeatModes += it },
                    onAudioTrackChange = { calls.audioTracks += it },
                    onSubtitleChange = { calls.subtitleChoices += it },
                    onSubtitleLookChange = { edit -> calls.subtitleLooks += state.subtitleLook.edit() },
                    fileMenu = fileMenu,
                    fileActions = if (withFileActions) calls.fileActions else null,
                    onAspectModeChange = { calls.aspectModes += it },
                    onSpeedChange = { calls.speeds += it },
                )
            }
        }
    }
}
