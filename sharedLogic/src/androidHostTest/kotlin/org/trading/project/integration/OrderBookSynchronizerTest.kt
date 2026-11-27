package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.trading.project.data.market.DepthUpdate
import org.trading.project.data.market.OrderBookSyncResult
import org.trading.project.data.market.OrderBookSynchronizer
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.model.OrderBookLevel

class OrderBookSynchronizerTest {

    @Test
    fun buffersUntilSequenceMatchesSnapshotThenEmitsInOrder() {
        val synchronizer = OrderBookSynchronizer(snapshot(lastUpdateId = 100))

        val before = synchronizer.onUpdate(update(first = 103, final = 104))
        val second = synchronizer.onUpdate(update(first = 101, final = 102))

        assertTrue(before is OrderBookSyncResult.Updates && before.updates.isEmpty())
        val synced = second as OrderBookSyncResult.Updates
        assertEquals(listOf(101L, 103L), synced.updates.map { it.firstUpdateId })
        assertEquals(listOf(102L, 104L), synced.updates.map { it.finalUpdateId })
        assertTrue(synchronizer.isSynchronized)
    }

    @Test
    fun reportsGapAfterTheStreamIsSynchronized() {
        val synchronizer = OrderBookSynchronizer(snapshot(lastUpdateId = 100))
        synchronizer.onUpdate(update(first = 101, final = 102))

        val gap = synchronizer.onUpdate(update(first = 110, final = 112))

        assertTrue(gap is OrderBookSyncResult.Gap)
    }

    @Test
    fun ignoresUpdatesAlreadyCoveredByTheSnapshot() {
        val synchronizer = OrderBookSynchronizer(snapshot(lastUpdateId = 100))
        synchronizer.onUpdate(update(first = 101, final = 102))

        val stale = synchronizer.onUpdate(update(first = 101, final = 102))

        val updates = stale as OrderBookSyncResult.Updates
        assertTrue(updates.updates.isEmpty())
        assertFalse(!synchronizer.isSynchronized)
    }

    private fun snapshot(lastUpdateId: Long) = OrderBook(
        bids = listOf(OrderBookLevel(Decimal.parse("50000"), Decimal.ONE)),
        asks = listOf(OrderBookLevel(Decimal.parse("50001"), Decimal.ONE)),
        lastUpdateId = lastUpdateId,
        receivedAt = TEST_NOW,
    )

    private fun update(first: Long, final: Long) = DepthUpdate(
        eventTime = TEST_NOW.toEpochMilliseconds(),
        firstUpdateId = first,
        finalUpdateId = final,
        bids = listOf(OrderBookLevel(Decimal.parse("49999"), Decimal.ONE)),
        asks = emptyList(),
    )
}
