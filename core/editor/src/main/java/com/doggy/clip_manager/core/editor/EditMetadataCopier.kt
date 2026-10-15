package com.doggy.clip_manager.core.editor

import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

/** Carries favorite and bookmarks of an edit's source over to its output file once the edit completes. */
class EditMetadataCopier @Inject constructor(
    private val identities: MediaIdentityRepository,
    private val metadata: MediaMetadataRepository,
) {
    suspend fun onStateChanged(spec: EditSpec, state: EditState) {
        if (state !is EditState.Completed) return
        val sourceFp = identities.resolve(spec.inputPath) ?: return
        val outputFp = identities.resolve(state.outputPath) ?: return
        metadata.copyTo(sourceFp, outputFp) { positionMs ->
            mapSourceToOutputUs(spec, positionMs * 1000)?.let { it / 1000 }
        }
    }
}

/** EditService is not an @AndroidEntryPoint, so that tests can still instantiate it without Hilt. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface EditServiceEntryPoint {
    fun metadataCopier(): EditMetadataCopier
}
