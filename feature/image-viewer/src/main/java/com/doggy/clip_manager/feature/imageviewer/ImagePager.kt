package com.doggy.clip_manager.feature.imageviewer

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.doggy.clip_manager.core.extension.ExtensionNavigator
import com.doggy.clip_manager.core.extension.OpenRequest
import kotlinx.coroutines.delay

internal data class ImageQueue(val pages: List<OpenRequest.Overlay>, val index: Int)

internal fun ExtensionNavigator.queueAround(request: OpenRequest.Overlay): ImageQueue {
    val before = neighbors(request, step = -1).asReversed()
    return ImageQueue(before + request + neighbors(request, step = 1), before.size)
}

internal fun ExtensionNavigator.replaceOverlay(before: OpenRequest.Overlay, now: OpenRequest.Overlay) {
    val slot = openState.overlaySlot
    if (slot == null || before == now) return
    open(if (slot.request == before) now else slot.request, slot.queue.map { if (it == before) now else it })
}

private fun ExtensionNavigator.neighbors(request: OpenRequest.Overlay, step: Int): List<OpenRequest.Overlay> =
    generateSequence(step) { it + step }
        .map { adjacent(request, it) as? OpenRequest.Overlay }
        .takeWhile { it != null }
        .filterNotNull()
        .toList()

private suspend fun PagerState.showTheRest() {
    delay(SLIDE_MILLIS)
    while (settledPage < pageCount - 1) {
        animateScrollToPage(settledPage + 1)
        delay(SLIDE_MILLIS)
    }
}

@Composable
internal fun ImagePager(
    queue: ImageQueue,
    onSettled: (Int) -> Unit,
    slideshow: Boolean,
    onSlideshowEnd: () -> Unit,
    page: @Composable (request: OpenRequest.Overlay, isCurrent: Boolean) -> Unit,
) {
    val pager = rememberPagerState(initialPage = queue.index) { queue.pages.size }
    val latestQueue by rememberUpdatedState(queue)
    val latestOnSettled by rememberUpdatedState(onSettled)
    val latestOnSlideshowEnd by rememberUpdatedState(onSlideshowEnd)
    LaunchedEffect(queue.index) {
        if (pager.settledPage != queue.index) pager.scrollToPage(queue.index)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { settled ->
            if (settled != latestQueue.index) latestOnSettled(settled)
        }
    }
    LaunchedEffect(pager, slideshow) {
        if (slideshow) {
            pager.showTheRest()
            latestOnSlideshowEnd()
        } else if (pager.currentPageOffsetFraction != 0f) {
            pager.animateScrollToPage(pager.currentPage)
        }
    }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        pageSpacing = dimensionResource(R.dimen.feature_image_viewer_page_spacing),
    ) { index ->
        page(queue.pages[index], index == pager.settledPage)
    }
}
