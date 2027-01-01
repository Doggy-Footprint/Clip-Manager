package com.doggy.clip_manager.feature.media_grid

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

private const val MONTH_FLAGS = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_SHOW_YEAR

internal data class CardSection(val month: YearMonth?, val firstCard: Int)

internal fun List<MediaCard>.monthSections(zone: ZoneId = ZoneId.systemDefault()): List<CardSection> = buildList {
    this@monthSections.forEachIndexed { index, card ->
        val month = card.month(zone)
        if (isEmpty() || last().month != month) add(CardSection(month, index))
    }
}

private fun MediaCard.month(zone: ZoneId): YearMonth? =
    if (modifiedSeconds > 0) YearMonth.from(Instant.ofEpochSecond(modifiedSeconds).atZone(zone)) else null

internal fun List<CardSection>.itemOf(card: Int): Int = card + count { it.firstCard <= card }

internal fun LazyGridScope.sectioned(cards: List<MediaCard>, sections: List<CardSection>, cells: LazyGridScope.(List<MediaCard>) -> Unit) {
    if (sections.isEmpty()) cells(cards)
    sections.forEachIndexed { index, section ->
        item(key = "month-${section.month}", span = { GridItemSpan(maxLineSpan) }, contentType = CardSection::class) { MonthHeader(section.month) }
        cells(cards.subList(section.firstCard, sections.getOrNull(index + 1)?.firstCard ?: cards.size))
    }
}

@Composable
private fun MonthHeader(month: YearMonth?) {
    Text(
        month?.title(LocalContext.current) ?: stringResource(R.string.feature_media_grid_undated),
        style = MaterialTheme.typography.titleSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { heading() }
            .padding(
                start = dimensionResource(R.dimen.feature_media_grid_cell_inset),
                top = dimensionResource(R.dimen.feature_media_grid_row_gap),
                bottom = dimensionResource(R.dimen.feature_media_grid_cell_inset),
            ),
    )
}

private fun YearMonth.title(context: Context): String =
    DateUtils.formatDateTime(context, atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), MONTH_FLAGS)
