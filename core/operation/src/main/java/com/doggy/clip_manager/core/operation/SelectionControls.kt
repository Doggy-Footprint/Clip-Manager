package com.doggy.clip_manager.core.operation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.handoff.rememberFileHandoff
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.launch

private val BarPadding = 4.dp
private val CheckboxRowPadding = 12.dp
private val CheckboxLabelGap = 8.dp
private val DialogButtonSpacing = 8.dp

private class BarAction(val label: String, val enabled: Boolean, val onClick: () -> Unit)

@Composable
fun SelectionTopBar(
    selectionMode: Boolean,
    count: Int,
    onSelect: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectAll: (() -> Unit)? = null,
) {
    if (!selectionMode) {
        Row(modifier.fillMaxWidth().padding(BarPadding), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onSelect) { Text("선택") }
        }
        return
    }
    val exitLabel = "선택 해제 ($count)"
    val icons = @Composable {
        if (onSelectAll != null) IconButton(onClick = onSelectAll) { Icon(Icons.Rounded.SelectAll, contentDescription = "전체 선택") }
        IconButton(onClick = onExit) { Icon(Icons.Rounded.Close, contentDescription = exitLabel) }
    }
    FirstFitting(
        listOf(
            @Composable {
                Row(Modifier.fillMaxWidth().padding(BarPadding), horizontalArrangement = Arrangement.End) {
                    if (onSelectAll != null) TextButton(onClick = onSelectAll) { Text("전체 선택") }
                    TextButton(onClick = onExit) { Text(exitLabel) }
                }
            },
            @Composable {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Text("$count", style = MaterialTheme.typography.labelLarge)
                    icons()
                }
            },
            @Composable { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { icons() } },
        ),
        modifier.fillMaxWidth(),
    )
}

@Composable
fun SelectionBottomBar(
    enabled: Boolean,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onZip: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit,
    modifier: Modifier = Modifier,
    share: List<FileOperationSource>? = null,
) {
    val handoff = rememberFileHandoff()
    val scope = rememberCoroutineScope()
    val shareable = remember(share) { !share.isNullOrEmpty() && share.all(::isShareableFile) }
    val actions = listOfNotNull(
        share?.let { sources -> BarAction("공유", shareable) { scope.launch { handoff.share(sources) } } },
        BarAction("복사", enabled, onCopy),
        BarAction("이동", enabled, onMove),
        BarAction("삭제", enabled, onDelete),
        BarAction("ZIP", enabled, onZip),
        BarAction("정보", enabled, onInfo),
    )
    FirstFitting(
        (actions.size downTo 0).map { shown ->
            @Composable {
                Row(Modifier.fillMaxWidth().padding(BarPadding), horizontalArrangement = Arrangement.SpaceEvenly) {
                    actions.take(shown).forEach { TextButton(onClick = it.onClick, enabled = it.enabled) { Text(it.label) } }
                    if (shown < actions.size) MoreMenu(actions.drop(shown))
                }
            }
        },
        modifier.fillMaxWidth(),
    )
}

@Composable
private fun MoreMenu(actions: List<BarAction>) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = actions.any { it.enabled }) {
            Icon(ClipIcons.MoreVert, contentDescription = "더보기")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    onClick = {
                        expanded = false
                        action.onClick()
                    },
                    enabled = action.enabled,
                )
            }
        }
    }
}

private fun isShareableFile(source: FileOperationSource): Boolean = when (source) {
    is FileOperationSource.Local -> !source.file.isDirectory
    is FileOperationSource.Content -> true
    is FileOperationSource.Archived -> false
}

@Composable
fun PasteBar(onPaste: () -> Unit, modifier: Modifier = Modifier) {
    val label = "붙여넣기"
    FirstFitting(
        listOf(
            @Composable { PasteRow { Button(onClick = onPaste) { Text(label) } } },
            @Composable { PasteRow { Button(onClick = onPaste, contentPadding = ButtonDefaults.TextButtonContentPadding) { Text(label) } } },
            @Composable { PasteRow { FilledIconButton(onClick = onPaste) { Icon(Icons.Rounded.ContentPaste, contentDescription = label) } } },
        ),
        modifier.fillMaxWidth(),
    )
}

@Composable
private fun PasteRow(button: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(BarPadding), horizontalArrangement = Arrangement.Center) { button() }
}

@Composable
fun ConflictDialog(
    name: String,
    applyRemaining: Boolean,
    onApplyRemainingChange: (Boolean) -> Unit,
    onSkip: () -> Unit,
    onAutoRename: () -> Unit,
    onReplace: () -> Unit,
    onCancel: () -> Unit,
) {
    val cancel = @Composable { TextButton(onClick = onCancel) { Text("취소") } }
    val skip = @Composable { TextButton(onClick = onSkip) { Text("건너뛰기") } }
    val rename = @Composable { TextButton(onClick = onAutoRename) { Text("자동 이름 변경") } }
    val replace = @Composable { TextButton(onClick = onReplace) { Text("덮어쓰기") } }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("이름 충돌") },
        text = {
            Column {
                Text(name)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = applyRemaining, role = Role.Checkbox, onValueChange = onApplyRemainingChange)
                        .padding(vertical = CheckboxRowPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = applyRemaining, onCheckedChange = null)
                    Text("남은 충돌에 적용", Modifier.padding(start = CheckboxLabelGap))
                }
            }
        },
        confirmButton = {
            FirstFitting(
                listOf(
                    @Composable {
                        Row(horizontalArrangement = Arrangement.spacedBy(DialogButtonSpacing)) {
                            cancel()
                            skip()
                            rename()
                            replace()
                        }
                    },
                    @Composable {
                        Column(horizontalAlignment = Alignment.End) {
                            replace()
                            rename()
                            skip()
                            cancel()
                        }
                    },
                ),
            )
        },
    )
}
