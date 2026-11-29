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
    fun eachSnapshotReplacesTheWholeBookAndDisconnectClearsIt() = sessionTest { harness, _ ->
        harness.emitOrderBook(
            OrderBookUpdate.Snapshot(
                book(
                    lastUpdateId = 100,
                    bids = listOf("50000" to "1", "49999" to "2"),
                    asks = listOf("50001" to "1", "50002" to "4"),
                ),
            ),
        )
        awaitUntil("first snapshot") {
            val state = harness.state.value.orderBookState
            state is OrderBookState.Ready && state.orderBook.lastUpdateId == 100L
        }
        val initial = harness.state.value.orderBookState as OrderBookState.Ready
        assertEquals(listOf("50000", "49999"), initial.orderBook.bids.map { it.price.toPlainString() })

        // A partial-book frame is the complete top of book: the level it omits must disappear and
        // the quantity it reports must replace the old one, never merge with it.
        harness.emitOrderBook(
            OrderBookUpdate.Snapshot(
                book(
                    lastUpdateId = 101,
                    bids = listOf("50000" to "0.25"),
                    asks = listOf("50001" to "3"),
                ),
            ),
        )
        awaitUntil("replacement") {
            val state = harness.state.value.orderBookState
            state is OrderBookState.Ready && state.orderBook.lastUpdateId == 101L
        }
        val replaced = harness.state.value.orderBookState as OrderBookState.Ready
        assertEquals(listOf("50000"), replaced.orderBook.bids.map { it.price.toPlainString() })
        assertEquals("0.25", replaced.orderBook.bids.first().quantity.toPlainString())
        assertEquals("3", replaced.orderBook.asks.single().quantity.toPlainString())

        harness.emitOrderBook(OrderBookUpdate.Disconnected)
        awaitUntil("disconnect") {
            harness.state.value.orderBookState == OrderBookState.Loading
        }
        assertTrue(harness.state.value.orderBookState == OrderBookState.Loading)
    }

    private fun book(
        lastUpdateId: Long,
        bids: List<Pair<String, String>>,
        asks: List<Pair<String, String>>,
    ) = OrderBook(
        bids = bids.map { (price, quantity) -> level(price, quantity) },
        asks = asks.map { (price, quantity) -> level(price, quantity) },
        lastUpdateId = lastUpdateId,
        receivedAt = TEST_NOW,
    )

    private fun level(price: String, quantity: String) =
        OrderBookLevel(Decimal.parse(price), Decimal.parse(quantity))
}
