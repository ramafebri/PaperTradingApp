package org.trading.project.ui.portfolio

import java.util.Locale
import kotlin.math.abs

/**
 * Formats an end-axis tick with a bounded width. The axis sizes itself from its widest label, so
 * an account value in the sextillions would otherwise produce a label dozens of characters long,
 * widen the axis past the chart, and leave Vico no plot area to draw in.
 *
 * Amounts under a million keep their exact digits; above that one decimal and a magnitude suffix
 * keep every label at most nine characters, falling back to scientific notation beyond trillions.
 */
internal fun formatEquityAxisLabel(value: Double, decimals: Int): String {
    if (!value.isFinite()) return "—"
    val magnitude = abs(value)
    return when {
        magnitude < MILLION -> String.format(Locale.US, "\$%,.${decimals}f", value)
        magnitude < BILLION -> String.format(Locale.US, "\$%.1fM", value / MILLION)
        magnitude < TRILLION -> String.format(Locale.US, "\$%.1fB", value / BILLION)
        magnitude < QUADRILLION -> String.format(Locale.US, "\$%.1fT", value / TRILLION)
        else -> String.format(Locale.US, "\$%.1e", value).replace("e+", "e")
    }
}

private const val MILLION = 1_000_000.0
private const val BILLION = 1_000_000_000.0
private const val TRILLION = 1_000_000_000_000.0
private const val QUADRILLION = 1_000_000_000_000_000.0
