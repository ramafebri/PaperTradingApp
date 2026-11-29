package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant
import org.trading.project.domain.math.WalletTransition
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquityPoint
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.PriceAvailability
import org.trading.project.domain.model.Valuation
import org.trading.project.domain.port.EquitySeriesStore
import org.trading.project.session.AppIntent

class PortfolioValuationSessionTest {

    @Test
    fun disconnectKeepsTheLastValuationAsStaleAndDisablesTrading() = sessionTest { harness, _ ->
        harness.seedBtcPosition()
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live valuation", detail = { harness.state.value.valuationDiagnostics() }) {
            harness.state.value.portfolio?.valuation is Valuation.Live
        }

        harness.emitDisconnected()
        awaitUntil("stale valuation", detail = { harness.state.value.valuationDiagnostics() }) {
            harness.state.value.priceAvailability == PriceAvailability.STALE &&
                harness.state.value.portfolio?.valuation is Valuation.Stale
        }

        val wallet = harness.state.value.wallet!!
        val stale = assertIs<Valuation.Stale>(harness.state.value.portfolio?.valuation)
        assertEquals(0, stale.total.compareTo(wallet.totalUsd + wallet.totalBtc * Decimal.parse("50000")))
        assertNull(harness.state.value.livePrice)

        harness.dispatch(AppIntent.AmountChanged("100"))
        assertFalse(harness.state.value.canSubmitOrder)
    }

    @Test
    fun reconnectWithoutANewTickStaysStale() = sessionTest { harness, _ ->
        harness.seedBtcPosition()
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live valuation", detail = { harness.state.value.valuationDiagnostics() }) {
            harness.state.value.portfolio?.valuation is Valuation.Live
        }
        harness.emitDisconnected()
        awaitUntil("stale valuation", detail = { harness.state.value.valuationDiagnostics() }) {
            harness.state.value.portfolio?.valuation is Valuation.Stale
        }

        harness.emitConnected(2)
        awaitUntil("reconnected without a price") {
            harness.state.value.connected && harness.state.value.priceAvailability == PriceAvailability.STALE
        }
        assertIs<Valuation.Stale>(harness.state.value.portfolio?.valuation)
    }

    @Test
    fun firstTickOfANewSessionIsLiveImmediately() = sessionTest { harness, _ ->
        harness.seedBtcPosition()
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live valuation", detail = { harness.state.value.valuationDiagnostics() }) {
            harness.state.value.portfolio?.valuation is Valuation.Live
        }
        harness.emitDisconnected()
        awaitUntil("stale valuation", detail = { harness.state.value.valuationDiagnostics() }) {
            harness.state.value.portfolio?.valuation is Valuation.Stale
        }
        harness.emitConnected(2)

        harness.emitTick("60000", sessionId = 2)
        awaitUntil("live valuation in the new session", detail = {
            harness.state.value.valuationDiagnostics()
        }) {
            harness.state.value.priceAvailability == PriceAvailability.LIVE
        }

        assertIs<Valuation.Live>(harness.state.value.portfolio?.valuation)
    }

    @Test
    fun offlineCashOnlyWalletIsValuedExactlyWithoutAQuote() = sessionTest { harness, _ ->
        awaitUntil("wallet") { harness.state.value.wallet != null }

        val valuation = assertIs<Valuation.CashOnly>(harness.state.value.portfolio?.valuation)
        assertEquals(0, valuation.total.compareTo(Decimal.parse("10000")))
        assertEquals(0, valuation.unrealizedPnl.compareTo(Decimal.ZERO))

        harness.dispatch(AppIntent.AmountChanged("100"))
        assertFalse(harness.state.value.canSubmitOrder)
    }

    @Test
    fun equitySeriesOnlyReceivesALivePrice() {
        val store = RecordingEquitySeriesStore()
        sessionTest(equitySeriesStore = store) { harness, _ ->
            awaitUntil("initial rebuild") { store.rebuiltWith.isNotEmpty() }

            harness.emitConnected(1)
            harness.emitTick("50000")
            awaitUntil("rebuild with a live price") { store.rebuiltWith.any { it != null } }

            store.rebuiltWith.clear()
            harness.setForeground(false)
            awaitUntil("background clears the live price") {
                !harness.state.value.foreground && harness.state.value.livePrice == null
            }
            harness.setForeground(true)
            awaitUntil("rebuild after resume") { store.rebuiltWith.isNotEmpty() }

            assertNull(store.rebuiltWith.last())
        }
    }

    private suspend fun SessionTestHarness.seedBtcPosition(amountUsd: String = "1000") {
        awaitUntil("wallet", detail = { state.value.valuationDiagnostics() }) { state.value.wallet != null }
        walletStore.commit(
            WalletTransition.create(
                state.value.wallet!!,
                orderRequest("seed-buy", OrderSide.BUY, amountUsd, AmountUnit.USD),
                snapshot("50000"),
                TEST_NOW,
            ),
        )
        awaitUntil("btc position", detail = {
            state.value.valuationDiagnostics()
        }) {
            state.value.wallet?.btcBalance?.isPositive() == true
        }
    }

    private class RecordingEquitySeriesStore : EquitySeriesStore {
        val rebuiltWith = mutableListOf<Decimal?>()

        override suspend fun rebuild(now: Instant, livePrice: Decimal?): Boolean {
            rebuiltWith += livePrice
            return false
        }

        override suspend fun series(since: Instant): List<EquityPoint> = emptyList()
    }
}
