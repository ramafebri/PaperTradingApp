package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.LedgerPage
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTransition
import org.trading.project.domain.port.CandleRemoteSource
import org.trading.project.domain.port.WalletStore
import org.trading.project.session.AppIntent

class FailureBoundaryIntegrationTest {

    @Test
    fun failedCommitLeavesWalletAndLedgerUntouchedAndReportsARecoverableError() {
        val database = TestDatabase.memory()
        val failingWallet = object : WalletStore by database.walletStore {
            override suspend fun commit(transition: TradeTransition): Trade =
                error("Simulated persistence failure")
        }

        sessionTestOn(database, walletStore = failingWallet) { harness, db ->
            harness.emitConnected(1)
            harness.emitTick("50000")
            awaitUntil("live price") {
                harness.state.value.priceAvailability ==
                    org.trading.project.domain.model.PriceAvailability.LIVE
            }
            harness.dispatch(AppIntent.AmountChanged("1000"))
            harness.dispatch(AppIntent.SubmitOrder)

            awaitUntil("failure message") { harness.state.value.message != null }
            assertNull(harness.state.value.lastFill)
            assertTrue(harness.state.value.submitting.not())
            assertEquals(0, tradeCount(db.db))
            assertWallet(db.db, usd = "10000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 0)
        }
    }

    @Test
    fun failedLedgerLoadIsIsolatedAndWalletStillLoads() {
        val database = TestDatabase.memory()
        val failingWallet = object : WalletStore by database.walletStore {
            override suspend fun ledgerPage(beforeLedgerId: Long?, limit: Int): LedgerPage =
                error("Simulated ledger failure")
        }

        sessionTestOn(database, walletStore = failingWallet, foreground = false) { harness, db ->
            awaitUntil("ledger error") { harness.state.value.ledgerError != null }
            awaitUntil("persisted wallet") { harness.state.value.wallet != null }
            assertNotNull(harness.state.value.wallet)
            assertEquals("10000", harness.state.value.wallet?.usdBalance?.toPlainString())
            assertEquals(0, tradeCount(db.db))
        }
    }

    @Test
    fun cancellationPropagatesAndDoesNotWriteAPartialCache() = runTest {
        TestDatabase.memory().use { database ->
            val cancellingRemote = object : CandleRemoteSource {
                override suspend fun candles(interval: Interval): List<org.trading.project.domain.model.Candle> =
                    throw CancellationException("cancelled by caller")
            }
            val repository = MarketDataRepository(cancellingRemote, database.candleStore, MutableClock())

            assertFailsWith<CancellationException> { repository.refresh(Interval.ONE_DAY) }
            assertNull(database.candleStore.read(Interval.ONE_DAY))
        }
    }
}
