package org.trading.project.session

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val FILL_BANNER_DURATION = 3.seconds

/** Owns the transient fill banner shown after a commit. */
internal class FillFeedback(
    private val scope: CoroutineScope,
    private val state: SessionState,
) {
    private var fillDismissJob: Job? = null

    /** Restarts the banner timer that clears the last fill. */
    fun scheduleDismiss() {
        fillDismissJob?.cancel()
        fillDismissJob = scope.launch {
            delay(FILL_BANNER_DURATION)
            state.update { it.copy(lastFill = null) }
        }
    }

    /** Cancels a pending dismiss, for callers that clear the banner in their own update. */
    fun cancelDismiss() {
        fillDismissJob?.cancel()
    }
}
