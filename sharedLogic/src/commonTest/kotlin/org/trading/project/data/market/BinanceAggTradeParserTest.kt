package org.trading.project.data.market

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.SystemMonotonicClock

class BinanceAggTradeParserTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val receivedAt: Instant = Instant.fromEpochMilliseconds(EVENT_TIME_MS + 5)

    @Test
    fun acceptsValidAggTradeEvent() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        val session = parser.startSession()

        val tick = parser.parse(aggTradeEvent(tradeId = 100, price = "57945.86"), receivedAt)

        assertNotNull(tick)
        assertEquals(session, tick.sessionId)
        assertEquals(100, tick.tradeId)
        assertEquals("57945.86", tick.price.toPlainString())
        assertEquals("0.001", tick.quantity.toPlainString())
        assertEquals(false, tick.isBuyerMaker)
        assertEquals(0, Decimal.parse("57.94586").compareTo(tick.quoteAmount), "Quote amount")
        assertEquals(OrderSide.BUY, tick.takerSide)
        assertEquals(EVENT_TIME_MS, tick.eventAt.toEpochMilliseconds())
    }

    @Test
    fun mapsBuyerMakerToSellingTaker() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()

        val tick = parser.parse(
            aggTradeEvent(tradeId = 100, price = "57945.86", makerFlag = "true"),
            receivedAt,
        )

        assertNotNull(tick)
        assertEquals(true, tick.isBuyerMaker)
        assertEquals(OrderSide.SELL, tick.takerSide)
    }

    @Test
    fun rejectsNonPositiveQuantity() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()

        assertNull(parser.parse(aggTradeEvent(tradeId = 100, price = "57945.86", quantity = "0"), receivedAt))
        assertNull(parser.parse(aggTradeEvent(tradeId = 101, price = "57945.86", quantity = "-0.5"), receivedAt))
    }

    @Test
    fun rejectsMissingOrNonBooleanMakerFlag() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()

        assertNull(
            parser.parse(
                """{"e":"aggTrade","E":$EVENT_TIME_MS,"s":"BTCUSDT","a":100,"p":"57945.86","q":"0.001"}""",
                receivedAt,
            ),
        )
        assertNull(parser.parse(aggTradeEvent(tradeId = 101, price = "57945.86", makerFlag = """"X""""), receivedAt))
    }

    @Test
    fun dropsDuplicateTradeId() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()
        val payload = aggTradeEvent(tradeId = 100, price = "57945.86")

        assertNotNull(parser.parse(payload, receivedAt))
        assertNull(parser.parse(payload, receivedAt))
    }

    @Test
    fun dropsStaleTradeId() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()

        assertNotNull(parser.parse(aggTradeEvent(tradeId = 101, price = "57946.00"), receivedAt))
        assertNull(parser.parse(aggTradeEvent(tradeId = 100, price = "57945.86"), receivedAt))
    }

    @Test
    fun rejectsWrongSymbol() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()

        assertNull(parser.parse(aggTradeEvent(tradeId = 100, price = "57945.86", symbol = "ETHUSDT"), receivedAt))
    }

    @Test
    fun rejectsWrongEventType() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()

        assertNull(parser.parse(aggTradeEvent(tradeId = 100, price = "57945.86", eventType = "trade"), receivedAt))
    }

    @Test
    fun rejectsNonPositivePrice() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()

        assertNull(parser.parse(aggTradeEvent(tradeId = 100, price = "0"), receivedAt))
        assertNull(parser.parse(aggTradeEvent(tradeId = 100, price = "-1.5"), receivedAt))
    }

    @Test
    fun rejectsMalformedPayload() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()

        assertNull(parser.parse("not json", receivedAt))
        assertNull(parser.parse("""{"e":"aggTrade"}""", receivedAt))
    }

    @Test
    fun sessionResetClearsDedupState() {
        val parser = BinanceAggTradeParser(json, SystemMonotonicClock)
        parser.startSession()
        assertNotNull(parser.parse(aggTradeEvent(tradeId = 100, price = "57945.86"), receivedAt))

        parser.startSession()
        assertNotNull(parser.parse(aggTradeEvent(tradeId = 100, price = "57945.86"), receivedAt))
    }

    private fun aggTradeEvent(
        tradeId: Long,
        price: String,
        symbol: String = "BTCUSDT",
        eventType: String = "aggTrade",
        eventAt: Long = EVENT_TIME_MS,
        quantity: String = "0.001",
        makerFlag: String = "false",
    ): String = """
        {
          "e": "$eventType",
          "E": $eventAt,
          "s": "$symbol",
          "a": $tradeId,
          "p": "$price",
          "q": "$quantity",
          "f": 100,
          "l": 105,
          "T": $eventAt,
          "m": $makerFlag
        }
    """.trimIndent()

    companion object {
        private const val EVENT_TIME_MS = 1_700_000_040_000L
    }
}
