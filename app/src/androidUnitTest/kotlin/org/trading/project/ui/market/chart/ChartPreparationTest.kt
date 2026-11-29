package org.trading.project.ui.market.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval

class ChartPreparationTest {

    @Test
    fun aFetchKeepsTheIndicatorUp() {
        assertEquals(
            true,
            candleChartIsLoading(
                chartLoading = true,
                hasCandles = false,
                prepared = null,
                drawnInterval = null,
                interval = Interval.ONE_HOUR,
            ),
        )
    }

    @Test
    fun candlesThatArriveBeforeThePayloadKeepTheIndicatorUp() {
        // No cache: the first list arrives with chartLoading already cleared, so the indicator has
        // to wait for the payload that is prepared from it.
        assertEquals(
            true,
            candleChartIsLoading(
                chartLoading = false,
                hasCandles = true,
                prepared = null,
                drawnInterval = null,
                interval = Interval.ONE_HOUR,
            ),
        )
    }

    @Test
    fun nothingToPrepareAndNothingToDrawStopsTheIndicator() {
        assertEquals(
            false,
            candleChartIsLoading(
                chartLoading = false,
                hasCandles = false,
                prepared = null,
                drawnInterval = null,
                interval = Interval.ONE_HOUR,
            ),
        )
    }

    @Test
    fun aPayloadForThePreviousIntervalKeepsTheIndicatorUp() {
        assertEquals(
            true,
            candleChartIsLoading(
                chartLoading = false,
                hasCandles = true,
                prepared = prepared(Interval.ONE_DAY),
                drawnInterval = Interval.ONE_DAY,
                interval = Interval.ONE_HOUR,
            ),
        )
    }

    @Test
    fun aPayloadThatIsNotDrawnYetKeepsTheIndicatorUp() {
        assertEquals(
            true,
            candleChartIsLoading(
                chartLoading = false,
                hasCandles = true,
                prepared = prepared(Interval.ONE_HOUR),
                drawnInterval = null,
                interval = Interval.ONE_HOUR,
            ),
        )
    }

    @Test
    fun aDrawnPayloadStopsTheIndicator() {
        assertEquals(
            false,
            candleChartIsLoading(
                chartLoading = false,
                hasCandles = true,
                prepared = prepared(Interval.ONE_HOUR),
                drawnInterval = Interval.ONE_HOUR,
                interval = Interval.ONE_HOUR,
            ),
        )
    }

    @Test
    fun aRepaintedPayloadInTheSameIntervalDoesNotRestartTheIndicator() {
        // A live 1m tick replaces the payload but keeps the interval, so the chart is already up.
        assertEquals(
            false,
            candleChartIsLoading(
                chartLoading = false,
                hasCandles = true,
                prepared = prepared(Interval.ONE_MINUTE, openMillis = BASE_MILLIS + 60_000),
                drawnInterval = Interval.ONE_MINUTE,
                interval = Interval.ONE_MINUTE,
            ),
        )
    }

    @Test
    fun aFailedLoadWithoutCandlesStopsTheIndicator() {
        assertEquals(
            false,
            candleChartIsLoading(
                chartLoading = false,
                hasCandles = false,
                prepared = null,
                drawnInterval = null,
                interval = Interval.ONE_HOUR,
            ),
        )
    }

    @Test
    fun aFailedRefreshWithACachedPayloadStillDrawsThatPayload() {
        assertEquals(
            false,
            candleChartIsLoading(
                chartLoading = false,
                hasCandles = true,
                prepared = prepared(Interval.ONE_HOUR),
                drawnInterval = Interval.ONE_HOUR,
                interval = Interval.ONE_HOUR,
            ),
        )
    }

    private fun prepared(interval: Interval, openMillis: Long = BASE_MILLIS): PreparedChart = assertNotNull(
        prepareChart(
            candles = listOf(
                Candle(
                    openTime = Instant.fromEpochMilliseconds(openMillis),
                    closeTime = Instant.fromEpochMilliseconds(openMillis + interval.durationMillis - 1),
                    open = Decimal.fromLong(100),
                    high = Decimal.fromLong(101),
                    low = Decimal.fromLong(99),
                    close = Decimal.fromLong(100),
                    volume = Decimal.fromLong(10),
                ),
            ),
            interval = interval,
        ),
    )

    private companion object {
        const val BASE_MILLIS = 1_760_000_000_000L
    }
}
