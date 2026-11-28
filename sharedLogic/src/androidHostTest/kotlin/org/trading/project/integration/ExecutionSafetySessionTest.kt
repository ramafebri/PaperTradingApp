package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.trading.project.domain.model.PriceAvailability
import org.trading.project.session.AppIntent

class ExecutionSafetySessionTest {

    @Test
    fun staleTickRejectsSubmissionAndLeavesDatabaseUntouched() = sessionTest { harness, database ->
        harness.emitConnected(1)
        harness.emitTick("50000", mark = staleMark())
        awaitUntil("retained stale quote") { harness.state.value.displayQuote != null }
        assertNull(harness.state.value.livePrice)
        assertEquals(PriceAvailability.STALE, harness.state.value.priceAvailability)

        harness.dispatch(AppIntent.AmountChanged("1000"))
        harness.dispatch(AppIntent.SubmitOrder)
        awaitUntil("rejection message") { harness.state.value.message != null }

        assertNull(harness.state.value.lastFill)
        assertEquals(0, tradeCount(database.db))
        assertWallet(database.db, usd = "10000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 0)
    }

    @Test
    fun disconnectRejectsSubmissionUntilANewTickArrives() = sessionTest { harness, database ->
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live price") { harness.state.value.priceAvailability == PriceAvailability.LIVE }

        harness.emitDisconnected()
        awaitUntil("disconnected state") { !harness.state.value.connected && harness.state.value.livePrice == null }

        harness.dispatch(AppIntent.AmountChanged("1000"))
        harness.dispatch(AppIntent.SubmitOrder)
        awaitUntil("rejection message") { harness.state.value.message != null }

        assertEquals(0, tradeCount(database.db))
        assertWallet(database.db, usd = "10000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 0)
    }

    @Test
    fun backgroundingRejectsSubmission() = sessionTest { harness, database ->
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live price") { harness.state.value.priceAvailability == PriceAvailability.LIVE }

        harness.setForeground(false)
        awaitUntil("background state") { !harness.state.value.foreground && harness.state.value.livePrice == null }

        harness.dispatch(AppIntent.AmountChanged("1000"))
        harness.dispatch(AppIntent.SubmitOrder)
        awaitUntil("rejection message") { harness.state.value.message != null }

        assertEquals(0, tradeCount(database.db))
        assertWallet(database.db, usd = "10000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 0)
    }

    @Test
    fun aNewWebSocketSessionRequiresANewTickBeforeExecution() = sessionTest { harness, database ->
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live price") { harness.state.value.priceAvailability == PriceAvailability.LIVE }

        harness.emitConnected(2)
        awaitUntil("new session without price") { harness.state.value.livePrice == null }

        harness.dispatch(AppIntent.AmountChanged("1000"))
        harness.dispatch(AppIntent.SubmitOrder)
        awaitUntil("rejection message") { harness.state.value.message != null }

        assertEquals(0, tradeCount(database.db))
        assertWallet(database.db, usd = "10000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 0)
    }

    @Test
    fun freshTickAfterReconnectRestoresExecution() = sessionTest { harness, database ->
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live price") { harness.state.value.priceAvailability == PriceAvailability.LIVE }

        harness.emitConnected(2)
        awaitUntil("new session without price") { harness.state.value.livePrice == null }
        harness.dispatch(AppIntent.AmountChanged("1000"))
        harness.dispatch(AppIntent.SubmitOrder)
        awaitUntil("first rejection") { harness.state.value.message != null }

        harness.emitTick("50000", sessionId = 2, tickId = 2)
        awaitUntil("fresh price in new session") { harness.state.value.priceAvailability == PriceAvailability.LIVE }
        harness.dispatch(AppIntent.DismissMessage)
        harness.dispatch(AppIntent.SubmitOrder)

        awaitUntil("committed fill") { harness.state.value.ledger.size == 1 }
        assertWallet(database.db, usd = "9000", btc = "0.02", costBasis = "1000", realizedPnl = "0", revision = 1)
        assertEquals(1, tradeCount(database.db))
    }
}
