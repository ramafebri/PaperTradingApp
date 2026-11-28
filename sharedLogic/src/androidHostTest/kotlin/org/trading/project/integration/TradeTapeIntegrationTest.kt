package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.trading.project.session.AppUiState

/** The Market screen tape: what the session keeps from the aggTrade stream and when it drops it. */
class TradeTapeIntegrationTest {

    @Test
    fun tapePrependsNewPrintsNewestFirstAndStopsAtTheLimit() = sessionTest { harness, _ ->
        awaitUntil("trade stream subscribed") { harness.tradeFeed.activeCollectors > 0 }
        harness.emitTradeConnected()

        repeat(AppUiState.TRADE_TAPE_LIMIT + 5) { index ->
            harness.emitTradeTick(price = "${50_000 + index}")
        }

        awaitUntil("tape filled") {
            harness.state.value.recentTrades.size == AppUiState.TRADE_TAPE_LIMIT
        }

        val tape = harness.state.value.recentTrades
        assertEquals(AppUiState.TRADE_TAPE_LIMIT, tape.size)
        assertEquals((AppUiState.TRADE_TAPE_LIMIT + 5).toLong(), tape.first().tradeId)
        assertEquals(6L, tape.last().tradeId)
        assertEquals("50024", tape.first().price.toPlainString())
        assertTrue(harness.state.value.tradesConnected)
    }

    @Test
    fun tapeKeepsPrintsArrivingWithoutAKlineSnapshot() = sessionTest(foreground = false) { harness, _ ->
        awaitUntil("trade stream subscribed") { harness.tradeFeed.activeCollectors > 0 }

        harness.emitTradeTick(price = "49000")

        awaitUntil("print recorded") { harness.state.value.recentTrades.size == 1 }
        assertEquals("49000", harness.state.value.recentTrades.single().price.toPlainString())
    }

    @Test
    fun disconnectClearsTheTapeAndTheLiveFlag() = sessionTest { harness, _ ->
        awaitUntil("trade stream subscribed") { harness.tradeFeed.activeCollectors > 0 }
        harness.emitTradeConnected()
        harness.emitTradeTick(price = "49000")
        harness.emitTradeTick(price = "49010")

        awaitUntil("prints recorded") { harness.state.value.recentTrades.size == 2 }
        assertTrue(harness.state.value.tradesConnected)

        harness.emitTradeDisconnected()

        awaitUntil("tape cleared") { harness.state.value.recentTrades.isEmpty() }
        assertFalse(harness.state.value.tradesConnected)

        harness.emitTradeConnected()
        awaitUntil("reconnected") { harness.state.value.tradesConnected }

        assertTrue(
            harness.state.value.recentTrades.isEmpty(),
            "A new session must not resurrect prints from the previous one",
        )
    }
}
