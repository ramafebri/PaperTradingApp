package org.trading.project.service

/**
 * Tracks foreground-service start state so that opening the app always restores
 * background streaming, even after the user stopped it from the notification.
 *
 * The Android main thread calls these methods; fields are volatile because the
 * service and [org.trading.project.MainActivity] can observe them from different
 * threads.
 */
internal class ServiceStartGate {

    @Volatile
    var isRunning: Boolean = false
        private set

    @Volatile
    var stoppedByUser: Boolean = false
        private set

    /** A user stop only lasts until the app is next opened. */
    fun onAppOpened() {
        stoppedByUser = false
    }

    /** Returns true when the caller should start the service. */
    fun onStartRequested(): Boolean {
        if (isRunning || stoppedByUser) return false
        isRunning = true
        return true
    }

    fun onStartFailed() {
        isRunning = false
    }

    fun onServiceCreated() {
        isRunning = true
    }

    fun onUserStopped() {
        stoppedByUser = true
        isRunning = false
    }

    fun onServiceDestroyed() {
        isRunning = false
    }
}
