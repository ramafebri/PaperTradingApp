package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.model.OrderBookState

class OrderBookStalenessTest {

    private val ready = OrderBookState.Ready(
        OrderBook(
            bids = emptyList(),
            asks = emptyList(),
            lastUpdateId = 1,
            receivedAt = Instant.fromEpochMilliseconds(0),
        ),
    )

    @Test
    fun keepsAReadyBookUpToTheThreshold() {
        assertEquals(ready, bookStateAfterSilence(ORDER_BOOK_STALE_AFTER, ready))
        assertEquals(ready, bookStateAfterSilence(ORDER_BOOK_STALE_AFTER - 1.seconds, ready))
    }

    @Test
    fun reportsASilentStreamAsAnError() {
        assertEquals(
            OrderBookState.Error("Order book is not updating"),
            bookStateAfterSilence(ORDER_BOOK_STALE_AFTER + 1.seconds, ready),
        )
    }

    @Test
    fun leavesLoadingAndFailedStatesUntouched() {
        assertEquals(
            OrderBookState.Loading,
            bookStateAfterSilence(ORDER_BOOK_STALE_AFTER * 10, OrderBookState.Loading),
        )
        val failed = OrderBookState.Error("Order book is not updating")
        assertEquals(failed, bookStateAfterSilence(ORDER_BOOK_STALE_AFTER * 10, failed))
    }
}
