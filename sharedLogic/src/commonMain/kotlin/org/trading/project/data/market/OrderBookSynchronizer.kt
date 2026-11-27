package org.trading.project.data.market

import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.port.OrderBookUpdate

sealed interface OrderBookSyncResult {
    data class Updates(val updates: List<OrderBookUpdate.Delta>) : OrderBookSyncResult
    data object Gap : OrderBookSyncResult
}

/**
 * Reconciles Binance depth updates with a REST snapshot.
 *
 * Updates received before the first matching sequence are buffered. Once the
 * stream is synchronized, a sequence gap is reported so the caller can discard
 * the local book and fetch a new snapshot.
 */
class OrderBookSynchronizer(snapshot: OrderBook) {
    private val buffered = mutableListOf<DepthUpdate>()
    private var lastUpdateId = snapshot.lastUpdateId

    var isSynchronized: Boolean = false
        private set

    fun onUpdate(update: DepthUpdate): OrderBookSyncResult {
        if (!isSynchronized) {
            buffered += update
            val syncIndex = buffered.indexOfFirst {
                it.firstUpdateId <= lastUpdateId + 1 && it.finalUpdateId >= lastUpdateId + 1
            }
            if (syncIndex < 0) return OrderBookSyncResult.Updates(emptyList())

            val updates = mutableListOf<OrderBookUpdate.Delta>()
            var nextExpected = lastUpdateId + 1
            for (candidate in buffered.sortedBy { it.firstUpdateId }) {
                if (candidate.finalUpdateId < nextExpected) continue
                if (candidate.firstUpdateId > nextExpected) {
                    buffered.clear()
                    isSynchronized = true
                    return OrderBookSyncResult.Gap
                }
                updates += candidate.toDelta()
                nextExpected = candidate.finalUpdateId + 1
                lastUpdateId = candidate.finalUpdateId
            }
            isSynchronized = true
            buffered.clear()
            return OrderBookSyncResult.Updates(updates)
        }

        if (update.firstUpdateId > lastUpdateId + 1) return OrderBookSyncResult.Gap
        if (update.finalUpdateId <= lastUpdateId) return OrderBookSyncResult.Updates(emptyList())

        lastUpdateId = update.finalUpdateId
        return OrderBookSyncResult.Updates(listOf(update.toDelta()))
    }
}

private fun DepthUpdate.toDelta() = OrderBookUpdate.Delta(
    bids = bids,
    asks = asks,
    firstUpdateId = firstUpdateId,
    finalUpdateId = finalUpdateId,
)
