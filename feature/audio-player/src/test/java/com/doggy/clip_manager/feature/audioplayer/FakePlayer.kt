package com.doggy.clip_manager.feature.audioplayer

import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.Util
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

internal class FakePlayer(private val durationMs: Long = 185_000) : SimpleBasePlayer(Looper.getMainLooper()) {
    private var state = State.Builder().setAvailableCommands(Player.Commands.Builder().addAllCommands().build()).build()

    fun update(change: State.Builder.() -> Unit) {
        state = state.buildUpon().apply(change).build()
        invalidateState()
    }

    fun reach(positionMs: Long) = update { holdAt(positionMs) }

    fun finishTrack() {
        val next = currentMediaItemIndex + 1
        reach(durationMs)
        update {
            if (next < mediaItemCount) {
                setCurrentMediaItemIndex(next)
                holdAt(0)
            } else {
                setPlaybackState(STATE_ENDED)
            }
        }
    }

    override fun getState(): State = state

    override fun handleSetMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) = done {
        setPlaylist(mediaItems.map(::dataOf))
        setCurrentMediaItemIndex(startIndex.coerceAtLeast(0))
        holdAt(startPositionMs.coerceAtLeast(0))
    }

    override fun handleReplaceMediaItems(fromIndex: Int, toIndex: Int, mediaItems: MutableList<MediaItem>) = done {
        val items = List(mediaItemCount, ::getMediaItemAt)
        setPlaylist((items.take(fromIndex) + mediaItems + items.drop(toIndex)).map(::dataOf))
    }

    override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int) = done {
        val items = List(mediaItemCount, ::getMediaItemAt)
        val left = items.take(fromIndex) + items.drop(toIndex)
        setPlaylist(left.map(::dataOf))
        if (left.isEmpty()) {
            setCurrentMediaItemIndex(0)
            holdAt(0)
        }
    }

    override fun handlePrepare() = done { setPlaybackState(STATE_READY) }

    override fun handleStop() = done { setPlaybackState(STATE_IDLE) }

    override fun handleRelease() = done {}

    override fun handleSetPlayWhenReady(playWhenReady: Boolean) = done {
        setPlayWhenReady(playWhenReady, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
    }

    override fun handleSetRepeatMode(repeatMode: Int) = done { setRepeatMode(repeatMode) }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean) = done { setShuffleModeEnabled(shuffleModeEnabled) }

    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters) = done { setPlaybackParameters(playbackParameters) }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) = done {
        setCurrentMediaItemIndex(mediaItemIndex)
        holdAt(positionMs.coerceAtLeast(0))
        setPlaybackState(STATE_READY)
    }

    private fun State.Builder.holdAt(positionMs: Long) = setContentPositionMs(PositionSupplier.getConstant(positionMs))

    private fun dataOf(item: MediaItem) = MediaItemData.Builder(item.mediaId).setMediaItem(item).setDurationUs(Util.msToUs(durationMs)).build()

    private fun done(change: State.Builder.() -> Unit): ListenableFuture<*> {
        state = state.buildUpon().apply(change).build()
        return Futures.immediateVoidFuture()
    }
}
