package org.trading.project.domain.model

import com.ionspin.kotlin.bignum.decimal.BigDecimal
import com.ionspin.kotlin.bignum.decimal.DecimalMode
import com.ionspin.kotlin.bignum.decimal.RoundingMode

@kotlin.jvm.JvmInline
value class Decimal internal constructor(internal val value: BigDecimal) : Comparable<Decimal> {
    override fun compareTo(other: Decimal): Int = value.compare(other.value)
    operator fun plus(other: Decimal): Decimal = Decimal(value + other.value)
    operator fun minus(other: Decimal): Decimal = Decimal(value - other.value)
    operator fun times(other: Decimal): Decimal = Decimal(value * other.value)
    operator fun unaryMinus(): Decimal = Decimal(-value)
    fun isZero(): Boolean = value.signum() == 0
    fun isPositive(): Boolean = value.signum() > 0
    fun isNegative(): Boolean = value.signum() < 0
    fun toPlainString(): String = value.toPlainString()
    override fun toString(): String = toPlainString()

    companion object {
        val ZERO = Decimal(BigDecimal.ZERO)
        val ONE = Decimal(BigDecimal.ONE)
        fun parse(value: String): Decimal {
            require(CANONICAL_DECIMAL.matches(value)) { "Invalid decimal: $value" }
            return Decimal(BigDecimal.parseString(value))
        }
        fun fromLong(value: Long): Decimal = Decimal(BigDecimal.fromLong(value))
        internal fun divide(dividend: Decimal, divisor: Decimal): Decimal {
            require(!divisor.isZero()) { "Cannot divide by zero" }
            return Decimal(dividend.value.divide(divisor.value, DIVISION_MODE))
        }
        internal fun rounded(value: Decimal, places: Long): Decimal = Decimal(
            value.value.roundToDigitPositionAfterDecimalPoint(places, RoundingMode.ROUND_HALF_AWAY_FROM_ZERO),
        )
        private val DIVISION_MODE = DecimalMode(
            decimalPrecision = 34,
            roundingMode = RoundingMode.TOWARDS_ZERO,
        )
        private val CANONICAL_DECIMAL = Regex("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?")
    }
}

fun divide34(dividend: Decimal, divisor: Decimal): Decimal = Decimal.divide(dividend, divisor)
fun Decimal.roundedForDisplay(places: Int): Decimal = Decimal.rounded(this, places.toLong())
