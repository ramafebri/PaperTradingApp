package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.PriceAvailability
import org.trading.project.session.AppIntent

class MarketOrderSessionIntegrationTest {

    @Test
    fun freshTickThenBuyCommitsToStoreAndDatabase() = sessionTest { harness, database ->
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live price", detail = { harness.state.value.marketDiagnostics() }) {
            harness.state.value.priceAvailability == PriceAvailability.LIVE
        }

        harness.dispatch(AppIntent.AmountChanged("1000"))
        harness.dispatch(AppIntent.SubmitOrder)

        awaitUntil("committed fill", detail = { harness.state.value.marketDiagnostics() }) {
            harness.state.value.ledger.size == 1
        }
        awaitUntil("wallet update", detail = {
            harness.state.value.marketDiagnostics()
        }) {
            harness.state.value.wallet?.revision == 1L
        }

        assertEquals(1, harness.state.value.ledger.size)
        assertWallet(database.db, usd = "9000", btc = "0.02", costBasis = "1000", realizedPnl = "0", revision = 1)
        assertEquals(1, tradeCount(database.db))
    }

    @Test
    fun freshTickThenSellCommitsToStoreAndDatabase() = sessionTest { harness, database ->
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live price", detail = { harness.state.value.marketDiagnostics() }) {
            harness.state.value.priceAvailability == PriceAvailability.LIVE
        }

        harness.dispatch(AppIntent.AmountChanged("10000"))
        harness.dispatch(AppIntent.SubmitOrder)
        awaitUntil("buy fill", detail = { harness.state.value.marketDiagnostics() }) {
            harness.state.value.ledger.size == 1
        }

        harness.dispatch(AppIntent.SelectSide(OrderSide.SELL))
        harness.dispatch(AppIntent.AmountChanged("0.1"))
        harness.dispatch(AppIntent.SubmitOrder)

        awaitUntil("sell fill", detail = { harness.state.value.marketDiagnostics() }) {
            harness.state.value.ledger.size == 2
        }
        awaitUntil("wallet update", detail = {
            harness.state.value.marketDiagnostics()
        }) {
            harness.state.value.wallet?.revision == 2L
        }

        assertEquals(2, harness.state.value.ledger.size)
        assertWallet(database.db, usd = "5000", btc = "0.1", costBasis = "5000", realizedPnl = "0", revision = 2)
        assertEquals(2, tradeCount(database.db))
    }

    @Test
    fun submissionWithoutAFreshTickIsRejectedAndLeavesDatabaseUntouched() = sessionTest { harness, database ->
        harness.dispatch(AppIntent.AmountChanged("1000"))
        harness.dispatch(AppIntent.SubmitOrder)

        awaitUntil("rejection message") { harness.state.value.message != null }

        assertNull(harness.state.value.lastFill)
        assertEquals(0, tradeCount(database.db))
        assertWallet(database.db, usd = "10000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 0)
    }
}
