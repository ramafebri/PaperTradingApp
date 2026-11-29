package org.trading.project.ui.portfolio

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EquityAxisFormatTest {

    @Test
    fun amountsUnderAMillionKeepTheirExactDigits() {
        assertEquals("\$0", formatEquityAxisLabel(0.0, 0))
        assertEquals("\$9,850.25", formatEquityAxisLabel(9_850.25, 2))
        assertEquals("\$55,000", formatEquityAxisLabel(55_000.0, 0))
        assertEquals("\$999,999", formatEquityAxisLabel(999_999.0, 0))
    }

    @Test
    fun largeAmountsUseOneDecimalAndAMagnitudeSuffix() {
        assertEquals("\$1.0M", formatEquityAxisLabel(1_000_000.0, 0))
        assertEquals("\$5.5M", formatEquityAxisLabel(5_500_000.0, 0))
        assertEquals("\$5.5B", formatEquityAxisLabel(5_500_000_000.0, 0))
        assertEquals("\$5.5T", formatEquityAxisLabel(5_500_000_000_000.0, 0))
    }

    @Test
    fun valuesPastTrillionsUseScientificNotation() {
        assertEquals("\$5.5e18", formatEquityAxisLabel(5.5e18, 0))
        assertEquals("\$5.5e43", formatEquityAxisLabel(5.5e43, 0))
    }

    @Test
    fun nonFiniteValuesShowADash() {
        assertEquals("—", formatEquityAxisLabel(Double.NaN, 0))
        assertEquals("—", formatEquityAxisLabel(Double.POSITIVE_INFINITY, 0))
    }

    @Test
    fun everyLabelStaysNarrowEnoughForTheAxis() {
        for (exponent in 6..300) {
            for (mantissa in listOf(1.0, 2.5, 5.5, 9.9)) {
                val label = formatEquityAxisLabel(mantissa * 10.0.pow(exponent), 2)
                assertTrue(label.length <= 11, "Label '$label' is too wide at 1e$exponent")
            }
        }
    }
}
