package com.doggy.clip_manager.feature.pickdocument

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.doggy.clip_manager.core.extension.RailAction
import com.doggy.clip_manager.core.extension.RootContent
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

private const val BEFORE_TRASH = -1

internal class PickDocumentAction @Inject constructor() : RailAction {
    override val id = "pick-document"
    override val icon: ImageVector = Icons.Rounded.CloudQueue
    override val order = BEFORE_TRASH

    @Composable
    override fun label() = stringResource(R.string.feature_pick_document_label)

    @Composable
    override fun rememberOnClick(): () -> Unit = rememberDocumentPicker(hiltViewModel())
}

internal class PickedDocumentHost @Inject constructor() : RootContent {
    @Composable
    override fun Content() = PickedDocument(hiltViewModel())
}

@Module
@InstallIn(SingletonComponent::class)
internal interface PickDocumentModule {
    @Binds
    @IntoSet
    fun action(action: PickDocumentAction): RailAction

    @Binds
    @IntoSet
    fun host(host: PickedDocumentHost): RootContent
}
