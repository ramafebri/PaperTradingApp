package org.trading.project.domain.math

import kotlin.time.Instant
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.OrderRequest
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTransition
import org.trading.project.domain.model.Wallet

object WalletTransition {
    fun create(
        wallet: Wallet,
        request: OrderRequest,
        snapshot: PriceSnapshot,
        recordedAt: Instant,
    ): TradeTransition {
        val quantity = when (request.unit) {
            AmountUnit.USD -> TradeMath.quantityFor(request.amount, snapshot.price)
            AmountUnit.BTC -> request.amount.also { require(it.isPositive()) { "Quantity must be positive" } }
        }
        val usdAmount = when (request.unit) {
            AmountUnit.USD -> request.amount
            AmountUnit.BTC -> request.amount * snapshot.price
        }
        val expectedUnit = when (request.side) {
            OrderSide.BUY -> AmountUnit.USD
            OrderSide.SELL -> AmountUnit.BTC
        }
        require(request.unit == expectedUnit) { "Amount unit does not match order side" }
        val updatedWallet = when (request.side) {
            OrderSide.BUY -> buy(wallet, usdAmount, quantity, recordedAt)
            OrderSide.SELL -> sell(wallet, usdAmount, quantity, recordedAt)
        }
        return TradeTransition(
            request = request,
            snapshot = snapshot,
            expectedRevision = wallet.revision,
            updatedWallet = updatedWallet,
            trade = Trade(
                ledgerId = 0,
                localOrderId = request.localOrderId,
                side = request.side,
                executionPrice = snapshot.price,
                btcQuantity = quantity,
                usdAmount = usdAmount,
                priceSourceAt = snapshot.sourceAt,
                priceReceivedAt = snapshot.receivedAt,
                recordedAt = recordedAt,
            ),
        )
    }

    private fun buy(wallet: Wallet, amount: Decimal, quantity: Decimal, now: Instant): Wallet {
        require(amount <= wallet.usdBalance) { "Insufficient USD balance" }
        return wallet.copy(
            usdBalance = wallet.usdBalance - amount,
            btcBalance = wallet.btcBalance + quantity,
            remainingCostBasis = wallet.remainingCostBasis + amount,
            updatedAt = now,
        )
    }

    private fun sell(wallet: Wallet, amount: Decimal, quantity: Decimal, now: Instant): Wallet {
        require(quantity <= wallet.btcBalance) { "Insufficient BTC balance" }
        val relieved = PortfolioAccounting.costBasisRelieved(wallet, quantity)
        val remainingBtc = wallet.btcBalance - quantity
        return wallet.copy(
            usdBalance = wallet.usdBalance + amount,
            btcBalance = remainingBtc,
            remainingCostBasis = if (remainingBtc.isZero()) Decimal.ZERO else wallet.remainingCostBasis - relieved,
            realizedPnl = wallet.realizedPnl + amount - relieved,
            updatedAt = now,
        )
    }

    fun reserve(wallet: Wallet, order: LimitOrder, now: Instant): Wallet = when (order.side) {
        OrderSide.BUY -> {
            require(order.usdValue <= wallet.usdBalance) { "Insufficient USD balance" }
            wallet.copy(
                usdBalance = wallet.usdBalance - order.usdValue,
                reservedUsd = wallet.reservedUsd + order.usdValue,
                updatedAt = now,
            )
        }
        OrderSide.SELL -> {
            require(order.quantity <= wallet.btcBalance) { "Insufficient BTC balance" }
            wallet.copy(
                btcBalance = wallet.btcBalance - order.quantity,
                reservedBtc = wallet.reservedBtc + order.quantity,
                remainingCostBasis = wallet.remainingCostBasis - order.reservedCostBasis,
                reservedCostBasis = wallet.reservedCostBasis + order.reservedCostBasis,
                updatedAt = now,
            )
        }
    }

    fun settleFill(wallet: Wallet, order: LimitOrder, now: Instant): Wallet = when (order.side) {
        OrderSide.BUY -> wallet.copy(
            reservedUsd = wallet.reservedUsd - order.usdValue,
            btcBalance = wallet.btcBalance + order.quantity,
            remainingCostBasis = wallet.remainingCostBasis + order.usdValue,
            updatedAt = now,
        )
        OrderSide.SELL -> wallet.copy(
            reservedBtc = wallet.reservedBtc - order.quantity,
            reservedCostBasis = wallet.reservedCostBasis - order.reservedCostBasis,
            usdBalance = wallet.usdBalance + order.usdValue,
            realizedPnl = wallet.realizedPnl + order.usdValue - order.reservedCostBasis,
            updatedAt = now,
        )
    }

    fun release(wallet: Wallet, order: LimitOrder, now: Instant): Wallet = when (order.side) {
        OrderSide.BUY -> wallet.copy(
            usdBalance = wallet.usdBalance + order.usdValue,
            reservedUsd = wallet.reservedUsd - order.usdValue,
            updatedAt = now,
        )
        OrderSide.SELL -> wallet.copy(
            btcBalance = wallet.btcBalance + order.quantity,
            reservedBtc = wallet.reservedBtc - order.quantity,
            remainingCostBasis = wallet.remainingCostBasis + order.reservedCostBasis,
            reservedCostBasis = wallet.reservedCostBasis - order.reservedCostBasis,
            updatedAt = now,
        )
    }
}
