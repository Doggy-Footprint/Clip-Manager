package com.doggy.clip_manager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.R
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.RailAction
import com.doggy.clip_manager.core.extension.TabExtension

@Composable
fun TabLayer(
    selected: TabKey,
    onSelect: (TabKey) -> Unit,
    tabs: List<TabExtension>,
    actions: List<RailAction>,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    NavigationRail(modifier = modifier.fillMaxHeight().width(dimensionResource(if (compact) R.dimen.tab_layer_compact_width else R.dimen.tab_layer_width))) {
        val scroll = rememberScrollState()
        Column(
            modifier = Modifier.weight(1f).verticalScroll(scroll),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.tab_layer_item_spacing)),
        ) {
            tabs.forEach { tab ->
                val isSelected = selected == TabKey.Tab(tab.id)
                val position = remember { BringIntoViewRequester() }
                LaunchedEffect(isSelected, scroll.viewportSize) { if (isSelected) position.bringIntoView() }
                RailItem(
                    icon = tab.icon,
                    label = tab.label(),
                    compact = compact,
                    selected = isSelected,
                    onClick = { onSelect(TabKey.Tab(tab.id)) },
                    modifier = Modifier.bringIntoViewRequester(position),
                )
            }
        }
        HorizontalDivider(Modifier.padding(vertical = dimensionResource(R.dimen.tab_layer_divider_padding)))
        actions.forEach { action ->
            RailItem(
                icon = action.icon,
                label = action.label(),
                compact = compact,
                selected = false,
                onClick = action.rememberOnClick(),
            )
        }
        RailItem(
            icon = ClipIcons.Settings,
            label = stringResource(R.string.tab_settings),
            compact = compact,
            selected = selected == TabKey.Settings,
            onClick = { onSelect(TabKey.Settings) },
        )
    }
}

@Composable
private fun RailItem(
    icon: ImageVector,
    label: String,
    compact: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationRailItem(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        icon = { Icon(icon, contentDescription = label) },
        label = if (compact) null else { { Text(label, maxLines = 1) } },
        alwaysShowLabel = !compact,
    )
}
