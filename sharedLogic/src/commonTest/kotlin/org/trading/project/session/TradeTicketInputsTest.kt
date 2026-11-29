package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide

@OptIn(ExperimentalCoroutinesApi::class)
class TradeTicketInputsTest {

    @Test
    fun selectingSideClearsAmountInput() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.AmountChanged("12."))
        assertEquals("12.", store.state.value.amountInput)
        assertEquals("Enter a positive USD amount with at most 2 decimals", store.state.value.inputError)

        store.dispatch(AppIntent.SelectSide(OrderSide.SELL))

        assertEquals("", store.state.value.amountInput)
        assertNull(store.state.value.inputError)
    }

    @Test
    fun selectingSideClearsMessageBanner() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore, executionSnapshot = null)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.AmountChanged("1000"))
        store.dispatch(AppIntent.SubmitOrder)
        runCurrent()
        assertNotNull(store.state.value.message)

        store.dispatch(AppIntent.SelectSide(OrderSide.SELL))

        assertNull(store.state.value.message)
        assertNull(store.state.value.inputError)
        assertNull(store.state.value.lastFill)
    }

    @Test
    fun buyAmountInputRejectsBeyondTwoDecimals() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.AmountChanged("12.34"))
        assertEquals("12.34", store.state.value.amountInput)

        store.dispatch(AppIntent.AmountChanged("12.345"))

        assertEquals("12.34", store.state.value.amountInput)
        assertNull(store.state.value.inputError)
    }

    @Test
    fun buyAmountInputNormalizesLeadingDot() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.AmountChanged("."))
        assertEquals("0", store.state.value.amountInput)
        assertEquals("Enter a positive USD amount with at most 2 decimals", store.state.value.inputError)

        store.dispatch(AppIntent.AmountChanged("0."))
        assertEquals("0.", store.state.value.amountInput)

        store.dispatch(AppIntent.AmountChanged("0.5"))

        assertEquals("0.5", store.state.value.amountInput)
        assertNull(store.state.value.inputError)
    }

    @Test
    fun sellAmountInputNormalizesLeadingDot() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialBtc = Decimal.ONE)
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectSide(OrderSide.SELL))
        store.dispatch(AppIntent.AmountChanged("."))
        assertEquals("0", store.state.value.amountInput)

        store.dispatch(AppIntent.AmountChanged("0.25"))

        assertEquals("0.25", store.state.value.amountInput)
        assertNull(store.state.value.inputError)
    }

    @Test
    fun buyAmountAboveBalanceShowsInsufficientError() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialUsd = Decimal.fromLong(100))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.AmountChanged("250.50"))

        assertEquals("Insufficient USD balance", store.state.value.inputError)
        assertEquals(false, store.state.value.canSubmitOrder)

        store.dispatch(AppIntent.AmountChanged("100"))

        assertNull(store.state.value.inputError)
    }

    @Test
    fun sellAmountInputRejectsBeyondEightDecimals() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialBtc = Decimal.ONE)
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectSide(OrderSide.SELL))
        store.dispatch(AppIntent.AmountChanged("0.12345678"))
        assertEquals("0.12345678", store.state.value.amountInput)
        assertNull(store.state.value.inputError)

        store.dispatch(AppIntent.AmountChanged("0.123456789"))

        assertEquals("0.12345678", store.state.value.amountInput)
        assertNull(store.state.value.inputError)
    }

    @Test
    fun sellAmountAboveBalanceShowsInsufficientError() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialBtc = Decimal.parse("0.5"))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectSide(OrderSide.SELL))
        store.dispatch(AppIntent.AmountChanged("0.6"))

        assertEquals("Insufficient BTC balance", store.state.value.inputError)
        assertEquals(false, store.state.value.canSubmitOrder)

        store.dispatch(AppIntent.AmountChanged("0.5"))

        assertNull(store.state.value.inputError)
    }

    @Test
    fun sellPresetFillsBtcBalanceFraction() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialBtc = Decimal.parse("0.5"))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.SelectSide(OrderSide.SELL))
        store.dispatch(AppIntent.ApplyPreset(AmountPreset.HALF))

        assertEquals("0.25", store.state.value.amountInput)
        assertNull(store.state.value.inputError)
    }
}
