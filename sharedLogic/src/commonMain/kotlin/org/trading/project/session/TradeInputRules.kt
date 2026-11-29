package org.trading.project.session

import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Wallet

internal fun normalizeInput(value: String): String =
    if (value.startsWith('.')) "0${value.drop(1)}" else value

internal fun parseInputAmount(value: String, side: OrderSide): Decimal? = when (side) {
    OrderSide.BUY -> TradeMath.parseAmount(value)
    OrderSide.SELL -> TradeMath.parseBtcAmount(value)
}

internal fun inputErrorMessage(side: OrderSide): String = when (side) {
    OrderSide.BUY -> "Enter a positive USD amount with at most 2 decimals"
    OrderSide.SELL -> "Enter a positive BTC amount with at most 8 decimals"
}

internal fun hasInsufficientBalance(
    side: OrderSide,
    quantity: Decimal?,
    price: Decimal?,
    wallet: Wallet?,
): Boolean = when (side) {
    OrderSide.BUY -> insufficientBuyBalance(quantity, price, wallet?.usdBalance)
    OrderSide.SELL -> insufficientSellBalance(quantity, wallet?.btcBalance)
}

private fun insufficientBuyBalance(quantity: Decimal?, price: Decimal?, usdBalance: Decimal?): Boolean {
    if (quantity == null || price == null || usdBalance == null) return false
    return quantity * price > usdBalance
}

private fun insufficientSellBalance(quantity: Decimal?, btcBalance: Decimal?): Boolean {
    if (quantity == null || btcBalance == null) return false
    return quantity > btcBalance
}
