package com.doggy.clip_manager.feature.editor

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.feature.editor.engine.TimeRange
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SEC = 1_000_000L

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorVideoEditorTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun startingWithTheRangeOfThePlayer_opensTheEditorOnThatRange() {
        val editor = editorIn(owner)
        lateinit var start: (String, Long, ClipRange?) -> Unit
        rule.setContent {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { start = EditorVideoEditor().rememberStartEditingRange() }
        }

        rule.runOnIdle { start("/a.mp4", 9 * SEC, ClipRange(1 * SEC, 4 * SEC)) }

        assertEquals(true, editor.editing)
        assertEquals("/a.mp4", editor.path)
        assertEquals(TimeRange(1 * SEC, 4 * SEC), editor.selection)
    }

    @Test
    fun startingWithoutARange_opensTheEditorOnTheWholeClip() {
        val editor = editorIn(owner)
        lateinit var start: (String, Long) -> Unit
        rule.setContent {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { start = EditorVideoEditor().rememberStartEditing() }
        }

        rule.runOnIdle { start("/a.mp4", 9 * SEC) }

        assertEquals(true, editor.editing)
        assertEquals(TimeRange(0L, 9 * SEC), editor.selection)
    }

    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    private fun editorIn(owner: ViewModelStoreOwner): EditorViewModel =
        ViewModelProvider(owner, viewModelFactory { initializer { EditorViewModel(SavedStateHandle()) } })[EditorViewModel::class.java]
}
