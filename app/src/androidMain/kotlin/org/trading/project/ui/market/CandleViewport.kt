package org.trading.project.ui.market

import kotlin.math.roundToInt

/**
 * Horizontal window over the candle history.
 *
 * [first] is fractional so that slow drags accumulate instead of being lost to per-event
 * rounding; the rendered window still snaps to whole candles. [count] is the requested number
 * of candles and may exceed the history size; [visibleCount] clamps it.
 */
internal data class CandleViewport(val first: Float, val count: Int) {
    fun visibleCount(total: Int): Int = count.coerceIn(1, total.coerceAtLeast(1))

    fun startIndex(total: Int): Int {
        val visible = visibleCount(total)
        return first.roundToInt().coerceIn(0, (total - visible).coerceAtLeast(0))
    }

    /**
     * Applies a horizontal drag and a pinch zoom to the window.
     *
     * [dragCandles] is the finger movement measured in candles: dragging right reveals earlier
     * candles. [zoom] is the distance ratio reported by the gesture (greater than 1 zooms in).
     * The window grows or shrinks around [anchorFraction] (0 = start edge, 1 = end edge) and
     * stays inside `0 until total`.
     */
    fun transformed(
        dragCandles: Float,
        zoom: Float,
        anchorFraction: Float,
        total: Int,
    ): CandleViewport {
        if (total <= 0 || !zoom.isFinite() || zoom <= 0f) return this
        val anchor = anchorFraction.coerceIn(0f, 1f)
        val visible = visibleCount(total)
        val newCount =
            (visible / zoom).roundToInt().coerceIn(
                MIN_COUNT.coerceAtMost(total),
                MAX_COUNT.coerceAtMost(total),
            )
        val focusIndex = startIndex(total) + visible * anchor
        val newFirst =
            (focusIndex - newCount * anchor - dragCandles)
                .coerceIn(0f, (total - newCount).toFloat())
        return CandleViewport(first = newFirst, count = newCount)
    }

    companion object {
        const val DEFAULT_COUNT = 30
        const val MIN_COUNT = 5
        const val MAX_COUNT = 120

        fun atEnd(total: Int, count: Int = DEFAULT_COUNT): CandleViewport {
            val requested = count.coerceAtLeast(1)
            val visible = requested.coerceAtMost(total.coerceAtLeast(1))
            return CandleViewport(
                first = (total - visible).coerceAtLeast(0).toFloat(),
                count = requested,
            )
        }
    }
}
