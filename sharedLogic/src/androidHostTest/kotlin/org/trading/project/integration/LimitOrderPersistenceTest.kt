package org.trading.project.integration

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertNotNull
import kotlinx.coroutines.test.runTest
import org.trading.project.data.persistence.SqlDelightLimitOrderStore
import org.trading.project.data.persistence.SqlDelightWalletStore
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.LimitOrderRequest
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.model.OrderSide
import org.trading.project.session.ExecutionEligibility
import org.trading.project.session.LimitOrderManager

class LimitOrderPersistenceTest {

    private lateinit var database: TestDatabase
    private lateinit var walletStore: SqlDelightWalletStore
    private lateinit var orderStore: SqlDelightLimitOrderStore
    private lateinit var manager: LimitOrderManager
    private val clock = MutableClock()

    private var temporaryFile: File? = null

    @AfterTest
    fun tearDown() {
        if (::database.isInitialized) database.close()
        temporaryFile?.let(TestDatabase::deleteTemp)
    }

    private fun setUpMemory() {
        database = TestDatabase.memory()
        walletStore = SqlDelightWalletStore(database.db)
        orderStore = SqlDelightLimitOrderStore(database.db)
        manager = LimitOrderManager(
            limitOrderStore = orderStore,
            walletStore = walletStore,
            eligibility = ExecutionEligibility({ true }, { 1L }, { null }),
            clock = clock,
        )
    }

    @Test
    fun placeBuyReservesUsdAndPersistsOpenOrder() = runTest {
        setUpMemory()
        walletStore.initialize(clock.now())

        val order = manager.place(buyRequest("limit-buy", "50000", "0.1")).getOrThrow()

        assertEquals(LimitOrderStatus.OPEN, order.status)
        assertWallet(database.db, usd = "5000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 1)
        val stored = orderStore.byOrderId("limit-buy")
        assertNotNull(stored)
        assertEquals(0, stored.usdValue.compareTo(Decimal.parse("5000")))
        assertEquals(1, orderStore.openOrders().size)
    }

    @Test
    fun crossingTickFillsExactlyOnceAndSettlesWallet() = runTest {
        setUpMemory()
        walletStore.initialize(clock.now())
        manager.place(buyRequest("limit-buy", "50000", "0.1")).getOrThrow()

        val fills = manager.onTradeTick(tradeTick("49000"))

        assertEquals(1, fills.size)
        assertEquals(OrderSide.BUY, fills.single().side)
        assertEquals(LimitOrderStatus.FILLED, orderStore.byOrderId("limit-buy")?.status)
        assertWallet(database.db, usd = "5000", btc = "0.1", costBasis = "5000", realizedPnl = "0", revision = 2)
        assertEquals(1, tradeCount(database.db))

        val second = manager.onTradeTick(tradeTick("48000", tradeId = 2))

        assertTrue(second.isEmpty())
        assertEquals(1, tradeCount(database.db))
        assertEquals(0, orderStore.openOrders().size)
    }

    @Test
    fun cancelReleasesReservedUsdAndMarksOrderCancelled() = runTest {
        setUpMemory()
        walletStore.initialize(clock.now())
        manager.place(buyRequest("limit-buy", "40000", "0.05")).getOrThrow()

        manager.cancel("limit-buy").getOrThrow()

        assertEquals(LimitOrderStatus.CANCELLED, orderStore.byOrderId("limit-buy")?.status)
        assertWallet(database.db, usd = "10000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 2)
        assertEquals(0, orderStore.openOrders().size)
    }

    @Test
    fun cancelAllReleasesEveryOpenOrder() = runTest {
        setUpMemory()
        walletStore.initialize(clock.now())
        manager.place(buyRequest("limit-1", "40000", "0.05")).getOrThrow()
        manager.place(buyRequest("limit-2", "50000", "0.02")).getOrThrow()

        val cancelled = manager.cancelAll().getOrThrow()

        assertEquals(2, cancelled)
        assertEquals(LimitOrderStatus.CANCELLED, orderStore.byOrderId("limit-1")?.status)
        assertEquals(LimitOrderStatus.CANCELLED, orderStore.byOrderId("limit-2")?.status)
        assertWallet(database.db, usd = "10000", btc = "0", costBasis = "0", realizedPnl = "0", revision = 4)
        assertEquals(0, orderStore.openOrders().size)
    }

    @Test
    fun sellReservationAndFillMoveBtcAndCostBasisCorrectly() = runTest {
        setUpMemory()
        walletStore.initialize(clock.now())
        manager.place(buyRequest("seed-buy", "50000", "0.2")).getOrThrow()
        manager.onTradeTick(tradeTick("50000"))

        manager.place(sellRequest("limit-sell", "60000", "0.1")).getOrThrow()
        assertWallet(database.db, usd = "0", btc = "0.1", costBasis = "5000", realizedPnl = "0", revision = 3)

        manager.cancel("limit-sell").getOrThrow()
        assertWallet(database.db, usd = "0", btc = "0.2", costBasis = "10000", realizedPnl = "0", revision = 4)

        manager.place(sellRequest("limit-sell-2", "60000", "0.1")).getOrThrow()
        val fills = manager.onTradeTick(tradeTick("61000", tradeId = 2))

        assertEquals(1, fills.size)
        assertEquals(LimitOrderStatus.FILLED, orderStore.byOrderId("limit-sell-2")?.status)
        assertWallet(database.db, usd = "6000", btc = "0.1", costBasis = "5000", realizedPnl = "1000", revision = 6)
    }

    @Test
    fun openOrdersAreRestoredAfterDatabaseReopen() = runTest {
        val file = TestDatabase.tempFile()
        temporaryFile = file

        TestDatabase.file(file).use { first ->
            val firstWalletStore = SqlDelightWalletStore(first.db)
            val firstOrderStore = SqlDelightLimitOrderStore(first.db)
            firstWalletStore.initialize(clock.now())
            LimitOrderManager(
                firstOrderStore,
                firstWalletStore,
                ExecutionEligibility({ true }, { 1L }, { null }),
                clock,
            ).place(buyRequest("limit-buy", "50000", "0.1")).getOrThrow()
        }

        TestDatabase.existing(file).use { reopened ->
            val restoredOrderStore = SqlDelightLimitOrderStore(reopened.db)
            val orders = restoredOrderStore.openOrders()

            assertEquals(1, orders.size)
            assertEquals("limit-buy", orders.single().localOrderId)
            assertEquals(0, orders.single().quantity.compareTo(Decimal.parse("0.1")))
        }
    }

    private fun buyRequest(id: String, price: String, quantity: String) =
        LimitOrderRequest(id, OrderSide.BUY, Decimal.parse(price), Decimal.parse(quantity))

    private fun sellRequest(id: String, price: String, quantity: String) =
        LimitOrderRequest(id, OrderSide.SELL, Decimal.parse(price), Decimal.parse(quantity))
}
