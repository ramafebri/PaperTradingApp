package org.trading.project.ui.market.chart

/**
 * The geometry Vico applies to the candle layers, in one place.
 *
 * A candlestick or column layer is measured with a base x spacing of `barWidth + gap` px and half a
 * bar of scalable padding on either side. [zoom] scales both; [scrollPx] is how far the content has
 * moved past the plot's start edge. The window math mirrors Vico 3.3.1's
 * `CartesianMeasuringContext.getVisibleXRange`, so the price pane, the volume pane and the window
 * publisher cannot disagree about which candles are on screen.
 */
internal object ChartGeometry {
    fun xSpacingPx(barWidthPx: Float, gapPx: Float, zoom: Float): Float = (barWidthPx + gapPx) * zoom

    fun scalablePaddingPx(barWidthPx: Float, zoom: Float): Float = barWidthPx / 2f * zoom

    /** The content's width in pixels; [widthInSteps] is the x range measured in x steps. */
    fun contentWidthPx(widthInSteps: Double, xSpacingPx: Float, paddingPx: Float): Float =
        xSpacingPx * widthInSteps.toFloat() + 2 * paddingPx

    fun maxScrollPx(contentWidthPx: Float, plotWidthPx: Float): Float =
        (contentWidthPx - plotWidthPx).coerceAtLeast(0f)

    /** The candle times at the plot's left and right edges for a given scroll and zoom. */
    fun visibleWindow(
        minX: Double,
        xStep: Double,
        plotWidthPx: Float,
        xSpacingPx: Float,
        startPaddingPx: Float,
        scrollPx: Float,
    ): VisibleWindow {
        if (xSpacingPx <= 0f || xStep <= 0.0) return VisibleWindow(minX, minX)
        val xPerPx = xStep / xSpacingPx.toDouble()
        val startX = minX + (scrollPx - startPaddingPx).toDouble() * xPerPx
        val endX = startX + plotWidthPx.toDouble() * xPerPx
        return VisibleWindow(startX = startX, endX = endX)
    }

    /**
     * The candle indexes whose values feed the y axis, rounded outward to whole [bucketCandles] so
     * the axis rescales once per bucket instead of once per scrolled pixel. [xs] is the ascending
     * list of candle times of the whole series.
     */
    fun bucketIndices(
        xs: List<Double>,
        startX: Double,
        endX: Double,
        bucketCandles: Int,
    ): IntRange {
        require(xs.isNotEmpty()) { "A bucket needs at least one candle" }
        val bucket = bucketCandles.coerceAtLeast(1)
        val first = floorIndex(xs, startX)
        val last = ceilIndex(xs, endX)
        val start = (first / bucket * bucket).coerceIn(0, xs.lastIndex)
        val endExclusive = (last + bucket) / bucket * bucket
        val end = (endExclusive - 1).coerceIn(start, xs.lastIndex)
        return start..end
    }

    /** The last index whose x is at or before [value]; `0` when [value] precedes the series. */
    private fun floorIndex(xs: List<Double>, value: Double): Int {
        val index = xs.binarySearch(value)
        return if (index >= 0) index else (-index - 2).coerceAtLeast(0)
    }

    /** The first index whose x is at or after [value]; the last index when [value] follows it. */
    private fun ceilIndex(xs: List<Double>, value: Double): Int {
        val index = xs.binarySearch(value)
        return if (index >= 0) index else (-index - 1).coerceAtMost(xs.lastIndex)
    }
}

/** The candle times at the plot's edges. */
internal data class VisibleWindow(val startX: Double, val endX: Double)
