package org.trading.project.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The session's single mutable state holder, shared by the store and its controllers. */
internal class SessionState {
    private val mutableState = MutableStateFlow(AppUiState())

    val state: StateFlow<AppUiState> = mutableState.asStateFlow()

    val current: AppUiState get() = mutableState.value

    /** Every state mutation re-derives the portfolio from the resulting wallet and quotes. */
    fun update(block: (AppUiState) -> AppUiState) {
        mutableState.update { block(it).withDerivedPortfolio() }
    }

    /** For the trade stream, which deliberately skips the portfolio derivation. */
    fun updateRaw(block: (AppUiState) -> AppUiState) {
        mutableState.update(block)
    }
}
