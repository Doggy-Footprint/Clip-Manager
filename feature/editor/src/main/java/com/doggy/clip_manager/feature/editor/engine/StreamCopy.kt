package com.doggy.clip_manager.feature.editor.engine

import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class SourceTrack(val mime: String, val channels: Int = 0, val configBytes: Int = 0)

internal sealed interface CopyBlock {
    data class Video(val mime: String) : CopyBlock
    data class Audio(val mime: String) : CopyBlock
    data object SeveralAudioTracks : CopyBlock
    data object ReorderedFrames : CopyBlock
}

internal sealed interface SourceVerdict

internal data object UnreadableSource : SourceVerdict

internal data class ReadableSource(val path: String, val video: SourceTrack, val audio: List<SourceTrack>) : SourceVerdict {
    fun streamCopy(removeAudio: Boolean, turn: QuarterTurn = QuarterTurn.NONE, sdk: Int = Build.VERSION.SDK_INT): StreamCopy {
        val copy = planStreamCopy(path, video, if (removeAudio) emptyList() else audio, sdk)
        val turnIsLost = turn != QuarterTurn.NONE && copy is StreamCopy.Possible && !copy.container.keepsTurn
        return if (turnIsLost) StreamCopy.LosesTurn else copy
    }
}

internal sealed interface StreamCopy {
    data class Possible(val container: CopyContainer) : StreamCopy
    data class Blocked(val block: CopyBlock) : StreamCopy
    data object LosesTurn : StreamCopy
}

internal data class CopyRule(val sinceSdk: Int = Build.VERSION_CODES.N, val maxChannels: Int = Int.MAX_VALUE)

private const val NEVER = Int.MAX_VALUE
private const val LARGEST_CONFIG_BYTES_BEFORE_ANDROID_10 = 78

private val ISO_CODECS = mapOf(
    MediaFormat.MIMETYPE_VIDEO_AVC to CopyRule(),
    MediaFormat.MIMETYPE_VIDEO_HEVC to CopyRule(),
    MediaFormat.MIMETYPE_VIDEO_MPEG4 to CopyRule(),
    MediaFormat.MIMETYPE_VIDEO_H263 to CopyRule(),
    MediaFormat.MIMETYPE_AUDIO_AAC to CopyRule(),
    MediaFormat.MIMETYPE_AUDIO_AMR_NB to CopyRule(),
    MediaFormat.MIMETYPE_AUDIO_AMR_WB to CopyRule(),
)

internal enum class CopyContainer(
    val extension: String,
    val muxerFormat: Int,
    val sinceSdk: Int,
    val keepsTurn: Boolean,
    private val severalAudioTracksSinceSdk: Int,
    private val reorderedFramesSinceSdk: Int,
    private val largeConfigSinceSdk: Int,
    private val codecs: Map<String, CopyRule>,
) {
    MP4(
        extension = "mp4",
        muxerFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
        sinceSdk = Build.VERSION_CODES.N,
        keepsTurn = true,
        severalAudioTracksSinceSdk = Build.VERSION_CODES.O,
        reorderedFramesSinceSdk = Build.VERSION_CODES.N_MR1,
        largeConfigSinceSdk = Build.VERSION_CODES.Q,
        codecs = ISO_CODECS + (MediaFormat.MIMETYPE_VIDEO_AV1 to CopyRule(sinceSdk = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)),
    ),
    THREE_GP(
        extension = "3gp",
        muxerFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP,
        sinceSdk = Build.VERSION_CODES.O,
        keepsTurn = true,
        severalAudioTracksSinceSdk = Build.VERSION_CODES.O,
        reorderedFramesSinceSdk = Build.VERSION_CODES.O,
        largeConfigSinceSdk = Build.VERSION_CODES.Q,
        codecs = ISO_CODECS,
    ),
    WEBM(
        extension = "webm",
        muxerFormat = MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM,
        sinceSdk = Build.VERSION_CODES.N,
        keepsTurn = false,
        severalAudioTracksSinceSdk = NEVER,
        reorderedFramesSinceSdk = NEVER,
        largeConfigSinceSdk = Build.VERSION_CODES.N,
        codecs = mapOf(
            MediaFormat.MIMETYPE_VIDEO_VP8 to CopyRule(),
            MediaFormat.MIMETYPE_VIDEO_VP9 to CopyRule(),
            MediaFormat.MIMETYPE_AUDIO_VORBIS to CopyRule(),
            MediaFormat.MIMETYPE_AUDIO_OPUS to CopyRule(sinceSdk = Build.VERSION_CODES.Q, maxChannels = 2),
        ),
    ),
    ;

    fun writesReorderedFrames(sdk: Int): Boolean = sdk >= reorderedFramesSinceSdk

    fun plan(video: SourceTrack, audio: List<SourceTrack>, sdk: Int): StreamCopy {
        val uncopyableAudio = audio.firstOrNull { !writes(it, sdk) }
        return when {
            !writes(video, sdk) -> StreamCopy.Blocked(CopyBlock.Video(video.mime))
            uncopyableAudio != null -> StreamCopy.Blocked(CopyBlock.Audio(uncopyableAudio.mime))
            audio.size > 1 && sdk < severalAudioTracksSinceSdk -> StreamCopy.Blocked(CopyBlock.SeveralAudioTracks)
            else -> StreamCopy.Possible(this)
        }
    }

    private fun writes(track: SourceTrack, sdk: Int): Boolean {
        val rule = codecs[track.mime] ?: return false
        return sdk >= rule.sinceSdk &&
            track.channels <= rule.maxChannels &&
            (sdk >= largeConfigSinceSdk || track.configBytes <= LARGEST_CONFIG_BYTES_BEFORE_ANDROID_10)
    }
}

internal fun planStreamCopy(path: String, video: SourceTrack, audio: List<SourceTrack>, sdk: Int): StreamCopy {
    val extension = File(path).extension.lowercase()
    val own = CopyContainer.entries.firstOrNull { it.extension == extension }
    val plans = listOfNotNull(own, CopyContainer.MP4, CopyContainer.WEBM)
        .distinct()
        .filter { sdk >= it.sinceSdk }
        .map { it.plan(video, audio, sdk) }
    return plans.firstOrNull { it is StreamCopy.Possible } ?: plans.first()
}

internal fun interface SourceCheck {
    suspend fun check(path: String): SourceVerdict
}

internal object ProbedSourceCheck : SourceCheck {
    override suspend fun check(path: String): SourceVerdict = withContext(Dispatchers.IO) {
        try {
            MediaProbe.probe(path).source()
        } catch (_: InputNotReadableException) {
            UnreadableSource
        }
    }
}
