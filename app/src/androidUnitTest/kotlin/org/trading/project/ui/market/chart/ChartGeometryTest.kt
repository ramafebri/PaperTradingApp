package org.trading.project.ui.market.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChartGeometryTest {
    private val xStep = 60_000.0
    private val barWidthPx = 8f
    private val gapPx = 4f
    private val plotWidthPx = 300f
    private val candleCount = 500

    @Test
    fun zoomScalesTheSpacingAndThePadding() {
        assertEquals(12f, ChartGeometry.xSpacingPx(barWidthPx, gapPx, zoom = 1f))
        assertEquals(24f, ChartGeometry.xSpacingPx(barWidthPx, gapPx, zoom = 2f))
        assertEquals(4f, ChartGeometry.scalablePaddingPx(barWidthPx, zoom = 1f))
        assertEquals(8f, ChartGeometry.scalablePaddingPx(barWidthPx, zoom = 2f))
    }

    @Test
    fun theVisibleSpanIsThePlotWidthInCandles() {
        val window = ChartGeometry.visibleWindow(
            minX = MIN_X,
            xStep = xStep,
            plotWidthPx = plotWidthPx,
            xSpacingPx = 12f,
            startPaddingPx = 4f,
            scrollPx = 0f,
        )

        // 300 px at 12 px per candle is 25 candles.
        assertEquals(25 * xStep, window.endX - window.startX, 0.001)
    }

    @Test
    fun atScrollZeroTheContentStartsHalfABarBeforeTheFirstCandle() {
        val window = ChartGeometry.visibleWindow(
            minX = MIN_X,
            xStep = xStep,
            plotWidthPx = plotWidthPx,
            xSpacingPx = 12f,
            startPaddingPx = 4f,
            scrollPx = 0f,
        )

        assertEquals(MIN_X - xStep * 4 / 12, window.startX, 0.001)
        assertTrue(window.startX < MIN_X)
    }

    @Test
    fun atTheEndThePlotEndsHalfABarPastTheLastCandle() {
        val widthInSteps = (candleCount - 1).toDouble()
        val contentWidth = ChartGeometry.contentWidthPx(widthInSteps, 12f, 4f)
        val maxScroll = ChartGeometry.maxScrollPx(contentWidth, plotWidthPx)
        val lastX = MIN_X + widthInSteps * xStep

        val window = ChartGeometry.visibleWindow(
            minX = MIN_X,
            xStep = xStep,
            plotWidthPx = plotWidthPx,
            xSpacingPx = 12f,
            startPaddingPx = 4f,
            scrollPx = maxScroll,
        )

        assertEquals(lastX + xStep * 4 / 12, window.endX, 0.001)
    }

    @Test
    fun scrollingLaterMovesTheWindowLater() {
        val start = ChartGeometry.visibleWindow(MIN_X, xStep, plotWidthPx, 12f, 4f, 0f)
        val later = ChartGeometry.visibleWindow(MIN_X, xStep, plotWidthPx, 12f, 4f, 120f)

        assertEquals(xStep * 10, later.startX - start.startX, 0.001)
    }

    @Test
    fun aBucketRoundsTheWindowOutward() {
        val xs = candleTimes(candleCount)

        val bucket = ChartGeometry.bucketIndices(xs, 470 * xStep, 494 * xStep, bucketCandles = 8)

        assertEquals(464, bucket.first)
        assertEquals(495, bucket.last)
        assertTrue(bucket.first % 8 == 0)
        assertTrue((bucket.last + 1) % 8 == 0)
        assertTrue(bucket.first <= 470 && bucket.last >= 494)
    }

    @Test
    fun aBucketStaysInsideTheSeries() {
        val xs = candleTimes(candleCount)

        assertEquals(0..7, ChartGeometry.bucketIndices(xs, -1_000.0, -500.0, bucketCandles = 8))
        assertEquals(
            496..499,
            ChartGeometry.bucketIndices(xs, 1e12, 2e12, bucketCandles = 8),
        )
    }

    @Test
    fun aShortSeriesIsOneBucket() {
        val xs = candleTimes(3)

        assertEquals(0..2, ChartGeometry.bucketIndices(xs, xs.first(), xs.last(), bucketCandles = 8))
    }

    private fun candleTimes(count: Int): List<Double> = List(count) { it * xStep }

    private companion object {
        const val MIN_X = 1_700_000_000_000.0
    }
}
