package org.trading.project.ui.market.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval

/**
 * The candle chart's prepared payload and whether it has reached the screen.
 *
 * [prepared] is the last finished computation and may still belong to the previously selected
 * interval. [drawnInterval] records the interval whose payload the panes have loaded, which is
 * what lets the loading indicator wait for the chart instead of for the fetch.
 */
@Stable
internal class ChartPreparation(
    initial: PreparedChart? = null,
    initialDrawnInterval: Interval? = null,
) {
    var prepared: PreparedChart? by mutableStateOf(initial)
        private set

    var drawnInterval: Interval? by mutableStateOf(initialDrawnInterval)
        private set

    fun readyFor(interval: Interval): PreparedChart? = prepared?.takeIf { it.interval == interval }

    fun markDrawn(interval: Interval) {
        if (drawnInterval != interval) drawnInterval = interval
    }

    internal fun set(prepared: PreparedChart?) {
        this.prepared = prepared
    }
}

/**
 * Prepares [candles] off the main thread whenever the candles or the interval change.
 *
 * A newer request cancels the older one, so the payload that lands always belongs to the interval
 * that is selected by then. Previews prepare in place and start out drawn: they render one frame
 * and never run the effect that would report the first draw.
 */
@Composable
internal fun rememberChartPreparation(candles: List<Candle>, interval: Interval): ChartPreparation {
    if (LocalInspectionMode.current) {
        return remember(candles, interval) {
            val prepared = prepareChart(candles, interval)
            ChartPreparation(initial = prepared, initialDrawnInterval = prepared?.interval)
        }
    }
    val preparation = remember { ChartPreparation() }
    LaunchedEffect(candles, interval) {
        preparation.set(prepareChartOffMain(candles, interval))
    }
    return preparation
}

/**
 * True while the chart cannot yet show the selected interval.
 *
 * A payload for another interval keeps the indicator up as long as there are candles to prepare,
 * and a prepared payload keeps it up until the panes have drawn it. Updates within the same
 * interval never bring it back: a live candle repaints silently. With no candles left to wait for
 * (a failed load, or a settled empty response) the indicator stops and the chart's space reports
 * the state instead of spinning forever.
 */
internal fun candleChartIsLoading(
    chartLoading: Boolean,
    hasCandles: Boolean,
    prepared: PreparedChart?,
    drawnInterval: Interval?,
    interval: Interval,
): Boolean {
    if (chartLoading) return true
    if (prepared?.interval != interval) return hasCandles
    return drawnInterval != interval
}
