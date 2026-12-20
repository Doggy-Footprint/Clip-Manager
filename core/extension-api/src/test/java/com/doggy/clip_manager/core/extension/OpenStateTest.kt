package com.doggy.clip_manager.core.extension

import androidx.compose.runtime.saveable.SaverScope
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class OpenStateTest {

    private val clipA = OpenRequest.Video("/movies/a.mp4")
    private val clipB = OpenRequest.Video("/movies/b.mkv")
    private val clipC = OpenRequest.Video("/movies/c.ts")
    private val photo1 = OpenRequest.Image("content://media/external/images/1")
    private val photo2 = OpenRequest.Image("content://media/external/images/2")
    private val photo3 = OpenRequest.Image("content://media/external/images/3")
    private val song = OpenRequest.File(FileOperationSource.Local(File("/movies/song.mp3")))
    private val notes = OpenRequest.File(FileOperationSource.Local(File("/movies/notes.txt")))
    private val uriOnlyClip = OpenRequest.File(FileOperationSource.Content("content://media/external/video/9", "uri.mp4"))

    @Test
    fun adjacent_skipsRequestsOfOtherKinds() {
        val state = OpenState().open(clipB, listOf(clipA, photo1, song, clipB, notes, photo2, clipC))

        assertEquals(clipA, state.adjacent(clipB, -1))
        assertEquals(clipC, state.adjacent(clipB, 1))
    }

    @Test
    fun adjacent_isNullPastEitherEnd() {
        val queue = listOf(photo1, clipA, photo2, clipB)

        assertNull(OpenState().open(clipA, queue).adjacent(clipA, -1))
        assertNull(OpenState().open(clipB, queue).adjacent(clipB, 1))
    }

    @Test
    fun noQueue_hasNoAdjacent() {
        val state = OpenState().open(photo1)

        assertNull(state.adjacent(photo1, -1))
        assertNull(state.adjacent(photo1, 1))
    }

    @Test
    fun requestMissingFromItsQueue_hasNoAdjacent() {
        val state = OpenState().open(photo1, listOf(photo2, photo3))

        assertNull(state.adjacent(photo1, -1))
        assertNull(state.adjacent(photo1, 1))
    }

    @Test
    fun overlayQueue_leavesTheVideoQueueAlone() {
        val state = OpenState()
            .open(clipA, listOf(clipA, clipB))
            .open(photo2, listOf(photo1, clipC, photo2, photo3))

        assertEquals(clipB, state.adjacent(clipA, 1))
        assertEquals(photo3, state.adjacent(photo2, 1))
        assertEquals(photo1, state.adjacent(photo2, -1))
        assertEquals(clipB, state.closeOverlay().adjacent(clipA, 1))
    }

    @Test
    fun closeVideo_keepsTheOverlayAndItsQueue() {
        val state = OpenState()
            .open(clipA, listOf(clipA, clipB))
            .open(photo1, listOf(photo1, photo2))
            .closeVideo()

        assertNull(state.video)
        assertEquals(photo1, state.current)
        assertEquals(photo2, state.adjacent(photo1, 1))
    }

    @Test
    fun closeVideo_withNoOverlay_showsNothing() {
        val state = OpenState().open(clipA, listOf(clipA, clipB)).closeVideo()

        assertNull(state.current)
        assertNull(state.adjacent(clipA, 1))
    }

    @Test
    fun openAdjacent_showsTheNeighborAndKeepsTheQueue() {
        val state = OpenState().open(photo1, listOf(photo1, clipA, photo2, photo3)).openAdjacent(photo1, 1)

        assertEquals(photo2, state.current)
        assertEquals(photo1, state.adjacent(photo2, -1))
        assertEquals(photo3, state.adjacent(photo2, 1))
    }

    @Test
    fun openAdjacentOverlay_keepsTheVideoUnderneath() {
        val state = OpenState()
            .open(clipA, listOf(clipA, clipB))
            .open(photo1, listOf(photo1, photo2))
            .openAdjacent(photo1, 1)

        assertEquals(photo2, state.current)
        assertEquals(clipA.path, state.video)
        assertEquals(clipB, state.adjacent(clipA, 1))
    }

    @Test
    fun openAdjacentVideo_replacesTheVideoAndClosesTheOverlay() {
        val queue = listOf(clipA, uriOnlyClip, clipB)
        val state = OpenState()
            .open(clipC)
            .open(uriOnlyClip, queue)
            .openAdjacent(uriOnlyClip, 1)

        assertEquals(clipB, state.current)
        assertNull(state.overlay)
        assertEquals(uriOnlyClip, state.adjacent(clipB, -1))
    }

    @Test
    fun openAdjacentFromVideo_toAnOverlayOfTheSameKind_keepsTheVideo() {
        val state = OpenState().open(clipA, listOf(clipA, uriOnlyClip, clipB)).openAdjacent(clipA, 1)

        assertEquals(uriOnlyClip, state.current)
        assertEquals(clipA.path, state.video)
        assertEquals(clipB, state.adjacent(uriOnlyClip, 1))
    }

    @Test
    fun requestNoLongerShown_hasNoAdjacentAndOpensNothing() {
        val state = OpenState().open(photo1, listOf(photo1, photo2, photo3)).open(photo3)

        assertNull(state.adjacent(photo1, 1))
        assertSame(state, state.openAdjacent(photo1, 1))
    }

    @Test
    fun openAdjacentPastTheEnd_changesNothing() {
        val state = OpenState().open(photo2, listOf(photo1, photo2))

        assertSame(state, state.openAdjacent(photo2, 1))
    }

    @Test
    fun archivedEntriesOfOneListing_areAdjacent() {
        val archive = File("/comics/locked.zip")
        val password = "secret".toCharArray()
        val queue = listOf("p/1.png", "p/2.png").map { OpenRequest.File(FileOperationSource.Archived(archive, it, password)) }
        val opened = OpenRequest.File(FileOperationSource.Archived(archive, "p/1.png", password))

        val state = OpenState().open(opened, queue)

        assertEquals(queue[1], state.adjacent(opened, 1))
        assertEquals(queue[1], state.openAdjacent(opened, 1).current)
    }

    @Test
    fun saverRoundTrip_keepsBothSlotsAndTheirQueues() {
        val notesB = OpenRequest.File(FileOperationSource.Local(File("/docs/b.txt")))
        val notesC = OpenRequest.File(FileOperationSource.Local(File("/docs/c.txt")))
        val state = OpenState()
            .open(clipA, listOf(clipA, clipB))
            .open(notesB, listOf(notes, photo1, notesB, notesC))

        val restored = restore(save(state))

        assertEquals(clipA.path, restored.video)
        assertEquals(notesB, restored.current)
        assertEquals(notes, restored.adjacent(notesB, -1))
        assertEquals(notesC, restored.adjacent(notesB, 1))
        assertEquals(clipB, restored.adjacent(clipA, 1))
    }

    @Test
    fun saverRoundTrip_keepsAFileOverlayFromEverySource() {
        val book = OpenRequest.File(FileOperationSource.Content("content://downloads/7", "book.pdf"))
        val page = OpenRequest.File(FileOperationSource.Archived(File("/comics/a.cbz"), "p/1.png"))
        val overlays = listOf(song, notes, book, page, photo1)

        val restored = overlays.map { restore(save(OpenState().open(clipA).open(it))).overlay }

        assertEquals(overlays, restored)
    }

    @Test
    fun saverRoundTrip_keepsAViewerChosenOverTheFileName() {
        val pictures = OpenRequest.File(FileOperationSource.Content("content://chat/4", "photos.zip"), ViewerKind.CBZ)

        val restored = restore(save(OpenState().open(clipA).open(pictures))).overlay

        assertEquals(pictures, restored)
        assertEquals(ViewerKind.CBZ, restored?.kind)
    }

    @Test
    fun saverRoundTrip_dropsAnArchiveEntryOpenedWithAPassword() {
        val locked = OpenRequest.File(FileOperationSource.Archived(File("/comics/locked.zip"), "p/1.png", "secret".toCharArray()))

        val restored = restore(save(OpenState().open(clipA).open(locked, listOf(locked))))

        assertNull(restored.overlay)
        assertEquals(clipA.path, restored.video)
    }

    @Test
    fun saverRoundTrip_dropsAFileOpenedWithAPassword() {
        val locked = OpenRequest.File(FileOperationSource.Local(File("/comics/locked.zip")), ViewerKind.CBZ, "secret".toCharArray())

        val restored = restore(save(OpenState().open(clipA).open(locked, listOf(locked))))

        assertNull(restored.overlay)
        assertEquals(clipA.path, restored.video)
    }

    @Test
    fun saverRoundTrip_leavesOutAQueuedFileOpenedWithAPassword() {
        val first = OpenRequest.File(FileOperationSource.Local(File("/comics/first.zip")), ViewerKind.CBZ)
        val locked = OpenRequest.File(FileOperationSource.Local(File("/comics/locked.zip")), ViewerKind.CBZ, "secret".toCharArray())
        val last = OpenRequest.File(FileOperationSource.Local(File("/comics/last.zip")), ViewerKind.CBZ)

        val restored = restore(save(OpenState().open(first, listOf(first, locked, last))))

        assertEquals(first, restored.overlay)
        assertEquals(last, restored.adjacent(first, 1))
    }

    @Test
    fun saverRoundTrip_ofALongQueue_keepsFiftyNeighborsOfTheSameKindOnEachSide() {
        val photos = (0 until 1000).map { OpenRequest.Image("content://media/external/images/media/$it") }
        val queue = photos.flatMap { listOf(it, notes) }

        val restored = restore(save(OpenState().open(photos[500], queue)))

        assertEquals(photos.subList(450, 551), restored.overlaySlot?.queue)
        assertEquals(photos[499], restored.adjacent(photos[500], -1))
    }

    private fun save(state: OpenState): Any =
        requireNotNull(with(OpenState.Saver) { SaverScope { value -> value is ArrayList<*> && value.all { it is String } }.save(state) })

    private fun restore(saved: Any): OpenState = requireNotNull(OpenState.Saver.restore(saved))
}
