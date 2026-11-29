package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerPagingTest {

    @Test
    fun loadMoreWithoutCursorDoesNotReloadLedger() = runTest {
        val walletStore = FakeWalletStore(trades = listOf(trade(ledgerId = 1)))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()
        assertEquals(listOf<Long?>(null), walletStore.ledgerPageCalls)

        store.dispatch(AppIntent.LoadMoreLedger)
        runCurrent()

        assertEquals(listOf<Long?>(null), walletStore.ledgerPageCalls)
        assertEquals(listOf(1L), store.state.value.ledger.map { it.ledgerId })
        assertNull(store.state.value.ledgerNextBeforeId)
    }

    @Test
    fun loadMoreAppendsOlderPagesUntilExhausted() = runTest {
        val walletStore = FakeWalletStore(trades = (1L..52L).map(::trade))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()
        assertEquals(50, store.state.value.ledger.size)
        assertEquals(3L, store.state.value.ledgerNextBeforeId)

        store.dispatch(AppIntent.LoadMoreLedger)
        runCurrent()

        assertEquals((52L downTo 1L).toList(), store.state.value.ledger.map { it.ledgerId })
        assertNull(store.state.value.ledgerNextBeforeId)

        store.dispatch(AppIntent.LoadMoreLedger)
        runCurrent()

        assertEquals(listOf<Long?>(null, 3L), walletStore.ledgerPageCalls)
        assertEquals(52, store.state.value.ledger.size)
    }

    @Test
    fun loadMoreDispatchedWhileLoadingDoesNotStartSecondLoad() = runTest {
        val walletStore = FakeWalletStore(trades = (1L..120L).map(::trade), pageDelayMillis = 1_000)
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        advanceTimeBy(1_000)
        runCurrent()

        store.dispatch(AppIntent.LoadMoreLedger)
        runCurrent()
        store.dispatch(AppIntent.LoadMoreLedger)
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()

        assertEquals(listOf<Long?>(null, 71L), walletStore.ledgerPageCalls)
        assertEquals(100, store.state.value.ledger.size)
    }
}
