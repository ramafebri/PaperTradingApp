package org.trading.project.ui.market.chart

import java.util.Locale
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.model.Interval

/** One date-axis tick: the x value Vico places it at and the text it draws. */
internal data class DateAxisTick(val xMillis: Long, val text: String)

/**
 * Calendar-aligned ticks for the candle chart's date axis.
 *
 * Ticks sit on boundaries of the data's own grid (the hour, UTC day, Monday, or month start), so
 * they coincide with candle open times, and the step comes from the visible span rather than from
 * one label's pixel width, so labels spread over the whole plot instead of crowding the left edge.
 */
internal object DateAxisTicks {
    const val MIN_LABELS = 2
    const val MAX_LABELS = 4

    /** Minimum space between two neighbouring labels, leaving room for their glyphs' side bearings. */
    private const val LABEL_GAP_PX = 16f

    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    private val SUB_DAY_STEPS = longArrayOf(
        MINUTE,
        2 * MINUTE,
        5 * MINUTE,
        10 * MINUTE,
        15 * MINUTE,
        30 * MINUTE,
        HOUR,
        2 * HOUR,
        3 * HOUR,
        4 * HOUR,
        6 * HOUR,
        8 * HOUR,
        12 * HOUR,
        18 * HOUR,
    )

    private val DAY_STEPS = longArrayOf(1, 2, 3, 7, 14, 28, 56, 91, 182, 365, 730, 1_460, 2_920)

    /** Month steps in months; every step is a whole number of years or a simple fraction of one. */
    private val MONTH_STEPS = intArrayOf(1, 2, 3, 6, 12, 24, 36, 60, 120, 240)

    private val MONTH_NAMES = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )

    /** How many labels fit across [plotWidthPx] given the widest label's width. */
    fun maxLabels(plotWidthPx: Float, labelWidthPx: Float): Int {
        if (plotWidthPx <= 0f || labelWidthPx <= 0f) return MAX_LABELS
        val fit = (plotWidthPx / (labelWidthPx + LABEL_GAP_PX)).toInt()
        return fit.coerceIn(MIN_LABELS, MAX_LABELS)
    }

    /** The ticks to draw, each with the text the axis shows for it. */
    fun labels(
        startMillis: Long,
        endMillis: Long,
        interval: Interval,
        maxLabels: Int,
        timeZone: TimeZone,
    ): List<DateAxisTick> {
        val ticks = ticks(startMillis, endMillis, interval, maxLabels)
        if (ticks.isEmpty()) return emptyList()
        val firstYear = yearOf(ticks.first(), timeZone)
        val lastYear = yearOf(ticks.last(), timeZone)
        var previousYear = firstYear
        return ticks.mapIndexed { index, millis ->
            val year = yearOf(millis, timeZone)
            val includeYear = when {
                interval != Interval.ONE_DAY && interval != Interval.ONE_WEEK -> false
                year != previousYear -> true
                index == 0 && firstYear != lastYear -> true
                else -> false
            }
            previousYear = year
            DateAxisTick(millis, formatText(millis, interval, timeZone, includeYear))
        }
    }

    /** The x values of the ticks inside `startMillis..endMillis`, ascending. */
    fun ticks(
        startMillis: Long,
        endMillis: Long,
        interval: Interval,
        maxLabels: Int,
    ): List<Long> {
        if (endMillis < startMillis) return emptyList()
        if (endMillis == startMillis) return listOf(startMillis)
        return if (interval == Interval.ONE_MONTH) {
            monthTicks(startMillis, endMillis, maxLabels)
        } else {
            val span = endMillis - startMillis
            val step =
                if (interval.durationMillis >= DAY) {
                    dayStep(span, interval.durationMillis / DAY, maxLabels) * DAY
                } else {
                    subDayStep(span, interval.durationMillis, maxLabels)
                }
            if (step >= DAY) {
                dayTicks(startMillis, endMillis, step / DAY)
            } else {
                subDayTicks(startMillis, endMillis, step)
            }
        }
    }

    /** The axis text for [millis]; [includeYear] only matters for the day and week formats. */
    fun formatText(
        millis: Long,
        interval: Interval,
        timeZone: TimeZone,
        includeYear: Boolean,
    ): String {
        val dateTime = Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone)
        val month = MONTH_NAMES[dateTime.month.ordinal]
        return when (interval) {
            Interval.ONE_MINUTE, Interval.FIFTEEN_MINUTES, Interval.ONE_HOUR ->
                String.format(Locale.US, "%02d:%02d", dateTime.hour, dateTime.minute)

            Interval.ONE_DAY, Interval.ONE_WEEK ->
                if (includeYear) "$month ${dateTime.day}, ${dateTime.year}"
                else "$month ${dateTime.day}"

            Interval.ONE_MONTH -> "$month ${dateTime.year}"
        }
    }

    private fun subDayStep(span: Long, minimum: Long, maxLabels: Int): Long {
        val limit = (maxLabels - 1).coerceAtLeast(1)
        return SUB_DAY_STEPS.firstOrNull { it >= minimum && span / it <= limit }
            ?: DAY_STEPS.first() * DAY
    }

    private fun dayStep(span: Long, minimumDays: Long, maxLabels: Int): Long {
        val limit = (maxLabels - 1).coerceAtLeast(1)
        val spanDays = span / DAY
        return DAY_STEPS.firstOrNull { it >= minimumDays && spanDays / it <= limit } ?: DAY_STEPS.last()
    }

    private fun subDayTicks(startMillis: Long, endMillis: Long, step: Long): List<Long> {
        val ticks = ArrayList<Long>()
        var tick = ceilDiv(startMillis, step) * step
        while (tick <= endMillis) {
            ticks += tick
            tick += step
        }
        return ticks
    }

    private fun dayTicks(startMillis: Long, endMillis: Long, stepDays: Long): List<Long> {
        val startDay = floorDiv(startMillis, DAY)
        val endDay = floorDiv(endMillis, DAY)
        val firstDay =
            if (stepDays % 7 == 0L) {
                val stepWeeks = stepDays / 7
                ceilDiv(mondayIndexOf(startDay), stepWeeks) * stepWeeks * 7 - 3
            } else {
                ceilDiv(startDay, stepDays) * stepDays
            }
        val ticks = ArrayList<Long>()
        var day = firstDay
        while (day <= endDay) {
            if (day >= startDay) ticks += day * DAY
            day += stepDays
        }
        return ticks
    }

    private fun monthTicks(startMillis: Long, endMillis: Long, maxLabels: Int): List<Long> {
        val startMonth = monthIndexOf(startMillis)
        val endMonth = monthIndexOf(endMillis)
        val limit = (maxLabels - 1).coerceAtLeast(1)
        val spanMonths = endMonth - startMonth
        val stepMonths = MONTH_STEPS.firstOrNull { spanMonths / it <= limit } ?: MONTH_STEPS.last()
        val ticks = ArrayList<Long>()
        var month = ceilDiv(startMonth.toLong(), stepMonths.toLong()).toInt() * stepMonths
        while (month <= endMonth) {
            val millis = monthStartMillis(month)
            if (millis in startMillis..endMillis) ticks += millis
            month += stepMonths
        }
        return ticks
    }

    private fun monthIndexOf(millis: Long): Int {
        val date = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
        return date.year * 12 + date.month.ordinal
    }

    private fun monthStartMillis(monthIndex: Int): Long {
        val year = floorDiv(monthIndex.toLong(), 12).toInt()
        val month = (monthIndex - year * 12) + 1
        return LocalDate(year = year, month = month, day = 1)
            .atStartOfDayIn(TimeZone.UTC)
            .toEpochMilliseconds()
    }

    private fun yearOf(millis: Long, timeZone: TimeZone): Int =
        Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone).year

    /** Epoch day index (1970-01-01 is 0) of the Monday that starts [day]'s week. */
    private fun mondayIndexOf(day: Long): Long = floorDiv(day + 3, 7)

    private fun floorDiv(value: Long, divisor: Long): Long {
        val quotient = value / divisor
        return if (value % divisor != 0L && (value xor divisor) < 0L) quotient - 1 else quotient
    }

    private fun ceilDiv(value: Long, divisor: Long): Long = -floorDiv(-value, divisor)
}
