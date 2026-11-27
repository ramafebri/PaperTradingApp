package org.trading.project.data.market

import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.MonotonicClock
import org.trading.project.domain.model.TRADING_SYMBOL
import org.trading.project.domain.model.TradeTick

class BinanceAggTradeParser(
    private val json: Json,
    private val clock: MonotonicClock,
) {
    private var sessionId: Long = 0
    private var lastTradeId: Long = Long.MIN_VALUE

    fun startSession(): Long {
        sessionId++
        lastTradeId = Long.MIN_VALUE
        return sessionId
    }

    fun parse(payload: String, receivedAt: Instant): TradeTick? {
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return null
        val event = runCatching { mapEvent(root) }.getOrNull() ?: return null
        if (event.tradeId <= lastTradeId) return null
        lastTradeId = event.tradeId
        return TradeTick(
            price = event.price,
            eventAt = Instant.fromEpochMilliseconds(event.eventAt),
            receivedAt = receivedAt,
            freshnessMark = clock.markNow(),
            sessionId = sessionId,
            tradeId = event.tradeId,
        )
    }

    private fun mapEvent(root: JsonObject): AggTradeEvent {
        require(root["e"]?.jsonPrimitive?.content == EVENT_TYPE) { "Invalid event type" }
        require(root["s"]?.jsonPrimitive?.content == TRADING_SYMBOL) { "Invalid symbol" }
        val price = Decimal.parse(root.getValue("p").jsonPrimitive.content)
        require(price.isPositive()) { "Price must be positive" }
        return AggTradeEvent(
            eventAt = root.getValue("E").jsonPrimitive.long,
            tradeId = root.getValue("a").jsonPrimitive.long,
            price = price,
        )
    }

    private data class AggTradeEvent(val eventAt: Long, val tradeId: Long, val price: Decimal)

    companion object {
        private const val EVENT_TYPE = "aggTrade"
    }
}
