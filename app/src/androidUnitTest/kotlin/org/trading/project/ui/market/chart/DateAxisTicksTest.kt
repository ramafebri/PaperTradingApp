package org.trading.project.ui.market.chart

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.trading.project.domain.model.Interval

class DateAxisTicksTest {
    private val utc = TimeZone.UTC
    private val start = LocalDate(year = 2026, month = 11, day = 1).atStartOfDayIn(utc).toEpochMilliseconds()
    private val plus7 = TimeZone.of("Asia/Bangkok")
    private val minus4 = TimeZone.of("Etc/GMT+4")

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
        assertEquals(1, DateAxisTicks.strideCandles(budgetPx = 100f, spacingPx = 200f))
        assertEquals(2, DateAxisTicks.strideCandles(budgetPx = 100f, spacingPx = 50f))
        assertEquals(3, DateAxisTicks.strideCandles(budgetPx = 101f, spacingPx = 50f))
        // A degenerate measurement must never produce a zero or negative stride.
        assertEquals(1, DateAxisTicks.strideCandles(budgetPx = 166f, spacingPx = 0f))
        assertEquals(1, DateAxisTicks.strideCandles(budgetPx = -1f, spacingPx = 33f))
    }

    @Test
    fun aThirtyDayPlotLabelsEverySixthDay() {
        val spacing = 33f
        val labelWidth = 150f
        val budget = labelWidth + DateAxisTicks.LABEL_GAP_PX
        val stride = DateAxisTicks.strideCandles(budget, spacing)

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
        val stride = DateAxisTicks.strideCandles(budget, spacing)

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
    fun everyIntervalLabelsAWidePlotMoreThanOnce() {
        val plotWidth = 1080f
        val candles = 30
        val spacing = plotWidth / candles

        Interval.entries.forEach { interval ->
            val labelWidth = labelWidthOf(interval)
            val budget = labelWidth + DateAxisTicks.LABEL_GAP_PX
            val stride = DateAxisTicks.strideCandles(budget, spacing)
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
            val stride = DateAxisTicks.strideCandles(budget, spacing)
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
    fun theFallbackTickSitsOnTheStrideGridNearTheCentre() {
        val stride = 6
        val centre = start + 20 * DAY
        val tick = DateAxisTicks.nearestTick(centre, Interval.ONE_DAY, stride)

        assertEquals(0L, tick % (stride * DAY))
        assertTrue(abs(tick - centre) <= stride * DAY / 2, "tick=$tick centre=$centre")
    }

    /** Fails when two labels would render closer than the pixel budget the axis reserved. */
    private fun assertSpaced(
        labels: List<DateAxisTick>,
        interval: Interval,
        spacingPx: Float,
        budgetPx: Float,
    ) {
        labels.zipWithNext().forEach { (first, second) ->
            val candles = (second.xMillis - first.xMillis).toDouble() / interval.durationMillis
            val gapPx = (candles * spacingPx).toFloat()
            assertTrue(gapPx >= budgetPx, "labels $first and $second are only $gapPx px apart")
        }
    }

    private fun labelWidthOf(interval: Interval): Float =
        if (interval.durationMillis >= DAY) 150f else 50f

    private companion object {
        const val DAY = 86_400_000L
        const val HOUR = 3_600_000L
    }
}
