package com.doggy.clip_manager.feature.videoplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import com.doggy.clip_manager.core.testing.compose.createAndroidComposeRule
import com.doggy.clip_manager.core.model.ViewerBackground
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.doggy.clip_manager.core.designsystem.R as DesignR

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], shadows = [ShadowTrackPlayer::class], qualifiers = "w360dp-h640dp-mdpi")
class PlayerBackgroundTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temp = TemporaryFolder()

    private val player = ShownPlayer(rule)

    @Before
    fun resetNativePlayer() = ShadowTrackPlayer.reset()

    private fun colorBetweenTheTopBarAndTheVideo(): Int {
        val window = rule.activity.window.decorView
        val picture = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)
        rule.runOnIdle { window.draw(Canvas(picture)) }
        return picture.getPixel(window.width / 2, BELOW_THE_TOP_BAR)
    }

    @Test
    fun theBackgroundChosenInTheSettings_surroundsTheVideo_andChangesWhileItPlays() {
        player.show(temp.newFile("a.mp4"))
        assertEquals(rule.activity.getColor(DesignR.color.clip_viewer_dark_charcoal), colorBetweenTheTopBarAndTheVideo())

        player.fixture.appSettings.viewerBackground.value = ViewerBackground.SOFT_LIGHT
        rule.waitForIdle()

        assertEquals(rule.activity.getColor(DesignR.color.clip_viewer_soft_light), colorBetweenTheTopBarAndTheVideo())
    }

    private companion object {
        const val BELOW_THE_TOP_BAR = 200
    }
}
