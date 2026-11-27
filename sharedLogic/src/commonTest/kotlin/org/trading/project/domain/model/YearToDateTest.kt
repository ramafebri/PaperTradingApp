package org.trading.project.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class YearToDateTest {

    @Test
    fun yearToDateStartReturnsLocalMidnightOfJanuaryFirst() {
        val now = Instant.parse("2026-06-15T12:00:00Z")
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), yearToDateStart(now, TimeZone.UTC))
    }

    @Test
    fun yearToDateStartAtUtcYearBoundary() {
        assertEquals(Instant.parse("2025-01-01T00:00:00Z"), yearToDateStart(Instant.parse("2025-12-31T23:59:59Z"), TimeZone.UTC))
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), yearToDateStart(Instant.parse("2026-01-01T00:00:00Z"), TimeZone.UTC))
    }

    @Test
    fun yearToDateStartFollowsLocalTimezoneYear() {
        val jakarta = TimeZone.of("Asia/Jakarta")
        // 2025-12-31T17:30:00Z is already 2026-01-01T00:30 in Jakarta
        assertEquals(Instant.parse("2025-12-31T17:00:00Z"), yearToDateStart(Instant.parse("2025-12-31T17:30:00Z"), jakarta))
    }
}
