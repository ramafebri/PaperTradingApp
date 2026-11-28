package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlin.time.TimeSource
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.PriceAvailability
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.Valuation
import org.trading.project.domain.model.ValuationQuote
import org.trading.project.domain.model.Wallet

class PortfolioProjectionTest {
    private val now = Instant.fromEpochMilliseconds(1_700_000_000_000)
    private val quote = ValuationQuote(Decimal.parse("80"), now)
    private val wallet = Wallet(
        usdBalance = Decimal.parse("10000"),
        btcBalance = Decimal.parse("2"),
        remainingCostBasis = Decimal.parse("100"),
        realizedPnl = Decimal.ZERO,
        revision = 0,
        createdAt = now,
        updatedAt = now,
    )

    @Test
    fun liveQuoteDerivesALiveValuationAndAvailability() {
        val state = AppUiState(wallet = wallet, livePrice = snapshot(), displayQuote = quote)
        val projected = state.withDerivedPortfolio()
        assertEquals(PriceAvailability.LIVE, projected.priceAvailability)
        val valuation = assertIs<Valuation.Live>(projected.portfolio?.valuation)
        assertEquals("10160", valuation.total.toPlainString())
        assertEquals("60", valuation.unrealizedPnl.toPlainString())
    }

    @Test
    fun retainedQuoteWithoutLivePriceIsStale() {
        val state = AppUiState(wallet = wallet, displayQuote = quote)
        val projected = state.withDerivedPortfolio()
        assertEquals(PriceAvailability.STALE, projected.priceAvailability)
        val valuation = assertIs<Valuation.Stale>(projected.portfolio?.valuation)
        assertEquals("10160", valuation.total.toPlainString())
        assertEquals(now, valuation.asOf)
    }

    @Test
    fun noQuoteAndNoBtcIsCashOnly() {
        val cash = wallet.copy(btcBalance = Decimal.ZERO, remainingCostBasis = Decimal.ZERO)
        val projected = AppUiState(wallet = cash).withDerivedPortfolio()
        assertEquals(PriceAvailability.UNAVAILABLE, projected.priceAvailability)
        val valuation = assertIs<Valuation.CashOnly>(projected.portfolio?.valuation)
        assertEquals("10000", valuation.total.toPlainString())
    }

    @Test
    fun btcWithoutAQuoteIsUnavailable() {
        val projected = AppUiState(wallet = wallet).withDerivedPortfolio()
        assertEquals(PriceAvailability.UNAVAILABLE, projected.priceAvailability)
        assertIs<Valuation.Unavailable>(projected.portfolio?.valuation)
    }

    @Test
    fun noWalletDerivesNoPortfolio() {
        assertNull(AppUiState(displayQuote = quote).withDerivedPortfolio().portfolio)
    }

    private fun snapshot(): PriceSnapshot = PriceSnapshot(
        price = Decimal.parse("80"),
        sourceAt = now,
        receivedAt = now,
        freshnessMark = TimeSource.Monotonic.markNow(),
        sessionId = 1,
        tickId = 1,
        candle = Candle(
            openTime = now,
            closeTime = now,
            open = Decimal.parse("80"),
            high = Decimal.parse("80"),
            low = Decimal.parse("80"),
            close = Decimal.parse("80"),
            volume = Decimal.ZERO,
        ),
    )
}
