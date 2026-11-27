package org.trading.project.domain.math

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Wallet

class PortfolioAccountingTest {
    @Test
    fun reliefUsesDirectProrataNotRoundedAverage() {
        val wallet = wallet(btc = "3", basis = "100")
        assertEquals("33.33333333333333333333333333333333", PortfolioAccounting.costBasisRelieved(wallet, Decimal.ONE).toPlainString())
    }

    @Test
    fun valuationUsesRemainingBasis() {
        val wallet = wallet(btc = "2", basis = "100")
        val value = PortfolioAccounting.value(wallet, Decimal.parse("80"))
        assertEquals("10160", value.totalValue?.toPlainString())
        assertEquals("60", value.unrealizedPnl?.toPlainString())
        assertEquals("50", value.averageEntry.toPlainString())
    }

    @Test
    fun unavailablePriceRetainsAccounting() {
        val value = PortfolioAccounting.value(wallet(btc = "2", basis = "100"), null)
        assertEquals(null, value.totalValue)
        assertEquals(null, value.unrealizedPnl)
        assertEquals("50", value.averageEntry.toPlainString())
    }

    private fun wallet(btc: String, basis: String) = Wallet(
        usdBalance = Decimal.parse("10000"), btcBalance = Decimal.parse(btc),
        remainingCostBasis = Decimal.parse(basis), realizedPnl = Decimal.ZERO,
        revision = 0, createdAt = Instant.fromEpochMilliseconds(1), updatedAt = Instant.fromEpochMilliseconds(1),
    )
}
