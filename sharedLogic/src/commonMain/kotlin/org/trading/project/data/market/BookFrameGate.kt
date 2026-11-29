package org.trading.project.data.market

/**
 * Guards one socket session of partial-book frames.
 *
 * A frame is accepted when it parses and its [BookFrame.lastUpdateId] advances the book. Frames
 * that cannot advance it are dropped, and a run of unusable payloads marks the session for
 * abandonment so a schema change reconnects instead of leaving a frozen book that looks live.
 */
class BookFrameGate(
    private val maxConsecutiveRejections: Int = MAX_CONSECUTIVE_REJECTIONS,
) {
    private var lastAcceptedUpdateId = Long.MIN_VALUE
    private var consecutiveRejections = 0

    /** Returns false when the frame must be ignored. */
    fun accept(frame: BookFrame?): Boolean {
        if (frame == null) {
            consecutiveRejections += 1
            return false
        }
        consecutiveRejections = 0
        if (frame.lastUpdateId <= lastAcceptedUpdateId) return false
        lastAcceptedUpdateId = frame.lastUpdateId
        return true
    }

    fun shouldAbandonSession(): Boolean = consecutiveRejections >= maxConsecutiveRejections

    companion object {
        /** One second of 100 ms frames: enough to ride out a single bad payload, short enough to recover. */
        internal const val MAX_CONSECUTIVE_REJECTIONS = 10
    }
}
