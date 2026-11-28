package org.trading.project.domain.math

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.divide34

class PriceAxisScaleTest {
    @Test
    fun theStepComesFromTheVisibleSpanNotFromThePriceLevel() {
        val scale = priceAxisScale(Decimal.parse("59561.80"), Decimal.parse("59598.30"))

        assertEquals("10", scale.step.toPlainString())
        assertEquals("59560", scale.min.toPlainString())
        assertEquals("59600", scale.max.toPlainString())
        assertEquals(5, scale.tickCount())
    }

    @Test
    fun aFifteenMinuteWindowStaysLabeledNearTheSamePriceLevel() {
        val scale = priceAxisScale(Decimal.parse("59540"), Decimal.parse("59605"))

        assertEquals("20", scale.step.toPlainString())
        assertEquals(6, scale.tickCount())
    }

    @Test
    fun aDailyWindowUsesARoundStepOfItsOwnSpan() {
        val scale = priceAxisScale(Decimal.parse("54087.36"), Decimal.parse("81087.36"))

        assertEquals("5000", scale.step.toPlainString())
        assertEquals("50000", scale.min.toPlainString())
        assertEquals("85000", scale.max.toPlainString())
        assertTrue(scale.tickCount() in MIN_TICKS..MAX_TICKS)
    }

    @Test
    fun theStepKeepsAtLeastThreeTicksForEverySpan() {
        val spans = listOf("0", "0.05", "0.9", "1", "7", "36", "65", "300", "27000", "100000")
        val levels = listOf("1", "100", "60000", "1000000")
        for (level in levels) {
            val low = Decimal.parse(level)
            for (span in spans) {
                val high = low + Decimal.parse(span)
                val scale = priceAxisScale(low, high)
                assertTrue(scale.min <= low, "min $low/$span")
                assertTrue(scale.max >= high, "max $high/$span")
                assertTrue(scale.tickCount() in MIN_TICKS..MAX_TICKS, "$level/$span -> ${scale.tickCount()}")
                assertNiceStep(scale.step)
            }
        }
    }

    @Test
    fun aFlatWindowStillGetsARoundRange() {
        val scale = priceAxisScale(Decimal.parse("60000"), Decimal.parse("60000"))

        assertTrue(scale.min < Decimal.parse("60000"))
        assertTrue(scale.max > Decimal.parse("60000"))
        assertTrue(scale.tickCount() in MIN_TICKS..MAX_TICKS)
        assertNiceStep(scale.step)
    }

    @Test
    fun aWiderSpanNeverLowersTheStep() {
        var previous = Decimal.ZERO
        listOf("0", "10", "50", "200", "1000", "5000", "20000").forEach { span ->
            val scale = priceAxisScale(Decimal.parse("60000"), Decimal.parse("60000") + Decimal.parse(span))
            assertTrue(scale.step >= previous, "span $span lowered the step")
            previous = scale.step
        }
    }

    @Test
    fun theLowerBoundCanBeRaisedAboveZero() {
        val scale = priceAxisScale(Decimal.parse("10"), Decimal.parse("400"), minimum = Decimal.ZERO)

        assertEquals("0", scale.min.toPlainString())
        assertTrue(scale.max >= Decimal.parse("400"))
    }

    @Test
    fun theDecimalsMatchTheStepPrecision() {
        assertEquals(0, priceAxisScale(Decimal.parse("100"), Decimal.parse("1100")).decimals)
        assertEquals(1, priceAxisScale(Decimal.parse("100"), Decimal.parse("112.2")).decimals)
        assertEquals(2, priceAxisScale(Decimal.parse("100"), Decimal.parse("101.3")).decimals)
    }

    private fun assertNiceStep(step: Decimal) {
        val digits = step.toPlainString().replace(".", "").trimStart('0').trimEnd('0')
        assertTrue(digits in NICE_MANTISSAS, "step ${step.toPlainString()} is not a nice number")
    }

    private fun PriceAxisScale.tickCount(): Int {
        val whole = divide34(max - min, step).toPlainString().substringBefore('.')
        return whole.toInt() + 1
    }

    private companion object {
        const val MIN_TICKS = 3
        const val MAX_TICKS = 8
        val NICE_MANTISSAS = setOf("1", "2", "25", "5")
    }
}
