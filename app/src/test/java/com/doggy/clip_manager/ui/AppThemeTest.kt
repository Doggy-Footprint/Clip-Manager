package com.doggy.clip_manager.ui

import android.app.UiModeManager
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.core.view.WindowCompat
import com.doggy.clip_manager.MainActivity
import com.doggy.clip_manager.core.data.settings.AppSettingsRepository
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.model.ThemeMode
import com.doggy.clip_manager.core.testing.compose.waitRunningMain
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = HiltTestApplication::class,
    sdk = [35],
    qualifiers = "w1280dp-h800dp-notnight-mdpi",
    shadows = [ShadowNativePlayer::class],
)
@OptIn(ExperimentalTestApi::class)
class AppThemeTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val storage = GrantedStorage()

    @get:Rule(order = 2)
    val compose = createEmptyComposeRule(effectContext = StandardTestDispatcher())

    @Inject
    lateinit var settings: AppSettingsRepository

    private val activity: ActivityController<MainActivity> by lazy { Robolectric.buildActivity(MainActivity::class.java) }

    @Before
    fun setUp() {
        hiltRule.inject()
        ComposedThemes.dark.clear()
    }

    @After
    fun finish() {
        activity.pause().stop().destroy()
    }

    @Test
    fun storedDarkTheme_isUsedFromTheFirstFrameWhileTheSystemIsLight() {
        launchWith(ThemeMode.DARK)

        assertEquals(setOf(true), ComposedThemes.dark.toSet())
        assertEquals(BarIcons.LIGHT, barIcons())
    }

    @Test
    @Config(qualifiers = "+night")
    fun storedLightTheme_isUsedFromTheFirstFrameWhileTheSystemIsDark() {
        launchWith(ThemeMode.LIGHT)

        assertEquals(setOf(false), ComposedThemes.dark.toSet())
        assertEquals(BarIcons.DARK, barIcons())
    }

    @Test
    fun systemTheme_followsTheSystemWithoutRestartingTheActivity() {
        launchWith(ThemeMode.SYSTEM)
        val started = activity.get()
        assertEquals(setOf(false), ComposedThemes.dark.toSet())
        assertEquals(BarIcons.DARK, barIcons())

        turnSystemDark()
        compose.waitRunningMain(TIMEOUT_MS) { ComposedThemes.dark.last() }

        assertSame(started, activity.get())
        assertEquals(BarIcons.LIGHT, barIcons())
    }

    @Test
    fun themeChosenInTheSettings_changesTheAppAndItsBarsAtOnce() {
        launchWith(ThemeMode.SYSTEM)
        click("설정")

        click("어둡게")
        compose.waitRunningMain(TIMEOUT_MS) { ComposedThemes.dark.last() }
        assertEquals(BarIcons.LIGHT, barIcons())

        click("밝게")
        compose.waitRunningMain(TIMEOUT_MS) { !ComposedThemes.dark.last() }
        assertEquals(BarIcons.DARK, barIcons())
    }

    @Test
    fun startingWindow_takesTheStoredThemeOnAndroid12AndLater() {
        val nightModes = ThemeMode.entries.associateWith { mode ->
            runBlocking { settings.setThemeMode(mode) }
            if (mode == ThemeMode.entries.first()) activity.setup()
            compose.waitForIdle()
            compose.waitRunningMain(TIMEOUT_MS) { nightMode() == NIGHT_MODES.getValue(mode) }
            nightMode()
        }

        assertEquals(NIGHT_MODES, nightModes)
        assertEquals(false, startsWithoutAWindow())
    }

    @Test
    @Config(sdk = [30])
    fun beforeAndroid12_noStartingWindowShowsTheSystemThemeFirst() {
        launchWith(ThemeMode.DARK)

        assertEquals(true, startsWithoutAWindow())
    }

    private fun launchWith(mode: ThemeMode) {
        runBlocking { settings.setThemeMode(mode) }
        activity.setup()
        compose.waitForIdle()
    }

    private fun turnSystemDark() {
        val night = Configuration(activity.get().resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        activity.configurationChange(night)
        compose.waitForIdle()
    }

    private fun click(label: String) {
        compose.onNode(hasText(label) and isSelectable()).performClick()
        compose.waitForIdle()
    }

    private fun nightMode(): Int = shadowOf(activity.get().getSystemService(UiModeManager::class.java)).applicationNightMode

    private fun startsWithoutAWindow(): Boolean {
        val attributes = activity.get().obtainStyledAttributes(intArrayOf(android.R.attr.windowDisablePreview))
        return try {
            attributes.getBoolean(0, false)
        } finally {
            attributes.recycle()
        }
    }

    private fun barIcons(): BarIcons {
        val window = activity.get().window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val shown = setOf(controller.isAppearanceLightStatusBars, controller.isAppearanceLightNavigationBars)
        return if (shown.single()) BarIcons.DARK else BarIcons.LIGHT
    }

    private enum class BarIcons { DARK, LIGHT }

    object ComposedThemes : RootContent {
        val dark = mutableListOf<Boolean>()

        @Composable
        override fun Content() {
            dark += MaterialTheme.colorScheme.surface.luminance() < 0.5f
        }
    }

    @Module
    @InstallIn(SingletonComponent::class)
    object TestBindings {
        @Provides
        @IntoSet
        fun composedThemes(): RootContent = ComposedThemes
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        val NIGHT_MODES = mapOf(
            ThemeMode.SYSTEM to UiModeManager.MODE_NIGHT_AUTO,
            ThemeMode.LIGHT to UiModeManager.MODE_NIGHT_NO,
            ThemeMode.DARK to UiModeManager.MODE_NIGHT_YES,
        )
    }
}
