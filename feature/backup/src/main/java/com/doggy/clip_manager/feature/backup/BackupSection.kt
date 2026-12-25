package com.doggy.clip_manager.feature.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.extension.RootContent
import com.doggy.clip_manager.core.extension.SettingsSection
import com.doggy.clip_manager.core.operation.OperationViewModel
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

private const val AFTER_OTHER_SECTIONS = 100
private const val BACKUP_MIME_TYPE = "application/json"
private const val FILE_NAME_PATTERN = "'clip-manager-backup-'yyyyMMdd'.json'"
private val ANY_TYPE = arrayOf("*/*")

internal class BackupSection @Inject constructor() : SettingsSection {
    override val id = "backup"
    override val order = AFTER_OTHER_SECTIONS

    @Composable
    override fun title() = stringResource(R.string.feature_backup_section)

    @Composable
    override fun Content() = BackupControls(hiltViewModel())
}

internal class BackupDialogHost @Inject constructor() : RootContent {
    @Composable
    override fun Content() {
        val operations: OperationViewModel = hiltViewModel()
        BackupDialogs(hiltViewModel(), onMerged = { operations.filesChanged() })
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface BackupModule {
    @Binds
    @IntoSet
    fun section(section: BackupSection): SettingsSection

    @Binds
    @IntoSet
    fun dialogs(host: BackupDialogHost): RootContent
}

@Composable
internal fun BackupControls(viewModel: BackupViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val working = state as? BackupState.Working
    val chooseTarget = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)) { document ->
        if (document != null) viewModel.export(document)
    }
    val chooseBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { document ->
        if (document != null) viewModel.check(document)
    }
    val spacing = Arrangement.spacedBy(dimensionResource(R.dimen.feature_backup_spacing))
    Text(stringResource(R.string.feature_backup_summary), style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = spacing) {
        FilledTonalButton(onClick = { chooseTarget.launch(fileNameOfToday()) }, enabled = working == null) {
            Text(stringResource(R.string.feature_backup_export))
        }
        FilledTonalButton(onClick = { chooseBackup.launch(ANY_TYPE) }, enabled = working == null) {
            Text(stringResource(R.string.feature_backup_import))
        }
    }
    if (working != null) {
        Row(horizontalArrangement = spacing, verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(dimensionResource(R.dimen.feature_backup_progress_size)))
            Text(stringResource(working.label), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun fileNameOfToday(): String = SimpleDateFormat(FILE_NAME_PATTERN, Locale.US).format(Date())
