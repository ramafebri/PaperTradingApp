package org.trading.project.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class StateObservation<T> internal constructor(private val job: Job) {
    fun cancel() = job.cancel()
}

fun <T> Flow<T>.observe(
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    onEach: (T) -> Unit,
): StateObservation<T> = StateObservation(scope.launch { collect(onEach) })
