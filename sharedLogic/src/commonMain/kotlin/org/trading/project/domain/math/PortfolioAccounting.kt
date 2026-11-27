package org.trading.project.domain.math

import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Portfolio
import org.trading.project.domain.model.Wallet
import org.trading.project.domain.model.divide34

object PortfolioAccounting {
    fun costBasisRelieved(preSaleWallet: Wallet, quantitySold: Decimal): Decimal {
        require(quantitySold.isPositive() && quantitySold <= preSaleWallet.btcBalance)
        require(preSaleWallet.btcBalance.isPositive())
        return divide34(
            preSaleWallet.remainingCostBasis * quantitySold,
            preSaleWallet.btcBalance,
        )
    }

    fun averageEntry(wallet: Wallet): Decimal = if (wallet.totalBtc.isPositive()) {
        divide34(wallet.totalCostBasis, wallet.totalBtc)
    } else {
        Decimal.ZERO
    }

    fun value(wallet: Wallet, price: Decimal?, stale: Boolean = false): Portfolio = Portfolio(
        wallet = wallet,
        totalValue = price?.let { wallet.totalUsd + wallet.totalBtc * it },
        averageEntry = averageEntry(wallet),
        unrealizedPnl = price?.let { wallet.totalBtc * it - wallet.totalCostBasis },
        priceAvailable = price != null,
        priceStale = stale,
    )
}
