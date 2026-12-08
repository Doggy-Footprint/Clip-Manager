package com.doggy.clip_manager.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import com.doggy.clip_manager.core.extension.BrowsingSaver
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import com.doggy.clip_manager.core.model.FileOperationSource
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ShellNavigatorTest {

    private val clip = OpenRequest.Video("/movies/a.mp4")
    private val photo1 = OpenRequest.Image("content://media/external/images/1")
    private val photo2 = OpenRequest.Image("content://media/external/images/2")
    private val photo3 = OpenRequest.Image("content://media/external/images/3")
    private val sentZip = FileOperationSource.Content("content://chat/4", "photos.zip")
    private val downloadedZip = FileOperationSource.Local(File("/sdcard/Download/docs.zip"))

    private val tab = mutableStateOf<TabKey>(TabKey.Tab("videos"))
    private val open = mutableStateOf(OpenState())
    private val fullscreen = mutableStateOf(false)
    private val browsing = mutableStateOf<FileOperationSource?>(null)

    private val navigator: ExtensionNavigator = ShellNavigator(tab, mutableStateOf(null), open, fullscreen, browsing)

    @Test
    fun openWithQueue_exposesTheNeighbor_andOpeningItKeepsTheQueue() {
        navigator.open(photo1, listOf(photo1, clip, photo2, photo3))

        assertEquals(photo2, navigator.adjacent(photo1, 1))

        navigator.openAdjacent(photo1, 1)

        assertEquals(photo2, navigator.openState.current)
        assertEquals(photo1, navigator.adjacent(photo2, -1))
        assertEquals(photo3, navigator.adjacent(photo2, 1))
    }

    @Test
    fun openWithoutQueue_hasNoNeighbor() {
        navigator.open(photo1)

        assertEquals(photo1, navigator.openState.current)
        assertNull(navigator.adjacent(photo1, 1))
    }

    @Test
    fun closeVideo_clearsTheVideo_keepsTheOverlay_andLeavesFullscreen() {
        navigator.open(clip)
        navigator.open(photo1)
        navigator.setFullscreen(true)

        navigator.closeVideo()

        assertNull(navigator.openState.video)
        assertEquals(photo1, navigator.openState.current)
        assertFalse(navigator.isFullscreen)
    }

    @Test
    fun browse_showsTheFilesTabOutOfFullscreen_andKeepsTheViewerOpen() {
        navigator.open(photo1)
        navigator.setFullscreen(true)

        navigator.browse(sentZip)

        assertEquals(TabKey.Tab("files"), tab.value)
        assertFalse(navigator.isFullscreen)
        assertEquals(sentZip, navigator.browsing)
        assertEquals(photo1, navigator.openState.current)
    }

    @Test
    fun browse_survivesAStateRestore() {
        navigator.browse(sentZip)
        assertEquals(sentZip, afterRestore().browsing)

        navigator.browse(downloadedZip)
        assertEquals(downloadedZip, afterRestore().browsing)
    }

    @Test
    fun consumedBrowse_isGoneAndStaysGoneAfterARestore() {
        navigator.browse(sentZip)

        navigator.consumeBrowse()

        assertNull(navigator.browsing)
        assertNull(afterRestore().browsing)
    }

    private fun afterRestore(): ExtensionNavigator {
        val saved = with(BrowsingSaver) { SaverScope { value -> value is ArrayList<*> && value.all { it is String } }.save(browsing.value) }
        return ShellNavigator(tab, mutableStateOf(null), open, fullscreen, mutableStateOf(saved?.let(BrowsingSaver::restore)))
    }
}
