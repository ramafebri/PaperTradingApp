package org.trading.project.data.market

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderBookLevel
import org.trading.project.domain.model.TRADING_SYMBOL

class BinanceOrderBookParser(
    private val json: Json,
) {
    fun parseDepthUpdate(payload: String): DepthUpdate? {
        val root = runCatching { 
            json.parseToJsonElement(payload) as? JsonObject 
        }.getOrNull() ?: return null
        return runCatching { mapDepthUpdate(root) }.getOrNull()
    }

    private fun mapDepthUpdate(root: JsonObject): DepthUpdate {
        val eventType = root["e"]?.jsonPrimitive?.content
        require(eventType == "depthUpdate") { "Invalid event type: $eventType" }
        
        val symbol = root["s"]?.jsonPrimitive?.content
        require(symbol == TRADING_SYMBOL) { "Invalid symbol: $symbol" }
        
        return DepthUpdate(
            eventTime = root.getValue("E").jsonPrimitive.long,
            firstUpdateId = root.getValue("U").jsonPrimitive.long,
            finalUpdateId = root.getValue("u").jsonPrimitive.long,
            bids = parseLevels(root["b"] as? JsonArray),
            asks = parseLevels(root["a"] as? JsonArray),
        )
    }

    private fun parseLevels(array: JsonArray?): List<OrderBookLevel> {
        if (array == null) return emptyList()
        return array.mapNotNull { element ->
            val row = element as? JsonArray ?: return@mapNotNull null
            if (row.size < 2) return@mapNotNull null
            OrderBookLevel(
                price = Decimal.parse(row[0].jsonPrimitive.content),
                quantity = Decimal.parse(row[1].jsonPrimitive.content),
            )
        }
    }
}

data class DepthUpdate(
    val eventTime: Long,
    val firstUpdateId: Long,
    val finalUpdateId: Long,
    val bids: List<OrderBookLevel>,
    val asks: List<OrderBookLevel>,
)
