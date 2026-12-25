package com.doggy.clip_manager.feature.audioplayer

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.abs

private const val TAG = "FloatingWindow"
private const val START_X_DP = 16
private const val START_Y_DP = 96

@RequiresApi(Build.VERSION_CODES.O)
internal class FloatingWindow(private val context: Context, private val content: @Composable () -> Unit) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val placement = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    ).apply {
        val density = context.resources.displayMetrics.density
        gravity = Gravity.TOP or Gravity.START
        x = (START_X_DP * density).toInt()
        y = (START_Y_DP * density).toInt()
    }
    private var shown: Shown? = null

    fun show() {
        if (shown != null) return
        val owner = WindowOwner()
        val frame = DragFrame(context, ::move).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(ComposeView(context).apply { setContent(content) })
        }
        try {
            windows.addView(frame, placement)
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "the permission to show the floating player is gone", e)
            return
        }
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        shown = Shown(frame, owner)
    }

    fun hide() {
        val leaving = shown ?: return
        shown = null
        leaving.owner.lifecycle.currentState = Lifecycle.State.DESTROYED
        windows.removeViewImmediate(leaving.frame)
    }

    private fun move(dx: Int, dy: Int) {
        val frame = shown?.frame ?: return
        val screen = context.resources.displayMetrics
        placement.x = (placement.x + dx).coerceIn(0, maxOf(0, screen.widthPixels - frame.width))
        placement.y = (placement.y + dy).coerceIn(0, maxOf(0, screen.heightPixels - frame.height))
        windows.updateViewLayout(frame, placement)
    }

    private class Shown(val frame: DragFrame, val owner: WindowOwner)
}

private class WindowOwner : SavedStateRegistryOwner {
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle = LifecycleRegistry(this)
    override val savedStateRegistry get() = saved.savedStateRegistry

    init {
        saved.performRestore(null)
    }
}

private class DragFrame(context: Context, private val onDrag: (dx: Int, dy: Int) -> Unit) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var fromX = 0f
    private var fromY = 0f

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            holdAt(event)
            false
        }
        MotionEvent.ACTION_MOVE -> maxOf(abs(event.rawX - fromX), abs(event.rawY - fromY)) > slop
        else -> false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_MOVE) {
            onDrag((event.rawX - fromX).toInt(), (event.rawY - fromY).toInt())
            holdAt(event)
        }
        return true
    }

    private fun holdAt(event: MotionEvent) {
        fromX = event.rawX
        fromY = event.rawY
    }
}
