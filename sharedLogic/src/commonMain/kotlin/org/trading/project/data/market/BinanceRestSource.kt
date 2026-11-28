package org.trading.project.data.market

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.model.OrderBookLevel
import org.trading.project.domain.model.TRADING_SYMBOL
import org.trading.project.domain.model.TickerStatistics
import org.trading.project.domain.port.CandleRemoteSource
import org.trading.project.domain.port.TickerRemoteSource
import org.trading.project.domain.port.WallClock

class BinanceRestSource(
    private val client: HttpClient,
    private val json: Json,
    private val clock: WallClock,
) : CandleRemoteSource, TickerRemoteSource {
    override suspend fun candles(interval: Interval): List<Candle> {
        val payload = client.get("$BASE_URL/api/v3/klines") {
            parameter("symbol", TRADING_SYMBOL)
            parameter("interval", interval.code)
            parameter("limit", 500)
        }.body<String>()
        val rows = json.parseToJsonElement(payload) as? JsonArray ?: error("Invalid candle response")
        return CandleValidator.completeResponse(rows.map { mapCandle(it, interval) }, interval)
    }

    override suspend fun statistics(): TickerStatistics {
        val payload = client.get("$BASE_URL/api/v3/ticker/24hr") {
            parameter("symbol", TRADING_SYMBOL)
        }.body<JsonObject>()
        require(payload["symbol"]?.jsonPrimitive?.content == TRADING_SYMBOL)
        fun decimal(name: String): Decimal {
            val raw = (payload[name] as? JsonPrimitive)?.contentOrNull ?: error("Missing $name")
            return Decimal.parse(raw)
        }
        return TickerStatistics(
            changePercent = decimal("priceChangePercent"),
            high = decimal("highPrice"),
            low = decimal("lowPrice"),
            baseVolume = decimal("volume"),
            quoteVolume = decimal("quoteVolume"),
            updatedAt = clock.now(),
        )
    }

    suspend fun orderBookSnapshot(limit: Int = 20): OrderBook {
        val payload = client.get("$BASE_URL/api/v3/depth") {
            parameter("symbol", TRADING_SYMBOL)
            parameter("limit", limit)
        }.body<JsonObject>()
        
        val lastUpdateId = payload["lastUpdateId"]?.jsonPrimitive?.content?.toLongOrNull() 
            ?: error("Missing lastUpdateId")
        val bids = parseOrderBookLevels(payload["bids"] as? JsonArray)
        val asks = parseOrderBookLevels(payload["asks"] as? JsonArray)
        
        return OrderBook(
            bids = bids,
            asks = asks,
            lastUpdateId = lastUpdateId,
            receivedAt = clock.now(),
        )
    }

    private fun parseOrderBookLevels(array: JsonArray?): List<OrderBookLevel> {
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

    private fun mapCandle(element: kotlinx.serialization.json.JsonElement, interval: Interval): Candle {
        val row = element as? JsonArray ?: error("Invalid candle row")
        require(row.size >= 7)
        fun decimal(index: Int) = Decimal.parse(row[index].jsonPrimitive.content)
        fun instant(index: Int) = Instant.fromEpochMilliseconds(row[index].jsonPrimitive.content.toLong())
        return Candle(
            openTime = instant(0),
            open = decimal(1),
            high = decimal(2),
            low = decimal(3),
            close = decimal(4),
            volume = decimal(5),
            closeTime = instant(6),
        ).also { CandleValidator.validate(it, interval) }
    }

    companion object {
        const val BASE_URL = "https://data-api.binance.vision"
    }
}
