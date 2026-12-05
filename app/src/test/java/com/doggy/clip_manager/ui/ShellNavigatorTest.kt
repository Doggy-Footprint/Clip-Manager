package com.doggy.clip_manager.ui

import androidx.compose.runtime.mutableStateOf
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.OpenState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ShellNavigatorTest {

    private val clip = OpenRequest.Video("/movies/a.mp4")
    private val photo1 = OpenRequest.Image("content://media/external/images/1")
    private val photo2 = OpenRequest.Image("content://media/external/images/2")
    private val photo3 = OpenRequest.Image("content://media/external/images/3")

    private val navigator: ExtensionNavigator = ShellNavigator(
        tab = mutableStateOf(TabKey.Tab("files")),
        settingsTarget = mutableStateOf(null),
        open = mutableStateOf(OpenState()),
        fullscreen = mutableStateOf(false),
    )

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
}
