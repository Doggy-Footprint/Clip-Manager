package com.doggy.clip_manager.core.operation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.LocalSelectionActions
import com.doggy.clip_manager.core.extension.SelectionAction
import com.doggy.clip_manager.core.handoff.rememberFileHandoff
import com.doggy.clip_manager.core.model.FileOperationSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BarPadding = 4.dp
private val CheckboxRowPadding = 12.dp
private val CheckboxLabelGap = 8.dp
private val DialogButtonSpacing = 8.dp
private val BarButtonSpacing = 8.dp
private val GuideTopGap = 12.dp
private val GuideLineGap = 4.dp

private class BarAction(val label: String, val icon: ImageVector, val enabled: Boolean, val onClick: () -> Unit)

private class Applicable(val selection: List<FileOperationSource>, val actions: List<SelectionAction>)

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
    onMove: (() -> Unit)?,
    onZip: () -> Unit,
    onDelete: (() -> Unit)?,
    onInfo: () -> Unit,
    modifier: Modifier = Modifier,
    share: List<FileOperationSource>? = null,
    deleteLabel: String = stringResource(R.string.core_operation_delete),
) {
    val handoff = rememberFileHandoff()
    val scope = rememberCoroutineScope()
    val shareableBySource = remember { HashMap<FileOperationSource, Boolean>() }
    val shareable = remember(share) {
        !share.isNullOrEmpty() && share.all { shareableBySource.getOrPut(it) { isShareableFile(it) } }
    }
    val fileActions = listOfNotNull(
        share?.let { sources -> BarAction("공유", ClipIcons.Share, shareable) { scope.launch { handoff.share(sources) } } },
        BarAction("복사", Icons.Rounded.ContentCopy, enabled, onCopy),
        onMove?.let { BarAction("이동", Icons.AutoMirrored.Rounded.DriveFileMove, enabled, it) },
        onDelete?.let { BarAction(deleteLabel, ClipIcons.Trash, enabled, it) },
        BarAction("ZIP", Icons.Rounded.FolderZip, enabled, onZip),
        BarAction("정보", Icons.Rounded.Info, enabled, onInfo),
    )
    val actions = fileActions + registeredActions(share.orEmpty())
    val shownCounts = listOf(actions.size) + (fileActions.size downTo 0)
    FirstFitting(
        shownCounts.distinct().map { shown ->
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
private fun registeredActions(selection: List<FileOperationSource>): List<BarAction> {
    val registered = LocalSelectionActions.current
    val applicable by produceState(Applicable(emptyList(), emptyList()), registered, selection) {
        val actions = if (selection.isEmpty()) emptyList() else withContext(Dispatchers.IO) { registered.filter { it.appliesTo(selection) } }
        value = Applicable(selection, actions)
    }
    return applicable.actions.map { action ->
        key(action.id) {
            val onClick = action.rememberOnClick()
            BarAction(action.label(), action.icon, enabled = true) { if (applicable.selection == selection) onClick(selection) }
        }
    }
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
                    leadingIcon = { Icon(action.icon, contentDescription = null) },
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
fun PasteBar(onPaste: () -> Unit, modifier: Modifier = Modifier, onCancel: (() -> Unit)? = null) {
    val label = "붙여넣기"
    val cancelLabel = "취소"
    val cancelText = @Composable { if (onCancel != null) TextButton(onClick = onCancel) { Text(cancelLabel) } }
    FirstFitting(
        listOf(
            @Composable {
                PasteRow {
                    cancelText()
                    Button(onClick = onPaste) { Text(label) }
                }
            },
            @Composable {
                PasteRow {
                    cancelText()
                    Button(onClick = onPaste, contentPadding = ButtonDefaults.TextButtonContentPadding) { Text(label) }
                }
            },
            @Composable {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (onCancel != null) IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, contentDescription = cancelLabel) }
                    FilledIconButton(onClick = onPaste) { Icon(Icons.Rounded.ContentPaste, contentDescription = label) }
                }
            },
        ),
        modifier.fillMaxWidth(),
    )
}

@Composable
private fun PasteRow(buttons: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(BarPadding),
        horizontalArrangement = Arrangement.spacedBy(BarButtonSpacing, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) { buttons() }
}

private val conflictChoices = listOf(
    "건너뛰기: 이 항목만 빼고 붙여넣습니다",
    "자동 이름 변경: 이름 뒤에 (2) 같은 번호를 붙여 붙여넣습니다",
    "덮어쓰기: 있던 항목을 바꿉니다. 폴더는 내용을 합칩니다",
    "취소: 붙여넣기를 멈춥니다. 이미 붙여넣은 항목은 남습니다",
)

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
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("‘$name’ 항목이 이 폴더에 이미 있습니다. 어떻게 할지 고르세요.")
                Column(Modifier.padding(top = GuideTopGap), verticalArrangement = Arrangement.spacedBy(GuideLineGap)) {
                    conflictChoices.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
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
