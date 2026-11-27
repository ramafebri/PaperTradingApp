package org.trading.project.domain.port

import kotlinx.coroutines.flow.Flow

interface ConnectivityObserver {
    val isConnected: Flow<Boolean>
    fun startObserving()
    fun stopObserving()
}
