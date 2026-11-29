package org.trading.project.ui.market.chart

import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval

class PreparedChartTest {

    @Test
    fun anEmptyHistoryHasNothingToDraw() {
        assertNull(prepareChart(candles = emptyList(), interval = Interval.ONE_HOUR))
    }

    @Test
    fun thePreparedSeriesKeepsCandleTimesAndTheIntervalStep() {
        val history = candles(count = 30, interval = Interval.ONE_HOUR)

        val prepared = assertNotNull(prepareChart(history, Interval.ONE_HOUR))

        assertEquals(Interval.ONE_HOUR, prepared.interval)
        assertEquals(3_600_000.0, prepared.series.xStep)
        assertEquals(history.map { it.openTime.toEpochMilliseconds().toDouble() }, prepared.series.x)
        assertEquals(history.size, prepared.series.volume.size)
    }

    @Test
    fun thePreparedPayloadCanBePublishedToBothPanes() = runBlocking {
        val prepared = assertNotNull(
            prepareChart(candles(count = 5, interval = Interval.ONE_MINUTE), Interval.ONE_MINUTE),
        )

        CartesianChartModelProducer().runTransaction { add(prepared.pricePartial) }
        CartesianChartModelProducer().runTransaction { add(prepared.volumePartial) }
    }

    private fun candles(count: Int, interval: Interval): List<Candle> = (0 until count).map { index ->
        val bullish = index % 2 == 0
        val open = Decimal.parse(if (bullish) "100" else "101")
        val close = Decimal.parse(if (bullish) "101" else "100")
        val openMillis = BASE_MILLIS + index * interval.durationMillis
        Candle(
            openTime = Instant.fromEpochMilliseconds(openMillis),
            closeTime = Instant.fromEpochMilliseconds(openMillis + interval.durationMillis - 1),
            open = open,
            high = maxOf(open, close),
            low = minOf(open, close),
            close = close,
            volume = Decimal.fromLong(10),
        )
    }

    private companion object {
        const val BASE_MILLIS = 1_760_000_000_000L
    }
}
