package org.trading.project.data.market

import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.MonotonicClock
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.TRADING_SYMBOL

class BinanceWebSocketParser(
    private val json: Json,
    private val clock: MonotonicClock,
) {
    private var sessionId: Long = 0
    private var lastEventAt = Long.MIN_VALUE
    private var lastOpenAt = Long.MIN_VALUE
    private var lastTickId = 0L
    private val eventsByOpenTime = mutableMapOf<Long, Candle>()

    fun sessionIdForConnection(): Long = sessionId

    fun startSession(): Long {
        sessionId++
        lastEventAt = Long.MIN_VALUE
        lastOpenAt = Long.MIN_VALUE
        eventsByOpenTime.clear()
        return sessionId
    }

    fun parse(payload: String, receivedAt: Instant): PriceSnapshot? {
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return null
        val event = runCatching { mapEvent(root) }.getOrNull() ?: return null
        if (event.eventAt < lastEventAt || event.candle.openTime.toEpochMilliseconds() < lastOpenAt) return null
        val openAt = event.candle.openTime.toEpochMilliseconds()
        val previous = eventsByOpenTime[openAt]
        if (previous == event.candle && event.eventAt <= lastEventAt) return null
        eventsByOpenTime[openAt] = event.candle
        lastEventAt = event.eventAt
        lastOpenAt = openAt
        lastTickId++
        return PriceSnapshot(
            price = event.candle.close,
            sourceAt = Instant.fromEpochMilliseconds(event.eventAt),
            receivedAt = receivedAt,
            freshnessMark = clock.markNow(),
            sessionId = sessionId,
            tickId = lastTickId,
            candle = event.candle,
        )
    }

    private fun mapEvent(root: JsonObject): WebSocketEvent {
        val data = root["k"]?.jsonObject ?: error("Missing kline")
        require(root["s"]?.jsonPrimitive?.content == TRADING_SYMBOL)
        require(data["s"]?.jsonPrimitive?.content == TRADING_SYMBOL)
        require(data["i"]?.jsonPrimitive?.content == Interval.ONE_MINUTE.code)
        val candle = Candle(
            openTime = Instant.fromEpochMilliseconds(data.getValue("t").jsonPrimitive.long),
            closeTime = Instant.fromEpochMilliseconds(data.getValue("T").jsonPrimitive.long),
            open = Decimal.parse(data.getValue("o").jsonPrimitive.content),
            high = Decimal.parse(data.getValue("h").jsonPrimitive.content),
            low = Decimal.parse(data.getValue("l").jsonPrimitive.content),
            close = Decimal.parse(data.getValue("c").jsonPrimitive.content),
            volume = Decimal.parse(data.getValue("v").jsonPrimitive.content),
        )
        CandleValidator.validate(candle, Interval.ONE_MINUTE)
        return WebSocketEvent(root.getValue("E").jsonPrimitive.long, candle)
    }

    private data class WebSocketEvent(val eventAt: Long, val candle: Candle)
}
