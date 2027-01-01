package com.doggy.clip_manager.feature.editor.engine

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.util.Log
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@UnstableApi
class VideoEditor(
    private val context: Context,
    private val timeModel: ExpectedTimeModel,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start(spec: EditSpec): EditJob {
        EditPlanner.validateRanges(spec.keepRanges)
        EditPlanner.validateEffects(spec.effects)

        val probeResult = runCatching { MediaProbe.probe(spec.inputPath) }
        val keepRangesResult = probeResult.mapCatching { probe ->
            EditPlanner.validateEffects(spec.effects, probe.durationUs)
            EditPlanner.normalizeKeepRanges(probe.durationUs, spec.keepRanges)
        }
        if (probeResult.isSuccess) {
            keepRangesResult.getOrThrow()
        }

        val job = RunningEditJob(UUID.randomUUID().toString(), spec)
        EditJobs.setCurrent(job)
        job.begin(probeResult, keepRangesResult)
        return job
    }

    private inner class RunningEditJob(
        override val id: String,
        override val spec: EditSpec,
    ) : EditJob {
        private val _state = MutableStateFlow<EditState>(EditState.Idle)
        override val state: StateFlow<EditState> = _state.asStateFlow()
        private var coroutineJob: Job? = null

        override fun cancel() {
            coroutineJob?.cancel()
            _state.compareAndSet(EditState.Idle, EditState.Cancelled)
        }

        fun begin(probeResult: Result<ProbeResult>, keepRangesResult: Result<List<TimeRange>>) {
            coroutineJob = scope.launch {
                val startMs = clock()
                val tempDir = File(context.cacheDir, "editor_job_$id")
                try {
                    ensureActive()
                    val probe = probeResult.getOrElse { cause ->
                        if (cause is EditException) throw cause
                        throw InputNotReadableException("cannot read input: ${spec.inputPath}", cause)
                    }
                    val keepRanges = keepRangesResult.getOrThrow()
                    val losslessCut = planLosslessCut(probe, keepRanges)
                    val effectiveMode = if (losslessCut == null) CutMode.PRECISE else CutMode.FAST

                    val segments = EditPlanner.plan(probe.durationUs, keepRanges, spec.effects).segments
                    val outputDurationUs = losslessCut?.let { EditPlanner.outputDurationUs(it.keepRanges) }
                        ?: EditPlanner.outputDurationUs(segments)
                    val overlays = EditPlanner.normalizeOutputOverlays(outputDurationUs, spec.effects.overlays)
                    val expectedMs = timeModel.expectedMs(effectiveMode, outputDurationUs, probe.width, probe.height)
                    val slowDetector = SlowDetector(expectedMs, startMs)

                    _state.value = EditState.Running(0f, SlowState.NORMAL)

                    tempDir.mkdirs()
                    val input = File(spec.inputPath)
                    val extension = (losslessCut?.container ?: CopyContainer.MP4).extension

                    val onProgress: suspend (Float) -> Unit = { fraction ->
                        val slowState = slowDetector.onProgress(clock(), fraction)
                        _state.value = EditState.Running(fraction, slowState)
                    }

                    val output = PendingOutputs.use(context, input.parentFile) { pending ->
                        if (losslessCut != null) {
                            FastMuxEditor.edit(probe, losslessCut.container, losslessCut.keepRanges, spec.removeAudio, spec.turn, pending.path, onProgress)
                        } else {
                            PreciseTransformEditor.edit(
                                context,
                                spec,
                                segments,
                                probe.width,
                                probe.height,
                                overlays,
                                pending.path,
                                tempDir,
                                timeModel,
                                onProgress,
                            )
                        }
                        ensureActive()
                        saveAsNewFile(pending) { OutputNaming.outputFileFor(input, extension, startMs, zone) { it.exists() } }
                    }

                    val elapsedMs = clock() - startMs
                    timeModel.record(effectiveMode, outputDurationUs, probe.width, probe.height, elapsedMs)
                    Log.i(BENCH_TAG, "strategy=${spec.concatStrategy} mode=$effectiveMode elapsedMs=$elapsedMs")
                    MediaScannerConnection.scanFile(context, arrayOf(output.path), null, null)
                    _state.value = EditState.Completed(output.path, elapsedMs)
                } catch (e: CancellationException) {
                    _state.value = EditState.Cancelled
                } catch (e: EditException) {
                    _state.value = EditState.Failed(e)
                } catch (e: Exception) {
                    _state.value = EditState.Failed(EncodingFailedException(e))
                } finally {
                    tempDir.deleteRecursively()
                }
            }
        }

        private fun planLosslessCut(probe: ProbeResult, keepRanges: List<TimeRange>): LosslessCut? {
            if (EditPlanner.effectiveCutMode(spec.cutMode, spec.effects) == CutMode.PRECISE) return null
            val container = when (val copy = probe.source().streamCopy(spec.removeAudio, spec.turn)) {
                is StreamCopy.Possible -> copy.container
                is StreamCopy.Blocked -> throw UnsupportedStreamCopyException(copy.block)
                StreamCopy.LosesTurn -> return null
            }
            val scan = MediaProbe.scanVideo(probe.path, probe.video.index)
            if (scan.framesReordered && !container.writesReorderedFrames(Build.VERSION.SDK_INT)) {
                throw UnsupportedStreamCopyException(CopyBlock.ReorderedFrames)
            }
            val wholeFrames = EditPlanner.extendToWholeFrames(keepRanges, scan.frameTimesUs, probe.durationUs)
            return LosslessCut(container, EditPlanner.snapToKeyframes(wholeFrames, scan.keyframesUs))
        }
    }

    private data class LosslessCut(val container: CopyContainer, val keepRanges: List<TimeRange>)

    private companion object {
        const val BENCH_TAG = "EditorBench"
    }
}
