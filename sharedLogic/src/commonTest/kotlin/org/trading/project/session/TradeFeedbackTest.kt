package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class TradeFeedbackTest {

    @Test
    fun lastFillClearsAfterThreeSeconds() = runTest {
        val filled = trade(ledgerId = 1, usdAmount = 1_000)
        val walletStore = FakeWalletStore(trades = emptyList(), committedTrade = filled)
        val snapshot = snapshot(sessionId = 7L)
        val store = newSessionStore(backgroundScope, walletStore, snapshot)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.AmountChanged("1000"))
        store.dispatch(AppIntent.SubmitOrder)
        runCurrent()
        assertEquals(filled, store.state.value.lastFill)

        advanceTimeBy(3_000)
        runCurrent()

        assertNull(store.state.value.lastFill)
    }

    @Test
    fun amountChangeClearsLastFill() = runTest {
        val filled = trade(ledgerId = 1, usdAmount = 1_000)
        val walletStore = FakeWalletStore(trades = emptyList(), committedTrade = filled)
        val snapshot = snapshot(sessionId = 7L)
        val store = newSessionStore(backgroundScope, walletStore, snapshot)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.AmountChanged("1000"))
        store.dispatch(AppIntent.SubmitOrder)
        runCurrent()
        assertEquals(filled, store.state.value.lastFill)

        store.dispatch(AppIntent.AmountChanged("5"))

        assertNull(store.state.value.lastFill)
        assertEquals("5", store.state.value.amountInput)
    }

    @Test
    fun amountChangeClearsMessageBanner() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore, executionSnapshot = null)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.AmountChanged("1000"))
        store.dispatch(AppIntent.SubmitOrder)
        runCurrent()
        assertNotNull(store.state.value.message)

        store.dispatch(AppIntent.AmountChanged("5"))

        assertNull(store.state.value.message)
    }

    @Test
    fun dismissTradeFeedbackClearsErrorAndFill() = runTest {
        val filled = trade(ledgerId = 1, usdAmount = 1_000)
        val walletStore = FakeWalletStore(trades = emptyList(), committedTrade = filled)
        val snapshot = snapshot(sessionId = 7L)
        val store = newSessionStore(backgroundScope, walletStore, snapshot)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.AmountChanged("1000"))
        store.dispatch(AppIntent.SubmitOrder)
        runCurrent()
        assertEquals(filled, store.state.value.lastFill)

        store.dispatch(AppIntent.DismissTradeFeedback)
        assertNull(store.state.value.lastFill)

        store.dispatch(AppIntent.AmountChanged("12."))
        assertEquals("Enter a positive USD amount with at most 2 decimals", store.state.value.inputError)

        store.dispatch(AppIntent.DismissTradeFeedback)
        assertNull(store.state.value.inputError)
        assertNull(store.state.value.message)
    }
}
