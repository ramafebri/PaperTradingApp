package org.trading.project.data.market

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BookFrameGateTest {

    @Test
    fun acceptsFramesThatAdvanceTheBook() {
        val gate = BookFrameGate()

        assertTrue(gate.accept(frame(100)))
        assertTrue(gate.accept(frame(101)))
        assertFalse(gate.shouldAbandonSession())
    }

    @Test
    fun dropsAFrameThatCannotAdvanceTheBook() {
        val gate = BookFrameGate()
        gate.accept(frame(100))

        assertFalse(gate.accept(frame(100)))
        assertFalse(gate.accept(frame(99)))
        assertTrue(gate.accept(frame(101)))
    }

    @Test
    fun abandonsTheSessionAfterARunOfUnusablePayloads() {
        val gate = BookFrameGate()

        repeat(BookFrameGate.MAX_CONSECUTIVE_REJECTIONS - 1) {
            assertFalse(gate.accept(null))
            assertFalse(gate.shouldAbandonSession())
        }
        assertFalse(gate.accept(null))
        assertTrue(gate.shouldAbandonSession())
    }

    @Test
    fun aValidFrameResetsTheRejectionStreak() {
        val gate = BookFrameGate()
        repeat(BookFrameGate.MAX_CONSECUTIVE_REJECTIONS - 1) { gate.accept(null) }

        assertTrue(gate.accept(frame(1)))
        gate.accept(null)

        assertFalse(gate.shouldAbandonSession())
    }

    private fun frame(lastUpdateId: Long) = BookFrame(
        lastUpdateId = lastUpdateId,
        bids = emptyList(),
        asks = emptyList(),
    )
}
