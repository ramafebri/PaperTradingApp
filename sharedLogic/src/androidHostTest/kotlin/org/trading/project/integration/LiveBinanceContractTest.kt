package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.trading.project.data.market.BinanceOrderBookParser
import org.trading.project.data.market.BinanceOrderBookSource
import org.trading.project.data.market.BinanceRestSource
import org.trading.project.di.createSharedHttpClient
import org.trading.project.di.sharedNetworkJson
import org.trading.project.domain.model.Interval
import org.trading.project.domain.port.OrderBookUpdate
import org.trading.project.domain.port.WallClock

/**
 * Opt-in contract check against the public Binance endpoints. It is skipped
 * unless LIVE_BINANCE_TEST=true so normal CI never depends on the network.
 */
class LiveBinanceContractTest {

    private val clock = object : WallClock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(System.currentTimeMillis())
    }

    @Test
    fun publicKlineAndTickerEndpointsRemainCompatible() = runTest {
        assumeTrue(
            "Set LIVE_BINANCE_TEST=true to run the live contract test",
            System.getenv("LIVE_BINANCE_TEST") == "true",
        )
        val client = createSharedHttpClient()
        try {
            val source = BinanceRestSource(
                client = client,
                json = sharedNetworkJson,
                clock = clock,
            )

            val candles = source.candles(Interval.ONE_DAY)
            assertTrue(candles.isNotEmpty())
            assertTrue(candles.zipWithNext().all { (a, b) -> a.openTime <= b.openTime })

            val ticker = source.statistics()
            assertTrue(ticker.changePercent.toString().isNotEmpty())
        } finally {
            client.close()
        }
    }

    /**
     * The partial-book stream is the order book's only source: a schema change here must fail this
     * check rather than silently freeze the panel the way the original `depthUpdate` parser did.
     */
    @Test
    fun partialBookStreamRemainsCompatible() = runTest {
        assumeTrue(
            "Set LIVE_BINANCE_TEST=true to run the live contract test",
            System.getenv("LIVE_BINANCE_TEST") == "true",
        )
        val client = createSharedHttpClient()
        try {
            val source = BinanceOrderBookSource(
                client = client,
                parser = BinanceOrderBookParser(sharedNetworkJson),
                clock = clock,
                foreground = flowOf(true),
            )

            val first = withContext(Dispatchers.Default) {
                withTimeout(30.seconds) {
                    source.orderBook().filterIsInstance<OrderBookUpdate.Snapshot>().first()
                }
            }

            assertTrue(first.orderBook.bids.isNotEmpty())
            assertTrue(first.orderBook.asks.isNotEmpty())
            assertTrue(first.orderBook.bids.first().price < first.orderBook.asks.first().price)
        } finally {
            client.close()
        }
    }
}
