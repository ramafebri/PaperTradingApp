package org.trading.project.ui.market.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval

class ChartSeriesTest {

    @Test
    fun theXAxisIsCandleTimeNotAListIndex() {
        val series = series(count = 500, interval = Interval.ONE_MINUTE)

        assertEquals(60_000.0, series.xStep)
        assertEquals(series.candles[470].openTime.toEpochMilliseconds().toDouble(), series.x[470])
        assertEquals(series.candles[0].openTime.toEpochMilliseconds().toDouble(), series.x[0])
    }

    @Test
    fun aWindowStartingLateStillResolvesItsDirections() {
        // The regression: the volume pane indexed a window-local direction list with an absolute
        // x, so every bar outside the first screenful fell back to neutral.
        val series = series(count = 500, interval = Interval.ONE_MINUTE)
        val window = series.window(startIndex = 470, count = 30)

        window.x.forEachIndexed { index, x ->
            assertEquals(series.directions[470 + index], series.directionAt(x))
        }
        assertEquals(CandleDirection.BULLISH, series.directionAt(window.x.first()))
    }

    @Test
    fun everyWindowOfTheHistoryKeepsTheSeriesDirections() {
        val series = series(count = 120, interval = Interval.ONE_DAY)

        for (start in 0 until series.candles.size) {
            val window = series.window(startIndex = start, count = 1)
            assertEquals(series.directions[start], series.directionAt(window.x.single()))
        }
    }

    @Test
    fun aDojiIsNeutral() {
        val doji = candleAt(
            openMillis = BASE_MILLIS,
            open = Decimal.parse("100"),
            close = Decimal.parse("100"),
        )

        val series = ChartSeries(listOf(doji), Interval.ONE_DAY)

        assertEquals(CandleDirection.NEUTRAL, series.directions.single())
        assertEquals(CandleDirection.NEUTRAL, series.directionAt(series.x.single()))
    }

    @Test
    fun anUnknownXIsNeutral() {
        val series = series(count = 10, interval = Interval.ONE_MINUTE)

        assertEquals(CandleDirection.NEUTRAL, series.directionAt(BASE_MILLIS - 1.0))
        assertEquals(CandleDirection.NEUTRAL, series.directionAt(BASE_MILLIS + 0.5))
    }

    @Test
    fun anEmptyHistoryIsUsable() {
        val series = ChartSeries(emptyList(), Interval.ONE_DAY)

        assertTrue(series.x.isEmpty())
        assertTrue(series.directions.isEmpty())
        assertEquals(CandleDirection.NEUTRAL, series.directionAt(BASE_MILLIS.toDouble()))
    }

    @Test
    fun aSingleCandleWindowCarriesItsOwnScale() {
        val series = series(count = 2, interval = Interval.ONE_DAY)
        val window = series.window(startIndex = 0, count = 1)

        assertEquals(1, window.candles.size)
        assertEquals(series.x[0], window.x.single())
        assertTrue(window.priceScale.min < series.candles[0].low)
        assertTrue(window.priceScale.max > series.candles[0].high)
    }

    @Test
    fun theVolumeScaleStaysZeroBasedAboveTheWindowMaximum() {
        val series = series(count = 4, interval = Interval.ONE_DAY)
        val window = series.window(startIndex = 0, count = 4)

        assertTrue(window.volumeScale.min <= Decimal.ZERO)
        assertTrue(window.volumeScale.min >= Decimal.ZERO)
        assertTrue(window.volumeScale.max > Decimal.fromLong(10))
    }

    @Test
    fun aWindowIsAViewOverTheWholeSeries() {
        val series = series(count = 40, interval = Interval.ONE_DAY)
        val window = series.window(startIndex = 10, count = 5)

        assertEquals(series.x.subList(10, 15), window.x)
        assertEquals(series.volume.subList(10, 15), window.volume)
        assertEquals(series.opening.subList(10, 15), window.opening)
    }

    private fun series(count: Int, interval: Interval): ChartSeries = ChartSeries(
        candles = (0 until count).map { index ->
            val bullish = index % 2 == 0
            candleAt(
                openMillis = BASE_MILLIS + index * interval.durationMillis,
                open = Decimal.parse(if (bullish) "100" else "101"),
                close = Decimal.parse(if (bullish) "101" else "100"),
            )
        },
        interval = interval,
    )

    private fun candleAt(openMillis: Long, open: Decimal, close: Decimal): Candle = Candle(
        openTime = Instant.fromEpochMilliseconds(openMillis),
        closeTime = Instant.fromEpochMilliseconds(openMillis + 59_999),
        open = open,
        high = maxOf(open, close),
        low = minOf(open, close),
        close = close,
        volume = Decimal.fromLong(10),
    )

    private companion object {
        const val BASE_MILLIS = 1_760_000_000_000L
    }
}
