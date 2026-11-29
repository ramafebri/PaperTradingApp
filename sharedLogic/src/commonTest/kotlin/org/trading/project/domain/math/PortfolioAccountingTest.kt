package org.trading.project.domain.math

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Valuation
import org.trading.project.domain.model.ValuationQuote
import org.trading.project.domain.model.Wallet

class PortfolioAccountingTest {
    private val quote = ValuationQuote(Decimal.parse("80"), Instant.fromEpochMilliseconds(123))

    @Test
    fun reliefUsesDirectProrataNotRoundedAverage() {
        val wallet = wallet(btc = "3", basis = "100")
        assertEquals("33.33333333333333333333333333333333", PortfolioAccounting.costBasisRelieved(wallet, Decimal.ONE).toPlainString())
    }

    @Test
    fun liveValuationUsesRemainingBasis() {
        val wallet = wallet(btc = "2", basis = "100")
        val value = PortfolioAccounting.valuation(wallet, quote, live = true)
        assertIs<Valuation.Live>(value)
        assertEquals("10160", value.total.toPlainString())
        assertEquals("60", value.unrealizedPnl.toPlainString())
        assertEquals("60", value.unrealizedPnlPercent?.toPlainString())
        assertEquals("50", PortfolioAccounting.averageEntry(wallet).toPlainString())
    }

    @Test
    fun aLossIsANegativePercentageOfCostBasis() {
        val lossQuote = ValuationQuote(Decimal.parse("40"), Instant.fromEpochMilliseconds(123))
        val value = PortfolioAccounting.valuation(wallet(btc = "2", basis = "100"), lossQuote, live = true)
        assertEquals("-20", value.unrealizedPnlPercent?.toPlainString())
    }

    @Test
    fun percentageUsesReservedCostBasisAndQuantity() {
        val wallet = wallet(btc = "2", basis = "100", reservedBtc = "1", reservedCostBasis = "50")
        val value = PortfolioAccounting.valuation(wallet, quote, live = true)
        assertEquals("60", value.unrealizedPnlPercent?.toPlainString())
    }

    @Test
    fun staleValuationKeepsTheSamePercentage() {
        val value = PortfolioAccounting.valuation(wallet(btc = "2", basis = "100"), quote, live = false)
        assertIs<Valuation.Stale>(value)
        assertEquals("60", value.unrealizedPnlPercent?.toPlainString())
    }

    @Test
    fun zeroCostBasisHasNoBreakeven() {
        val value = PortfolioAccounting.valuation(wallet(btc = "1", basis = "0"), quote, live = true)
        assertEquals("80", value.unrealizedPnl?.toPlainString())
        assertEquals(null, value.unrealizedPnlPercent)
    }

    @Test
    fun staleValuationKeepsTheAmountsAndTheQuoteTime() {
        val value = PortfolioAccounting.valuation(wallet(btc = "2", basis = "100"), quote, live = false)
        assertIs<Valuation.Stale>(value)
        assertEquals("10160", value.total.toPlainString())
        assertEquals("60", value.unrealizedPnl.toPlainString())
        assertEquals(quote.asOf, value.asOf)
    }

    @Test
    fun unavailablePriceRetainsAccounting() {
        val wallet = wallet(btc = "2", basis = "100")
        val value = PortfolioAccounting.valuation(wallet, null, live = false)
        assertIs<Valuation.Unavailable>(value)
        assertEquals(null, value.total)
        assertEquals(null, value.unrealizedPnl)
        assertEquals(null, value.unrealizedPnlPercent)
        assertEquals("50", PortfolioAccounting.averageEntry(wallet).toPlainString())
    }

    @Test
    fun cashOnlyValuesExactlyAtTheUsdBalanceWithoutAQuote() {
        val wallet = wallet(btc = "0", basis = "0", btcBalance = "0")
        val value = PortfolioAccounting.valuation(wallet, null, live = false)
        assertIs<Valuation.CashOnly>(value)
        assertEquals("10000", value.total.toPlainString())
        assertEquals("0", value.unrealizedPnl.toPlainString())
        assertEquals(null, value.unrealizedPnlPercent)
    }

    @Test
    fun cashOnlyIgnoresAnAvailableQuote() {
        val value = PortfolioAccounting.valuation(wallet(btc = "0", basis = "0", btcBalance = "0"), quote, live = true)
        assertIs<Valuation.CashOnly>(value)
        assertEquals("10000", value.total.toPlainString())
    }

    @Test
    fun reservedBalancesAreIncludedButDoNotNeedAQuote() {
        val wallet = wallet(btc = "2", basis = "100", reservedBtc = "1", reservedCostBasis = "50")
        val value = PortfolioAccounting.valuation(wallet, quote, live = true)
        assertIs<Valuation.Live>(value)
        assertEquals("10240", value.total.toPlainString())
        assertEquals("90", value.unrealizedPnl.toPlainString())
    }

    private fun wallet(
        btc: String,
        basis: String,
        btcBalance: String = btc,
        reservedBtc: String = "0",
        reservedCostBasis: String = "0",
    ) = Wallet(
        usdBalance = Decimal.parse("10000"), btcBalance = Decimal.parse(btcBalance),
        remainingCostBasis = Decimal.parse(basis), realizedPnl = Decimal.ZERO,
        revision = 0, createdAt = Instant.fromEpochMilliseconds(1), updatedAt = Instant.fromEpochMilliseconds(1),
        reservedBtc = Decimal.parse(reservedBtc), reservedCostBasis = Decimal.parse(reservedCostBasis),
    )
}
