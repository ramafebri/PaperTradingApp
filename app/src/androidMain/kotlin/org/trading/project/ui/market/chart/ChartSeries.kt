package org.trading.project.ui.market.chart

import androidx.compose.runtime.Immutable
import kotlin.math.roundToLong
import org.trading.project.domain.math.PriceAxisScale
import org.trading.project.domain.math.priceAxisScale
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval

/** The colour a candle's body and its volume bar share. */
internal enum class CandleDirection { BULLISH, BEARISH, NEUTRAL }

internal fun directionOf(candle: Candle): CandleDirection = when {
    candle.close > candle.open -> CandleDirection.BULLISH
    candle.close < candle.open -> CandleDirection.BEARISH
    else -> CandleDirection.NEUTRAL
}

/**
 * The whole candle history as one model.
 *
 * The x values are candle times (UTC epoch milliseconds), never list indexes. A window onto the
 * history is a view over the same values, so a direction lookup, a volume bar, and a date label
 * cannot drift by the number of candles that were scrolled out of view.
 *
 * [xStep] is the interval's duration rather than the gap between two stored x values: a missing
 * candle has to leave a gap in the chart instead of compressing the candles after it.
 */
@Immutable
internal class ChartSeries(
    val candles: List<Candle>,
    val interval: Interval,
) {
    val xStep: Double = interval.durationMillis.toDouble()
    val x: List<Double> = candles.map { it.openTime.toEpochMilliseconds().toDouble() }
    val opening: List<Double> = candles.map { it.open.toPlainString().toDouble() }
    val closing: List<Double> = candles.map { it.close.toPlainString().toDouble() }
    val low: List<Double> = candles.map { it.low.toPlainString().toDouble() }
    val high: List<Double> = candles.map { it.high.toPlainString().toDouble() }
    val volume: List<Double> = candles.map { it.volume.toPlainString().toDouble() }
    val directions: List<CandleDirection> = candles.map(::directionOf)

    private val directionsByTime: Map<Long, CandleDirection> =
        buildMap(candles.size) {
            candles.forEachIndexed { index, candle ->
                put(candle.openTime.toEpochMilliseconds(), directions[index])
            }
        }

    /** The colour of the candle at [x]; an x with no candle (padding, a tick, a gap) is neutral. */
    fun directionAt(x: Double): CandleDirection =
        directionsByTime[x.roundToLong()] ?: CandleDirection.NEUTRAL

    fun window(startIndex: Int, count: Int): ChartWindow = ChartWindow(this, startIndex, count)
}

/**
 * The candles a published y-fit bucket covers.
 *
 * The bucket is a view over the series, so it costs a sub-list rather than a copy. The price and
 * volume scales are computed here, once per bucket, in exact decimal math.
 */
@Immutable
internal class ChartWindow(
    val series: ChartSeries,
    val startIndex: Int,
    val count: Int,
) {
    init {
        require(count > 0) { "A chart window needs at least one candle" }
        require(startIndex >= 0 && startIndex + count <= series.candles.size) {
            "The chart window must stay inside the series"
        }
    }

    private val endIndex: Int = startIndex + count

    val candles: List<Candle> = series.candles.subList(startIndex, endIndex)
    val x: List<Double> = series.x.subList(startIndex, endIndex)
    val opening: List<Double> = series.opening.subList(startIndex, endIndex)
    val closing: List<Double> = series.closing.subList(startIndex, endIndex)
    val low: List<Double> = series.low.subList(startIndex, endIndex)
    val high: List<Double> = series.high.subList(startIndex, endIndex)
    val volume: List<Double> = series.volume.subList(startIndex, endIndex)

    val priceScale: PriceAxisScale = priceAxisScale(
        low = candles.minOf { it.low },
        high = candles.maxOf { it.high },
    )

    /** A zero-based scale for the volume pane; zero stays the floor even when every bar is tiny. */
    val volumeScale: PriceAxisScale = priceAxisScale(
        low = Decimal.ZERO,
        high = candles.maxOf { it.volume },
        minimum = Decimal.ZERO,
    )
}
