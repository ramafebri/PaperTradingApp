package org.trading.project.integration

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.trading.project.data.market.BinanceRestSource
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval

class BinanceRestIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val clock = MutableClock()

    @Test
    fun klinesTickerAndDepthAreMappedFromThePublicEndpoints() = runTest {
        val candle = cachedCandle(Interval.ONE_DAY, 1)
        val requests = mutableListOf<CapturedRequest>()
        val client = HttpClient(MockEngine { request ->
            requests += CapturedRequest(
                path = request.url.encodedPath,
                symbol = request.url.parameters["symbol"],
                interval = request.url.parameters["interval"],
                limit = request.url.parameters["limit"],
            )
            when (request.url.encodedPath) {
                "/api/v3/klines" -> respondJson(klinesJson(listOf(candle)))
                "/api/v3/ticker/24hr" -> respondJson(
                    """{"symbol":"BTCUSDT","priceChangePercent":"2.53","highPrice":"51234.50",""" +
                        """"lowPrice":"49876.10","volume":"12841.48","quoteVolume":"659000000"}""",
                )
                "/api/v3/depth" -> respondJson(
                    """{"lastUpdateId":101,"bids":[["50000","1.25"],["49999","0.5"]],"asks":[["50001","2"],["50002","0.25"]]}""",
                )
                else -> respondJson("{}", HttpStatusCode.NotFound)
            }
        }) {
            install(ContentNegotiation) { json(json) }
        }
        val source = BinanceRestSource(client, json, clock)

        val candles = source.candles(Interval.ONE_DAY)
        val ticker = source.statistics()
        val orderBook = source.orderBookSnapshot(limit = 20)

        assertEquals(listOf(candle), candles)
        assertEquals(Decimal.parse("2.53"), ticker.changePercent)
        assertEquals(Decimal.parse("51234.50"), ticker.high)
        assertEquals(Decimal.parse("49876.10"), ticker.low)
        assertEquals(Decimal.parse("12841.48"), ticker.baseVolume)
        assertEquals(Decimal.parse("659000000"), ticker.quoteVolume)
        assertEquals(TEST_NOW, ticker.updatedAt)
        assertEquals(101L, orderBook.lastUpdateId)
        assertEquals(Decimal.parse("50000"), orderBook.bids.first().price)
        assertEquals(Decimal.parse("50001"), orderBook.asks.first().price)

        assertEquals(
            listOf("/api/v3/klines", "/api/v3/ticker/24hr", "/api/v3/depth"),
            requests.map { it.path },
        )
        assertTrue(requests.all { it.symbol == "BTCUSDT" })
        assertEquals("1d", requests.first().interval)
        assertEquals("500", requests.first().limit)
        assertEquals("20", requests.last().limit)
        assertTrue(requests.none { it.path.contains("order", ignoreCase = true) })
    }

    @Test
    fun statisticsRejectsATickerMissingTheVolumeFigures() = runTest {
        val source = sourceReturning(
            """{"symbol":"BTCUSDT","priceChangePercent":"2.53","highPrice":"51234.50","lowPrice":"49876.10","volume":"12841.48"}""",
        )

        assertFailsWith<IllegalStateException> { source.statistics() }
    }

    @Test
    fun statisticsRejectsAHighBelowTheLow() = runTest {
        val source = sourceReturning(
            """{"symbol":"BTCUSDT","priceChangePercent":"2.53","highPrice":"100.00","lowPrice":"200.00","volume":"1.00","quoteVolume":"150.00"}""",
        )

        assertFailsWith<IllegalArgumentException> { source.statistics() }
    }

    private fun sourceReturning(payload: String): BinanceRestSource {
        val client = HttpClient(MockEngine { respondJson(payload) }) {
            install(ContentNegotiation) { json(json) }
        }
        return BinanceRestSource(client, json, clock)
    }

    private fun MockRequestHandleScope.respondJson(
        content: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ) = respond(
        content = content,
        status = status,
        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
    )

    private fun klinesJson(candles: List<org.trading.project.domain.model.Candle>): String =
        candles.joinToString(prefix = "[", postfix = "]") { candle ->
            val open = candle.openTime.toEpochMilliseconds()
            val close = candle.closeTime.toEpochMilliseconds()
            """[$open,"${candle.open}","${candle.high}","${candle.low}","${candle.close}","${candle.volume}",$close]"""
        }

    private data class CapturedRequest(
        val path: String,
        val symbol: String?,
        val interval: String?,
        val limit: String?,
    )
}
