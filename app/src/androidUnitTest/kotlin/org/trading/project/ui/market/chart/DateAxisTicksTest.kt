package org.trading.project.ui.market.chart

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.model.Interval

class DateAxisTicksTest {
    private val utc = TimeZone.UTC
    private val start = LocalDate(year = 2026, month = 11, day = 1).atStartOfDayIn(utc).toEpochMilliseconds()
    private val plus7 = TimeZone.of("Asia/Bangkok")
    private val minus4 = TimeZone.of("Etc/GMT+4")

    @Test
    fun everyTickIsACandleOpen() {
        Interval.entries.forEach { interval ->
            val opens = candleOpens(interval, 50)
            listOf(0, 1, 5, 11).forEach { offset ->
                val window = opens.subList(offset, offset + 30)
                (1..3).forEach { stride ->
                    val labels =
                        DateAxisTicks.labels(window.first(), window.last(), interval, stride, utc)

                    assertTrue(labels.isNotEmpty(), "$interval stride=$stride offset=$offset")
                    labels.forEach { tick ->
                        assertTrue(
                            tick.xMillis in window,
                            "$interval stride=$stride offset=$offset: ${tick.xMillis} has no candle",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun weeklyTicksAreMondays() {
        val end = start + 200 * DAY
        val labels = DateAxisTicks.labels(start, end, Interval.ONE_WEEK, 2, utc)

        assertTrue(labels.size >= 2, "$labels")
        labels.forEach { tick ->
            val dateTime = Instant.fromEpochMilliseconds(tick.xMillis).toLocalDateTime(utc)
            assertEquals(DayOfWeek.MONDAY, dateTime.dayOfWeek, "$tick")
            assertEquals(0, dateTime.hour, "$tick")
            assertEquals(0, dateTime.minute, "$tick")
            assertEquals(0, dateTime.second, "$tick")
        }
    }

    @Test
    fun monthlyTicksAreMonthStarts() {
        val end = start + 900 * DAY
        val labels = DateAxisTicks.labels(start, end, Interval.ONE_MONTH, 2, utc)

        assertTrue(labels.size >= 2, "$labels")
        labels.forEach { tick ->
            val dateTime = Instant.fromEpochMilliseconds(tick.xMillis).toLocalDateTime(utc)
            assertEquals(1, dateTime.day, "$tick")
            assertEquals(0, dateTime.hour, "$tick")
            assertEquals(0, dateTime.minute, "$tick")
            assertEquals(0, dateTime.second, "$tick")
        }
    }

    @Test
    fun aDailyTickNamesTheSameInstantInEveryZone() {
        val target = LocalDate(year = 2026, month = 11, day = 16).atStartOfDayIn(utc).toEpochMilliseconds()
        val end = start + 20 * DAY
        val local = DateAxisTicks.labels(start, end, Interval.ONE_DAY, 1, plus7)
        val western = DateAxisTicks.labels(start, end, Interval.ONE_DAY, 1, minus4)

        assertEquals(local.map { it.xMillis }, western.map { it.xMillis })
        assertEquals("2026-11-16 07:00", local.first { it.xMillis == target }.text)
        assertEquals("2026-11-15 20:00", western.first { it.xMillis == target }.text)
    }

    @Test
    fun eachIntervalUsesItsOwnFormat() {
        val noon = start + 6 * HOUR

        assertEquals("06:00", DateAxisTicks.formatText(noon, Interval.ONE_MINUTE, utc))
        assertEquals("06:00", DateAxisTicks.formatText(noon, Interval.FIFTEEN_MINUTES, utc))
        assertEquals("06:00", DateAxisTicks.formatText(noon, Interval.ONE_HOUR, utc))
        assertEquals("2026-11-01 06:00", DateAxisTicks.formatText(noon, Interval.ONE_DAY, utc))
        assertEquals("2026-11-01 06:00", DateAxisTicks.formatText(noon, Interval.ONE_WEEK, utc))
        assertEquals("2026-11-01 06:00", DateAxisTicks.formatText(noon, Interval.ONE_MONTH, utc))
    }

    @Test
    fun theStrideIsTheCeilingOfTheBudgetOverTheSpacing() {
        assertEquals(1, DateAxisTicks.strideCandles(100f, 200f, Interval.ONE_DAY))
        assertEquals(2, DateAxisTicks.strideCandles(100f, 50f, Interval.ONE_DAY))
        assertEquals(3, DateAxisTicks.strideCandles(101f, 50f, Interval.ONE_DAY))
        // A degenerate measurement must never produce a zero or negative stride.
        assertEquals(1, DateAxisTicks.strideCandles(166f, 0f, Interval.ONE_DAY))
        assertEquals(1, DateAxisTicks.strideCandles(-1f, 33f, Interval.ONE_DAY))
        // A February month gap is 28/30 of the spacing, so a monthly stride of one is widened.
        assertEquals(1, DateAxisTicks.strideCandles(266f, 266f, Interval.ONE_DAY))
        assertEquals(2, DateAxisTicks.strideCandles(266f, 266f, Interval.ONE_MONTH))
    }

    @Test
    fun aThirtyDayPlotLabelsEverySixthDay() {
        val spacing = 33f
        val labelWidth = 150f
        val budget = labelWidth + DateAxisTicks.LABEL_GAP_PX
        val stride = DateAxisTicks.strideCandles(budget, spacing, Interval.ONE_DAY)

        assertEquals(6, stride)
        val labels = DateAxisTicks.labels(start, start + 29 * DAY, Interval.ONE_DAY, stride, utc)
        assertTrue(labels.size in 4..6, "$labels")
        labels.zipWithNext().forEach { (first, second) ->
            assertEquals(6 * DAY, second.xMillis - first.xMillis)
        }
        assertSpaced(labels, Interval.ONE_DAY, spacing, budget)
    }

    @Test
    fun aFiveCandleWindowStillShowsOneWholeLabel() {
        val spacing = 70f
        val labelWidth = 150f
        val budget = labelWidth + DateAxisTicks.LABEL_GAP_PX
        val stride = DateAxisTicks.strideCandles(budget, spacing, Interval.ONE_DAY)

        assertEquals(3, stride)
        val step = stride * DAY
        val anchor = start / step * step
        val windowStart = anchor - 2 * DAY
        val labels = DateAxisTicks.labels(windowStart, windowStart + 4 * DAY, Interval.ONE_DAY, stride, utc)

        assertEquals(1, labels.size, "$labels")
        val px = (labels.single().xMillis - windowStart).toFloat() / DAY * spacing
        val halfLabelWidth = labelWidth / 2f
        val plotWidth = 5 * spacing
        assertTrue(px >= halfLabelWidth && px <= plotWidth - halfLabelWidth, "label at $px px")
    }

    @Test
    fun aFebruaryMonthlyWindowKeepsLabelsApart() {
        val labelWidth = 150f
        val budget = labelWidth + DateAxisTicks.LABEL_GAP_PX
        val spacing = budget

        // The placer widens the monthly budget by 30/28, so a plot this tight gets a two-month
        // stride and production never draws adjacent month labels at one month's spacing.
        assertEquals(2, DateAxisTicks.strideCandles(budget, spacing, Interval.ONE_MONTH))

        val january = LocalDate(2026, 1, 1).atStartOfDayIn(utc).toEpochMilliseconds()
        val march = LocalDate(2026, 3, 1).atStartOfDayIn(utc).toEpochMilliseconds()
        // Direct stride 1 exercises the tightest pair: February, at 28 days.
        val labels = DateAxisTicks.labels(january, march, Interval.ONE_MONTH, 1, utc)

        assertEquals(3, labels.size, "$labels")
        labels.zipWithNext().forEach { (first, second) ->
            val gapPx = (second.xMillis - first.xMillis).toDouble() /
                Interval.ONE_MONTH.durationMillis * spacing
            assertTrue(gapPx >= labelWidth, "labels $first and $second are only $gapPx px apart")
        }
    }

    @Test
    fun everyIntervalLabelsAWidePlotMoreThanOnce() {
        val plotWidth = 1080f
        val candles = 30
        val spacing = plotWidth / candles

        Interval.entries.forEach { interval ->
            val labelWidth = labelWidthOf(interval)
            val budget = labelWidth + DateAxisTicks.LABEL_GAP_PX
            val stride = DateAxisTicks.strideCandles(budget, spacing, interval)
            val labels = DateAxisTicks.labels(
                startMillis = start,
                endMillis = start + (candles - 1) * interval.durationMillis,
                interval = interval,
                strideCandles = stride,
                timeZone = utc,
            )

            assertTrue(labels.size >= 2, "$interval produced $labels")
            assertSpaced(labels, interval, spacing, budget)
        }
    }

    @Test
    fun everyIntervalStillLabelsANarrowPlot() {
        val spacing = 64f
        val candles = 5

        Interval.entries.forEach { interval ->
            val labelWidth = labelWidthOf(interval)
            val budget = labelWidth + DateAxisTicks.LABEL_GAP_PX
            val stride = DateAxisTicks.strideCandles(budget, spacing, interval)
            val labels = DateAxisTicks.labels(
                startMillis = start,
                endMillis = start + (candles - 1) * interval.durationMillis,
                interval = interval,
                strideCandles = stride,
                timeZone = utc,
            )

            assertTrue(labels.isNotEmpty(), "$interval produced no label")
            assertSpaced(labels, interval, spacing, budget)
        }
    }

    @Test
    fun theFallbackTickSitsOnTheSameGrid() {
        Interval.entries.forEach { interval ->
            val opens = candleOpens(interval, 40)
            val probe = opens[20] + interval.durationMillis / 3
            val tick = DateAxisTicks.nearestTick(probe, interval, strideCandles = 2)

            assertTrue(tick in opens, "$interval fallback $tick is not a candle open")
        }
    }

    @Test
    fun theFallbackTickSitsOnTheStrideGridNearTheCentre() {
        val stride = 6
        val centre = start + 20 * DAY
        val tick = DateAxisTicks.nearestTick(centre, Interval.ONE_DAY, stride)

        assertEquals(0L, tick % (stride * DAY))
        assertTrue(abs(tick - centre) <= stride * DAY / 2, "tick=$tick centre=$centre")
    }

    /** Fails when two labels would render closer than the gap the axis reserved for them. */
    private fun assertSpaced(
        labels: List<DateAxisTick>,
        interval: Interval,
        spacingPx: Float,
        minimumGapPx: Float,
    ) {
        labels.zipWithNext().forEach { (first, second) ->
            val gapPx =
                (second.xMillis - first.xMillis).toDouble() / interval.durationMillis * spacingPx
            assertTrue(gapPx >= minimumGapPx, "labels $first and $second are only $gapPx px apart")
        }
    }

    /**
     * The candle open times [CandleValidator] accepts: multiples of the duration for the fixed
     * intervals, Mondays 00:00 UTC for `1w`, and the 1st 00:00 UTC for `1M`.
     */
    private fun candleOpens(interval: Interval, count: Int): List<Long> =
        List(count) { index ->
            when (interval) {
                Interval.ONE_WEEK -> LocalDate(2026, 1, 5)
                    .plus(index * 7, DateTimeUnit.DAY)
                    .atStartOfDayIn(utc)
                    .toEpochMilliseconds()

                Interval.ONE_MONTH -> LocalDate(2026, 1, 1)
                    .plus(index, DateTimeUnit.MONTH)
                    .atStartOfDayIn(utc)
                    .toEpochMilliseconds()

                else -> LocalDate(2026, 1, 1).atStartOfDayIn(utc).toEpochMilliseconds() +
                    index * interval.durationMillis
            }
        }

    private fun labelWidthOf(interval: Interval): Float =
        if (interval.durationMillis >= DAY) 150f else 50f

    private companion object {
        const val DAY = 86_400_000L
        const val HOUR = 3_600_000L
    }
}
