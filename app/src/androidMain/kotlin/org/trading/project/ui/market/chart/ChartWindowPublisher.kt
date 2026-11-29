package org.trading.project.ui.market.chart

import com.patrykandpatrick.vico.compose.cartesian.data.CandlestickCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import org.trading.project.ui.shared.forVico
import org.trading.project.ui.shared.putChartPriceScale

/** Candles shown at the initial zoom. */
internal const val DEFAULT_VISIBLE_CANDLES = 30

/** The most candles a zoomed-out viewport shows. */
internal const val MAX_VISIBLE_CANDLES = 120

/** The fewest candles a zoomed-in viewport shows. */
internal const val MIN_VISIBLE_CANDLES = 5

/**
 * Width of the published y-fit bucket, in candles.
 *
 * Vico recomputes a chart's ranges only when its model changes, so the visible window is published
 * as a rounded-outward bucket through `ExtraStore`: the axis rescales once per bucket instead of
 * once per scrolled pixel, and the model's data lists are never rebuilt for a pan.
 */
internal const val WINDOW_BUCKET_CANDLES = 8

/**
 * Publishes the visible window's y-fit to both panes.
 *
 * The full candle series is the model; only the extras change while panning or zooming, which is
 * Vico's cheap path (the cached partials are reused and the model is copied with the new extras).
 */
internal class ChartWindowPublisher(
    private val series: ChartSeries,
    private val priceProducer: CartesianChartModelProducer,
    private val volumeProducer: CartesianChartModelProducer,
    private val pricePartial: CandlestickCartesianLayerModel.Partial,
    private val volumePartial: ColumnCartesianLayerModel.Partial,
    private val barWidthPx: Float,
    private val gapPx: Float,
) {
    /** The bucket the viewport covers at [scrollPx] and [zoom], rounded outward. */
    fun rangeFor(scrollPx: Float, zoom: Float, plotWidthPx: Float): IntRange {
        if (series.x.isEmpty()) return EMPTY_RANGE
        val xSpacingPx = ChartGeometry.xSpacingPx(barWidthPx, gapPx, zoom)
        if (plotWidthPx <= 0f || xSpacingPx <= 0f) return initialRange()
        val visible = ChartGeometry.visibleWindow(
            minX = series.x.first(),
            xStep = series.xStep,
            plotWidthPx = plotWidthPx,
            xSpacingPx = xSpacingPx,
            startPaddingPx = ChartGeometry.scalablePaddingPx(barWidthPx, zoom),
            scrollPx = scrollPx,
        )
        return ChartGeometry.bucketIndices(
            xs = series.x,
            startX = visible.startX,
            endX = visible.endX,
            bucketCandles = WINDOW_BUCKET_CANDLES,
        )
    }

    /** Publishes the bucket's scales to both producers, re-adding the partials they already hold. */
    suspend fun publish(range: IntRange) {
        if (range.first > range.last) return
        val start = range.first
        val count = range.last - start + 1
        priceProducer.runTransaction {
            val window = series.window(startIndex = start, count = count)
            add(pricePartial)
            extras { extraStore -> extraStore.putChartPriceScale(window.priceScale.forVico()) }
        }
        volumeProducer.runTransaction {
            val window = series.window(startIndex = start, count = count)
            add(volumePartial)
            extras { extraStore -> extraStore.putChartPriceScale(window.volumeScale.forVico()) }
        }
    }

    /** The last screenful: what the viewport shows before anything has been scrolled or zoomed. */
    fun initialRange(): IntRange {
        if (series.x.isEmpty()) return EMPTY_RANGE
        val start = (series.candles.size - DEFAULT_VISIBLE_CANDLES).coerceAtLeast(0)
        return ChartGeometry.bucketIndices(
            xs = series.x,
            startX = series.x[start],
            endX = series.x.last(),
            bucketCandles = WINDOW_BUCKET_CANDLES,
        )
    }

    private companion object {
        val EMPTY_RANGE = 0..-1
    }
}
