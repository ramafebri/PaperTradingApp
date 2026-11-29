package org.trading.project.ui.market.chart

import java.util.Locale
import kotlin.math.abs

/** Compact volume-axis labels, e.g. `1.2K` or `3.4M`. */
internal fun formatVolumeAxis(value: Double): String = when {
    abs(value) >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000)
    abs(value) >= 1_000 -> String.format(Locale.US, "%.1fK", value / 1_000)
    abs(value) >= 10 -> String.format(Locale.US, "%.0f", value)
    else -> String.format(Locale.US, "%.2f", value)
}

/** Price-axis labels with thousands separators and two decimals. */
internal fun formatPriceAxis(value: Double): String =
    String.format(Locale.US, "%,.2f", value)
