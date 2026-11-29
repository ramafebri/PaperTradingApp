package org.trading.project.data.market

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderBookLevel

/**
 * One partial-book frame: the complete top of book at [lastUpdateId].
 *
 * Partial-book streams (`@depth20`) publish a full snapshot per frame and carry no event type,
 * symbol or event time, so this is not a delta and there is no sequence to bridge.
 */
data class BookFrame(
    val lastUpdateId: Long,
    val bids: List<OrderBookLevel>,
    val asks: List<OrderBookLevel>,
)

class BinanceOrderBookParser(
    private val json: Json,
) {
    /**
     * Returns null for any frame that is not a usable book, so the caller keeps the last good one
     * rather than publishing a partially parsed book.
     */
    fun parseBookFrame(payload: String): BookFrame? {
        val root = runCatching { json.parseToJsonElement(payload) as? JsonObject }.getOrNull()
            ?: return null
        return runCatching { mapFrame(root) }.getOrNull()
    }

    private fun mapFrame(root: JsonObject): BookFrame {
        val lastUpdateId = root["lastUpdateId"]?.jsonPrimitive?.content?.toLongOrNull()
            ?: error("Missing lastUpdateId")
        val bids = mapSide(root["bids"] as? JsonArray, descending = true)
        val asks = mapSide(root["asks"] as? JsonArray, descending = false)
        require(bids.isNotEmpty() || asks.isNotEmpty()) { "Empty order book" }
        return BookFrame(
            lastUpdateId = lastUpdateId,
            bids = bids.take(MAX_LEVELS_PER_SIDE),
            asks = asks.take(MAX_LEVELS_PER_SIDE),
        )
    }

    /** Bids arrive descending and asks ascending; any other order means the frame is corrupt. */
    private fun mapSide(array: JsonArray?, descending: Boolean): List<OrderBookLevel> {
        val levels = array
            ?.map(::mapLevel)
            ?.filter { it.quantity.isPositive() }
            ?: error("Missing order book side")
        require(
            levels.zipWithNext().all { (first, second) ->
                if (descending) first.price > second.price else first.price < second.price
            },
        ) { "Order book side is not sorted" }
        return levels
    }

    private fun mapLevel(element: JsonElement): OrderBookLevel {
        val row = element as? JsonArray ?: error("Level is not a pair")
        require(row.size >= 2) { "Level pair is incomplete" }
        val price = Decimal.parse(row[0].jsonPrimitive.content)
        val quantity = Decimal.parse(row[1].jsonPrimitive.content)
        require(price.isPositive()) { "Level price must be positive" }
        require(!quantity.isNegative()) { "Level quantity must not be negative" }
        return OrderBookLevel(price = price, quantity = quantity)
    }

    companion object {
        /** Tied to the `@depth20` stream; the UI never asks for more than this per side. */
        internal const val MAX_LEVELS_PER_SIDE = 20
    }
}
