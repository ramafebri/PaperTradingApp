package org.trading.project.domain.math

import com.ionspin.kotlin.bignum.decimal.DecimalMode
import com.ionspin.kotlin.bignum.decimal.RoundingMode
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.divide34

/**
 * Bounds and tick step of a value axis fitted to a visible range.
 *
 * [step] is always a "nice" number (1, 2, 2.5, or 5 times a power of ten), so every tick is a
 * round value, and [min] and [max] are multiples of it. [decimals] is the smallest precision that
 * prints a tick exactly.
 */
data class PriceAxisScale(
    val min: Decimal,
    val max: Decimal,
    val step: Decimal,
    val decimals: Int,
)

/**
 * Fits an axis around the visible [low]..[high] values.
 *
 * The range takes [PADDING_FRACTION] of padding on both sides and is then widened to the nearest
 * multiples of [PriceAxisScale.step], so values never touch the axis edges and the step stays put
 * while they move within one interval. [step] derives from the span of the visible values rather
 * than from their magnitude, which keeps the axis labeled on short intervals and when zoomed in.
 *
 * [minimum] raises the lower bound when padding would go below it, as account values must not be
 * plotted under zero. Zero is a multiple of every step, so the bound stays round.
 */
fun priceAxisScale(
    low: Decimal,
    high: Decimal,
    targetTicks: Int = DEFAULT_TARGET_TICKS,
    minimum: Decimal? = null,
): PriceAxisScale {
    require(targetTicks >= MIN_TARGET_TICKS) { "A price axis needs at least $MIN_TARGET_TICKS ticks" }
    require(low <= high) { "The axis low must not exceed its high" }
    val span = maxOf(high - low, maxOf(low.abs(), high.abs()) * MIN_SPAN_FRACTION, MIN_SPAN)
    val padding = span * PADDING_FRACTION
    val step = niceStepAtLeast(divide34(span * (ONE + PADDING_FRACTION * TWO), targetTicks.asDecimal()))
    val snappedMin = floorToStep(low - padding, step.value)
    val min = minimum?.takeIf { it > snappedMin } ?: snappedMin
    var max = ceilToStep(high + padding, step.value)
    while (max - min < step.value * TWO) max += step.value
    return PriceAxisScale(min = min, max = max, step = step.value, decimals = step.decimals)
}

private data class NiceStep(val value: Decimal, val decimals: Int)

/**
 * The smallest nice step that is at least [target].
 *
 * [exponent] tracks the power of ten the mantissa multiplies, so a mantissa of 2.5 (one decimal
 * digit) at 10^-1 reports two decimals, while the same mantissa at 10^3 reports none.
 */
private fun niceStepAtLeast(target: Decimal): NiceStep {
    require(target.isPositive()) { "A price axis step must be positive" }
    var decade = ONE
    var exponent = 0
    while (decade > target) {
        decade = divide34(decade, TEN)
        exponent--
    }
    while (decade * TEN <= target) {
        decade *= TEN
        exponent++
    }
    MANTISSAS.forEach { (multiplier, mantissaDecimals) ->
        val candidate = decade * multiplier
        if (candidate >= target) return NiceStep(candidate, maxOf(0, mantissaDecimals - exponent))
    }
    return NiceStep(decade * TEN, maxOf(0, -exponent))
}

private fun floorToStep(value: Decimal, step: Decimal): Decimal =
    Decimal(value.value.divide(step.value, DIVISION_MODE).floor() * step.value)

private fun ceilToStep(value: Decimal, step: Decimal): Decimal =
    Decimal(value.value.divide(step.value, DIVISION_MODE).ceil() * step.value)

private fun Decimal.abs(): Decimal = if (isNegative()) -this else this

private fun Int.asDecimal(): Decimal = Decimal.fromLong(toLong())

private val ONE = Decimal.ONE
private val TWO = Decimal.fromLong(2)
private val FIVE = Decimal.fromLong(5)
private val TEN = Decimal.fromLong(10)
private val PADDING_FRACTION = Decimal.parse("0.04")
private val MIN_SPAN_FRACTION = Decimal.parse("0.0001")
private val MIN_SPAN = Decimal.parse("0.01")
private val HALF_STEP = Decimal.parse("2.5")
private val MANTISSAS: List<Pair<Decimal, Int>> = listOf(
    ONE to 0,
    TWO to 0,
    HALF_STEP to 1,
    FIVE to 0,
    TEN to 0,
)
private val DIVISION_MODE = DecimalMode(decimalPrecision = 34, roundingMode = RoundingMode.TOWARDS_ZERO)
private const val DEFAULT_TARGET_TICKS = 6
private const val MIN_TARGET_TICKS = 3
