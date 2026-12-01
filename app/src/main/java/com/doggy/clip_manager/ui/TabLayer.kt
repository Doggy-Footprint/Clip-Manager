package com.doggy.clip_manager.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.doggy.clip_manager.R
import com.doggy.clip_manager.core.designsystem.icon.ClipIcons
import com.doggy.clip_manager.core.extension.RailAction
import com.doggy.clip_manager.core.extension.TabExtension

/** Tabs at the top, then rail actions and the settings item at the bottom. */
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
        tabs.forEach { tab ->
            RailItem(
                icon = tab.icon,
                label = tab.label(),
                compact = compact,
                selected = selected == TabKey.Tab(tab.id),
                onClick = { onSelect(TabKey.Tab(tab.id)) },
            )
        }
        Spacer(Modifier.weight(1f))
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
) {
    NavigationRailItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = label) },
        label = if (compact) null else { { Text(label, maxLines = 1) } },
        alwaysShowLabel = !compact,
    )
}
