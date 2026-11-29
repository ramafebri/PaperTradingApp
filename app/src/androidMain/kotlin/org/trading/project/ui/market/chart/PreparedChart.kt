package org.trading.project.ui.market.chart

import androidx.compose.runtime.Immutable
import com.patrykandpatrick.vico.compose.cartesian.data.CandlestickCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval

/**
 * Everything both panes need to draw one candle history, already computed.
 *
 * Building it visits every candle and converts each decimal value to a [Double]. That was done
 * during composition, so a timeframe switch paid for it on the main thread while the spinner was
 * already gone. [prepareChartOffMain] does the same work on a background dispatcher instead, and
 * the chart receives the result as one immutable payload.
 */
@Immutable
internal class PreparedChart(
    val series: ChartSeries,
    val pricePartial: CandlestickCartesianLayerModel.Partial,
    val volumePartial: ColumnCartesianLayerModel.Partial,
) {
    val interval: Interval get() = series.interval
}

/** Null when there is nothing to draw: an empty history is a spinner or an error, not a series. */
internal fun prepareChart(candles: List<Candle>, interval: Interval): PreparedChart? {
    if (candles.isEmpty()) return null
    val series = ChartSeries(candles, interval)
    return PreparedChart(
        series = series,
        pricePartial = CandlestickCartesianLayerModel.partial(
            x = series.x,
            opening = series.opening,
            closing = series.closing,
            low = series.low,
            high = series.high,
        ),
        volumePartial = ColumnCartesianLayerModel.partial {
            series(x = series.x, y = series.volume)
        },
    )
}

/** [prepareChart] on a background thread; the caller stays on the composition dispatcher. */
internal suspend fun prepareChartOffMain(candles: List<Candle>, interval: Interval): PreparedChart? =
    withContext(Dispatchers.Default) { prepareChart(candles, interval) }
