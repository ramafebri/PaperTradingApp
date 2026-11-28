package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.LimitOrderRequest
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.model.Wallet
import org.trading.project.domain.port.LimitOrderStore
import org.trading.project.domain.port.WallClock

@OptIn(ExperimentalCoroutinesApi::class)
class LimitOrderManagerTest {

    private val now: Instant = Instant.fromEpochMilliseconds(1_000)

    @Test
    fun buyLimitFillsWhenTickPriceAtOrBelowLimit() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.fromLong(10_000))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)
        manager.place(buyRequest(price = "50000", quantity = "0.1")).getOrThrow()

        val fills = manager.onTradeTick(tick(price = "49900"))

        assertEquals(1, fills.size)
        assertEquals("50000", fills[0].executionPrice.toPlainString())
        assertEquals(LimitOrderStatus.FILLED, orderStore.byOrderId("order-1")?.status)
        val wallet = walletStore.wallet()
        assertEquals("0.1", wallet.btcBalance.toPlainString())
        assertEquals(0, wallet.usdBalance.compareTo(Decimal.fromLong(5_000)))
    }

    @Test
    fun buyLimitDoesNotFillAboveLimit() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.fromLong(10_000))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)
        manager.place(buyRequest(price = "50000", quantity = "0.1")).getOrThrow()

        val fills = manager.onTradeTick(tick(price = "50100"))

        assertTrue(fills.isEmpty())
        assertEquals(LimitOrderStatus.OPEN, orderStore.byOrderId("order-1")?.status)
    }

    @Test
    fun sellLimitFillsWhenTickPriceAtOrAboveLimit() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.ZERO, btc = Decimal.ONE, costBasis = Decimal.fromLong(40_000))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)
        manager.place(sellRequest(price = "60000", quantity = "0.5")).getOrThrow()

        val fills = manager.onTradeTick(tick(price = "61000"))

        assertEquals(1, fills.size)
        assertEquals("60000", fills[0].executionPrice.toPlainString())
        val wallet = walletStore.wallet()
        assertEquals(0, wallet.usdBalance.compareTo(Decimal.fromLong(30_000)))
        assertEquals("0.5", wallet.btcBalance.toPlainString())
        assertEquals(0, wallet.realizedPnl.compareTo(Decimal.fromLong(10_000)))
    }

    @Test
    fun sellLimitDoesNotFillBelowLimit() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.ZERO, btc = Decimal.ONE, costBasis = Decimal.fromLong(40_000))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)
        manager.place(sellRequest(price = "60000", quantity = "0.5")).getOrThrow()

        val fills = manager.onTradeTick(tick(price = "59000"))

        assertTrue(fills.isEmpty())
        assertEquals(LimitOrderStatus.OPEN, orderStore.byOrderId("order-1")?.status)
    }

    @Test
    fun staleTickDoesNotFill() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.fromLong(10_000))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)
        manager.place(buyRequest(price = "50000", quantity = "0.1")).getOrThrow()

        val fills = manager.onTradeTick(tick(price = "49000", stale = true))

        assertTrue(fills.isEmpty())
        assertEquals(LimitOrderStatus.OPEN, orderStore.byOrderId("order-1")?.status)
    }

    @Test
    fun cancelReleasesReservedFunds() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.fromLong(10_000))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)
        manager.place(buyRequest(price = "50000", quantity = "0.1")).getOrThrow()
        assertEquals(0, walletStore.wallet().usdBalance.compareTo(Decimal.fromLong(5_000)))

        manager.cancel("order-1").getOrThrow()

        assertEquals(LimitOrderStatus.CANCELLED, orderStore.byOrderId("order-1")?.status)
        assertEquals(0, walletStore.wallet().usdBalance.compareTo(Decimal.fromLong(10_000)))
    }

    @Test
    fun cancelAllReleasesEveryOpenOrder() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.fromLong(10_000))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)
        manager.place(buyRequest(id = "order-1", price = "50000", quantity = "0.1")).getOrThrow()
        manager.place(buyRequest(id = "order-2", price = "45000", quantity = "0.1")).getOrThrow()

        val cancelled = manager.cancelAll().getOrThrow()

        assertEquals(2, cancelled)
        assertEquals(LimitOrderStatus.CANCELLED, orderStore.byOrderId("order-1")?.status)
        assertEquals(LimitOrderStatus.CANCELLED, orderStore.byOrderId("order-2")?.status)
        assertEquals(0, walletStore.wallet().usdBalance.compareTo(Decimal.fromLong(10_000)))
    }

    @Test
    fun placeBuyWithInsufficientUsdFails() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.fromLong(1_000))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)

        val result = manager.place(buyRequest(price = "50000", quantity = "0.1"))

        assertTrue(result.isFailure)
        assertNull(orderStore.byOrderId("order-1"))
    }

    @Test
    fun placeSellWithInsufficientBtcFails() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.ZERO, btc = Decimal.parse("0.1"))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)

        val result = manager.place(sellRequest(price = "60000", quantity = "0.5"))

        assertTrue(result.isFailure)
        assertNull(orderStore.byOrderId("order-1"))
    }

    @Test
    fun filledOrderDoesNotFillTwice() = runTest {
        val walletStore = FakeWalletStore(usd = Decimal.fromLong(10_000))
        val orderStore = FakeLimitOrderStore()
        val manager = newManager(walletStore, orderStore)
        manager.place(buyRequest(price = "50000", quantity = "0.1")).getOrThrow()
        manager.onTradeTick(tick(price = "49000"))

        val fills = manager.onTradeTick(tick(price = "48000"))

        assertTrue(fills.isEmpty())
        assertEquals(1, walletStore.tradeCount)
    }

    private fun newManager(
        walletStore: FakeWalletStore,
        orderStore: FakeLimitOrderStore,
    ): LimitOrderManager {
        walletStore.orderStore = orderStore
        return LimitOrderManager(
            limitOrderStore = orderStore,
            walletStore = walletStore,
            eligibility = ExecutionEligibility({ true }, { 1L }, { null }),
            clock = FixedClock(now),
        )
    }

    private fun buyRequest(id: String = "order-1", price: String, quantity: String) =
        LimitOrderRequest(id, OrderSide.BUY, Decimal.parse(price), Decimal.parse(quantity))

    private fun sellRequest(id: String = "order-1", price: String, quantity: String) =
        LimitOrderRequest(id, OrderSide.SELL, Decimal.parse(price), Decimal.parse(quantity))

    private fun tick(price: String, stale: Boolean = false): TradeTick = TradeTick(
        price = Decimal.parse(price),
        quantity = Decimal.parse("0.00100000"),
        eventAt = now,
        receivedAt = now,
        freshnessMark = if (stale) staleMark() else TimeSource.Monotonic.markNow(),
        sessionId = 1L,
        tradeId = 1L,
        isBuyerMaker = false,
    )

    private fun staleMark(): TimeMark {
        val mark = TimeSource.Monotonic.markNow()
        return object : TimeMark {
            override fun elapsedNow(): Duration = mark.elapsedNow() + ExecutionEligibility.FRESHNESS_THRESHOLD + 1.seconds
        }
    }

    private class FixedClock(private val instant: Instant) : WallClock {
        override fun now(): Instant = instant
    }

    private class FakeLimitOrderStore : LimitOrderStore {
        private val orders = mutableMapOf<String, LimitOrder>()
        private val openFlow = MutableStateFlow<List<LimitOrder>>(emptyList())

        override suspend fun insert(order: LimitOrder) {
            orders[order.localOrderId] = order
            publish()
        }

        override fun observeOpenOrders(): Flow<List<LimitOrder>> = openFlow

        override suspend fun openOrders(): List<LimitOrder> =
            orders.values.filter { it.status == LimitOrderStatus.OPEN }

        override suspend fun byOrderId(localOrderId: String): LimitOrder? = orders[localOrderId]

        override suspend fun updateStatus(
            localOrderId: String,
            status: LimitOrderStatus,
            filledQuantity: Decimal,
            now: Instant,
        ): Boolean {
            val current = orders[localOrderId] ?: return false
            if (current.status != LimitOrderStatus.OPEN) return false
            orders[localOrderId] = current.copy(status = status, filledQuantity = filledQuantity, updatedAt = now)
            publish()
            return true
        }

        private fun publish() {
            openFlow.value = orders.values.filter { it.status == LimitOrderStatus.OPEN }
        }
    }

    private class FakeWalletStore(
        usd: Decimal,
        btc: Decimal = Decimal.ZERO,
        costBasis: Decimal = Decimal.ZERO,
    ) : org.trading.project.domain.port.WalletStore {
        var orderStore: FakeLimitOrderStore? = null
        private var wallet = Wallet(
            usdBalance = usd,
            btcBalance = btc,
            remainingCostBasis = costBasis,
            realizedPnl = Decimal.ZERO,
            revision = 0,
            createdAt = Instant.fromEpochMilliseconds(0),
            updatedAt = Instant.fromEpochMilliseconds(0),
        )
        var tradeCount = 0
            private set

        override suspend fun initialize(now: Instant): Wallet = wallet
        override fun observeWallet(): Flow<Wallet?> = MutableStateFlow(wallet)
        override suspend fun wallet(): Wallet = wallet
        override suspend fun commit(transition: org.trading.project.domain.model.TradeTransition): Trade = transition.trade
        override suspend fun topUpUsd(amount: Decimal, now: Instant, idempotencyKey: String): Wallet = wallet
        override suspend fun withdrawUsd(amount: Decimal, now: Instant, idempotencyKey: String): Wallet = wallet
        override suspend fun ledgerPage(beforeLedgerId: Long?, limit: Int) =
            org.trading.project.domain.model.LedgerPage(emptyList(), null)
        override fun observeTrades(): Flow<List<Trade>> = MutableStateFlow(emptyList())

        override suspend fun reserveLimitOrder(order: LimitOrder, now: Instant): Wallet {
            wallet = org.trading.project.domain.math.WalletTransition.reserve(wallet, order, now)
            orderStore?.insert(order)
            return wallet
        }

        override suspend fun settleLimitOrderFill(order: LimitOrder, tick: TradeTick, now: Instant): Trade {
            wallet = org.trading.project.domain.math.WalletTransition.settleFill(wallet, order, now)
            orderStore?.updateStatus(order.localOrderId, LimitOrderStatus.FILLED, order.quantity, now)
            tradeCount++
            return Trade(
                ledgerId = tradeCount.toLong(),
                localOrderId = order.localOrderId,
                side = order.side,
                executionPrice = order.limitPrice,
                btcQuantity = order.quantity,
                usdAmount = order.usdValue,
                priceSourceAt = tick.eventAt,
                priceReceivedAt = tick.receivedAt,
                recordedAt = now,
            )
        }

        override suspend fun releaseLimitOrder(order: LimitOrder, now: Instant): Wallet {
            wallet = org.trading.project.domain.math.WalletTransition.release(wallet, order, now)
            orderStore?.updateStatus(order.localOrderId, LimitOrderStatus.CANCELLED, order.filledQuantity, now)
            return wallet
        }
    }
}
