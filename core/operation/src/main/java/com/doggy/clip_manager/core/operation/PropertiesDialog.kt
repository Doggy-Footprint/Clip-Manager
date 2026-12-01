package com.doggy.clip_manager.core.operation

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doggy.clip_manager.core.data.operation.SourceFacts
import com.doggy.clip_manager.core.data.operation.knownBytes
import com.doggy.clip_manager.core.model.FileOperationSource
import com.doggy.clip_manager.core.model.ViewerKind
import java.text.NumberFormat

sealed interface PropertiesState {
    val sources: List<FileOperationSource>

    data class Measuring(override val sources: List<FileOperationSource>) : PropertiesState

    data class Measured(override val sources: List<FileOperationSource>, val facts: List<SourceFacts>) : PropertiesState
}

@Composable
fun PropertiesHost(operations: OperationViewModel) {
    val state by operations.properties.collectAsStateWithLifecycle()
    state?.let { PropertiesDialog(it, onDismiss = operations::dismissProperties) }
}

@Composable
fun PropertiesDialog(state: PropertiesState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("정보") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val single = state.sources.singleOrNull()
                if (single != null) {
                    SingleProperties(single, (state as? PropertiesState.Measured)?.facts?.singleOrNull())
                } else {
                    SelectionProperties(state)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("확인") } },
    )
}

@Composable
private fun SingleProperties(source: FileOperationSource, facts: SourceFacts?) {
    val context = LocalContext.current
    Property("이름", source.name)
    Property("경로", pathOf(source))
    when (facts) {
        null -> Measuring()
        is SourceFacts.FileFacts -> {
            Property("유형", typeOf(source.name))
            Property("크기", facts.bytes?.let { sizeText(context, it) } ?: "알 수 없음")
            facts.modifiedMillis?.let { Property("수정한 날짜", formatTimestamp(context, it)) }
        }
        is SourceFacts.FolderFacts -> {
            Property("유형", "폴더")
            Property("크기", sizeText(context, facts.bytes))
            Property("내용", contentsText(facts.files, facts.folders))
            facts.modifiedMillis?.let { Property("수정한 날짜", formatTimestamp(context, it)) }
        }
    }
}

@Composable
private fun SelectionProperties(state: PropertiesState) {
    val context = LocalContext.current
    Property("선택한 항목", "${state.sources.size}개")
    when (state) {
        is PropertiesState.Measuring -> Measuring()
        is PropertiesState.Measured -> {
            val folders = state.facts.filterIsInstance<SourceFacts.FolderFacts>()
            val files = state.facts.size - folders.size + folders.sumOf { it.files }
            Property("전체 크기", sizeText(context, state.facts.sumOf { it.knownBytes }))
            Property("내용", contentsText(files, folders.size + folders.sumOf { it.folders }))
        }
    }
}

@Composable
private fun Measuring() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("propertiesMeasuring"),
    ) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text("크기 계산 중…", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Property(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun pathOf(source: FileOperationSource): String = when (source) {
    is FileOperationSource.Local -> source.file.absolutePath
    is FileOperationSource.Content -> source.uri
    is FileOperationSource.Archived -> "${source.archive.absolutePath}/${source.path}"
}

private fun typeOf(name: String): String {
    val kind = when (ViewerKind.of(name)) {
        ViewerKind.VIDEO -> "동영상"
        ViewerKind.AUDIO -> "오디오"
        ViewerKind.IMAGE -> "이미지"
        ViewerKind.PDF -> "PDF 문서"
        ViewerKind.TEXT -> "텍스트"
        ViewerKind.CBZ -> "만화책"
        ViewerKind.UNSUPPORTED -> "파일"
    }
    val extension = name.lastIndexOf('.').takeIf { it > 0 }?.let { name.substring(it + 1).uppercase() }.orEmpty()
    return if (extension.isEmpty()) kind else "$kind ($extension)"
}

private fun contentsText(files: Int, folders: Int): String = "파일 ${files}개, 폴더 ${folders}개"

private fun sizeText(context: Context, bytes: Long): String =
    "${Formatter.formatFileSize(context, bytes)} (${NumberFormat.getIntegerInstance().format(bytes)} 바이트)"
