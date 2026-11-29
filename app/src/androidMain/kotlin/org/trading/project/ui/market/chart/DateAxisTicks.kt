package org.trading.project.ui.market.chart

import java.util.Locale
import kotlin.math.ceil
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.model.Interval

/** One date-axis tick: the x value Vico places it at and the text it draws. */
internal data class DateAxisTick(val xMillis: Long, val text: String)

/**
 * Binance-style date-axis ticks for the candle chart.
 *
 * A label is drawn every `strideCandles` candles, and the stride is derived from the room one label
 * needs rather than from a label count. Ticks always sit on candle open times: epoch multiples of
 * the stride step for the fixed intervals, Monday 00:00 UTC for `1w` and the 1st 00:00 UTC for `1M`,
 * matching what `CandleValidator` requires of those candles.
 */
internal object DateAxisTicks {
    /** Minimum free space between two neighbouring labels, in pixels. */
    const val LABEL_GAP_PX = 16f

    private const val DAY = 86_400_000L
    private const val WEEK_DAYS = 7L
    private const val MONTHS_PER_YEAR = 12
    private const val MONTH_BUDGET_FACTOR = 30f / 28f

    /**
     * How many candles to skip between labels so two of them keep [budgetPx] apart.
     *
     * Month candles are not a fixed length: a one-month stride can span only 28 days. The budget is
     * widened by 30/28 for [Interval.ONE_MONTH] so a February pair cannot touch.
     */
    fun strideCandles(budgetPx: Float, spacingPx: Float, interval: Interval): Int {
        if (budgetPx <= 0f || spacingPx <= 0f) return 1
        val effectiveBudget =
            if (interval == Interval.ONE_MONTH) budgetPx * MONTH_BUDGET_FACTOR else budgetPx
        return ceil(effectiveBudget / spacingPx).toInt().coerceAtLeast(1)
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
        val stride = strideCandles.coerceAtLeast(1)
        val ticks =
            if (interval.isCalendarBased) {
                calendarTicks(startMillis, endMillis, interval, stride)
            } else {
                fixedTicks(startMillis, endMillis, interval, stride)
            }
        return ticks.map { DateAxisTick(it, formatText(it, interval, timeZone)) }
    }

    /** The stride-grid tick closest to [millis], for when a window holds no tick of its own. */
    fun nearestTick(millis: Long, interval: Interval, strideCandles: Int): Long {
        val stride = strideCandles.coerceAtLeast(1)
        return when (interval) {
            Interval.ONE_WEEK -> {
                val week = floorDiv(floorDiv(millis, DAY) + 3, WEEK_DAYS)
                val nearestWeek = floorDiv(week + stride / 2, stride.toLong()) * stride
                (nearestWeek * WEEK_DAYS - 3) * DAY
            }

            Interval.ONE_MONTH -> {
                val month = monthIndexOf(millis).toLong()
                val nearestMonth = floorDiv(month + stride / 2, stride.toLong()) * stride
                monthStartMillis(nearestMonth.toInt())
            }

            else -> {
                val step = stepMillis(interval, stride)
                floorDiv(millis + step / 2, step) * step
            }
        }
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

    private fun calendarTicks(
        startMillis: Long,
        endMillis: Long,
        interval: Interval,
        stride: Int,
    ): List<Long> = when (interval) {
        Interval.ONE_WEEK -> weeklyTicks(startMillis, endMillis, stride)
        Interval.ONE_MONTH -> monthlyTicks(startMillis, endMillis, stride)
        else -> error("Not a calendar-based interval: $interval")
    }

    private fun fixedTicks(
        startMillis: Long,
        endMillis: Long,
        interval: Interval,
        stride: Int,
    ): List<Long> {
        val step = stepMillis(interval, stride)
        val ticks = ArrayList<Long>()
        var tick = ceilDiv(startMillis, step) * step
        while (tick <= endMillis) {
            ticks += tick
            tick += step
        }
        return ticks
    }

    /** Mondays 00:00 UTC. Epoch day 0 is a Thursday, so week 0's Monday is epoch day -3 (1969-12-29). */
    private fun weeklyTicks(startMillis: Long, endMillis: Long, stride: Int): List<Long> {
        val startWeek = floorDiv(floorDiv(startMillis, DAY) + 3, WEEK_DAYS)
        var week = ceilDiv(startWeek, stride.toLong()) * stride
        val ticks = ArrayList<Long>()
        while (true) {
            val tick = (week * WEEK_DAYS - 3) * DAY
            if (tick > endMillis) break
            if (tick >= startMillis) ticks += tick
            week += stride
        }
        return ticks
    }

    /** The 1st of each month at 00:00 UTC. */
    private fun monthlyTicks(startMillis: Long, endMillis: Long, stride: Int): List<Long> {
        val startMonth = monthIndexOf(startMillis).toLong()
        var month = ceilDiv(startMonth, stride.toLong()).toInt() * stride
        val ticks = ArrayList<Long>()
        while (true) {
            val tick = monthStartMillis(month)
            if (tick > endMillis) break
            if (tick >= startMillis) ticks += tick
            month += stride
        }
        return ticks
    }

    private fun monthIndexOf(millis: Long): Int {
        val date = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
        return date.year * MONTHS_PER_YEAR + date.month.ordinal
    }

    private fun monthStartMillis(monthIndex: Int): Long {
        val year = floorDiv(monthIndex.toLong(), MONTHS_PER_YEAR.toLong()).toInt()
        val month = (monthIndex - year * MONTHS_PER_YEAR) + 1
        return LocalDate(year = year, month = month, day = 1)
            .atStartOfDayIn(TimeZone.UTC)
            .toEpochMilliseconds()
    }

    private fun stepMillis(interval: Interval, strideCandles: Int): Long =
        interval.durationMillis * strideCandles.coerceAtLeast(1).toLong()

    private fun floorDiv(value: Long, divisor: Long): Long {
        val quotient = value / divisor
        return if (value % divisor != 0L && (value xor divisor) < 0L) quotient - 1 else quotient
    }

    private fun ceilDiv(value: Long, divisor: Long): Long = -floorDiv(-value, divisor)
}
