package org.trading.project.ui.shared

import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Wall-clock time of day in the device time zone, zero-padded to `HH:mm:ss`. */
internal fun formatClockTime(instant: Instant): String {
    val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    fun Int.twoDigits() = toString().padStart(2, '0')
    return "${local.hour.twoDigits()}:${local.minute.twoDigits()}:${local.second.twoDigits()}"
}
