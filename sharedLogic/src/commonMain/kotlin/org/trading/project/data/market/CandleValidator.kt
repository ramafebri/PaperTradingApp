package org.trading.project.data.market

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval

object CandleValidator {
    fun validate(candle: Candle, interval: Interval) {
        require(candle.open.isPositive() && candle.high.isPositive() && candle.low.isPositive() && candle.close.isPositive())
        require(!candle.volume.isNegative())
        require(candle.high >= candle.open && candle.high >= candle.close && candle.high >= candle.low)
        require(candle.low <= candle.open && candle.low <= candle.close)
        require(candle.openTime.toEpochMilliseconds() > 0)
        require(candle.closeTime > candle.openTime)

        when {
            interval.isCalendarBased -> validateCalendarAlignment(candle, interval)
            else -> validateFixedAlignment(candle, interval)
        }
    }

    private fun validateFixedAlignment(candle: Candle, interval: Interval) {
        val open = candle.openTime.toEpochMilliseconds()
        val close = candle.closeTime.toEpochMilliseconds()
        require(open % interval.durationMillis == 0L)
        require(close - open in interval.durationMillis - 1..interval.durationMillis + 1)
    }

    private fun validateCalendarAlignment(candle: Candle, interval: Interval) {
        val openUtc = candle.openTime.toLocalDateTime(TimeZone.UTC)

        when (interval) {
            Interval.ONE_WEEK -> {
                require(openUtc.dayOfWeek == DayOfWeek.MONDAY) {
                    "Weekly candle must open on Monday, got ${openUtc.dayOfWeek}"
                }
                require(openUtc.hour == 0 && openUtc.minute == 0 && openUtc.second == 0) {
                    "Weekly candle must open at 00:00:00 UTC"
                }
                val expectedClose = candle.openTime
                    .plus(7, DateTimeUnit.DAY, TimeZone.UTC)
                    .minus(1, DateTimeUnit.MILLISECOND)
                require(candle.closeTime == expectedClose) {
                    "Weekly candle close time must be exactly 7 days minus 1ms after open"
                }
            }
            Interval.ONE_MONTH -> {
                require(openUtc.day == 1) {
                    "Monthly candle must open on 1st of month, got day ${openUtc.day}"
                }
                require(openUtc.hour == 0 && openUtc.minute == 0 && openUtc.second == 0) {
                    "Monthly candle must open at 00:00:00 UTC"
                }
                val nextMonth = candle.openTime.plus(1, DateTimeUnit.MONTH, TimeZone.UTC)
                val expectedClose = nextMonth.minus(1, DateTimeUnit.MILLISECOND)
                require(candle.closeTime == expectedClose) {
                    "Monthly candle close time must be exactly 1 month minus 1ms after open"
                }
            }
            else -> error("Not a calendar-based interval: $interval")
        }
    }

    fun completeResponse(candles: List<Candle>, interval: Interval): List<Candle> {
        candles.forEach { validate(it, interval) }
        val byOpenTime = linkedMapOf<Long, Candle>()
        candles.forEach { candle ->
            val key = candle.openTime.toEpochMilliseconds()
            val previous = byOpenTime[key]
            if (previous == null) byOpenTime[key] = candle
            require(previous == null || previous == candle) { "Conflicting candles at $key" }
        }
        return byOpenTime.values.sortedBy { it.openTime }
    }
}
