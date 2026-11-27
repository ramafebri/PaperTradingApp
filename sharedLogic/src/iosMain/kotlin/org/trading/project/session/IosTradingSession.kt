package org.trading.project.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class IosTradingSession {
    private val foreground = MutableStateFlow(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val store: TradingSessionStore = createIosTradingSession(foreground)

    val state: StateFlow<AppUiState> = store.state

    fun start() = store.start()
    fun dispatch(intent: AppIntent) = store.dispatch(intent)
    fun setForeground(active: Boolean) {
        foreground.value = active
    }
    fun observeState(onEach: (AppUiState) -> Unit): StateObservation<AppUiState> = state.observe(scope, onEach)
}
