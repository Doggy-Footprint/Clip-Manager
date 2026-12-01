package com.doggy.clip_manager.feature.editor.engine

import com.doggy.clip_manager.core.data.repository.MediaIdentityRepository
import com.doggy.clip_manager.core.data.repository.MediaMetadataRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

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

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface EditServiceEntryPoint {
    fun metadataCopier(): EditMetadataCopier
}
