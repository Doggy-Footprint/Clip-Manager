package com.doggy.clip_manager.feature.sidelayer

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.RailAction
import com.doggy.clip_manager.core.extension.RootContent
import javax.inject.Inject

internal class TrashRailAction @Inject constructor() : RailAction {
    override val id = "sidelayer.trash"
    override val icon: ImageVector = ClipIcons.Trash
    override val order = 0

    @Composable
    override fun label() = stringResource(R.string.feature_sidelayer_trash)

    @Composable
    override fun rememberOnClick(): () -> Unit {
        val operations: OperationViewModel = hiltViewModel()
        return remember(operations) { operations::openTrash }
    }
}

/**
 * The trash dialog, and the system consent prompt that deleting or moving another app's media can
 * need. Both stay composed in every layout, because a paste or delete can ask for consent after the
 * user has left the screen that started it.
 */
internal class FileOperationsHost @Inject constructor() : RootContent {
    @Composable
    override fun Content() {
        val operations: OperationViewModel = hiltViewModel()
        val showTrash by operations.showTrash.collectAsStateWithLifecycle()
        val trashEntries by operations.trashEntries.collectAsStateWithLifecycle()
        val consentRequest by operations.consentRequest.collectAsStateWithLifecycle()
        val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            operations.onConsentResult(result.resultCode == Activity.RESULT_OK)
        }
        LaunchedEffect(consentRequest) {
            consentRequest?.let { sender -> consentLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
        }
        if (showTrash) {
            TrashDialog(
                entries = trashEntries,
                onRestore = operations::restore,
                onEmpty = operations::emptyTrash,
                onDismiss = operations::closeTrash,
            )
        }
    }
}
