package org.trading.project.integration

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import org.trading.project.data.persistence.SqlDelightWalletStore
import org.trading.project.domain.math.WalletTransition
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide

class WalletRestartIntegrationTest {

    private var temporaryFile: File? = null

    @AfterTest
    fun tearDown() {
        temporaryFile?.let(TestDatabase::deleteTemp)
    }

    @Test
    fun firstInitializationCreatesSingletonWallet() = runTest {
        TestDatabase.memory().use { database ->
            val wallet = SqlDelightWalletStore(database.db).initialize(TEST_NOW)

            assertEquals(0, wallet.usdBalance.compareTo(Decimal.fromLong(10_000)))
            assertEquals(0, wallet.btcBalance.compareTo(Decimal.ZERO))
            assertEquals(0, wallet.remainingCostBasis.compareTo(Decimal.ZERO))
            assertEquals(0, wallet.realizedPnl.compareTo(Decimal.ZERO))
            assertEquals(0, wallet.revision)
            assertWallet(database.db, usd = "10000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 0)
        }
    }

    @Test
    fun repeatedInitializationDoesNotResetBalances() = runTest {
        TestDatabase.memory().use { database ->
            val store = SqlDelightWalletStore(database.db)
            val wallet = store.initialize(TEST_NOW)
            store.commit(
                WalletTransition.create(
                    wallet,
                    orderRequest("buy-1", OrderSide.BUY, "2500", AmountUnit.USD),
                    snapshot("50000"),
                    TEST_NOW,
                ),
            )

            store.initialize(TEST_NOW.plus(1.seconds))

            assertWallet(database.db, usd = "7500", btc = "0.05", costBasis = "2500", realizedPnl = "0", revision = 1)
            assertEquals(1, tradeCount(database.db))
        }
    }

    @Test
    fun fileDatabaseReopenRestoresExactWalletAndLedger() = runTest {
        val file = TestDatabase.tempFile()
        temporaryFile = file

        TestDatabase.file(file).use { database ->
            val store = SqlDelightWalletStore(database.db)
            val wallet = store.initialize(TEST_NOW)
            store.commit(
                WalletTransition.create(
                    wallet,
                    orderRequest("buy-1", OrderSide.BUY, "10000", AmountUnit.USD),
                    snapshot("50000"),
                    TEST_NOW,
                ),
            )
            store.commit(
                WalletTransition.create(
                    store.wallet()!!,
                    orderRequest("sell-1", OrderSide.SELL, "0.1", AmountUnit.BTC),
                    snapshot("60000"),
                    TEST_NOW,
                ),
            )
        }

        TestDatabase.existing(file).use { reopened ->
            val store = SqlDelightWalletStore(reopened.db)
            store.initialize(TEST_NOW.plus(2.seconds))

            assertWallet(reopened.db, usd = "6000", btc = "0.1", costBasis = "5000", realizedPnl = "1000", revision = 2)
            assertEquals(2, tradeCount(reopened.db))

            val page = store.ledgerPage()
            assertEquals(listOf("sell-1", "buy-1"), page.trades.map { it.localOrderId })
            assertEquals(null, page.nextBeforeLedgerId)
        }
    }

    @Test
    fun fileDatabaseReopenDoesNotResetWalletEvenWhenInitializeRunsAgain() = runTest {
        val file = TestDatabase.tempFile()
        temporaryFile = file

        TestDatabase.file(file).use { database ->
            SqlDelightWalletStore(database.db).initialize(TEST_NOW)
        }

        TestDatabase.existing(file).use { reopened ->
            val wallet = SqlDelightWalletStore(reopened.db).initialize(TEST_NOW.plus(1.seconds))

            assertEquals(0, wallet.usdBalance.compareTo(Decimal.fromLong(10_000)))
            assertEquals(0, wallet.revision)
        }
    }
}
