package com.doggy.clip_manager.feature.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.doggy.clip_manager.feature.editor.engine.CutMode
import com.doggy.clip_manager.feature.editor.engine.EditJobs
import com.doggy.clip_manager.feature.editor.engine.EditSpec
import com.doggy.clip_manager.feature.editor.engine.EditState
import com.doggy.clip_manager.feature.editor.engine.FlipRange
import com.doggy.clip_manager.feature.editor.engine.FrameLayout
import com.doggy.clip_manager.feature.editor.engine.FrameMode
import com.doggy.clip_manager.feature.editor.engine.ImageOverlay
import com.doggy.clip_manager.feature.editor.engine.InvalidEffectException
import com.doggy.clip_manager.feature.editor.engine.OverlayEditSession
import com.doggy.clip_manager.feature.editor.engine.OverlaySpec
import com.doggy.clip_manager.feature.editor.engine.QuarterTurn
import com.doggy.clip_manager.feature.editor.engine.SpeedRange
import com.doggy.clip_manager.feature.editor.engine.TextOverlay
import com.doggy.clip_manager.feature.editor.engine.TimeRange
import com.doggy.clip_manager.core.extension.ClipRange
import com.doggy.clip_manager.core.model.ImageAsset
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@UnstableApi
@HiltViewModel
class EditorViewModel @Inject constructor(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val session = OverlayEditSession()
    val overlays: StateFlow<List<OverlaySpec>> = session.overlays

    var editing: Boolean by savedStateHandle.persisted(KEY_EDITING, false, { it }, { it as? Boolean ?: false })
        private set
    var path: String? by savedStateHandle.persisted<String?>(KEY_PATH, null, { it }, { it as? String })
        private set
    var durationUs: Long by savedStateHandle.persisted(KEY_DURATION, 0L, { it }, { it as? Long ?: 0L })
        private set
    var selection: TimeRange by savedStateHandle.persisted(
        key = KEY_SELECTION,
        default = TimeRange(0L, 0L),
        encode = ::encodeTimeRange,
        decode = { value ->
            val decoded = decodeTimeRange(value)
            if (decoded != null) clampSelection(durationUs, decoded.startUs, decoded.endUs) else defaultSelection(durationUs)
        },
    )
        private set
    var cutMode: CutMode by savedStateHandle.persisted(KEY_CUT_MODE, CutMode.PRECISE, ::encodeCutMode, ::decodeCutMode)
        private set
    var selectedOverlayId: String? by savedStateHandle.persisted<String?>(KEY_SELECTED, null, { it }, { it as? String })
        private set
    var exportState: EditState by mutableStateOf(EditState.Idle)
        private set
    internal var ratioPreset: RatioPreset by savedStateHandle.persisted(
        KEY_RATIO,
        RatioPreset.ORIGINAL,
        ::encodeRatioPreset,
        ::decodeRatioPreset,
    )
        private set
    var frameMode: FrameMode by savedStateHandle.persisted(KEY_FRAME_MODE, FrameMode.CROP, ::encodeFrameMode, ::decodeFrameMode)
        private set
    val frameLayout: FrameLayout
        get() = frameLayoutOf(ratioPreset, frameMode)
    var flips: List<FlipRange> by savedStateHandle.persisted(KEY_FLIPS, emptyList(), ::encodeFlips, ::decodeFlips)
        private set
    var speeds: List<SpeedRange> by savedStateHandle.persisted(KEY_SPEEDS, emptyList(), ::encodeSpeeds, ::decodeSpeeds)
        private set
    var removeAudio: Boolean by savedStateHandle.persisted(KEY_REMOVE_AUDIO, false, { it }, { it as? Boolean ?: false })
        private set
    var turn: QuarterTurn by savedStateHandle.persisted(KEY_TURN, QuarterTurn.NONE, ::encodeTurn, ::decodeTurn)
        private set
    var stowedOverlayIds: Set<String> by savedStateHandle.persisted(KEY_STOWED, emptySet(), ::encodeStringSet, ::decodeStringSet)
        private set
    var fullscreen: Boolean by savedStateHandle.persisted(KEY_FULLSCREEN, false, { it }, { it as? Boolean ?: false })
        private set

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val jobStates = EditJobs.current.flatMapLatest { it?.state ?: flowOf(EditState.Idle) }

    init {
        val restoredOverlays = decodeOverlays(savedStateHandle.get<Any?>(KEY_OVERLAYS))
        runCatching { restoredOverlays.forEach(session::add) }.onFailure { session.clear() }

        val overlayIds = overlays.value.map { it.id }.toSet()
        if (stowedOverlayIds.any { it !in overlayIds }) {
            stowedOverlayIds = stowedOverlayIds.intersect(overlayIds)
        }
        if (selectedOverlayId != null && (selectedOverlayId !in overlayIds || selectedOverlayId in stowedOverlayIds)) {
            selectedOverlayId = null
        }
        flips = if (durationUs <= 0) {
            emptyList()
        } else {
            flips.filter { (it.horizontal || it.vertical) && fitsDuration(durationUs, it.range) }
        }
        val validSpeeds = if (durationUs <= 0) {
            emptyList()
        } else {
            speeds.filter { it.speed in SPEED_STEPS && fitsDuration(durationUs, it.range) }
        }
        speeds = if (speedsOverlap(validSpeeds)) emptyList() else validSpeeds

        viewModelScope.launch { jobStates.collect { exportState = it } }
        viewModelScope.launch { overlays.collect { savedStateHandle[KEY_OVERLAYS] = encodeOverlays(it) } }
    }

    fun begin(path: String, durationUs: Long, range: ClipRange? = null) {
        if (this.path != path) {
            session.clear()
            selectedOverlayId = null
            stowedOverlayIds = emptySet()
            this.path = path
            this.durationUs = durationUs
            selection = defaultSelection(durationUs)
            ratioPreset = RatioPreset.ORIGINAL
            frameMode = FrameMode.CROP
            flips = emptyList()
            speeds = emptyList()
            removeAudio = false
            turn = QuarterTurn.NONE
        }
        if (range != null) setSelection(range.startUs, range.endUs)
        editing = true
    }

    fun end() {
        editing = false
    }

    fun setSelection(startUs: Long, endUs: Long) {
        selection = clampSelection(durationUs, startUs, endUs)
    }

    fun chooseCutMode(mode: CutMode) {
        cutMode = mode
    }

    fun chooseRemoveAudio(remove: Boolean) {
        removeAudio = remove
    }

    fun turnRight() {
        turn = turn.next()
    }

    internal fun chooseRatio(preset: RatioPreset) {
        ratioPreset = preset
    }

    fun chooseFrameMode(mode: FrameMode) {
        frameMode = mode
    }

    fun addSpeed(speed: Float): Boolean {
        if (speed !in SPEED_STEPS) return false
        val candidate = SpeedRange(clampSelection(durationUs, selection.startUs, selection.endUs), speed)
        val updated = speeds + candidate
        if (speedsOverlap(updated)) return false
        speeds = updated
        return true
    }

    fun updateSpeed(index: Int, value: SpeedRange): Boolean {
        if (index !in speeds.indices || value.speed !in SPEED_STEPS) return false
        val clamped = value.copy(range = clampSelection(durationUs, value.range.startUs, value.range.endUs))
        val updated = speeds.toMutableList().also { it[index] = clamped }
        if (speedsOverlap(updated)) return false
        speeds = updated
        return true
    }

    fun removeSpeed(index: Int) {
        if (index !in speeds.indices) return
        speeds = speeds.toMutableList().also { it.removeAt(index) }
    }

    fun addFlip(horizontal: Boolean, vertical: Boolean): Boolean {
        if (!horizontal && !vertical) return false
        flips = flips + FlipRange(clampSelection(durationUs, selection.startUs, selection.endUs), horizontal, vertical)
        return true
    }

    fun updateFlip(index: Int, value: FlipRange): Boolean {
        if (index !in flips.indices || (!value.horizontal && !value.vertical)) return false
        val clamped = value.copy(range = clampSelection(durationUs, value.range.startUs, value.range.endUs))
        flips = flips.toMutableList().also { it[index] = clamped }
        return true
    }

    fun removeFlip(index: Int) {
        if (index !in flips.indices) return
        flips = flips.toMutableList().also { it.removeAt(index) }
    }

    fun select(id: String?) {
        if (id != null && id in stowedOverlayIds) return
        selectedOverlayId = id
    }

    fun addTextOverlay(text: String): TextOverlay =
        TextOverlay(id = UUID.randomUUID().toString(), range = selection, text = text).also {
            session.add(it)
            selectedOverlayId = it.id
        }

    fun addImageOverlay(asset: ImageAsset): ImageOverlay =
        ImageOverlay(id = UUID.randomUUID().toString(), range = selection, source = asset.source)
            .also {
                session.add(it)
                selectedOverlayId = it.id
            }

    fun update(overlay: OverlaySpec) {
        runCatching { session.update(overlay) }.exceptionOrNull()?.let { if (it !is InvalidEffectException) throw it }
    }

    fun remove(id: String) {
        session.remove(id)
        stowedOverlayIds = stowedOverlayIds - id
        if (selectedOverlayId == id) selectedOverlayId = null
    }

    fun stow(id: String) {
        if (overlays.value.none { it.id == id }) return
        stowedOverlayIds = stowedOverlayIds + id
        if (selectedOverlayId == id) selectedOverlayId = null
    }

    fun unstow(id: String) {
        if (id !in stowedOverlayIds) return
        stowedOverlayIds = stowedOverlayIds - id
        selectedOverlayId = id
    }

    fun toggleFullscreen() {
        fullscreen = !fullscreen
    }

    fun stopExport() {
        EditJobs.current.value?.cancel()
    }

    fun exportSpec(): EditSpec? {
        val input = path ?: return null
        return editorExportSpec(input, selection, cutMode, overlays.value, frameLayout, flips, speeds, removeAudio, turn)
    }
}

private const val KEY_EDITING = "editor.editing"
private const val KEY_PATH = "editor.path"
private const val KEY_DURATION = "editor.durationUs"
private const val KEY_SELECTION = "editor.selection"
private const val KEY_CUT_MODE = "editor.cutMode"
private const val KEY_SELECTED = "editor.selectedOverlayId"
private const val KEY_RATIO = "editor.ratioPreset"
private const val KEY_FRAME_MODE = "editor.frameMode"
private const val KEY_FLIPS = "editor.flips"
private const val KEY_SPEEDS = "editor.speeds"
private const val KEY_REMOVE_AUDIO = "editor.removeAudio"
private const val KEY_TURN = "editor.turn"
private const val KEY_STOWED = "editor.stowedOverlayIds"
private const val KEY_FULLSCREEN = "editor.fullscreen"
private const val KEY_OVERLAYS = "editor.overlays"
