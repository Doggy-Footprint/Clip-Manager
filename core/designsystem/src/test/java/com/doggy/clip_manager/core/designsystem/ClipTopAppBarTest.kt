package com.doggy.clip_manager.core.designsystem

import androidx.compose.ui.test.assertHasClickAction
import com.doggy.clip_manager.core.testing.compose.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.core.designsystem.component.ClipTopAppBar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClipTopAppBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theUpButton_isNamedForScreenReaders() {
        var clicks = 0
        compose.setContent { ClipTopAppBar(title = "여행", onNavigateUp = { clicks++ }) }

        compose.onNodeWithContentDescription("상위 폴더로").assertHasClickAction().performClick()

        assertEquals(1, clicks)
    }
}
