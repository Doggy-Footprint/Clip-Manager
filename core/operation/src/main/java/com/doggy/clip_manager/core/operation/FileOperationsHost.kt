package com.doggy.clip_manager.core.operation

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.extension.RootContent
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject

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
    TransferProgressHost(operations)
    ArchivePasswordHost(operations)
}

@Module
@InstallIn(SingletonComponent::class)
internal interface FileOperationsModule {
    @Binds
    @IntoSet
    fun host(host: FileOperationsHost): RootContent
}
