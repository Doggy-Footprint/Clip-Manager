package com.doggy.clip_manager.feature.fileinfo

import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.model.MediaKind
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject

internal class SheetFileInfoEditor @Inject constructor() : FileInfoEditor {
    @Composable
    override fun Content(path: String, kind: MediaKind, onDismiss: () -> Unit) = FileInfoSheet(hiltViewModel(), path, kind, onDismiss)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface FileInfoModule {
    @Binds
    fun editor(editor: SheetFileInfoEditor): FileInfoEditor
}
