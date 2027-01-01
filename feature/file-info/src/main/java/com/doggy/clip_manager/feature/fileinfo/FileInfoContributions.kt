package com.doggy.clip_manager.feature.fileinfo

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.FileInfoEditor
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.MediaKind
import com.doggy.clip_manager.core.model.ViewerKind
import com.doggy.clip_manager.core.operation.OperationViewModel
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

private const val FIRST_ACTION_ORDER = 10

internal class SheetFileInfoEditor @Inject constructor() : FileInfoEditor {
    @Composable
    override fun Content(path: String, kind: MediaKind, onDismiss: () -> Unit) = FileInfoSheet(hiltViewModel(), path, kind, onDismiss)
}

private fun List<FileOperationSource>.anyFolderOr(accepts: (MediaKind) -> Boolean): Boolean =
    any { it is FileOperationSource.Local && (it.file.isDirectory || ViewerKind.of(it.name).mediaKind?.let(accepts) == true) }

internal class TagSelectionAction @Inject constructor() : SelectionAction {
    override val id = "fileinfo.tags"
    override val icon = ClipIcons.Tag
    override val order = FIRST_ACTION_ORDER

    @Composable
    override fun label() = stringResource(R.string.feature_file_info_tags)

    override suspend fun appliesTo(sources: List<FileOperationSource>) = sources.anyFolderOr { true }

    @Composable
    override fun rememberOnClick(): (List<FileOperationSource>) -> Unit {
        val labeling: LabelingViewModel = hiltViewModel()
        return remember(labeling) { { labeling.start(LabelingPurpose.TAGS, it) } }
    }
}

internal class ActorSelectionAction @Inject constructor() : SelectionAction {
    override val id = "fileinfo.actors"
    override val icon = Icons.Rounded.Person
    override val order = FIRST_ACTION_ORDER + 1

    @Composable
    override fun label() = stringResource(R.string.feature_file_info_actors)

    override suspend fun appliesTo(sources: List<FileOperationSource>) = sources.anyFolderOr { it == MediaKind.VIDEO }

    @Composable
    override fun rememberOnClick(): (List<FileOperationSource>) -> Unit {
        val labeling: LabelingViewModel = hiltViewModel()
        return remember(labeling) { { labeling.start(LabelingPurpose.ACTORS, it) } }
    }
}

internal class FavoriteSelectionAction @Inject constructor() : SelectionAction {
    override val id = "fileinfo.favorite"
    override val icon = ClipIcons.Favorite
    override val order = FIRST_ACTION_ORDER + 2

    @Composable
    override fun label() = stringResource(R.string.feature_file_info_favorite)

    override suspend fun appliesTo(sources: List<FileOperationSource>) = sources.anyFolderOr { true }

    @Composable
    override fun rememberOnClick(): (List<FileOperationSource>) -> Unit {
        val favoriting: FavoritingViewModel = hiltViewModel()
        return remember(favoriting) { favoriting::toggle }
    }
}

internal class SelectionFlowsHost @Inject constructor() : RootContent {
    @Composable
    override fun Content() {
        val operations: OperationViewModel = hiltViewModel()
        LabelingFlow(hiltViewModel(), operations::filesChanged)
        FavoritingFlow(hiltViewModel(), operations::filesChanged)
    }
}

internal class LabelManagementSection @Inject constructor() : SettingsSection {
    override val id = "fileinfo.labels"
    override val order = FIRST_ACTION_ORDER

    @Composable
    override fun title() = stringResource(R.string.feature_file_info_manage_section)

    @Composable
    override fun Content() = LabelManagerEntry(hiltViewModel())
}

@Module
@InstallIn(SingletonComponent::class)
internal interface FileInfoModule {
    @Binds
    fun editor(editor: SheetFileInfoEditor): FileInfoEditor

    @Binds
    @IntoSet
    fun tagAction(action: TagSelectionAction): SelectionAction

    @Binds
    @IntoSet
    fun actorAction(action: ActorSelectionAction): SelectionAction

    @Binds
    @IntoSet
    fun favoriteAction(action: FavoriteSelectionAction): SelectionAction

    @Binds
    @IntoSet
    fun flows(host: SelectionFlowsHost): RootContent

    @Binds
    @IntoSet
    fun managementSection(section: LabelManagementSection): SettingsSection
}
