package com.doggy.clip_manager.core.operation

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.ConflictPolicy
import com.doggy.clip_manager.core.data.operation.TRASH_RETENTION_DAYS
import com.doggy.clip_manager.core.extension.LocalExtensionNavigator
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.model.FileOperationSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext

private val RoomForBottomBars = 72.dp
private val BarMargin = 12.dp

internal class FileOperationsHost @Inject constructor() : RootContent {
    @Composable
    override fun Content() {
        val activity = LocalActivity.current
        val inPictureInPicture = remember(activity, LocalConfiguration.current) { activity?.isInPictureInPictureMode == true }
        FileOperationsContent(hiltViewModel(), watching = inPictureInPicture || LocalExtensionNavigator.current.isFullscreen)
    }
}

@Composable
internal fun FileOperationsContent(operations: OperationViewModel, watching: Boolean = false) {
    val consentRequest by operations.consentRequest.collectAsStateWithLifecycle()
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        operations.onConsentResult(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(consentRequest) {
        consentRequest?.let { sender -> consentLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding(),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!watching) HiddenTransferHost(operations, Modifier.padding(horizontal = BarMargin))
        Box(Modifier.heightIn(min = RoomForBottomBars), contentAlignment = Alignment.BottomCenter) { ShellSnackbars(operations) }
    }
    TransferProgressHost(operations)
    ArchivePasswordHost(operations)
    ShellConflictHost(operations)
}

@Composable
private fun TransferProgressHost(operations: OperationViewModel) {
    val context = LocalContext.current
    val progress by operations.transfer.collectAsStateWithLifecycle()
    val kind by operations.transferKind.collectAsStateWithLifecycle()
    val pace by operations.transferPace.collectAsStateWithLifecycle()
    val hidden by operations.transferHidden.collectAsStateWithLifecycle()
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val lasting = rememberLongEnoughToShow(running = progress != null)
    val shown = progress.takeIf { lasting && !hidden } ?: return
    TransferDialog(
        shown,
        kind,
        onCancel = operations::cancelTransfer,
        onHide = {
            operations.hideTransfer()
            if (!context.mayNotify()) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        pace = pace,
    )
}

private fun Context.mayNotify(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

@Composable
private fun HiddenTransferHost(operations: OperationViewModel, modifier: Modifier) {
    val hidden by operations.transferHidden.collectAsStateWithLifecycle()
    val progress by operations.transfer.collectAsStateWithLifecycle()
    val kind by operations.transferKind.collectAsStateWithLifecycle()
    val shown = progress.takeIf { hidden } ?: return
    HiddenTransferBar(shown, kind, operations::showTransfer, operations::cancelTransfer, modifier)
}

@Composable
private fun ShellConflictHost(operations: OperationViewModel) {
    val conflict by operations.shellConflict.collectAsStateWithLifecycle()
    var applyRemaining by rememberSaveable { mutableStateOf(false) }
    val source = conflict ?: return
    ConflictDialog(
        name = source.name,
        applyRemaining = applyRemaining,
        onApplyRemainingChange = { applyRemaining = it },
        onSkip = { operations.resolveConflict(ConflictPolicy.SKIP, applyRemaining) },
        onAutoRename = { operations.resolveConflict(ConflictPolicy.AUTO_RENAME, applyRemaining) },
        onReplace = { operations.resolveConflict(ConflictPolicy.REPLACE, applyRemaining = false) },
        onCancel = operations::cancelConflict,
    )
}

@Composable
private fun ShellSnackbars(operations: OperationViewModel) {
    val resources = LocalContext.current.resources
    val snackbars = remember { SnackbarHostState() }
    LaunchedEffect(operations) {
        operations.shellUndoableTrash.filter { it.isNotEmpty() }.collectLatest { entries ->
            val result = snackbars.showSnackbar(
                resources.getString(R.string.core_operation_trashed, entries.size, TRASH_RETENTION_DAYS),
                actionLabel = resources.getString(R.string.core_operation_undo),
                duration = SnackbarDuration.Long,
            )
            operations.takeShellUndo()
            if (result == SnackbarResult.ActionPerformed) operations.undoTrash(entries, inShell = true)
        }
    }
    LaunchedEffect(operations) {
        operations.extracted.collectLatest { extracted ->
            val archive = extracted?.archive ?: return@collectLatest
            if (withContext(Dispatchers.IO) { archive.isFile }) {
                val result = snackbars.showSnackbar(
                    resources.getString(R.string.core_operation_extracted),
                    actionLabel = resources.getString(R.string.core_operation_delete_archive),
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) operations.deleteOfferingShellUndo(listOf(FileOperationSource.Local(archive)))
            }
            operations.takeExtracted()
        }
    }
    LaunchedEffect(operations) {
        operations.shellMessage.filterNotNull().collectLatest { text ->
            snackbars.showSnackbar(text)
            operations.messages.consume(inShell = true)
        }
    }
    SnackbarHost(snackbars)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface FileOperationsModule {
    @Binds
    @IntoSet
    fun host(host: FileOperationsHost): RootContent
}
