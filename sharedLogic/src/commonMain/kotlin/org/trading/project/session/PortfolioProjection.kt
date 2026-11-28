package org.trading.project.session

import org.trading.project.domain.math.PortfolioAccounting
import org.trading.project.domain.model.Portfolio

/**
 * The only place the portfolio is derived. Callers must not compute or pass a price themselves:
 * the valuation then always matches the wallet, the retained display quote, and the live price
 * that produced the current availability.
 */
internal fun AppUiState.withDerivedPortfolio(): AppUiState = copy(
    portfolio = wallet?.let { wallet ->
        Portfolio(
            averageEntry = PortfolioAccounting.averageEntry(wallet),
            valuation = PortfolioAccounting.valuation(wallet, displayQuote, livePrice != null),
        )
    },
)
