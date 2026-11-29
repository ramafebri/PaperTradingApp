package org.trading.project.ui.portfolio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Valuation

class ValuationTextTest {
    private val asOf = Instant.fromEpochMilliseconds(1_764_000_000_000)

    @Test
    fun liveValuationShowsTheAmountWithoutACaption() {
        val valuation = Valuation.Live(
            Decimal.parse("10436.40"),
            Decimal.parse("302.85"),
            Decimal.parse("9.4640625"),
        )

        assertEquals("\$10,436.40", valuationHeadline(valuation))
        assertNull(valuationCaption(valuation))
        assertEquals("+\$302.85", valuationUnrealized(valuation))
        assertEquals("+9.46%", valuationUnrealizedPercent(valuation))
    }

    @Test
    fun staleValuationShowsTheAmountWithAnAsOfCaption() {
        val valuation = Valuation.Stale(
            Decimal.parse("10436.40"),
            Decimal.parse("302.85"),
            Decimal.parse("9.4640625"),
            asOf,
        )

        assertEquals("\$10,436.40", valuationHeadline(valuation))
        val caption = valuationCaption(valuation)
        assertTrue(caption?.startsWith("Last known price, as of ") == true)
        assertTrue(caption.matches(Regex(".*\\d{2}:\\d{2}$")))
        assertEquals("+9.46%", valuationUnrealizedPercent(valuation))
    }

    @Test
    fun cashOnlyShowsTheExactUsdTotalWithoutACaption() {
        val valuation = Valuation.CashOnly(Decimal.parse("10000.00"))

        assertEquals("\$10,000.00", valuationHeadline(valuation))
        assertNull(valuationCaption(valuation))
        assertEquals("\$0.00", valuationUnrealized(valuation))
        assertEquals("—", valuationUnrealizedPercent(valuation))
    }

    @Test
    fun unavailableShowsADashAndExplainsWhy() {
        assertEquals("—", valuationHeadline(Valuation.Unavailable))
        assertEquals("Valuation unavailable — waiting for a live price", valuationCaption(Valuation.Unavailable))
        assertEquals("Unavailable", valuationUnrealized(Valuation.Unavailable))
        assertEquals("—", valuationUnrealizedPercent(Valuation.Unavailable))
    }

    @Test
    fun missingPortfolioShowsADash() {
        assertEquals("—", valuationHeadline(null))
        assertNull(valuationCaption(null))
        assertEquals("Unavailable", valuationUnrealized(null))
        assertEquals("—", valuationUnrealizedPercent(null))
    }

    @Test
    fun unrealizedPnlIsSigned() {
        val valuation = Valuation.Live(
            Decimal.parse("10436.40"),
            Decimal.parse("-302.85"),
            Decimal.parse("-4.2"),
        )

        assertEquals("-\$302.85", valuationUnrealized(valuation))
        assertEquals("-4.20%", valuationUnrealizedPercent(valuation))
    }
}
