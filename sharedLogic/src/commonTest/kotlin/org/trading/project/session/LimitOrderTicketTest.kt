package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType

@OptIn(ExperimentalCoroutinesApi::class)
class LimitOrderTicketTest {

    @Test
    fun limitBuyPresetFillsTotalAndDerivesAmount() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialUsd = Decimal.fromLong(10_000))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
        store.dispatch(AppIntent.PriceChanged("50000"))
        store.dispatch(AppIntent.ApplyPreset(AmountPreset.HALF))

        assertEquals("5000", store.state.value.totalInput)
        assertEquals("0.1", store.state.value.amountInput)
        assertNull(store.state.value.totalInputError)
        assertNull(store.state.value.inputError)
    }

    @Test
    fun limitSellPresetFillsAmountAndDerivesTotal() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialBtc = Decimal.parse("0.5"))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
        store.dispatch(AppIntent.SelectSide(OrderSide.SELL))
        store.dispatch(AppIntent.PriceChanged("50000"))
        store.dispatch(AppIntent.ApplyPreset(AmountPreset.HALF))

        assertEquals("0.25", store.state.value.amountInput)
        assertEquals("12500", store.state.value.totalInput)
        assertNull(store.state.value.inputError)
        assertNull(store.state.value.totalInputError)
    }

    @Test
    fun limitAmountTypingDerivesTotal() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
        store.dispatch(AppIntent.PriceChanged("50000"))
        store.dispatch(AppIntent.AmountChanged("0.5"))

        assertEquals("0.5", store.state.value.amountInput)
        assertEquals("25000", store.state.value.totalInput)
    }

    @Test
    fun limitTotalTypingDerivesAmount() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
        store.dispatch(AppIntent.PriceChanged("50000"))
        store.dispatch(AppIntent.TotalChanged("25000"))

        assertEquals("25000", store.state.value.totalInput)
        assertEquals("0.5", store.state.value.amountInput)
    }

    @Test
    fun limitPriceChangeRederivesTotalFromAmount() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
        store.dispatch(AppIntent.PriceChanged("50000"))
        store.dispatch(AppIntent.AmountChanged("0.5"))
        assertEquals("25000", store.state.value.totalInput)

        store.dispatch(AppIntent.PriceChanged("60000"))

        assertEquals("0.5", store.state.value.amountInput)
        assertEquals("30000", store.state.value.totalInput)
    }

    @Test
    fun limitBuyTotalAboveBalanceShowsInsufficientUsd() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialUsd = Decimal.fromLong(1_000))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
        store.dispatch(AppIntent.PriceChanged("50000"))
        store.dispatch(AppIntent.TotalChanged("2000"))

        assertEquals(true, store.state.value.insufficientBalance)
        assertEquals(null, store.state.value.totalInputError)
        assertEquals(null, store.state.value.inputError)
        assertEquals(false, store.state.value.canSubmitOrder)
    }

    @Test
    fun limitSellAmountAboveBalanceShowsInsufficientBtc() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialBtc = Decimal.parse("0.5"))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
        store.dispatch(AppIntent.SelectSide(OrderSide.SELL))
        store.dispatch(AppIntent.PriceChanged("50000"))
        store.dispatch(AppIntent.AmountChanged("0.6"))

        assertEquals(true, store.state.value.insufficientBalance)
        assertEquals(null, store.state.value.inputError)
        assertEquals(null, store.state.value.totalInputError)
        assertEquals(false, store.state.value.canSubmitOrder)
    }

    @Test
    fun limitOrderConnectivityPropagatesToState() = runTest {
        val connectivityObserver = FakeConnectivityObserver()
        val walletStore = FakeWalletStore(trades = emptyList(), initialUsd = Decimal.fromLong(100_000))
        val store = newSessionStore(backgroundScope, walletStore, connectivityObserver = connectivityObserver)
        store.start()
        runCurrent()

        assertEquals(true, store.state.value.hasInternetConnection)

        connectivityObserver.connected.value = false
        runCurrent()

        assertEquals(false, store.state.value.hasInternetConnection)
        assertEquals(false, store.state.value.canSubmitOrder)
    }
}
