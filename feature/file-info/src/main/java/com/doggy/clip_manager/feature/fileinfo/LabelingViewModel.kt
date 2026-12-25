package com.doggy.clip_manager.feature.fileinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.repository.FileRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val SUBSCRIPTION_TIMEOUT_MS = 5_000L

internal enum class LabelingPurpose { TAGS, ACTORS }

internal sealed interface Labeling {
    data class Choosing(
        val purpose: LabelingPurpose,
        val asksKind: Boolean,
        val kind: MediaKind?,
        val counts: Map<MediaKind, Int>,
        val counting: Boolean,
        val withoutPath: Int,
        val chosen: List<Label> = emptyList(),
    ) : Labeling {
        val category: LabelCategory? = when (purpose) {
            LabelingPurpose.TAGS -> kind?.let(LabelCategory::tagsOf)
            LabelingPurpose.ACTORS -> LabelCategory.ACTORS
        }

        val count: Int = kind?.let { counts[it] } ?: 0
    }

    data class Reading(val progress: ReadProgress) : Labeling
}

internal data class LabelingResult(val purpose: LabelingPurpose, val kind: MediaKind, val labeled: Int, val unreadable: Int, val withoutPath: Int)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class LabelingViewModel @Inject constructor(
    private val files: FileRepository,
    private val identities: MediaIdentityRepository,
    private val labels: LabelStore,
) : ViewModel() {
    private val _state = MutableStateFlow<Labeling?>(null)
    val state: StateFlow<Labeling?> = _state.asStateFlow()

    private val _result = MutableStateFlow<LabelingResult?>(null)
    val result: StateFlow<LabelingResult?> = _result.asStateFlow()

    val known: StateFlow<List<StoredLabel>> = _state
        .map { (it as? Labeling.Choosing)?.category }
        .distinctUntilChanged()
        .flatMapLatest { category -> if (category == null) flowOf(emptyList()) else labels.observe(category) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), emptyList())

    private val paths = mutableMapOf<MediaKind, LinkedHashSet<String>>()
    private var job: Job? = null

    fun start(purpose: LabelingPurpose, sources: List<FileOperationSource>) {
        job?.cancel()
        paths.clear()
        job = viewModelScope.launch {
            val targets = withContext(Dispatchers.IO) { targetsOf(sources) }
            include(targets.files)
            val asksKind = purpose == LabelingPurpose.TAGS && (targets.folders.isNotEmpty() || targets.files.size > 1)
            _state.value = Labeling.Choosing(
                purpose = purpose,
                asksKind = asksKind,
                kind = when {
                    purpose == LabelingPurpose.ACTORS -> MediaKind.VIDEO
                    asksKind -> null
                    else -> targets.files.keys.firstOrNull()
                },
                counts = counts(),
                counting = targets.folders.isNotEmpty(),
                withoutPath = targets.withoutPath,
            )
            files.mediaUnder(targets.folders).collect { found ->
                include(found)
                choose { copy(counts = counts()) }
            }
            choose { copy(counting = false) }
        }
    }

    private fun include(found: PathsByKind) = found.forEach { (kind, more) -> paths.getOrPut(kind) { LinkedHashSet() } += more }

    private fun counts(): Map<MediaKind, Int> = paths.mapValues { it.value.size }

    fun chooseKind(kind: MediaKind) = choose { if (kind == this.kind) this else copy(kind = kind, chosen = emptyList()) }

    fun add(label: Label) = choose { if (chosen.any { it.key == label.key }) this else copy(chosen = chosen + label) }

    fun remove(label: Label) = choose { copy(chosen = chosen - label) }

    private fun choose(change: Labeling.Choosing.() -> Labeling.Choosing) {
        _state.value = (_state.value as? Labeling.Choosing)?.change() ?: return
    }

    fun apply() {
        val choice = _state.value as? Labeling.Choosing ?: return
        val kind = choice.kind ?: return
        val category = choice.category ?: return
        val targets = paths[kind].orEmpty().toList()
        if (choice.counting || targets.isEmpty() || choice.chosen.isEmpty()) return
        job = viewModelScope.launch {
            val fingerprints = identities.fingerprintsOf(targets) { _state.value = Labeling.Reading(it) }
            withContext(NonCancellable) {
                labels.attach(category, fingerprints.values.toSet(), choice.chosen)
                _result.value = LabelingResult(choice.purpose, kind, fingerprints.size, targets.size - fingerprints.size, choice.withoutPath)
            }
            _state.value = null
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = null
    }

    fun consumeResult() {
        _result.value = null
    }
}
