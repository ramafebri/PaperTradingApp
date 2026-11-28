package org.trading.project.integration

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.trading.project.domain.math.WalletTransition
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Valuation
import org.trading.project.session.AppIntent

class OfflineRestartIntegrationTest {

    private var temporaryFile: File? = null

    @AfterTest
    fun tearDown() {
        temporaryFile?.let(TestDatabase::deleteTemp)
    }

    @Test
    fun offlineRestartLoadsPersistedStateAndTradingWaitsForAFreshTick() {
        val file = TestDatabase.tempFile()
        temporaryFile = file
        val expectedCandle = cachedCandle(Interval.ONE_DAY, 1)

        runBlocking { runBlockingSeed(file, expectedCandle) }

        val failingRemote = TestCandleRemoteSource(fail = true)
        sessionTestOn(
            database = TestDatabase.existing(file),
            candleRemote = failingRemote,
        ) { harness, database ->
            awaitUntil("persisted wallet") { harness.state.value.wallet != null }
            awaitUntil("persisted ledger") { harness.state.value.ledger.size == 1 }
            awaitUntil("cached chart") { harness.state.value.chartError != null }

            val wallet = assertNotNull(harness.state.value.wallet)
            assertEquals("9000", wallet.usdBalance.toPlainString())
            assertEquals("0.02", wallet.btcBalance.toPlainString())
            assertEquals(1, harness.state.value.ledger.size)
            assertEquals("offline-1", harness.state.value.ledger.single().localOrderId)
            assertEquals(listOf(expectedCandle), harness.state.value.candles)
            assertTrue(harness.state.value.chartCached)
            assertTrue(failingRemote.calls > 0)
            assertIs<Valuation.Unavailable>(harness.state.value.portfolio?.valuation)

            harness.dispatch(AppIntent.AmountChanged("100"))
            assertFalse(harness.state.value.canSubmitOrder)

            harness.emitConnected(1)
            harness.emitTick("50000")
            awaitUntil("fresh tick") {
                harness.state.value.priceAvailability == org.trading.project.domain.model.PriceAvailability.LIVE
            }
            assertTrue(harness.state.value.canSubmitOrder)

            assertWallet(database.db, usd = "9000", btc = "0.02", costBasis = "1000", realizedPnl = "0", revision = 1)
        }
    }

    private suspend fun runBlockingSeed(file: File, candle: org.trading.project.domain.model.Candle) {
        TestDatabase.file(file).use { database ->
            val wallet = database.walletStore.initialize(TEST_NOW)
            database.walletStore.commit(
                WalletTransition.create(
                    wallet,
                    orderRequest("offline-1", OrderSide.BUY, "1000", AmountUnit.USD),
                    snapshot("50000"),
                    TEST_NOW,
                ),
            )
            database.candleStore.refresh(Interval.ONE_DAY, listOf(candle), TEST_NOW)
        }
    }
}
