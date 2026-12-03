package com.doggy.clip_manager.feature.audioplayer

import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.model.FileOperationSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class PlayQueueTest {
    private val a = audio("a.mp3")
    private val clip = OpenRequest.File(FileOperationSource.Local(File("/sdcard/test/video/clip.mp4")))
    private val b = audio("b.ogg")
    private val c = audio("c.flac")
    private val d = audio("d.wav")
    private val queue = listOf(a, clip, b, c, d)
    private val audios = setOf(a, b, c, d)
    private var replays = 0

    private fun PlayQueue.endTrack(navigator: FakeNavigator) = onTrackEnd(navigator, navigator.current) { replays++ }

    private fun PlayQueue.repeating(mode: RepeatMode): PlayQueue = apply { while (repeat != mode) cycleRepeat() }

    @Test
    fun repeat_cyclesOffAllOneOff() {
        val queue = PlayQueue()
        val seen = List(4) { queue.repeat.also { queue.cycleRepeat() } }

        assertEquals(listOf(RepeatMode.OFF, RepeatMode.ALL, RepeatMode.ONE, RepeatMode.OFF), seen)
    }

    @Test
    fun queueAround_listsTheSameKindInQueueOrder() {
        assertEquals(listOf(a, b, c, d), FakeNavigator(c, queue).queueAround(c))
        assertEquals(listOf(b), FakeNavigator(b).queueAround(b))
    }

    @Test
    fun repeatOff_opensTheNextThenStopsAtTheLast() {
        val navigator = FakeNavigator(c, queue)
        val playQueue = PlayQueue()

        playQueue.endTrack(navigator)
        assertEquals(d, navigator.current)
        playQueue.endTrack(navigator)

        assertEquals(d, navigator.current)
        assertEquals(0, replays)
    }

    @Test
    fun repeatAll_wrapsFromTheLastToTheFirst() {
        val navigator = FakeNavigator(d, queue)

        PlayQueue().repeating(RepeatMode.ALL).endTrack(navigator)

        assertEquals(a, navigator.current)
        assertEquals(b, navigator.adjacent(a, 1))
    }

    @Test
    fun repeatAll_aLoneFileReplays() {
        val navigator = FakeNavigator(b)

        PlayQueue().repeating(RepeatMode.ALL).endTrack(navigator)

        assertEquals(b, navigator.current)
        assertEquals(1, replays)
    }

    @Test
    fun repeatOne_replaysEvenWithANextFile() {
        val navigator = FakeNavigator(b, queue)

        PlayQueue().repeating(RepeatMode.ONE).endTrack(navigator)

        assertEquals(b, navigator.current)
        assertEquals(1, replays)
    }

    @Test
    fun shuffle_playsEveryFileOnceFromTheCurrentThenStops() {
        val navigator = FakeNavigator(b, queue)
        val playQueue = PlayQueue(Random(3))
        playQueue.toggleShuffle(navigator, b)

        val played = mutableListOf(navigator.current)
        repeat(6) {
            playQueue.endTrack(navigator)
            if (navigator.current != played.last()) played += navigator.current
        }

        assertEquals(b, played.first())
        assertEquals(4, played.size)
        assertEquals(audios, played.toSet())
    }

    @Test
    fun shuffle_buttonsWalkTheShuffledOrderBothWays() {
        val navigator = FakeNavigator(a, queue)
        val playQueue = PlayQueue(Random(11))
        playQueue.toggleShuffle(navigator, a)

        assertNull(playQueue.neighbor(navigator, a, -1))
        val target = checkNotNull(playQueue.neighbor(navigator, a, 1))
        playQueue.step(navigator, a, 1)

        assertEquals(target, navigator.current)
        assertEquals(a, playQueue.neighbor(navigator, target, -1))
    }

    @Test
    fun shuffleOff_returnsToQueueOrder() {
        val navigator = FakeNavigator(b, queue)
        val playQueue = PlayQueue(Random(11))
        playQueue.toggleShuffle(navigator, b)

        playQueue.toggleShuffle(navigator, b)

        assertFalse(playQueue.shuffle)
        assertEquals(a, playQueue.neighbor(navigator, b, -1))
        assertEquals(c, playQueue.neighbor(navigator, b, 1))
    }

    @Test
    fun shuffleWithRepeatAll_reshufflesEachRoundWithoutAnImmediateRepeat() {
        val navigator = FakeNavigator(b, queue)
        val playQueue = PlayQueue(Random(5)).repeating(RepeatMode.ALL)
        playQueue.toggleShuffle(navigator, b)

        val played = mutableListOf(navigator.current)
        repeat(7) {
            playQueue.endTrack(navigator)
            played += navigator.current
        }

        assertEquals(audios, played.take(4).toSet())
        assertEquals(audios, played.drop(4).toSet())
        assertNotEquals(played[3], played[4])
        assertEquals(0, replays)
    }

    @Test
    fun follow_reshufflesAroundAFileFromAnotherQueue() {
        val navigator = FakeNavigator(a, queue)
        val playQueue = PlayQueue(Random(2))
        playQueue.toggleShuffle(navigator, a)
        val other = listOf(audio("x.mp3"), audio("y.mp3"), audio("z.mp3"))
        navigator.open(other[1], other)

        playQueue.follow(navigator, other[1])

        assertNull(playQueue.neighbor(navigator, other[1], -1))
        val next = checkNotNull(playQueue.neighbor(navigator, other[1], 1))
        assertTrue(next in other)
    }
}
