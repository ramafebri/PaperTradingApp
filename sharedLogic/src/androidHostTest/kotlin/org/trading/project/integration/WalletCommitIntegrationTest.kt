package org.trading.project.integration

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.trading.project.data.persistence.SqlDelightWalletStore
import org.trading.project.domain.math.WalletTransition
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide

class WalletCommitIntegrationTest {

    private lateinit var database: TestDatabase
    private lateinit var store: SqlDelightWalletStore
    private val clock = MutableClock()

    @BeforeTest
    fun setUp() {
        database = TestDatabase.memory()
        store = SqlDelightWalletStore(database.db)
    }

    @AfterTest
    fun tearDown() {
        database.close()
    }

    @Test
    fun buyCommitsBalancesCostBasisRevisionAndLedgerAtomically() = runTest {
        val wallet = store.initialize(clock.now())
        val transition = WalletTransition.create(
            wallet,
            orderRequest("buy-1", OrderSide.BUY, "1000", AmountUnit.USD),
            snapshot("50000"),
            clock.now(),
        )

        val trade = store.commit(transition)

        assertEquals("buy-1", trade.localOrderId)
        assertEquals(OrderSide.BUY, trade.side)
        assertWallet(database.db, usd = "9000", btc = "0.02", costBasis = "1000", realizedPnl = "0", revision = 1)
        assertEquals(1, tradeCount(database.db))
    }

    @Test
    fun sellAppliesDirectCostBasisReliefAndRealizedPnl() = runTest {
        val wallet = store.initialize(clock.now())
        store.commit(
            WalletTransition.create(
                wallet,
                orderRequest("buy-1", OrderSide.BUY, "10000", AmountUnit.USD),
                snapshot("50000"),
                clock.now(),
            ),
        )

        store.commit(
            WalletTransition.create(
                store.wallet()!!,
                orderRequest("sell-1", OrderSide.SELL, "0.1", AmountUnit.BTC),
                snapshot("60000"),
                clock.now(),
            ),
        )

        // Proceeds 6,000; relief = 10,000 * 0.1 / 0.2 = 5,000; realized = 1,000.
        assertWallet(database.db, usd = "6000", btc = "0.1", costBasis = "5000", realizedPnl = "1000", revision = 2)
        assertEquals(2, tradeCount(database.db))
    }

    @Test
    fun fullSellZeroesCostBasisAndRetainsRealizedPnl() = runTest {
        val wallet = store.initialize(clock.now())
        store.commit(
            WalletTransition.create(
                wallet,
                orderRequest("buy-1", OrderSide.BUY, "10000", AmountUnit.USD),
                snapshot("50000"),
                clock.now(),
            ),
        )
        store.commit(
            WalletTransition.create(
                store.wallet()!!,
                orderRequest("sell-1", OrderSide.SELL, "0.2", AmountUnit.BTC),
                snapshot("60000"),
                clock.now(),
            ),
        )

        assertWallet(database.db, usd = "12000", btc = "0", costBasis = "0", realizedPnl = "2000", revision = 2)
    }

    @Test
    fun duplicateOrderIdReturnsOriginalTradeWithoutMutation() = runTest {
        val wallet = store.initialize(clock.now())
        val first = store.commit(
            WalletTransition.create(
                wallet,
                orderRequest("duplicate", OrderSide.BUY, "1000", AmountUnit.USD),
                snapshot("50000"),
                clock.now(),
            ),
        )

        val second = store.commit(
            WalletTransition.create(
                wallet,
                orderRequest("duplicate", OrderSide.BUY, "500", AmountUnit.USD),
                snapshot("40000"),
                clock.now(),
            ),
        )

        assertEquals(first.ledgerId, second.ledgerId)
        assertEquals(0, first.usdAmount.compareTo(second.usdAmount))
        assertWallet(database.db, usd = "9000", btc = "0.02", costBasis = "1000", realizedPnl = "0", revision = 1)
        assertEquals(1, tradeCount(database.db))
    }

    @Test
    fun staleRevisionRollsBackTheTrade() = runTest {
        val wallet = store.initialize(clock.now())
        store.commit(
            WalletTransition.create(
                wallet,
                orderRequest("first", OrderSide.BUY, "1000", AmountUnit.USD),
                snapshot("50000"),
                clock.now(),
            ),
        )

        val staleTransition = WalletTransition.create(
            wallet,
            orderRequest("stale", OrderSide.BUY, "500", AmountUnit.USD),
            snapshot("50000"),
            clock.now(),
        )

        assertFailsWith<IllegalStateException> {
            store.commit(staleTransition)
        }

        assertWallet(database.db, usd = "9000", btc = "0.02", costBasis = "1000", realizedPnl = "0", revision = 1)
        assertEquals(1, tradeCount(database.db))
    }

    @Test
    fun ledgerTriggersRejectUpdateAndDelete() = runTest {
        val wallet = store.initialize(clock.now())
        store.commit(
            WalletTransition.create(
                wallet,
                orderRequest("buy-1", OrderSide.BUY, "1000", AmountUnit.USD),
                snapshot("50000"),
                clock.now(),
            ),
        )

        assertFailsWith<Exception> {
            executeRaw(database.driver, "UPDATE trade SET usd_amount = '1'")
        }
        assertFailsWith<Exception> {
            executeRaw(database.driver, "DELETE FROM trade")
        }
        assertEquals(1, tradeCount(database.db))
        assertTrue(store.wallet()!!.usdBalance > Decimal.ZERO)
    }

    @Test
    fun foreignKeysRejectOrphanTradeRows() = runTest {
        store.initialize(clock.now())

        assertFailsWith<Exception> {
            executeRaw(
                database.driver,
                """
                INSERT INTO trade (
                    local_order_id, wallet_id, side, execution_price, btc_quantity, usd_amount,
                    fee_usd, price_source_at_epoch_ms, price_received_at_epoch_ms, recorded_at_epoch_ms
                ) VALUES ('orphan', 99, 'BUY', '1', '1', '1', '0', 1, 1, 1)
                """.trimIndent(),
            )
        }
        assertEquals(0, tradeCount(database.db))
    }
}
