package com.doggy.clip_manager.feature.browser

import androidx.annotation.StringRes
import com.doggy.clip_manager.core.data.operation.FileOperationRepository
import com.doggy.clip_manager.core.data.operation.InvalidNameReason
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.operation.zipBaseOf
import com.doggy.clip_manager.core.operation.nameChangeMessage
import java.io.File
import java.text.Normalizer

internal enum class RenameMode(@StringRes val label: Int, @StringRes val field: Int) {
    NUMBER(R.string.feature_browser_batch_number, R.string.feature_browser_batch_number_field),
    PREFIX(R.string.feature_browser_batch_prefix, R.string.feature_browser_batch_add_field),
    SUFFIX(R.string.feature_browser_batch_suffix, R.string.feature_browser_batch_add_field),
    CUT_START(R.string.feature_browser_batch_cut_start, R.string.feature_browser_batch_cut_field),
    CUT_END(R.string.feature_browser_batch_cut_end, R.string.feature_browser_batch_cut_field),
}

internal data class RenameForm(
    val mode: RenameMode = RenameMode.NUMBER,
    val texts: Map<RenameMode, String> = mapOf(RenameMode.NUMBER to "file"),
    val firstNumber: String = "1",
) {
    val text: String get() = texts[mode].orEmpty()

    fun withText(text: String): RenameForm = copy(texts = texts + (mode to text))
}

internal data class NewName(val file: File, val name: String) {
    val changes: Boolean get() = name != file.name
}

internal data class RenameRow(val change: NewName, @StringRes val problem: Int?)

internal data class RenamePreview(val form: RenameForm, val rows: List<RenameRow>) {
    val names: List<NewName> get() = rows.map { it.change }
    val changing: Int = rows.count { it.change.changes }
    val refused: Int = rows.count { it.problem != null }
    val applicable: Boolean get() = refused == 0 && changing > 0
}

private const val NUMBER_DIGITS = 3

internal fun RenameForm.namesOf(files: List<File>): List<NewName> {
    val first = firstNumber.toIntOrNull() ?: 1
    val digits = maxOf(NUMBER_DIGITS, "${first + files.lastIndex}".length)
    return files.mapIndexed { index, file ->
        val stem = zipBaseOf(file.name, isDirectory = file.isDirectory)
        val next = when (mode) {
            RenameMode.NUMBER -> listOf(text, "${first + index}".padStart(digits, '0')).filter { it.isNotBlank() }.joinToString("_")
            RenameMode.PREFIX -> text + stem
            RenameMode.SUFFIX -> stem + text
            RenameMode.CUT_START -> stem.removePrefix(text)
            RenameMode.CUT_END -> stem.removeSuffix(text)
        }
        NewName(
            file,
            when {
                next == stem -> file.name
                next.isBlank() -> ""
                else -> (next + file.name.removePrefix(stem)).trim()
            },
        )
    }
}

internal fun samePlaceKey(file: File): String = Normalizer.normalize(file.path, Normalizer.Form.NFC).lowercase()

private val NewName.targetKey: String get() = samePlaceKey(File(file.parentFile, name))

internal suspend fun FileOperationRepository.preview(form: RenameForm, files: List<File>): RenamePreview {
    val names = form.namesOf(files)
    val claims = names.groupingBy { it.targetKey }.eachCount()
    val selected = files.mapTo(HashSet(), ::samePlaceKey)
    return RenamePreview(
        form,
        names.map { change ->
            val key = change.targetKey
            val refusal = if (change.changes) refusalOf(change, isSelected = key in selected) else null
            RenameRow(change, refusal ?: R.string.feature_browser_batch_repeated.takeIf { claims.getValue(key) > 1 })
        },
    )
}

@StringRes
private suspend fun FileOperationRepository.refusalOf(change: NewName, isSelected: Boolean): Int? {
    val parent = change.file.absoluteFile.parentFile ?: return R.string.feature_browser_rename_failed
    return when (val claim = claimName(parent, change.name)) {
        NameChange.AlreadyExists -> nameChangeMessage(claim, R.string.feature_browser_rename_failed).takeUnless { isSelected }
        NameChange.InvalidName(InvalidNameReason.EMPTY) -> R.string.feature_browser_batch_empty
        else -> nameChangeMessage(claim, R.string.feature_browser_rename_failed)
    }
}
