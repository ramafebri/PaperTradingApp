package org.trading.project.session

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.LimitOrderRequest
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.port.LimitOrderStore
import org.trading.project.domain.port.WallClock
import org.trading.project.domain.port.WalletStore

class LimitOrderManager(
    private val limitOrderStore: LimitOrderStore,
    private val walletStore: WalletStore,
    private val eligibility: ExecutionEligibility,
    private val clock: WallClock,
) {
    private val mutations = Mutex()

    val openOrders: Flow<List<LimitOrder>> = limitOrderStore.observeOpenOrders()

    suspend fun place(request: LimitOrderRequest): Result<LimitOrder> = mutations.withLock {
        runCatching {
            require(request.limitPrice.isPositive()) { "Limit price must be positive" }
            require(request.quantity.isPositive()) { "Quantity must be positive" }
            val now = clock.now()
            val wallet = walletStore.wallet() ?: error("Wallet is unavailable")
            val reservedCostBasis = when (request.side) {
                OrderSide.BUY -> Decimal.ZERO
                OrderSide.SELL -> reservedCostBasis(wallet.btcBalance, wallet.remainingCostBasis, request.quantity)
            }
            val order = LimitOrder(
                localOrderId = request.localOrderId,
                side = request.side,
                limitPrice = request.limitPrice,
                quantity = request.quantity,
                usdValue = request.usdValue,
                reservedCostBasis = reservedCostBasis,
                filledQuantity = Decimal.ZERO,
                status = LimitOrderStatus.OPEN,
                createdAt = now,
                updatedAt = now,
            )
            walletStore.reserveLimitOrder(order, now)
            order
        }
    }

    suspend fun onTradeTick(tick: TradeTick): List<Trade> {
        if (!eligibility.isFresh(tick.freshnessMark)) return emptyList()
        val crossed = limitOrderStore.openOrders().filter { it.crosses(tick.price) }
        if (crossed.isEmpty()) return emptyList()
        val fills = mutableListOf<Trade>()
        mutations.withLock {
            for (order in crossed) {
                val current = limitOrderStore.byOrderId(order.localOrderId) ?: continue
                if (current.status != LimitOrderStatus.OPEN) continue
                runCatching { walletStore.settleLimitOrderFill(current, tick, clock.now()) }
                    .onSuccess { fills.add(it) }
            }
        }
        return fills
    }

    suspend fun cancel(localOrderId: String): Result<Unit> = mutations.withLock {
        runCatching {
            val order = limitOrderStore.byOrderId(localOrderId) ?: error("Order not found")
            if (order.status != LimitOrderStatus.OPEN) return@runCatching
            walletStore.releaseLimitOrder(order, clock.now())
            Unit
        }
    }

    suspend fun cancelAll(): Result<Int> = mutations.withLock {
        runCatching {
            val open = limitOrderStore.openOrders()
            val now = clock.now()
            var cancelled = 0
            for (order in open) {
                runCatching { walletStore.releaseLimitOrder(order, now) }
                    .onSuccess { cancelled++ }
            }
            cancelled
        }
    }

    private fun LimitOrder.crosses(price: Decimal): Boolean = when (side) {
        OrderSide.BUY -> price <= limitPrice
        OrderSide.SELL -> price >= limitPrice
    }

    private fun reservedCostBasis(btcBalance: Decimal, remainingCostBasis: Decimal, quantity: Decimal): Decimal {
        require(quantity.isPositive() && quantity <= btcBalance) { "Insufficient BTC balance" }
        if (quantity == btcBalance) return remainingCostBasis
        return org.trading.project.domain.model.divide34(remainingCostBasis * quantity, btcBalance)
    }
}
