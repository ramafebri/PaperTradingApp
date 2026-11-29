package org.trading.project.domain.model

import kotlin.time.Instant

/** A price observed for valuation display, with the wall-clock time it was received. */
data class ValuationQuote(
    val price: Decimal,
    val asOf: Instant,
)

/**
 * One derived portfolio valuation. [total] is null only when [Unavailable]; a cash-only wallet is
 * valued exactly at its total USD balance and never needs a quote.
 *
 * [unrealizedPnlPercent] is the unrealized PnL as a percentage of cost basis, in percent units
 * (a 9.46% gain is `9.46`), never rounded. It is null whenever breakeven is undefined: with no
 * position, with no quote, or with zero cost basis.
 */
sealed interface Valuation {
    val total: Decimal?
    val unrealizedPnl: Decimal?
    val unrealizedPnlPercent: Decimal?

    data class Live(
        override val total: Decimal,
        override val unrealizedPnl: Decimal,
        override val unrealizedPnlPercent: Decimal?,
    ) : Valuation

    data class Stale(
        override val total: Decimal,
        override val unrealizedPnl: Decimal,
        override val unrealizedPnlPercent: Decimal?,
        val asOf: Instant,
    ) : Valuation

    data class CashOnly(override val total: Decimal) : Valuation {
        override val unrealizedPnl: Decimal get() = Decimal.ZERO
        override val unrealizedPnlPercent: Decimal? get() = null
    }

    data object Unavailable : Valuation {
        override val total: Decimal? = null
        override val unrealizedPnl: Decimal? = null
        override val unrealizedPnlPercent: Decimal? = null
    }
}
