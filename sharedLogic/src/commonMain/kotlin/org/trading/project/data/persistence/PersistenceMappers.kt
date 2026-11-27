package org.trading.project.data.persistence

import kotlin.time.Instant
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.Wallet

internal fun org.trading.project.data.persistence.Wallet.toDomain(): Wallet = Wallet(
    usdBalance = usd_balance,
    btcBalance = btc_balance,
    remainingCostBasis = remaining_cost_basis,
    realizedPnl = realized_pnl,
    revision = revision,
    createdAt = Instant.fromEpochMilliseconds(created_at_epoch_ms),
    updatedAt = Instant.fromEpochMilliseconds(updated_at_epoch_ms),
    reservedUsd = reserved_usd,
    reservedBtc = reserved_btc,
    reservedCostBasis = reserved_cost_basis,
)

internal fun org.trading.project.data.persistence.Trade.toDomain(): Trade = Trade(
    ledgerId = ledger_id,
    localOrderId = local_order_id,
    side = OrderSide.valueOf(side),
    executionPrice = execution_price,
    btcQuantity = btc_quantity,
    usdAmount = usd_amount,
    feeUsd = fee_usd,
    priceSourceAt = Instant.fromEpochMilliseconds(price_source_at_epoch_ms),
    priceReceivedAt = Instant.fromEpochMilliseconds(price_received_at_epoch_ms),
    recordedAt = Instant.fromEpochMilliseconds(recorded_at_epoch_ms),
)

internal fun org.trading.project.data.persistence.Candle.toDomain(): Candle = Candle(
    openTime = Instant.fromEpochMilliseconds(open_time_epoch_ms),
    closeTime = Instant.fromEpochMilliseconds(close_time_epoch_ms),
    open = open_price,
    high = high_price,
    low = low_price,
    close = close_price,
    volume = base_asset_volume,
)

internal fun org.trading.project.data.persistence.Limit_order.toDomain(): LimitOrder = LimitOrder(
    localOrderId = local_order_id,
    side = OrderSide.valueOf(side),
    limitPrice = limit_price,
    quantity = quantity,
    usdValue = usd_value,
    reservedCostBasis = reserved_cost_basis,
    filledQuantity = filled_quantity,
    status = LimitOrderStatus.valueOf(status),
    createdAt = Instant.fromEpochMilliseconds(created_at_epoch_ms),
    updatedAt = Instant.fromEpochMilliseconds(updated_at_epoch_ms),
)
