package org.trading.project.ui.market.chart

import com.patrykandpatrick.vico.compose.cartesian.data.CandlestickCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval

class ChartWindowPublisherTest {
    private val chartSeries = seriesOf(500)

    @Test
    fun theInitialBucketCoversTheLastScreenful() {
        val range = publisher().initialRange()

        assertEquals(464, range.first)
        assertEquals(499, range.last)
    }

    @Test
    fun theStartOfHistoryIsTheFirstBucket() {
        val range = publisher().rangeFor(scrollPx = 0f, zoom = 1f, plotWidthPx = 300f)

        assertEquals(0, range.first)
        assertEquals(31, range.last)
    }

    @Test
    fun theEndOfHistoryCoversTheNewestCandles() {
        val contentWidth =
            ChartGeometry.contentWidthPx(widthInSteps = 499.0, xSpacingPx = 12f, paddingPx = 4f)
        val range = publisher().rangeFor(
            scrollPx = ChartGeometry.maxScrollPx(contentWidth, 300f),
            zoom = 1f,
            plotWidthPx = 300f,
        )

        assertEquals(472, range.first)
        assertEquals(499, range.last)
    }

    @Test
    fun aPlotWithoutWidthFallsBackToTheLastScreenful() {
        assertEquals(publisher().initialRange(), publisher().rangeFor(0f, 1f, plotWidthPx = 0f))
    }

    @Test
    fun publishingABucketCompletesBothTransactions() = runBlocking {
        val publisher = publisher()

        publisher.publish(0..31)
        publisher.publish(0..31)
    }

    private fun publisher(): ChartWindowPublisher = ChartWindowPublisher(
        series = chartSeries,
        priceProducer = CartesianChartModelProducer(),
        volumeProducer = CartesianChartModelProducer(),
        pricePartial = CandlestickCartesianLayerModel.partial(
            x = chartSeries.x,
            opening = chartSeries.opening,
            closing = chartSeries.closing,
            low = chartSeries.low,
            high = chartSeries.high,
        ),
        volumePartial = ColumnCartesianLayerModel.partial {
            series(x = chartSeries.x, y = chartSeries.volume)
        },
        barWidthPx = 8f,
        gapPx = 4f,
    )

    private companion object {
        const val BASE_MILLIS = 1_760_000_000_000L

        fun seriesOf(count: Int): ChartSeries = ChartSeries(
            candles = (0 until count).map { index ->
                val open = Decimal.parse(if (index % 2 == 0) "100" else "101")
                val close = Decimal.parse(if (index % 2 == 0) "101" else "100")
                val openMillis = BASE_MILLIS + index * 60_000L
                Candle(
                    openTime = Instant.fromEpochMilliseconds(openMillis),
                    closeTime = Instant.fromEpochMilliseconds(openMillis + 59_999L),
                    open = open,
                    high = maxOf(open, close),
                    low = minOf(open, close),
                    close = close,
                    volume = Decimal.fromLong(10),
                )
            },
            interval = Interval.ONE_MINUTE,
        )
    }
}
