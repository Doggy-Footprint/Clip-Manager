package com.doggy.clip_manager.feature.videoplayer

import com.doggy.clip_manager.core.extension.OpenRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlayOrderTest {
    private val videos = (1..8).map { video("$it.mp4") }
    private val random = Random(7)

    private fun PlayOrder.upcoming(): List<OpenRequest> = generateSequence(this) { if (it.hasNextInRound) it.next(random) else null }.mapNotNull { it.current }.toList()

    @Test
    fun shuffle_playsTheCurrentVideoFirst_andEveryOtherOneOnceAfterIt() {
        val round = PlayOrder.shuffle(videos, videos[3], random).upcoming()

        assertEquals(videos[3], round.first())
        assertEquals(videos.size, round.size)
        assertEquals(videos.toSet(), round.toSet())
        assertNotEquals(listOf(videos[3]) + (videos - videos[3]), round)
    }

    @Test
    fun shuffle_withTheSameSeed_givesTheSameOrder() {
        assertEquals(PlayOrder.shuffle(videos, videos[0], Random(3)), PlayOrder.shuffle(videos, videos[0], Random(3)))
        assertNotEquals(PlayOrder.shuffle(videos, videos[0], Random(3)), PlayOrder.shuffle(videos, videos[0], Random(4)))
    }

    @Test
    fun afterAFullRound_shuffleStartsAnotherRoundInANewOrder_withoutRepeatingTheLastVideo() {
        var last = PlayOrder.shuffle(videos, videos[0], random)
        while (last.hasNextInRound) last = checkNotNull(last.next(random))

        val again = checkNotNull(last.next(random))
        val secondRound = listOfNotNull(last.current) + again.upcoming()

        assertNotEquals(last.current, again.current)
        assertEquals(videos.toSet(), secondRound.toSet())
        assertEquals(videos.size, secondRound.size)
        assertNotEquals(last.items.drop(1), secondRound.drop(1))
        assertEquals(last.current, again.previous()?.current)
    }

    @Test
    fun aShuffleOfOneVideo_hasNowhereToGo() {
        val alone = PlayOrder.shuffle(videos.take(1), videos[0], random)

        assertFalse(alone.hasNext)
        assertFalse(alone.hasPrevious)
        assertNull(alone.next(random))
        assertNull(alone.anotherRound(random))
    }

    @Test
    fun theList_playsInOrder_andStartsOverFromItsFirstVideo() {
        val middle = PlayOrder.listed(videos, videos[6])

        val last = checkNotNull(middle.next(random))

        assertEquals(videos[7], last.current)
        assertEquals(videos[5], middle.previous()?.current)
        assertNull(last.next(random))
        assertFalse(last.hasNext)
        assertEquals(videos[0], last.anotherRound(random)?.current)
    }

    @Test
    fun theFirstVideo_hasNoPrevious() {
        assertNull(PlayOrder.listed(videos, videos[0]).previous())
        assertNull(PlayOrder.shuffle(videos, videos[5], random).previous())
    }

    @Test
    fun aShuffle_isKeptOnlyForTheSameVideosAtTheSamePlace() {
        val second = checkNotNull(PlayOrder.shuffle(videos, videos[0], random).next(random))
        val current = checkNotNull(second.current)

        assertTrue(second.isShuffleOf(videos.reversed(), current))
        assertFalse(second.isShuffleOf(videos, videos[0]))
        assertFalse(second.isShuffleOf(videos.drop(1), current))
        assertFalse(PlayOrder.listed(videos, current).isShuffleOf(videos, current))
    }

    @Test
    fun groupedVideos_countOnceInTheOrder_andSitTogetherInTheQueue() {
        val group = listOf(videos[1], videos[4], videos[6])
        val filesOf = { request: OpenRequest -> group.takeIf { request in it } }

        assertEquals(listOf(1, 2, 3, 4, 6, 8).map { video("$it.mp4") }, videos.oncePerGroup(filesOf))
        assertEquals(listOf(1, 2, 5, 7, 3, 4, 6, 8).map { video("$it.mp4") }, videos.withGroupsTogether(filesOf))
        assertNotNull(PlayOrder.listed(videos.oncePerGroup(filesOf), group.first()).previous())
    }
}
