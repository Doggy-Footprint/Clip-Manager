package com.doggy.clip_manager.feature.editor.engine

import com.doggy.clip_manager.feature.editor.R
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.media3.common.util.UnstableApi
import dagger.hilt.android.EntryPointAccessors
import com.doggy.clip_manager.core.model.ImageSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@UnstableApi
class EditService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var videoEditor: VideoEditor? = null
    private var currentJob: EditJob? = null
    private var observerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        videoEditor = VideoEditor(
            applicationContext,
            ExpectedTimeModel(SharedPreferencesCoefficientStore(applicationContext)),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            currentJob?.cancel()
            return START_NOT_STICKY
        }

        val spec = intent?.let(::decodeStartSpec) ?: return START_NOT_STICKY
        try {
            startForeground(NOTIFICATION_ID, buildNotification(EditState.Running(0f, SlowState.NORMAL)))
        } catch (e: IllegalStateException) {
            Log.w(TAG, "The edit goes on without the foreground service", e)
        }
        val job = try {
            checkNotNull(videoEditor).start(spec)
        } catch (e: EditException) {
            Log.w(TAG, "The edit was refused", e)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        currentJob = job

        observerJob?.cancel()
        observerJob = serviceScope.launch {
            job.state.collect { state ->
                if (state is EditState.Completed) copyMetadata(job.spec, state)
                if (state is EditState.Completed || state is EditState.Failed || state is EditState.Cancelled) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                } else {
                    val notificationManager = getSystemService(NotificationManager::class.java)
                    notificationManager.notify(NOTIFICATION_ID, buildNotification(state))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        observerJob?.cancel()
        super.onDestroy()
    }

    private fun copyMetadata(spec: EditSpec, state: EditState.Completed) {
        serviceScope.launch(Dispatchers.IO) {
            try {
                EntryPointAccessors.fromApplication(applicationContext, EditServiceEntryPoint::class.java)
                    .metadataCopier()
                    .onStateChanged(spec, state)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "metadata copy to edit output failed", e)
            }
        }
    }

    private fun buildNotification(state: EditState): Notification {
        val progressPercent = ((state as? EditState.Running)?.progress ?: 0f).let { (it * 100).toInt() }
        val cancelIntent = Intent(this, EditService::class.java).setAction(ACTION_CANCEL)
        val cancelPendingIntent = PendingIntent.getService(
            this,
            0,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val cancelAction = Notification.Action.Builder(
            0,
            getString(R.string.feature_editor_notification_cancel),
            cancelPendingIntent,
        ).build()
        return builder
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.feature_editor_notification_title))
            .setContentText(getString(R.string.feature_editor_notification_progress, progressPercent))
            .setOngoing(state is EditState.Running)
            .setProgress(100, progressPercent, false)
            .addAction(cancelAction)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val notificationManager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.feature_editor_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_CANCEL = "com.doggy.clip_manager.core.editor.action.CANCEL"
        const val NOTIFICATION_ID = 4271

        private const val TAG = "EditService"
        private const val CHANNEL_ID = "editor_progress"

        private const val EXTRA_INPUT_PATH = "input_path"
        private const val EXTRA_STARTS = "starts"
        private const val EXTRA_ENDS = "ends"
        private const val EXTRA_CUT_MODE = "cut_mode"
        private const val EXTRA_CONCAT_STRATEGY = "concat_strategy"
        private const val EXTRA_REMOVE_AUDIO = "remove_audio"
        private const val EXTRA_TURN = "turn"
        internal const val EXTRA_FRAME_WIDTH = "frame_width"
        internal const val EXTRA_FRAME_HEIGHT = "frame_height"
        internal const val EXTRA_FRAME_MODE = "frame_mode"
        internal const val EXTRA_CROP_X = "crop_x"
        internal const val EXTRA_CROP_Y = "crop_y"
        internal const val EXTRA_FLIP_STARTS = "flip_starts"
        internal const val EXTRA_FLIP_ENDS = "flip_ends"
        internal const val EXTRA_FLIP_HORIZONTAL = "flip_horizontal"
        internal const val EXTRA_FLIP_VERTICAL = "flip_vertical"
        internal const val EXTRA_SPEED_STARTS = "speed_starts"
        internal const val EXTRA_SPEED_ENDS = "speed_ends"
        internal const val EXTRA_SPEED_VALUES = "speed_values"
        internal const val EXTRA_OVERLAY_KINDS = "overlay_kinds"
        internal const val EXTRA_OVERLAY_IDS = "overlay_ids"
        internal const val EXTRA_OVERLAY_STARTS = "overlay_starts"
        internal const val EXTRA_OVERLAY_ENDS = "overlay_ends"
        internal const val EXTRA_OVERLAY_TEXTS = "overlay_texts"
        internal const val EXTRA_OVERLAY_POSITION_X = "overlay_position_x"
        internal const val EXTRA_OVERLAY_POSITION_Y = "overlay_position_y"
        internal const val EXTRA_OVERLAY_FONT_SIZES = "overlay_font_sizes"
        internal const val EXTRA_OVERLAY_COLORS = "overlay_colors"
        internal const val EXTRA_OVERLAY_HAS_BACKGROUND = "overlay_has_background"
        internal const val EXTRA_OVERLAY_BACKGROUNDS = "overlay_backgrounds"
        internal const val EXTRA_OVERLAY_CENTER_ALIGNED = "overlay_center_aligned"
        internal const val EXTRA_OVERLAY_SOURCE_URIS = "overlay_source_uris"
        internal const val EXTRA_OVERLAY_SCALES = "overlay_scales"
        internal const val EXTRA_OVERLAY_ALPHAS = "overlay_alphas"
        internal const val EXTRA_OVERLAY_ROTATIONS = "overlay_rotations"
        private const val OVERLAY_KIND_TEXT = "TEXT"
        private const val OVERLAY_KIND_IMAGE = "IMAGE"

        internal fun encodeStartIntent(context: Context, spec: EditSpec): Intent =
            Intent(context, EditService::class.java).apply {
                putExtra(EXTRA_INPUT_PATH, spec.inputPath)
                putExtra(EXTRA_STARTS, spec.keepRanges.map { it.startUs }.toLongArray())
                putExtra(EXTRA_ENDS, spec.keepRanges.map { it.endUs }.toLongArray())
                putExtra(EXTRA_CUT_MODE, spec.cutMode.name)
                putExtra(EXTRA_CONCAT_STRATEGY, spec.concatStrategy.name)
                putExtra(EXTRA_REMOVE_AUDIO, spec.removeAudio)
                putExtra(EXTRA_TURN, spec.turn.name)
                when (val layout = spec.effects.frameLayout) {
                    FrameLayout.Original -> Unit
                    is FrameLayout.Ratio -> {
                        putExtra(EXTRA_FRAME_WIDTH, layout.width)
                        putExtra(EXTRA_FRAME_HEIGHT, layout.height)
                        putExtra(EXTRA_FRAME_MODE, layout.mode.name)
                        putExtra(EXTRA_CROP_X, layout.cropCenter.x)
                        putExtra(EXTRA_CROP_Y, layout.cropCenter.y)
                    }
                }
                putExtra(EXTRA_FLIP_STARTS, spec.effects.flips.map { it.range.startUs }.toLongArray())
                putExtra(EXTRA_FLIP_ENDS, spec.effects.flips.map { it.range.endUs }.toLongArray())
                putExtra(EXTRA_FLIP_HORIZONTAL, spec.effects.flips.map { it.horizontal }.toBooleanArray())
                putExtra(EXTRA_FLIP_VERTICAL, spec.effects.flips.map { it.vertical }.toBooleanArray())
                putExtra(EXTRA_SPEED_STARTS, spec.effects.speeds.map { it.range.startUs }.toLongArray())
                putExtra(EXTRA_SPEED_ENDS, spec.effects.speeds.map { it.range.endUs }.toLongArray())
                putExtra(EXTRA_SPEED_VALUES, spec.effects.speeds.map { it.speed }.toFloatArray())
                val overlays = spec.effects.overlays
                putExtra(EXTRA_OVERLAY_KINDS, overlays.map { if (it is TextOverlay) OVERLAY_KIND_TEXT else OVERLAY_KIND_IMAGE }.toTypedArray())
                putExtra(EXTRA_OVERLAY_IDS, overlays.map { it.id }.toTypedArray())
                putExtra(EXTRA_OVERLAY_STARTS, overlays.map { it.range.startUs }.toLongArray())
                putExtra(EXTRA_OVERLAY_ENDS, overlays.map { it.range.endUs }.toLongArray())
                putExtra(EXTRA_OVERLAY_TEXTS, overlays.map { (it as? TextOverlay)?.text ?: "" }.toTypedArray())
                putExtra(EXTRA_OVERLAY_POSITION_X, overlays.map(::overlayPositionX).toFloatArray())
                putExtra(EXTRA_OVERLAY_POSITION_Y, overlays.map(::overlayPositionY).toFloatArray())
                putExtra(EXTRA_OVERLAY_FONT_SIZES, overlays.map { (it as? TextOverlay)?.style?.fontSizePt ?: 0f }.toFloatArray())
                putExtra(EXTRA_OVERLAY_COLORS, overlays.map { (it as? TextOverlay)?.style?.colorArgb ?: 0L }.toLongArray())
                putExtra(EXTRA_OVERLAY_HAS_BACKGROUND, overlays.map { (it as? TextOverlay)?.style?.backgroundArgb != null }.toBooleanArray())
                putExtra(EXTRA_OVERLAY_BACKGROUNDS, overlays.map { (it as? TextOverlay)?.style?.backgroundArgb ?: 0L }.toLongArray())
                putExtra(EXTRA_OVERLAY_CENTER_ALIGNED, overlays.map { (it as? TextOverlay)?.style?.centerAligned ?: false }.toBooleanArray())
                putExtra(EXTRA_OVERLAY_SOURCE_URIS, overlays.map { (it as? ImageOverlay)?.source?.uri ?: "" }.toTypedArray())
                putExtra(EXTRA_OVERLAY_SCALES, overlays.map { (it as? ImageOverlay)?.transform?.scale ?: 0f }.toFloatArray())
                putExtra(EXTRA_OVERLAY_ALPHAS, overlays.map { (it as? ImageOverlay)?.transform?.alpha ?: 0f }.toFloatArray())
                putExtra(EXTRA_OVERLAY_ROTATIONS, overlays.map { (it as? ImageOverlay)?.transform?.rotationDegrees ?: 0f }.toFloatArray())
            }

        internal fun decodeStartSpec(intent: Intent): EditSpec? {
            val inputPath = intent.getStringExtra(EXTRA_INPUT_PATH) ?: return null
            val starts = intent.getLongArrayExtra(EXTRA_STARTS) ?: return null
            val ends = intent.getLongArrayExtra(EXTRA_ENDS) ?: return null
            val cutMode = intent.getStringExtra(EXTRA_CUT_MODE)?.let { runCatching { CutMode.valueOf(it) }.getOrNull() } ?: return null
            val concatStrategy = intent.getStringExtra(EXTRA_CONCAT_STRATEGY)?.let {
                runCatching { ConcatStrategy.valueOf(it) }.getOrNull()
            } ?: ConcatStrategy.SINGLE_COMPOSITION
            val turn = QuarterTurn.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_TURN) } ?: QuarterTurn.NONE
            if (starts.size != ends.size) return null
            val layout = decodeLayout(intent) ?: return null
            val flips = decodeFlips(intent) ?: return null
            val speeds = decodeSpeeds(intent) ?: return null
            val overlays = decodeOverlays(intent) ?: return null
            val effects = EditEffects(layout, flips, speeds, overlays)
            try {
                EditPlanner.validateEffects(effects)
            } catch (_: InvalidEffectException) {
                return null
            }
            return EditSpec(
                inputPath = inputPath,
                keepRanges = starts.indices.map { TimeRange(starts[it], ends[it]) },
                cutMode = cutMode,
                effects = effects,
                concatStrategy = concatStrategy,
                removeAudio = intent.getBooleanExtra(EXTRA_REMOVE_AUDIO, false),
                turn = turn,
            )
        }

        fun start(context: Context, spec: EditSpec) {
            val intent = encodeStartIntent(context, spec)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        private fun decodeLayout(intent: Intent): FrameLayout? {
            if (!intent.hasExtra(EXTRA_FRAME_WIDTH)) return FrameLayout.Original
            val mode = intent.getStringExtra(EXTRA_FRAME_MODE)?.let { runCatching { FrameMode.valueOf(it) }.getOrNull() } ?: return null
            return FrameLayout.Ratio(
                intent.getIntExtra(EXTRA_FRAME_WIDTH, 0), intent.getIntExtra(EXTRA_FRAME_HEIGHT, 0), mode,
                NormalizedPoint(intent.getFloatExtra(EXTRA_CROP_X, Float.NaN), intent.getFloatExtra(EXTRA_CROP_Y, Float.NaN)),
            )
        }

        private fun decodeFlips(intent: Intent): List<FlipRange>? {
            val keys = listOf(EXTRA_FLIP_STARTS, EXTRA_FLIP_ENDS, EXTRA_FLIP_HORIZONTAL, EXTRA_FLIP_VERTICAL)
            if (!keys.any(intent::hasExtra)) return emptyList()
            val starts = intent.getLongArrayExtra(EXTRA_FLIP_STARTS) ?: return null
            val ends = intent.getLongArrayExtra(EXTRA_FLIP_ENDS) ?: return null
            val horizontal = intent.getBooleanArrayExtra(EXTRA_FLIP_HORIZONTAL) ?: return null
            val vertical = intent.getBooleanArrayExtra(EXTRA_FLIP_VERTICAL) ?: return null
            if (starts.size != ends.size || starts.size != horizontal.size || starts.size != vertical.size) return null
            return starts.indices.map { FlipRange(TimeRange(starts[it], ends[it]), horizontal[it], vertical[it]) }
        }

        private fun decodeSpeeds(intent: Intent): List<SpeedRange>? {
            val keys = listOf(EXTRA_SPEED_STARTS, EXTRA_SPEED_ENDS, EXTRA_SPEED_VALUES)
            if (!keys.any(intent::hasExtra)) return emptyList()
            val starts = intent.getLongArrayExtra(EXTRA_SPEED_STARTS) ?: return null
            val ends = intent.getLongArrayExtra(EXTRA_SPEED_ENDS) ?: return null
            val speeds = intent.getFloatArrayExtra(EXTRA_SPEED_VALUES) ?: return null
            if (starts.size != ends.size || starts.size != speeds.size) return null
            return starts.indices.map { SpeedRange(TimeRange(starts[it], ends[it]), speeds[it]) }
        }

        private fun overlayPositionX(overlay: OverlaySpec): Float = when (overlay) {
            is TextOverlay -> overlay.style.positionX
            is ImageOverlay -> overlay.transform.positionX
        }

        private fun overlayPositionY(overlay: OverlaySpec): Float = when (overlay) {
            is TextOverlay -> overlay.style.positionY
            is ImageOverlay -> overlay.transform.positionY
        }

        private fun decodeOverlays(intent: Intent): List<OverlaySpec>? {
            val keys = listOf(
                EXTRA_OVERLAY_KINDS, EXTRA_OVERLAY_IDS, EXTRA_OVERLAY_STARTS, EXTRA_OVERLAY_ENDS,
                EXTRA_OVERLAY_TEXTS, EXTRA_OVERLAY_POSITION_X, EXTRA_OVERLAY_POSITION_Y, EXTRA_OVERLAY_FONT_SIZES,
                EXTRA_OVERLAY_COLORS, EXTRA_OVERLAY_HAS_BACKGROUND, EXTRA_OVERLAY_BACKGROUNDS, EXTRA_OVERLAY_CENTER_ALIGNED,
                EXTRA_OVERLAY_SOURCE_URIS, EXTRA_OVERLAY_SCALES, EXTRA_OVERLAY_ALPHAS, EXTRA_OVERLAY_ROTATIONS,
            )
            if (!keys.any(intent::hasExtra)) return emptyList()
            val kinds = intent.getStringArrayExtra(EXTRA_OVERLAY_KINDS) ?: return null
            val ids = intent.getStringArrayExtra(EXTRA_OVERLAY_IDS) ?: return null
            val starts = intent.getLongArrayExtra(EXTRA_OVERLAY_STARTS) ?: return null
            val ends = intent.getLongArrayExtra(EXTRA_OVERLAY_ENDS) ?: return null
            val texts = intent.getStringArrayExtra(EXTRA_OVERLAY_TEXTS) ?: return null
            val positionX = intent.getFloatArrayExtra(EXTRA_OVERLAY_POSITION_X) ?: return null
            val positionY = intent.getFloatArrayExtra(EXTRA_OVERLAY_POSITION_Y) ?: return null
            val fontSizes = intent.getFloatArrayExtra(EXTRA_OVERLAY_FONT_SIZES) ?: return null
            val colors = intent.getLongArrayExtra(EXTRA_OVERLAY_COLORS) ?: return null
            val hasBackground = intent.getBooleanArrayExtra(EXTRA_OVERLAY_HAS_BACKGROUND) ?: return null
            val backgrounds = intent.getLongArrayExtra(EXTRA_OVERLAY_BACKGROUNDS) ?: return null
            val centerAligned = intent.getBooleanArrayExtra(EXTRA_OVERLAY_CENTER_ALIGNED) ?: return null
            val sourceUris = intent.getStringArrayExtra(EXTRA_OVERLAY_SOURCE_URIS) ?: return null
            val scales = intent.getFloatArrayExtra(EXTRA_OVERLAY_SCALES) ?: return null
            val alphas = intent.getFloatArrayExtra(EXTRA_OVERLAY_ALPHAS) ?: return null
            val rotations = intent.getFloatArrayExtra(EXTRA_OVERLAY_ROTATIONS) ?: return null

            val size = kinds.size
            val sizes = listOf(
                ids.size, starts.size, ends.size, texts.size, positionX.size, positionY.size, fontSizes.size,
                colors.size, hasBackground.size, backgrounds.size, centerAligned.size, sourceUris.size,
                scales.size, alphas.size, rotations.size,
            )
            if (sizes.any { it != size }) return null

            return kinds.indices.map { i ->
                val range = TimeRange(starts[i], ends[i])
                when (kinds[i]) {
                    OVERLAY_KIND_TEXT -> TextOverlay(
                        id = ids[i],
                        range = range,
                        text = texts[i],
                        style = TextOverlayStyle(
                            positionX = positionX[i],
                            positionY = positionY[i],
                            fontSizePt = fontSizes[i],
                            colorArgb = colors[i],
                            backgroundArgb = if (hasBackground[i]) backgrounds[i] else null,
                            centerAligned = centerAligned[i],
                        ),
                    )
                    OVERLAY_KIND_IMAGE -> ImageOverlay(
                        id = ids[i],
                        range = range,
                        source = ImageSource(sourceUris[i]),
                        transform = OverlayTransform(
                            positionX = positionX[i],
                            positionY = positionY[i],
                            scale = scales[i],
                            alpha = alphas[i],
                            rotationDegrees = rotations[i],
                        ),
                    )
                    else -> return null
                }
            }
        }
    }
}
