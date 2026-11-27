package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import org.trading.project.data.market.BinanceRestSource
import org.trading.project.di.createSharedHttpClient
import org.trading.project.di.sharedNetworkJson
import org.trading.project.domain.model.Interval
import org.trading.project.domain.port.WallClock

/**
 * Opt-in contract check against the public Binance endpoints. It is skipped
 * unless LIVE_BINANCE_TEST=true so normal CI never depends on the network.
 */
class LiveBinanceContractTest {

    @Test
    fun publicKlineTickerAndDepthEndpointsRemainCompatible() = runTest {
        assumeTrue(
            "Set LIVE_BINANCE_TEST=true to run the live contract test",
            System.getenv("LIVE_BINANCE_TEST") == "true",
        )
        val client = createSharedHttpClient()
        try {
            val source = BinanceRestSource(
                client = client,
                json = sharedNetworkJson,
                clock = object : WallClock {
                    override fun now(): Instant = Instant.fromEpochMilliseconds(System.currentTimeMillis())
                },
            )

            val candles = source.candles(Interval.ONE_DAY)
            assertTrue(candles.isNotEmpty())
            assertTrue(candles.zipWithNext().all { (a, b) -> a.openTime <= b.openTime })

            val ticker = source.statistics()
            assertTrue(ticker.changePercent.toString().isNotEmpty())

            val orderBook = source.orderBookSnapshot(limit = 20)
            assertTrue(orderBook.bids.isNotEmpty())
            assertTrue(orderBook.asks.isNotEmpty())
        } finally {
            client.close()
        }
    }
}
