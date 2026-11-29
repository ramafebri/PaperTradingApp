package org.trading.project.ui.market.chart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.model.Interval

class DateAxisTicksTest {
    private val utc = TimeZone.UTC
    private val start = LocalDate(year = 2026, month = 11, day = 1).atStartOfDayIn(utc).toEpochMilliseconds()

    @Test
    fun everyIntervalSpreadsLabelsAcrossTheWindow() {
        Interval.entries.forEach { interval ->
            val end = start + 30 * interval.durationMillis
            val labels = DateAxisTicks.labels(start, end, interval, DateAxisTicks.MAX_LABELS, utc)

            assertTrue(
                labels.size in DateAxisTicks.MIN_LABELS..DateAxisTicks.MAX_LABELS,
                "$interval produced ${labels.size} labels: $labels",
            )
            assertTrue(labels.all { it.xMillis in start..end }, "$interval: $labels")
            assertTrue(labels.all { it.text.isNotBlank() }, "$interval: $labels")
            assertEquals(labels.map { it.xMillis }.distinct(), labels.map { it.xMillis })
            assertEquals(labels.sortedBy { it.xMillis }, labels)
        }
    }

    @Test
    fun aZoomedInWindowStillGetsAtLeastTwoLabels() {
        val end = start + 5 * Interval.ONE_MINUTE.durationMillis
        val ticks = DateAxisTicks.ticks(start, end, Interval.ONE_MINUTE, DateAxisTicks.MAX_LABELS)

        assertTrue(ticks.size >= DateAxisTicks.MIN_LABELS, "$ticks")
    }

    @Test
    fun aNarrowPlotGetsFewerLabelsThanAWideOne() {
        assertEquals(
            DateAxisTicks.MIN_LABELS,
            DateAxisTicks.maxLabels(plotWidthPx = 40f, labelWidthPx = 60f),
        )
        assertEquals(
            DateAxisTicks.MAX_LABELS,
            DateAxisTicks.maxLabels(plotWidthPx = 400f, labelWidthPx = 30f),
        )
    }

    @Test
    fun intradayTicksSitOnBoundariesOfTheirOwnInterval() {
        listOf(Interval.ONE_MINUTE, Interval.FIFTEEN_MINUTES, Interval.ONE_HOUR).forEach { interval ->
            val end = start + 30 * interval.durationMillis
            val ticks = DateAxisTicks.ticks(start, end, interval, DateAxisTicks.MAX_LABELS)

            assertTrue(ticks.isNotEmpty(), "$interval")
            assertTrue(
                ticks.all { it % interval.durationMillis == 0L },
                "$interval: $ticks",
            )
        }
    }

    @Test
    fun dailyTicksSitOnUtcMondays() {
        val end = start + 90L * DAY_MILLIS
        val ticks = DateAxisTicks.ticks(start, end, Interval.ONE_DAY, DateAxisTicks.MAX_LABELS)

        assertTrue(ticks.isNotEmpty())
        assertTrue(ticks.all { it % DAY_MILLIS == 0L }, "$ticks")
        // 1970-01-01 was a Thursday, so a Monday is four days into the week grid.
        assertTrue(ticks.all { (it / DAY_MILLIS + 3) % 7 == 0L }, "$ticks")
    }

    @Test
    fun monthlyTicksStartOnTheFirstOfTheMonth() {
        val end = start + 400L * DAY_MILLIS
        val ticks = DateAxisTicks.ticks(start, end, Interval.ONE_MONTH, DateAxisTicks.MAX_LABELS)

        assertTrue(ticks.isNotEmpty())
        val dates = ticks.map { Instant.fromEpochMilliseconds(it).toLocalDateTime(utc).date }
        assertTrue(dates.all { it.day == 1 }, "$dates")
    }

    @Test
    fun aSingleYearWindowOmitsTheYear() {
        val end = start + 30L * DAY_MILLIS
        val labels = DateAxisTicks.labels(start, end, Interval.ONE_DAY, DateAxisTicks.MAX_LABELS, utc)

        assertTrue(labels.none { it.text.contains("2026") }, "$labels")
        assertTrue(labels.all { SHORT_DAY.matches(it.text) }, "$labels")
    }

    @Test
    fun aWindowCrossingAYearShowsItOnTheFirstLabelAndAtTheChange() {
        val end = start + 120L * DAY_MILLIS
        val labels = DateAxisTicks.labels(start, end, Interval.ONE_DAY, DateAxisTicks.MAX_LABELS, utc)

        assertTrue(labels.first().text.endsWith(", 2026"), "$labels")
        assertEquals(1, labels.count { it.text.endsWith(", 2027") }, "$labels")
    }

    @Test
    fun eachIntervalUsesItsOwnShortFormat() {
        val noon = start + 6 * HOUR_MILLIS

        assertEquals("06:00", DateAxisTicks.formatText(noon, Interval.ONE_HOUR, utc, false))
        assertEquals("Nov 1", DateAxisTicks.formatText(start, Interval.ONE_DAY, utc, false))
        assertEquals("Nov 1, 2026", DateAxisTicks.formatText(start, Interval.ONE_DAY, utc, true))
        assertEquals("Nov 1", DateAxisTicks.formatText(start, Interval.ONE_WEEK, utc, false))
        assertEquals("Nov 2026", DateAxisTicks.formatText(start, Interval.ONE_MONTH, utc, true))
    }

    @Test
    fun theDisplayZoneChangesTheTextButNotTheTicks() {
        val newYork = TimeZone.of("America/New_York")
        val end = start + 30L * DAY_MILLIS
        val utcLabels = DateAxisTicks.labels(start, end, Interval.ONE_DAY, DateAxisTicks.MAX_LABELS, utc)
        val localLabels =
            DateAxisTicks.labels(start, end, Interval.ONE_DAY, DateAxisTicks.MAX_LABELS, newYork)

        assertEquals(utcLabels.map { it.xMillis }, localLabels.map { it.xMillis })
        // The tick is a UTC midnight; New York still sees the previous evening, and the label is
        // formatted from the tick's own instant, so it names the same day the candle does.
        assertEquals("Nov 2", utcLabels.first().text)
        assertEquals("Nov 1", localLabels.first().text)
    }

    private companion object {
        const val DAY_MILLIS = 86_400_000L
        const val HOUR_MILLIS = 3_600_000L
        val SHORT_DAY = Regex("[A-Z][a-z]{2} \\d{1,2}")
    }
}
