package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.model.OrderBookLevel
import org.trading.project.domain.model.OrderBookState
import org.trading.project.domain.port.OrderBookUpdate

class OrderBookIntegrationTest {

    @Test
    fun snapshotDeltasAndDisconnectDriveTheSessionOrderBookState() = sessionTest { harness, _ ->
        harness.emitOrderBook(
            OrderBookUpdate.Snapshot(
                OrderBook(
                    bids = listOf(level("50000", "1"), level("49999", "2")),
                    asks = listOf(level("50001", "1"), level("50002", "4")),
                    lastUpdateId = 100,
                    receivedAt = TEST_NOW,
                ),
            ),
        )
        awaitUntil("snapshot") { harness.state.value.orderBookState is OrderBookState.Ready }
        val initial = harness.state.value.orderBookState as OrderBookState.Ready
        assertEquals(listOf("50000", "49999"), initial.orderBook.bids.map { it.price.toPlainString() })

        harness.emitOrderBook(
            OrderBookUpdate.Delta(
                bids = listOf(level("49999", "0"), level("49998", "0.5")),
                asks = listOf(level("50001", "3")),
                firstUpdateId = 101,
                finalUpdateId = 102,
            ),
        )
        awaitUntil("delta applied") {
            val state = harness.state.value.orderBookState
            state is OrderBookState.Ready &&
                state.orderBook.lastUpdateId == 102L &&
                state.orderBook.bids.any { it.price == Decimal.parse("49998") }
        }
        val updated = harness.state.value.orderBookState as OrderBookState.Ready
        assertEquals(listOf("50000", "49998"), updated.orderBook.bids.map { it.price.toPlainString() })
        assertEquals("3", updated.orderBook.asks.first { it.price == Decimal.parse("50001") }.quantity.toPlainString())

        harness.emitOrderBook(OrderBookUpdate.Disconnected)
        awaitUntil("disconnect") { harness.state.value.orderBookState == OrderBookState.Loading }
        assertTrue(harness.state.value.orderBookState == OrderBookState.Loading)
    }

    private fun level(price: String, quantity: String) =
        OrderBookLevel(Decimal.parse(price), Decimal.parse(quantity))
}
