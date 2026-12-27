package com.doggy.clip_manager.feature.browser

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons

@Composable
internal fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    val close: @Composable () -> Unit = {
        IconButton(onClick = onClose) {
            Icon(ClipIcons.ArrowBack, contentDescription = stringResource(R.string.feature_browser_search_close))
        }
    }
    val field: @Composable (Modifier) -> Unit = { fieldModifier ->
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                onQueryChange(it.text)
            },
            placeholder = { Text(stringResource(if (compact) R.string.feature_browser_search else R.string.feature_browser_search_hint)) },
            singleLine = true,
            textStyle = if (compact) MaterialTheme.typography.labelSmall else LocalTextStyle.current,
            keyboardOptions = fileNameKeyboard.copy(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = fieldModifier.focusRequester(focus),
        )
    }
    if (compact) {
        Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            close()
            field(Modifier.fillMaxWidth().padding(horizontal = dimensionResource(R.dimen.feature_browser_list_padding)))
        }
    } else {
        Row(
            modifier.fillMaxWidth().padding(
                start = dimensionResource(R.dimen.feature_browser_search_start_padding),
                end = dimensionResource(R.dimen.feature_browser_search_end_padding),
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            close()
            field(Modifier.weight(1f))
        }
    }
}
