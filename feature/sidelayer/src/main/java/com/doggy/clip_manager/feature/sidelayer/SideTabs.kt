package com.doggy.clip_manager.feature.sidelayer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.BuiltInTab
import com.doggy.clip_manager.core.extension.LocalCompactSideLayer
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.extension.TabExtension
import com.doggy.clip_manager.core.model.MediaEntry
import com.doggy.clip_manager.core.model.MediaKind
import javax.inject.Inject

internal class FilesTab @Inject constructor() : TabExtension {
    override val id = BuiltInTab.FILES.tabId
    override val icon: ImageVector = ClipIcons.Folder
    override val order = BuiltInTab.FILES.order

    @Composable
    override fun label() = stringResource(R.string.feature_sidelayer_tab_files)

    @Composable
    override fun Content(modifier: Modifier) {
        val navigator = LocalExtensionNavigator.current
        BrowserScreenRoute(
            onOpenVideo = { navigator.open(OpenRequest.Video(it)) },
            onOpenViewer = { navigator.open(OpenRequest.File(it)) },
            selectedPath = navigator.openState.video,
            compact = LocalCompactSideLayer.current,
            modifier = modifier,
        )
    }
}

internal class MediaGridTab(
    private val tab: BuiltInTab,
    private val kind: MediaKind,
    override val icon: ImageVector,
    @param:StringRes private val label: Int,
) : TabExtension {
    override val id = tab.tabId
    override val order = tab.order

    @Composable
    override fun label() = stringResource(label)

    @Composable
    override fun Content(modifier: Modifier) {
        val navigator = LocalExtensionNavigator.current
        val viewModel: MediaGridViewModel = hiltViewModel()
        val selectedUri by viewModel.selectedUri.collectAsStateWithLifecycle()
        val treatAsPathless by viewModel.treatAsPathless.collectAsStateWithLifecycle()
        MediaGridRoute(
            kind = kind,
            onEntrySelected = { entry ->
                viewModel.select(entry.uri)
                navigator.open(entry.openRequest())
            },
            selectedUri = selectedUri,
            treatAsPathless = treatAsPathless,
            modifier = modifier,
            viewModel = viewModel,
        )
    }
}

/**
 * The native player opens videos by path and plays no audio-only streams, so audio and videos
 * without a path open in the file viewer instead.
 */
internal fun MediaEntry.openRequest(): OpenRequest = when (kind) {
    MediaKind.IMAGE -> OpenRequest.Image(uri)
    MediaKind.AUDIO -> OpenRequest.File(toSource())
    MediaKind.VIDEO -> filePath?.let(OpenRequest::Video) ?: OpenRequest.File(toSource())
}

/** The switch for [MediaGridViewModel.treatAsPathless], bound only in debug builds. */
internal class PathlessMediaDebugSection @Inject constructor() : SettingsSection {
    override val id = "sidelayer.pathless-media-debug"
    override val order = Int.MIN_VALUE

    @Composable
    override fun title() = ""

    @Composable
    override fun Content() {
        val viewModel: MediaGridViewModel = hiltViewModel()
        val enabled by viewModel.treatAsPathless.collectAsStateWithLifecycle()
        Row {
            Text(stringResource(R.string.feature_sidelayer_pathless_media_debug_toggle))
            Switch(checked = enabled, onCheckedChange = viewModel::setTreatAsPathless)
        }
    }
}
