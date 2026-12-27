package com.doggy.clip_manager.feature.videoplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doggy.clip_manager.core.data.NaturalOrder
import com.doggy.clip_manager.core.data.media.MediaRepository
import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MergeGroupRepository
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.MediaQuery
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

private val WHITESPACE = Regex("\\s+")

internal sealed interface MergeResult {
    data class Done(val leftOut: Int) : MergeResult
    data object Failed : MergeResult
}

@HiltViewModel
class MergeViewModel @Inject internal constructor(
    private val media: MediaRepository,
    private val identities: MediaIdentityRepository,
    private val groups: MergeGroupRepository,
) : ViewModel() {
    internal var head: File by mutableStateOf(File(""))
        private set
    internal var picks: List<File> by mutableStateOf(emptyList())
        private set
    internal var query: String by mutableStateOf("")
    private var videos: List<File> by mutableStateOf(emptyList())
    private var groupId: Long? by mutableStateOf(null)

    internal val found: List<File>
        get() {
            val words = query.split(WHITESPACE).filter { it.isNotEmpty() }
            return videos.filter { video -> video != head && video !in picks && words.all { video.name.contains(it, ignoreCase = true) } }
        }

    internal val dissolves: Boolean get() = picks.isEmpty() && groupId != null

    internal fun begin(files: List<File>, groupId: Long?) {
        head = files.first()
        picks = files.drop(1)
        query = ""
        this.groupId = groupId
        val folder = head.parentFile
        viewModelScope.launch {
            videos = media.query(MediaQuery(setOf(MediaKind.VIDEO))).mapNotNull { it.filePath?.let(::File) }.distinct()
                .sortedWith(compareByDescending<File> { it.parentFile == folder }.thenBy(NaturalOrder) { it.name }.thenBy { it.path })
        }
    }

    internal fun pick(video: File) {
        picks = picks + video
    }

    internal fun remove(video: File) {
        picks = picks - video
    }

    internal suspend fun confirm(): MergeResult {
        val group = groupId
        if (picks.isEmpty()) {
            if (group != null) groups.dissolve(group)
            return MergeResult.Done(leftOut = 0)
        }
        val first = identities.resolve(head.path) ?: return MergeResult.Failed
        val following = picks.mapNotNull { identities.resolve(it.path) }
        val fingerprints = (listOf(first) + following).distinct()
        if (fingerprints.size < 2) return MergeResult.Failed
        groups.setGroup(MediaKind.VIDEO, fingerprints, replacing = group) ?: return MergeResult.Failed
        return MergeResult.Done(leftOut = picks.size - following.size)
    }
}
