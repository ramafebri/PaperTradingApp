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

    /** Plain numeric form used to seed editable input fields; UI display uses [displayUsdAmount]. */
    fun displayUsd(value: Decimal): String = value.roundedForDisplay(2).toPlainString()

    fun displayBtc(value: Decimal): String = value.roundedForDisplay(8).toPlainString()

    fun displayPercentage(value: Decimal): String = value.roundedForDisplay(2).toPlainString()

    /** A percentage with a `%` mark and a `+` only for a positive value that rounds to non-zero. */
    fun displaySignedPercent(value: Decimal): String {
        val rounded = value.roundedForDisplay(2)
        val plain = twoDecimals(rounded)
        return if (rounded.isPositive()) "+$plain%" else "$plain%"
    }

    fun displayUsdAmount(value: Decimal): String {
        val rounded = value.roundedForDisplay(2)
        if (rounded.isZero()) return "\$0.00"
        val plain = rounded.toPlainString()
        val negative = plain.startsWith("-")
        val body = "\$${groupedCents(plain.removePrefix("-"))}"
        return if (negative) "-$body" else body
    }

    /** Grouped two-decimal amount with no currency mark, e.g. a 24h BTC volume of `21,841.48`. */
    fun displayGroupedAmount(value: Decimal): String {
        val plain = value.roundedForDisplay(2).toPlainString()
        val negative = plain.startsWith("-")
        val body = groupedCents(plain.removePrefix("-"))
        return if (negative) "-$body" else body
    }

    fun displaySignedUsdAmount(value: Decimal): String {
        val amount = displayUsdAmount(value)
        return if (value.isPositive()) "+$amount" else amount
    }

    /**
     * Read-only BTC quantity: at most eight decimals, trailing zeros trimmed, no grouping.
     * Like the other display helpers this rounds a copy; the stored value is untouched.
     */
    fun displayBtcAmount(value: Decimal): String {
        val plain = value.roundedForDisplay(BTC_DISPLAY_DECIMALS).toPlainString()
        val negative = plain.startsWith("-")
        val unsigned = plain.removePrefix("-")
        val whole = unsigned.substringBefore('.').trimStart('0').ifEmpty { "0" }
        val fraction = unsigned.substringAfter('.', "").trimEnd('0')
        val body = if (fraction.isEmpty()) whole else "$whole.$fraction"
        return if (negative) "-$body" else body
    }

    private fun parsePositive(input: String, pattern: Regex): Decimal? {
        if (!pattern.matches(input)) return null
        return Decimal.parse(input).takeIf { it.isPositive() }
    }

    private fun floorToScale(value: Decimal, scale: Long): Decimal {
        val factor = Decimal.fromLong(scale)
        val scaled = value * factor
        return Decimal.parse(scaled.toPlainString().substringBefore('.')) / factor
    }

    /**
     * Dense form for large USD volumes: `1.33B`, `566.67M`, always two decimals and no grouping.
     * Values below 1000 fall back to [displayUsdAmount]. Rounding may promote a value to the next
     * unit (999.999M renders as `1.00B`) so the suffix never contradicts the magnitude.
     */
    fun displayCompactUsd(value: Decimal): String {
        if (value.isNegative()) return "-" + displayCompactUsd(-value)
        val index = COMPACT_UNITS.indexOfFirst { value >= it.threshold }
        if (index < 0) return displayUsdAmount(value)
        val unit = COMPACT_UNITS[index]
        val scaled = divide34(value, unit.threshold).roundedForDisplay(2)
        if (scaled >= COMPACT_PROMOTION && index > 0) {
            val larger = COMPACT_UNITS[index - 1]
            return twoDecimals(divide34(value, larger.threshold)) + larger.suffix
        }
        return twoDecimals(scaled) + unit.suffix
    }

    private fun twoDecimals(value: Decimal): String {
        val plain = value.roundedForDisplay(2).toPlainString()
        val fraction = plain.substringAfter('.', "").padEnd(2, '0').take(2)
        return "${plain.substringBefore('.')}.$fraction"
    }

    private fun groupedCents(unsigned: String): String {
        val whole = unsigned.substringBefore('.')
        val fraction = unsigned.substringAfter('.', "").padEnd(2, '0').take(2)
        val grouped = whole.reversed().chunked(USD_GROUP_DIGITS).joinToString(",").reversed()
        return "$grouped.$fraction"
    }

    private operator fun Decimal.div(other: Decimal): Decimal = divide34(this, other)
    private const val USD_GROUP_DIGITS = 3
    private const val BTC_DISPLAY_DECIMALS = 8
    private val COMPACT_PROMOTION = Decimal.fromLong(1000)
    private val COMPACT_UNITS = listOf(
        CompactUnit(Decimal.parse("1000000000000"), "T"),
        CompactUnit(Decimal.parse("1000000000"), "B"),
        CompactUnit(Decimal.parse("1000000"), "M"),
        CompactUnit(Decimal.parse("1000"), "K"),
    )
    private class CompactUnit(val threshold: Decimal, val suffix: String)
    private val USD_AMOUNT_PATTERN = Regex("(?:0|[1-9][0-9]*)(?:\\.[0-9]{1,2})?")
    private val BTC_AMOUNT_PATTERN = Regex("(?:0|[1-9][0-9]*)(?:\\.[0-9]{1,8})?")
    private val USD_INPUT_PATTERN = Regex("[0-9]*(?:\\.[0-9]{0,2})?")
    private val BTC_INPUT_PATTERN = Regex("[0-9]*(?:\\.[0-9]{0,8})?")
}
