package org.trading.project.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.port.WallClock
import org.trading.project.domain.port.WalletStore

/** Wallet top-up, withdraw, and ledger paging. */
internal class WalletController(
    private val scope: CoroutineScope,
    private val sessionState: SessionState,
    private val walletStore: WalletStore,
    private val clock: WallClock,
    private val orderIdGenerator: () -> String,
) {
    fun updateTopUpAmount(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsUsdAmountInput(normalized)) return
        sessionState.update { it.copy(topUpAmountInput = normalized) }
    }

    fun confirmTopUp() {
        val state = sessionState.current
        if (!state.canConfirmTopUp) return
        val amount = TradeMath.parseAmount(state.topUpAmountInput) ?: return
        sessionState.update { it.copy(topUpSubmitting = true, message = null) }
        scope.launch {
            runCatching { walletStore.topUpUsd(amount, clock.now(), "cash-${orderIdGenerator()}") }
                .onSuccess { wallet ->
                    sessionState.update {
                        it.copy(topUpSubmitting = false, topUpAmountInput = "", message = null)
                    }
                }
                .onFailure { error -> sessionState.update { it.copy(topUpSubmitting = false, message = userMessage(error)) } }
        }
    }

    fun updateWithdrawAmount(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsUsdAmountInput(normalized)) return
        sessionState.update { it.copy(withdrawAmountInput = normalized, message = null) }
    }

    fun confirmWithdraw() {
        val state = sessionState.current
        if (!state.canConfirmWithdraw) return
        val amount = TradeMath.parseAmount(state.withdrawAmountInput) ?: return
        sessionState.update { it.copy(withdrawSubmitting = true, message = null) }
        scope.launch {
            runCatching { walletStore.withdrawUsd(amount, clock.now(), "cash-${orderIdGenerator()}") }
                .onSuccess { wallet ->
                    sessionState.update {
                        it.copy(withdrawSubmitting = false, withdrawAmountInput = "", message = null)
                    }
                }
                .onFailure { error -> sessionState.update { it.copy(withdrawSubmitting = false, message = userMessage(error)) } }
        }
    }

    fun loadMoreLedger() {
        scope.launch {
            val current = sessionState.current
            val cursor = current.ledgerNextBeforeId ?: return@launch
            if (!current.ledgerLoading) loadLedger(cursor)
        }
    }

    suspend fun loadLedger(before: Long? = null) {
        sessionState.update { it.copy(ledgerLoading = true, ledgerError = null) }
        recoverOperation { walletStore.ledgerPage(before) }
            .onSuccess { page -> sessionState.update { it.copy(ledger = if (before == null) page.trades else it.ledger + page.trades, ledgerNextBeforeId = page.nextBeforeLedgerId, ledgerLoading = false) } }
            .onFailure { error -> sessionState.update { it.copy(ledgerLoading = false, ledgerError = userMessage(error)) } }
    }
}
