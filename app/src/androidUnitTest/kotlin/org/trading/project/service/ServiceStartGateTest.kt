package org.trading.project.service

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServiceStartGateTest {

    @Test
    fun openingTheAppClearsAUserStop() {
        val gate = ServiceStartGate()
        gate.onServiceCreated()
        gate.onUserStopped()

        assertFalse(gate.isRunning)
        assertFalse(gate.onStartRequested())

        gate.onAppOpened()

        assertTrue(gate.onStartRequested())
    }

    @Test
    fun aRunningServiceIsNotStartedTwice() {
        val gate = ServiceStartGate()
        gate.onServiceCreated()

        gate.onAppOpened()

        assertFalse(gate.onStartRequested())
    }

    @Test
    fun aFailedStartCanBeRetried() {
        val gate = ServiceStartGate()

        assertTrue(gate.onStartRequested())
        gate.onStartFailed()

        assertFalse(gate.isRunning)
        assertTrue(gate.onStartRequested())
    }

    @Test
    fun aDestroyedServiceCanBeStartedAgain() {
        val gate = ServiceStartGate()
        gate.onServiceCreated()
        gate.onServiceDestroyed()

        assertFalse(gate.isRunning)
        assertTrue(gate.onStartRequested())
    }
}
