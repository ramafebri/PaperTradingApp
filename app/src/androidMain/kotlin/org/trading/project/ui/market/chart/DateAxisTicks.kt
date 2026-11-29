package org.trading.project.ui.market.chart

import java.util.Locale
import kotlin.math.ceil
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.model.Interval

/** One date-axis tick: the x value Vico places it at and the text it draws. */
internal data class DateAxisTick(val xMillis: Long, val text: String)

/**
 * Binance-style date-axis ticks for the candle chart.
 *
 * A label is drawn every `strideCandles` candles, and the stride is derived from the room one label
 * needs rather than from a label count. Ticks sit on epoch multiples of the stride step; Binance
 * aligns every candle's open time to a multiple of its interval, so for the minute-to-day intervals
 * each tick is a candle open time and the axis cannot drift off the data.
 */
internal object DateAxisTicks {
    /** Minimum free space between two neighbouring labels, in pixels. */
    const val LABEL_GAP_PX = 16f

    /** How many candles to skip between labels so two of them keep [budgetPx] apart. */
    fun strideCandles(budgetPx: Float, spacingPx: Float): Int {
        if (budgetPx <= 0f || spacingPx <= 0f) return 1
        return ceil(budgetPx / spacingPx).toInt().coerceAtLeast(1)
    }

    /** The labelled ticks inside `startMillis..endMillis`, ascending. */
    fun labels(
        startMillis: Long,
        endMillis: Long,
        interval: Interval,
        strideCandles: Int,
        timeZone: TimeZone,
    ): List<DateAxisTick> {
        if (endMillis < startMillis) return emptyList()
        val step = stepMillis(interval, strideCandles)
        val ticks = ArrayList<DateAxisTick>()
        var tick = ceilDiv(startMillis, step) * step
        while (tick <= endMillis) {
            ticks += DateAxisTick(tick, formatText(tick, interval, timeZone))
            tick += step
        }
        return ticks
    }

    /** The stride-grid tick closest to [millis], for when a window holds no tick of its own. */
    fun nearestTick(millis: Long, interval: Interval, strideCandles: Int): Long {
        val step = stepMillis(interval, strideCandles)
        return floorDiv(millis + step / 2, step) * step
    }

    /** The axis text for [millis], rendered in [timeZone]. */
    fun formatText(millis: Long, interval: Interval, timeZone: TimeZone): String {
        val dateTime = Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone)
        return when (interval) {
            Interval.ONE_MINUTE, Interval.FIFTEEN_MINUTES, Interval.ONE_HOUR ->
                String.format(Locale.US, "%02d:%02d", dateTime.hour, dateTime.minute)

            Interval.ONE_DAY, Interval.ONE_WEEK, Interval.ONE_MONTH ->
                String.format(
                    Locale.US,
                    "%04d-%02d-%02d %02d:%02d",
                    dateTime.year,
                    dateTime.month.ordinal + 1,
                    dateTime.day,
                    dateTime.hour,
                    dateTime.minute,
                )
        }
    }

    private fun stepMillis(interval: Interval, strideCandles: Int): Long =
        interval.durationMillis * strideCandles.coerceAtLeast(1).toLong()

    private fun floorDiv(value: Long, divisor: Long): Long {
        val quotient = value / divisor
        return if (value % divisor != 0L && (value xor divisor) < 0L) quotient - 1 else quotient
    }

    private fun ceilDiv(value: Long, divisor: Long): Long = -floorDiv(-value, divisor)
}
