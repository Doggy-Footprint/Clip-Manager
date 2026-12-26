package com.doggy.clip_manager.feature.media_grid

import com.doggy.clip_manager.core.model.MediaKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class MediaGridSettingsTest {
    private val movies = "/storage/emulated/0/Movies"
    private val trip = "$movies/trip"
    private val music = "/storage/emulated/0/Music"

    private suspend fun storeWith(settings: MediaGridSettings) =
        MediaGridSettingsStore(InMemoryPreferences()).also { store -> store.update { settings } }

    @Test
    fun movedFoldersAndFiles_areFollowed() {
        val settings = MediaGridSettings(
            folders = mapOf(MediaKind.VIDEO to setOf(movies, trip, "$movies 2"), MediaKind.AUDIO to setOf(music)),
            lastOpened = mapOf(MediaKind.VIDEO to "$trip/a.mp4", MediaKind.IMAGE to "content://media/images/1"),
        )

        val moved = settings.followingMove(movies, "/storage/ABCD-1234/Films")

        assertEquals(setOf("/storage/ABCD-1234/Films", "/storage/ABCD-1234/Films/trip", "$movies 2"), moved.foldersOf(MediaKind.VIDEO))
        assertEquals(setOf(music), moved.foldersOf(MediaKind.AUDIO))
        assertEquals("/storage/ABCD-1234/Films/trip/a.mp4", moved.lastOpened[MediaKind.VIDEO])
        assertEquals("content://media/images/1", moved.lastOpened[MediaKind.IMAGE])
        assertEquals("$trip/b.mp4", settings.followingMove("$trip/a.mp4", "$trip/b.mp4").lastOpened[MediaKind.VIDEO])
    }

    @Test
    fun backup_bringsSortLayoutCardAndFoldersToAnotherInstall() = runTest {
        val exported = MediaGridBackup(
            storeWith(
                MediaGridSettings(
                    sorts = mapOf(MediaKind.VIDEO to SortOrder(GridSort.SIZE, descending = true)),
                    layouts = mapOf(MediaKind.VIDEO to CardLayout.LIST),
                    folders = mapOf(MediaKind.VIDEO to setOf(movies)),
                    card = CardParts(size = false),
                    lastOpened = mapOf(MediaKind.VIDEO to "$movies/a.mp4"),
                ),
            ),
        ).export()
        val here = storeWith(
            MediaGridSettings(
                sorts = mapOf(MediaKind.VIDEO to SortOrder(GridSort.NAME), MediaKind.AUDIO to SortOrder(GridSort.LENGTH)),
                layouts = mapOf(MediaKind.VIDEO to CardLayout.GRID, MediaKind.AUDIO to CardLayout.LIST),
                folders = mapOf(MediaKind.VIDEO to setOf(trip), MediaKind.AUDIO to setOf(music)),
                lastOpened = mapOf(MediaKind.VIDEO to "$trip/b.mp4"),
            ),
        )

        repeat(2) { MediaGridBackup(here).import(exported) }

        assertEquals(
            MediaGridSettings(
                sorts = mapOf(MediaKind.VIDEO to SortOrder(GridSort.SIZE, descending = true), MediaKind.AUDIO to SortOrder(GridSort.LENGTH)),
                layouts = mapOf(MediaKind.VIDEO to CardLayout.LIST, MediaKind.AUDIO to CardLayout.LIST),
                folders = mapOf(MediaKind.VIDEO to setOf(trip, movies), MediaKind.AUDIO to setOf(music)),
                card = CardParts(size = false),
                lastOpened = mapOf(MediaKind.VIDEO to "$trip/b.mp4"),
            ),
            here.settings.first(),
        )
    }

    @Test
    fun backupOfANewerVersion_isReadAsFarAsItIsKnown() = runTest {
        val store = storeWith(MediaGridSettings())

        MediaGridBackup(store).import(
            """{"sorts":{"VIDEO":{"key":"RATING","descending":true}},"folders":{"AUDIO":["$music/","relative"]},"card":{"name":false,"rating":true},"new":1}""",
        )

        assertEquals(
            MediaGridSettings(
                sorts = mapOf(MediaKind.VIDEO to SortOrder(GridSort.NAME, descending = true)),
                folders = mapOf(MediaKind.AUDIO to setOf(music)),
                card = CardParts(name = false),
            ),
            store.settings.first(),
        )
    }

    @Test
    fun unreadableBackup_isReportedAndChangesNothing() = runTest {
        val settings = MediaGridSettings(card = CardParts(name = false))
        val store = storeWith(settings)

        val failure = try {
            MediaGridBackup(store).import("not json")
            null
        } catch (e: SerializationException) {
            e
        }

        assertEquals(true, failure != null)
        assertEquals(settings, store.settings.first())
    }

    @Test
    fun folderChoices_listEveryFolderAboveAFileUpToItsVolume() {
        val internal = File("/storage/emulated/0")
        val card = File("/storage/ABCD-1234")
        val entries = listOf(
            mediaEntry("a.mp4", path = "$movies/a.mp4"),
            mediaEntry("b.mp4", path = "$trip/b.mp4"),
            mediaEntry("c.mp4", path = "/storage/ABCD-1234/DCIM/c.mp4"),
            mediaEntry("d.mp4", path = null),
        )

        val folders = foldersHolding(entries, listOf(internal, card), chosen = setOf("/storage/emulated/0/Gone"))

        assertEquals(
            listOf(
                MediaFolder("/storage/ABCD-1234", depth = 0, files = 1),
                MediaFolder("/storage/ABCD-1234/DCIM", depth = 1, files = 1),
                MediaFolder("/storage/emulated/0", depth = 0, files = 2),
                MediaFolder("/storage/emulated/0/Gone", depth = 1, files = 0),
                MediaFolder(movies, depth = 1, files = 2),
                MediaFolder(trip, depth = 2, files = 1),
            ),
            folders,
        )
    }
}
