package org.trading.project.ui.portfolio

import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Valuation

/** The only mapping from a valuation to Portfolio-screen text. */
internal fun valuationHeadline(valuation: Valuation?): String =
    valuation?.total?.let(TradeMath::displayUsdAmount) ?: "—"

internal fun valuationCaption(valuation: Valuation?): String? = when (valuation) {
    is Valuation.Stale -> "Last known price, as of ${asOfLabel(valuation.asOf)}"
    Valuation.Unavailable -> "Valuation unavailable — waiting for a live price"
    is Valuation.Live, is Valuation.CashOnly, null -> null
}

internal fun valuationUnrealized(valuation: Valuation?): String =
    valuation?.unrealizedPnl?.let(TradeMath::displaySignedUsdAmount) ?: "Unavailable"

/** Secondary line under the unrealized amount; a cash-only or unknown position has no breakeven. */
internal fun valuationUnrealizedPercent(valuation: Valuation?): String =
    valuation?.unrealizedPnlPercent?.let(TradeMath::displaySignedPercent) ?: "—"

private fun asOfLabel(instant: Instant): String {
    val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    val hour = local.hour.toString().padStart(2, '0')
    val minute = local.minute.toString().padStart(2, '0')
    return "$hour:$minute"
}
