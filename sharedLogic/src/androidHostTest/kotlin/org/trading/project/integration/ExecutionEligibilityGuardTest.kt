package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.trading.project.session.ExecutionEligibility

class ExecutionEligibilityGuardTest {

    @Test
    fun acceptsTheLatestFreshSnapshotFromTheConnectedSession() {
        val current = snapshot("50000", sessionId = 1)
        val guard = ExecutionEligibility(
            foreground = { true },
            connectedSession = { 1L },
            latestSnapshot = { current },
        )

        assertNotNull(guard.capture())
    }

    @Test
    fun rejectsASnapshotFromAnotherSession() {
        val guard = ExecutionEligibility(
            foreground = { true },
            connectedSession = { 2L },
            latestSnapshot = { snapshot("50000", sessionId = 1) },
        )

        assertNull(guard.capture())
    }

    @Test
    fun rejectsAStaleSnapshot() {
        val guard = ExecutionEligibility(
            foreground = { true },
            connectedSession = { 1L },
            latestSnapshot = { snapshot("50000", sessionId = 1, mark = staleMark()) },
        )

        assertNull(guard.capture())
    }

    @Test
    fun rejectsASnapshotThatWasSupersededBetweenChecks() {
        var calls = 0
        val first = snapshot("50000", sessionId = 1, tickId = 1)
        val second = snapshot("50001", sessionId = 1, tickId = 2)
        val guard = ExecutionEligibility(
            foreground = { true },
            connectedSession = { 1L },
            latestSnapshot = { if (calls++ == 0) first else second },
        )

        assertNull(guard.capture())
    }
}
