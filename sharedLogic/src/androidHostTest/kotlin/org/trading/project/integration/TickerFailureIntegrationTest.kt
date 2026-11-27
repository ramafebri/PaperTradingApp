package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertTrue
import org.trading.project.domain.model.PriceAvailability
import org.trading.project.session.AppIntent

class TickerFailureIntegrationTest {

    @Test
    fun tickerFailureMarksOnlyTickerStaleAndTradingStillWorks() {
        val ticker = TestTickerSource(fail = true)
        sessionTest(tickerSource = ticker) { harness, database ->
            awaitUntil("ticker marked stale") { harness.state.value.tickerStale }
            assertTrue(ticker.calls > 0)

            harness.emitConnected(1)
            harness.emitTick("50000")
            awaitUntil("live price") {
                harness.state.value.priceAvailability == PriceAvailability.LIVE
            }
            assertTrue(harness.state.value.tickerStale)
            assertTrue(harness.state.value.canSubmitOrder.not())

            harness.dispatch(AppIntent.AmountChanged("1000"))
            assertTrue(harness.state.value.canSubmitOrder)
            harness.dispatch(AppIntent.SubmitOrder)

            awaitUntil("committed fill") { harness.state.value.ledger.size == 1 }
            assertWallet(database.db, usd = "9000", btc = "0.02", costBasis = "1000", realizedPnl = "0", revision = 1)
            assertTrue(tradeCount(database.db) == 1)
        }
    }
}
