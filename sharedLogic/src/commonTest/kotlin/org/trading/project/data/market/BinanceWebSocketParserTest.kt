package org.trading.project.data.market

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import org.trading.project.domain.model.SystemMonotonicClock

class BinanceWebSocketParserTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val receivedAt: Instant = Instant.fromEpochMilliseconds(OPEN_TIME_MS + 1_000)

    @Test
    fun acceptsIntraMinuteCandleUpdates() {
        val parser = BinanceWebSocketParser(json, SystemMonotonicClock)
        val session = parser.startSession()

        val first = parser.parse(klineEvent(eventAt = 1_000, close = "57945.86", high = "57950.00", volume = "1.25"), receivedAt)
        val second = parser.parse(klineEvent(eventAt = 2_000, close = "57950.25", high = "57951.00", volume = "2.50"), receivedAt)

        assertNotNull(first)
        assertEquals(session, first.sessionId)
        assertEquals("57945.86", first.price.toPlainString())
        assertNotNull(second)
        assertEquals("57950.25", second.price.toPlainString())
        assertEquals(first.tickId + 1, second.tickId)
    }

    @Test
    fun acceptsFirstTickOfNextMinute() {
        val parser = BinanceWebSocketParser(json, SystemMonotonicClock)
        parser.startSession()

        assertNotNull(parser.parse(klineEvent(eventAt = 1_000, close = "57945.86", high = "57950.00", volume = "1.25"), receivedAt))
        val next = parser.parse(
            klineEvent(eventAt = 61_000, openTimeMs = OPEN_TIME_MS + 60_000, close = "57952.55", high = "57953.00", volume = "0.75"),
            receivedAt,
        )

        assertNotNull(next)
        assertEquals("57952.55", next.price.toPlainString())
    }

    @Test
    fun ignoresExactDuplicateEvent() {
        val parser = BinanceWebSocketParser(json, SystemMonotonicClock)
        parser.startSession()
        val payload = klineEvent(eventAt = 1_000, close = "57945.86", high = "57950.00", volume = "1.25")

        assertNotNull(parser.parse(payload, receivedAt))
        assertNull(parser.parse(payload, receivedAt))
    }

    @Test
    fun ignoresOlderEvent() {
        val parser = BinanceWebSocketParser(json, SystemMonotonicClock)
        parser.startSession()

        assertNotNull(parser.parse(klineEvent(eventAt = 2_000, close = "57945.86", high = "57950.00", volume = "1.25"), receivedAt))
        assertNull(parser.parse(klineEvent(eventAt = 1_000, close = "57946.00", high = "57950.00", volume = "1.50"), receivedAt))
    }

    private fun klineEvent(
        eventAt: Long,
        close: String,
        high: String,
        volume: String,
        openTimeMs: Long = OPEN_TIME_MS,
        open: String = "57945.00",
        low: String = "57940.00",
    ): String {
        val closeTimeMs = openTimeMs + 59_999
        return """
            {
              "e": "kline",
              "E": $eventAt,
              "s": "BTCUSDT",
              "k": {
                "t": $openTimeMs,
                "T": $closeTimeMs,
                "s": "BTCUSDT",
                "i": "1m",
                "o": "$open",
                "c": "$close",
                "h": "$high",
                "l": "$low",
                "v": "$volume",
                "x": false
              }
            }
        """.trimIndent()
    }

    companion object {
        private const val OPEN_TIME_MS = 1_700_000_040_000L
    }
}
