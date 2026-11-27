package org.trading.project.data.connectivity

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.trading.project.domain.port.ConnectivityObserver

class IosConnectivityObserver : ConnectivityObserver {
    private val mutableIsConnected = MutableStateFlow(true)
    private val _isConnected: StateFlow<Boolean> = mutableIsConnected.asStateFlow()

    override val isConnected: Flow<Boolean> = _isConnected

    override fun startObserving() {
        // iOS implementation using NWPathMonitor would go here
        // For now, assume always connected
        mutableIsConnected.value = true
    }

    override fun stopObserving() {
        // Cleanup would go here
    }
}
