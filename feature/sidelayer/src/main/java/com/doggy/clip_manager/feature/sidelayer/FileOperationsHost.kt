package com.doggy.clip_manager.feature.sidelayer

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

/**
 * The system consent prompt that deleting or moving another app's media can need. It stays composed
 * in every layout, because a paste or delete can ask for consent after the user has left the screen
 * that started it.
 */
internal class FileOperationsHost @Inject constructor() : RootContent {
    @Composable
    override fun Content() {
        val operations: OperationViewModel = hiltViewModel()
        val consentRequest by operations.consentRequest.collectAsStateWithLifecycle()
        val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            operations.onConsentResult(result.resultCode == Activity.RESULT_OK)
        }
        LaunchedEffect(consentRequest) {
            consentRequest?.let { sender -> consentLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
        }
    }
}

/** Binds the consent prompt once, next to [OperationViewModel], so it does not depend on which screens are installed. */
@Module
@InstallIn(SingletonComponent::class)
internal interface FileOperationsModule {
    @Binds
    @IntoSet
    fun host(host: FileOperationsHost): RootContent
}
