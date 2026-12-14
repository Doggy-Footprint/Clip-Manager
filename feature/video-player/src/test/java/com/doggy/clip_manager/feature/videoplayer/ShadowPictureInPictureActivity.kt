package com.doggy.clip_manager.feature.videoplayer

import android.app.Activity
import android.app.PictureInPictureParams
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowActivity

@Implements(Activity::class)
class ShadowPictureInPictureActivity : ShadowActivity() {
    val entered = mutableListOf<PictureInPictureParams>()
    var params: PictureInPictureParams? = null
        private set

    @Implementation
    override fun enterPictureInPictureMode(params: PictureInPictureParams): Boolean {
        entered += params
        return super.enterPictureInPictureMode(params)
    }

    @Implementation
    protected fun setPictureInPictureParams(params: PictureInPictureParams) {
        this.params = params
    }
}
