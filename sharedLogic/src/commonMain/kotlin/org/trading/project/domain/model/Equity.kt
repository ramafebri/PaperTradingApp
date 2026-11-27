package org.trading.project.domain.model

import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/** The reason a cash flow changed the account's USD balance. */
enum class CashFlowKind { DEPOSIT, WITHDRAWAL, SERIES_START }

/**
 * An append-only record of a USD/BTC movement that is not a trade.
 *
 * [SERIES_START] is written once when the equity series is created and contains
 * the balances the series starts from; the replay ignores every event before it.
 */
data class CashFlow(
    val kind: CashFlowKind,
    val usdAmount: Decimal,
    val btcAmount: Decimal,
    val occurredAt: Instant,
    val idempotencyKey: String,
)

/** A point on the account-value curve, valued at [at]. */
data class EquityPoint(
    val at: Instant,
    val totalEquity: Decimal,
)

/** The persisted account-value series. The list is sorted and has unique timestamps. */
data class EquitySeries(
    val points: List<EquityPoint>,
) {
    companion object {
        val Empty = EquitySeries(emptyList())
    }
}

fun yearToDateStart(now: Instant, timeZone: TimeZone): Instant {
    val year = now.toLocalDateTime(timeZone).year
    return LocalDate(year, 1, 1).atStartOfDayIn(timeZone)
}
