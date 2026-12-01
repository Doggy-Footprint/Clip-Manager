package com.doggy.clip_manager.feature.browser

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.core.data.ListingOptions
import com.doggy.clip_manager.core.data.SortKey

@StringRes
private fun sortLabel(key: SortKey): Int = when (key) {
    SortKey.NAME -> R.string.feature_browser_sort_name
    SortKey.DATE -> R.string.feature_browser_sort_date
    SortKey.SIZE -> R.string.feature_browser_sort_size
    SortKey.TYPE -> R.string.feature_browser_sort_type
}

private val directions = listOf(
    false to R.string.feature_browser_sort_ascending,
    true to R.string.feature_browser_sort_descending,
)

@Composable
internal fun BrowserActions(
    options: ListingOptions,
    onOptionsChange: (ListingOptions) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SortMenu(options, onOptionsChange)
    }
}

@Composable
private fun SortMenu(options: ListingOptions, onOptionsChange: (ListingOptions) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val choose = { next: ListingOptions ->
        expanded = false
        onOptionsChange(next)
    }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(stringResource(sortLabel(options.sort)) + if (options.descending) " ↓" else " ↑")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SortKey.entries.forEach { key ->
                DropdownMenuItem(
                    text = { Text(stringResource(sortLabel(key))) },
                    leadingIcon = { RadioButton(selected = options.sort == key, onClick = null) },
                    onClick = { choose(options.copy(sort = key)) },
                )
            }
            HorizontalDivider()
            directions.forEach { (descending, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    leadingIcon = { RadioButton(selected = options.descending == descending, onClick = null) },
                    onClick = { choose(options.copy(descending = descending)) },
                )
            }
        }
    }
}
