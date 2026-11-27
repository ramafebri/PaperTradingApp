package org.trading.project.data.market

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.time.Instant
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval

class CandleValidatorTest {
    @Test
    fun rejectsEntireResponseForOneInvalidCandle() {
        val invalid = candle(60_000).copy(high = Decimal.parse("1"), low = Decimal.parse("2"))
        assertFails { CandleValidator.completeResponse(listOf(candle(0), invalid), Interval.ONE_MINUTE) }
    }

    @Test
    fun deduplicatesIdenticalAndRejectsConflicts() {
        assertEquals(1, CandleValidator.completeResponse(listOf(candle(60_000), candle(60_000)), Interval.ONE_MINUTE).size)
        assertFails { CandleValidator.completeResponse(listOf(candle(60_000), candle(60_000).copy(close = Decimal.parse("12"))), Interval.ONE_MINUTE) }
    }

    @Test
    fun acceptsValidWeeklyCandle() {
        // Monday, January 1, 2024 00:00:00 UTC
        val mondayOpen = 1_704_067_200_000L
        val weeklyCandle = candle(mondayOpen, mondayOpen + 604_799_999L) // 7 days - 1ms
        val result = CandleValidator.completeResponse(listOf(weeklyCandle), Interval.ONE_WEEK)
        assertEquals(1, result.size)
    }

    @Test
    fun rejectsWeeklyCandleNotOpeningOnMonday() {
        // Tuesday, January 2, 2024 00:00:00 UTC
        val tuesdayOpen = 1_704_153_600_000L
        val invalidCandle = candle(tuesdayOpen, tuesdayOpen + 604_799_999L)
        assertFails { CandleValidator.completeResponse(listOf(invalidCandle), Interval.ONE_WEEK) }
    }

    @Test
    fun rejectsWeeklyCandleWithWrongCloseTime() {
        // Monday, January 1, 2024 00:00:00 UTC
        val mondayOpen = 1_704_067_200_000L
        // Close time is 6 days instead of 7
        val invalidCandle = candle(mondayOpen, mondayOpen + 518_399_999L)
        assertFails { CandleValidator.completeResponse(listOf(invalidCandle), Interval.ONE_WEEK) }
    }

    @Test
    fun acceptsValidMonthlyCandle() {
        // January 1, 2024 00:00:00 UTC
        val januaryOpen = 1_704_067_200_000L
        // January has 31 days, so close is January 31 23:59:59.999 UTC
        val januaryClose = januaryOpen + 2_678_399_999L // 31 days - 1ms
        val monthlyCandle = candle(januaryOpen, januaryClose)
        val result = CandleValidator.completeResponse(listOf(monthlyCandle), Interval.ONE_MONTH)
        assertEquals(1, result.size)
    }

    @Test
    fun acceptsFebruaryMonthlyCandle() {
        // February 1, 2024 00:00:00 UTC (2024 is a leap year)
        val februaryOpen = 1_706_745_600_000L
        // February 2024 has 29 days
        val februaryClose = februaryOpen + 2_505_599_999L // 29 days - 1ms
        val monthlyCandle = candle(februaryOpen, februaryClose)
        val result = CandleValidator.completeResponse(listOf(monthlyCandle), Interval.ONE_MONTH)
        assertEquals(1, result.size)
    }

    @Test
    fun rejectsMonthlyCandleNotOpeningOnFirst() {
        // January 2, 2024 00:00:00 UTC
        val january2Open = 1_704_153_600_000L
        val invalidCandle = candle(january2Open, january2Open + 2_678_399_999L)
        assertFails { CandleValidator.completeResponse(listOf(invalidCandle), Interval.ONE_MONTH) }
    }

    @Test
    fun rejectsMonthlyCandleWithWrongCloseTime() {
        // January 1, 2024 00:00:00 UTC
        val januaryOpen = 1_704_067_200_000L
        // Close time is 30 days instead of 31
        val invalidCandle = candle(januaryOpen, januaryOpen + 2_591_999_999L)
        assertFails { CandleValidator.completeResponse(listOf(invalidCandle), Interval.ONE_MONTH) }
    }

    private fun candle(open: Long, close: Long = open + 59_999L) = Candle(
        openTime = Instant.fromEpochMilliseconds(open), closeTime = Instant.fromEpochMilliseconds(close),
        open = Decimal.parse("10"), high = Decimal.parse("12"), low = Decimal.parse("9"),
        close = Decimal.parse("11"), volume = Decimal.parse("2"),
    )
}
