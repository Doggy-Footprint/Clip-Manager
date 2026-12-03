package com.doggy.clip_manager.feature.documentviewer.pdf

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.doggy.clip_manager.feature.documentviewer.R
import kotlin.math.max
import kotlin.math.min

internal data class PageSpan(val page: Int, val top: Float, val bottom: Float)

internal fun dominantPage(spans: List<PageSpan>, windowTop: Float, windowBottom: Float): Int? =
    spans.maxByOrNull { (min(it.bottom, windowBottom) - max(it.top, windowTop)).coerceAtLeast(0f) }?.page

internal fun parsePageNumber(input: String, pageCount: Int): Int? =
    input.trim().toIntOrNull()?.takeIf { it in 1..pageCount }?.minus(1)

@Composable
internal fun PageIndicator(page: Int, pageCount: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f),
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        modifier = modifier.padding(16.dp),
    ) {
        Text(
            text = stringResource(R.string.feature_document_viewer_page_indicator, page + 1, pageCount),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
internal fun JumpToPageDialog(pageCount: Int, onJump: (Int) -> Unit, onDismiss: () -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val target = parsePageNumber(input, pageCount)
    val submit = { target?.let(onJump) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_document_viewer_jump_title)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { value -> input = value.filter(Char::isDigit) },
                singleLine = true,
                isError = input.isNotEmpty() && target == null,
                label = { Text(stringResource(R.string.feature_document_viewer_jump_range, pageCount)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
            )
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = target != null) {
                Text(stringResource(R.string.feature_document_viewer_jump_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_document_viewer_jump_cancel)) }
        },
    )
}
