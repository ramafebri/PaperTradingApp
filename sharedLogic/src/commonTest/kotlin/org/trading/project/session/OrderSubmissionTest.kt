package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide

@OptIn(ExperimentalCoroutinesApi::class)
class OrderSubmissionTest {

    @Test
    fun confirmedOrderPrependsTradeToLedger() = runTest {
        val existing = trade(ledgerId = 1)
        val filled = trade(ledgerId = 2, usdAmount = 1_000)
        val walletStore = FakeWalletStore(trades = listOf(existing), committedTrade = filled)
        val snapshot = snapshot(sessionId = 7L)
        val store = newSessionStore(backgroundScope, walletStore, snapshot)
        store.start()
        runCurrent()
        assertEquals(listOf(1L), store.state.value.ledger.map { it.ledgerId })

        store.dispatch(AppIntent.AmountChanged("1000"))
        store.dispatch(AppIntent.SubmitOrder)
        runCurrent()

        assertEquals(listOf(2L, 1L), store.state.value.ledger.map { it.ledgerId })
        assertEquals(filled, store.state.value.lastFill)
    }

    @Test
    fun confirmedSellFillsExactBtcQuantity() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialBtc = Decimal.parse("0.5"))
        val snapshot = snapshot(sessionId = 7L)
        val store = newSessionStore(backgroundScope, walletStore, snapshot)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectSide(OrderSide.SELL))
        store.dispatch(AppIntent.AmountChanged("0.125"))
        store.dispatch(AppIntent.SubmitOrder)
        runCurrent()

        val fill = store.state.value.lastFill!!
        assertEquals(OrderSide.SELL, fill.side)
        assertEquals("0.125", fill.btcQuantity.toPlainString())
        assertEquals(0, fill.usdAmount.compareTo(Decimal.parse("6250")))
    }
}
