package com.doggy.clip_manager.core.operation

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.TRASH_RETENTION_DAYS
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

internal class FileOperationsHost @Inject constructor() : RootContent {
    @Composable
    override fun Content() = FileOperationsContent(hiltViewModel())
}

@Composable
internal fun FileOperationsContent(operations: OperationViewModel) {
    val consentRequest by operations.consentRequest.collectAsStateWithLifecycle()
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        operations.onConsentResult(result.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(consentRequest) {
        consentRequest?.let { sender -> consentLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
    }
    ShellSnackbars(operations)
    TransferProgressHost(operations)
    ArchivePasswordHost(operations)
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
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.BottomCenter) { SnackbarHost(snackbars) }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface FileOperationsModule {
    @Binds
    @IntoSet
    fun host(host: FileOperationsHost): RootContent
}
