package org.trading.project.domain.math

import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Wallet
import org.trading.project.domain.model.divide34
import org.trading.project.domain.model.roundedForDisplay

object TradeMath {
    fun quantityFor(usdAmount: Decimal, executionPrice: Decimal): Decimal {
        require(usdAmount.isPositive()) { "Amount must be positive" }
        require(executionPrice.isPositive()) { "Price must be positive" }
        return divide34(usdAmount, executionPrice).also { require(it.isPositive()) { "Quantity is zero" } }
    }

    fun parseAmount(input: String): Decimal? = parsePositive(input, USD_AMOUNT_PATTERN)

    fun parseBtcAmount(input: String): Decimal? = parsePositive(input, BTC_AMOUNT_PATTERN)

    fun acceptsAmountInput(input: String, side: OrderSide): Boolean = when (side) {
        OrderSide.BUY -> acceptsUsdAmountInput(input)
        OrderSide.SELL -> acceptsBtcAmountInput(input)
    }

    fun acceptsUsdAmountInput(input: String): Boolean = USD_INPUT_PATTERN.matches(input)

    fun acceptsBtcAmountInput(input: String): Boolean = BTC_INPUT_PATTERN.matches(input)

    fun limitTotal(quantityBtc: Decimal, price: Decimal): Decimal = floorToCents(quantityBtc * price)

    fun limitQuantity(usdTotal: Decimal, price: Decimal): Decimal = floorToSatoshis(divide34(usdTotal, price))

    fun preset(side: OrderSide, preset: AmountPreset, wallet: Wallet): Decimal {
        val fraction = divide34(Decimal.fromLong(preset.numerator), Decimal.fromLong(preset.denominator))
        return when (side) {
            OrderSide.BUY -> floorToCents(wallet.usdBalance * fraction)
            OrderSide.SELL -> floorToSatoshis(wallet.btcBalance * fraction)
        }
    }

    fun floorToCents(value: Decimal): Decimal = floorToScale(value, 100)

    fun floorToSatoshis(value: Decimal): Decimal = floorToScale(value, 100_000_000)

    fun displayUsd(value: Decimal): String = value.roundedForDisplay(2).toPlainString()
    fun displayBtc(value: Decimal): String = value.roundedForDisplay(8).toPlainString()

    private fun parsePositive(input: String, pattern: Regex): Decimal? {
        if (!pattern.matches(input)) return null
        return Decimal.parse(input).takeIf { it.isPositive() }
    }

    private fun floorToScale(value: Decimal, scale: Long): Decimal {
        val factor = Decimal.fromLong(scale)
        val scaled = value * factor
        return Decimal.parse(scaled.toPlainString().substringBefore('.')) / factor
    }

    private operator fun Decimal.div(other: Decimal): Decimal = divide34(this, other)
    private val USD_AMOUNT_PATTERN = Regex("(?:0|[1-9][0-9]*)(?:\\.[0-9]{1,2})?")
    private val BTC_AMOUNT_PATTERN = Regex("(?:0|[1-9][0-9]*)(?:\\.[0-9]{1,8})?")
    private val USD_INPUT_PATTERN = Regex("[0-9]*(?:\\.[0-9]{0,2})?")
    private val BTC_INPUT_PATTERN = Regex("[0-9]*(?:\\.[0-9]{0,8})?")
}
