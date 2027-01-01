package com.doggy.clip_manager.feature.imageviewer

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect as AndroidRect
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.doggy.clip_manager.core.ui.ZoomState
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

internal data class TilePlan(val region: IntRect, val sample: Int)

internal fun planTile(image: ImageBounds, orientation: Orientation, visible: Rect, viewport: IntSize, baseSample: Int): TilePlan? {
    if (viewport.width <= 0 || viewport.height <= 0) return null
    val stored = orientation.toStored(visible)
    val region = IntRect(
        floor(stored.left * image.width).toInt(),
        floor(stored.top * image.height).toInt(),
        ceil(stored.right * image.width).toInt().coerceAtMost(image.width),
        ceil(stored.bottom * image.height).toInt().coerceAtMost(image.height),
    )
    if (region.width <= 0 || region.height <= 0) return null
    val shown = orientation.displayed(region.size)
    val density = max(shown.width.toFloat() / viewport.width, shown.height.toFloat() / viewport.height)
    var sample = 1
    while (sample * 2 <= density || region.width / sample > MAX_TILE_EDGE_PX || region.height / sample > MAX_TILE_EDGE_PX) sample *= 2
    return if (sample < baseSample) TilePlan(region, sample) else null
}

internal class DetailTile(val plan: TilePlan, val bitmap: ImageBitmap, val region: Rect)

internal fun DrawScope.drawTile(tile: DetailTile, image: Rect, orientation: Orientation) {
    val shown = orientation.toDisplayed(tile.region)
    val target = Rect(
        image.left + shown.left * image.width,
        image.top + shown.top * image.height,
        image.left + shown.right * image.width,
        image.top + shown.bottom * image.height,
    )
    drawBitmap(tile.bitmap, orientation, target)
}

@Composable
internal fun rememberDetailTile(uri: String, image: StillImage, orientation: Orientation, zoom: ZoomState, viewport: IntSize, enabled: Boolean): State<DetailTile?> {
    val resolver = LocalContext.current.contentResolver
    val tile = remember(uri) { mutableStateOf<DetailTile?>(null) }
    LaunchedEffect(uri, orientation, zoom, viewport, enabled) {
        if (!enabled) {
            tile.value = null
            return@LaunchedEffect
        }
        RegionSource(resolver, uri).use { source ->
            snapshotFlow { if (zoom.isZoomed) planTile(image.bounds, orientation, zoom.visibleContent, viewport, image.sample) else null }
                .collectLatest { plan ->
                    when {
                        plan == null -> tile.value = null
                        plan != tile.value?.plan -> {
                            delay(SETTLE_MILLIS)
                            tile.value = withContext(Dispatchers.IO) { source.decode(plan, image.bounds) }
                        }
                    }
                }
        }
    }
    return tile
}

private class RegionSource(private val resolver: ContentResolver, private val uri: String) : Closeable {
    private var decoder: BitmapRegionDecoder? = null
    private var unsupported = false

    fun decode(plan: TilePlan, image: ImageBounds): DetailTile? {
        val source = opened() ?: return null
        val r = plan.region
        val options = BitmapFactory.Options().apply { inSampleSize = plan.sample }
        val bitmap = source.decodeRegion(AndroidRect(r.left, r.top, r.right, r.bottom), options) ?: return null
        val region = Rect(
            r.left.toFloat() / image.width,
            r.top.toFloat() / image.height,
            r.right.toFloat() / image.width,
            r.bottom.toFloat() / image.height,
        )
        return DetailTile(plan, bitmap.asImageBitmap(), region)
    }

    @Synchronized
    private fun opened(): BitmapRegionDecoder? {
        if (unsupported) return null
        decoder?.let { return it }
        val opened = try {
            resolver.read(uri, ::regionDecoder)
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        decoder = opened
        unsupported = opened == null
        return opened
    }

    @Synchronized
    override fun close() {
        decoder?.recycle()
        decoder = null
    }
}

private fun regionDecoder(input: InputStream): BitmapRegionDecoder? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BitmapRegionDecoder.newInstance(input) else BitmapRegionDecoder.newInstance(input, false)

private const val MAX_TILE_EDGE_PX = 4096
private const val SETTLE_MILLIS = 150L
