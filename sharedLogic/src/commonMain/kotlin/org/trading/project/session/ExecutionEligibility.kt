package org.trading.project.session

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import org.trading.project.domain.model.PriceSnapshot

class ExecutionEligibility(
    private val foreground: () -> Boolean,
    private val connectedSession: () -> Long?,
    private val latestSnapshot: () -> PriceSnapshot?,
) {
    fun capture(): PriceSnapshot? {
        if (!foreground()) return null
        val session = connectedSession() ?: return null
        val snapshot = latestSnapshot() ?: return null
        if (snapshot.sessionId != session) return null
        if (snapshot.freshnessMark.elapsedNow() > FRESHNESS_THRESHOLD) return null
        return if (snapshot == latestSnapshot()) snapshot else null
    }

    fun isFresh(mark: TimeMark): Boolean = mark.elapsedNow() <= FRESHNESS_THRESHOLD

    companion object {
        val FRESHNESS_THRESHOLD = 10.seconds
        val REEVALUATION_INTERVAL = 1.seconds
    }
}
