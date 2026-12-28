package com.doggy.clip_manager.ui

import android.os.Bundle
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import com.doggy.clip_manager.MainActivity
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.testing.util.awaitRunningMain
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = HiltTestApplication::class,
    sdk = [35],
    qualifiers = "w1280dp-h800dp-mdpi",
    shadows = [ShadowNativePlayer::class],
)
@OptIn(ExperimentalTestApi::class)
class LastTabTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val storage = GrantedStorage()

    @get:Rule(order = 2)
    val compose = createEmptyComposeRule(effectContext = StandardTestDispatcher())

    @Inject
    lateinit var settings: AppSettingsRepository

    private var activity: ActivityController<MainActivity>? = null

    @Before
    fun setUp() = hiltRule.inject()

    @After
    fun finish() {
        close()
    }

    @Test
    fun coldStart_opensTheLastTabThatIsNotSettings() {
        start()
        selected(FILES)
        clickRail(AUDIO)
        clickRail(SETTINGS)
        awaitStored("audio")
        close()

        start()

        selected(AUDIO)
    }

    @Test
    fun coldStart_opensTheFirstTabWhenTheStoredOneIsGone() {
        runBlocking { settings.setLastTabId("removed-extension") }

        start()

        selected(FILES)
        clickRail(IMAGES)
        selected(IMAGES)
    }

    @Test
    fun restoredActivity_keepsTheTabItShowedInsteadOfTheStoredOne() {
        start()
        clickRail(AUDIO)
        clickRail(SETTINGS)
        val state = close()

        start(state)

        selected(SETTINGS)
    }

    private fun start(state: Bundle? = null) {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        activity = if (state == null) controller.setup() else controller.setup(state)
        compose.waitForIdle()
    }

    private fun close(): Bundle = Bundle().also { state ->
        activity?.pause()?.stop()?.saveInstanceState(state)?.destroy()
        activity = null
    }

    private fun awaitStored(id: String) = awaitRunningMain(TIMEOUT_MS) { runBlocking { settings.lastTabId.first() } == id }

    private fun clickRail(label: String) {
        compose.onNode(hasText(label) and isSelectable()).performClick()
        compose.waitForIdle()
    }

    private fun selected(label: String) {
        compose.onNode(hasText(label) and isSelectable()).assertIsSelected()
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val FILES = "파일"
        const val AUDIO = "음성"
        const val IMAGES = "이미지"
        const val SETTINGS = "설정"
    }
}
