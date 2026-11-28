package org.trading.project.domain.math

import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Valuation
import org.trading.project.domain.model.ValuationQuote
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

    fun valuation(wallet: Wallet, quote: ValuationQuote?, live: Boolean): Valuation {
        if (wallet.totalBtc.isZero()) return Valuation.CashOnly(wallet.totalUsd)
        if (quote == null) return Valuation.Unavailable
        val total = wallet.totalUsd + wallet.totalBtc * quote.price
        val unrealized = wallet.totalBtc * quote.price - wallet.totalCostBasis
        return if (live) {
            Valuation.Live(total, unrealized)
        } else {
            Valuation.Stale(total, unrealized, quote.asOf)
        }
    }
}
