package org.trading.project.domain.model

import kotlin.time.Instant

enum class OrderSide { BUY, SELL }

enum class OrderType { MARKET, LIMIT }

enum class LimitOrderStatus { OPEN, FILLED, CANCELLED }

enum class AmountUnit { USD, BTC }

enum class AmountPreset(val numerator: Long, val denominator: Long) {
    QUARTER(1, 4),
    HALF(1, 2),
    THREE_QUARTERS(3, 4),
    MAX(1, 1),
}

data class Wallet(
    val usdBalance: Decimal,
    val btcBalance: Decimal,
    val remainingCostBasis: Decimal,
    val realizedPnl: Decimal,
    val revision: Long,
    val createdAt: Instant,
    val updatedAt: Instant,
    /**
     * Funds held by open limit orders. [usdBalance]/[btcBalance] are the amounts
     * available to trade; the totals below include the reservations.
     */
    val reservedUsd: Decimal = Decimal.ZERO,
    val reservedBtc: Decimal = Decimal.ZERO,
    val reservedCostBasis: Decimal = Decimal.ZERO,
) {
    val totalUsd: Decimal get() = usdBalance + reservedUsd
    val totalBtc: Decimal get() = btcBalance + reservedBtc
    val totalCostBasis: Decimal get() = remainingCostBasis + reservedCostBasis
}

data class OrderRequest(
    val localOrderId: String,
    val side: OrderSide,
    val amount: Decimal,
    val unit: AmountUnit,
)

data class LimitOrderRequest(
    val localOrderId: String,
    val side: OrderSide,
    val limitPrice: Decimal,
    val quantity: Decimal,
) {
    val usdValue: Decimal
        get() = limitPrice * quantity
}

data class LimitOrder(
    val localOrderId: String,
    val side: OrderSide,
    val limitPrice: Decimal,
    val quantity: Decimal,
    val usdValue: Decimal,
    val reservedCostBasis: Decimal,
    val filledQuantity: Decimal,
    val status: LimitOrderStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class Trade(
    val ledgerId: Long,
    val localOrderId: String,
    val side: OrderSide,
    val executionPrice: Decimal,
    val btcQuantity: Decimal,
    val usdAmount: Decimal,
    val feeUsd: Decimal = Decimal.ZERO,
    val priceSourceAt: Instant,
    val priceReceivedAt: Instant,
    val recordedAt: Instant,
)

data class TradeTransition(
    val request: OrderRequest,
    val snapshot: PriceSnapshot,
    val expectedRevision: Long,
    val updatedWallet: Wallet,
    val trade: Trade,
)

data class Portfolio(
    val wallet: Wallet,
    val totalValue: Decimal?,
    val averageEntry: Decimal,
    val unrealizedPnl: Decimal?,
    val priceAvailable: Boolean,
    val priceStale: Boolean,
)

data class LedgerPage(
    val trades: List<Trade>,
    val nextBeforeLedgerId: Long?,
)
