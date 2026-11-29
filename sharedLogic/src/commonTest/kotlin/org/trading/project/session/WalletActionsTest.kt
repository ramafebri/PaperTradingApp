package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.trading.project.domain.model.Decimal

@OptIn(ExperimentalCoroutinesApi::class)
class WalletActionsTest {

    @Test
    fun topUpAmountInputRejectsMoreThanTwoDecimals() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.TopUpAmountChanged("1.234"))
        assertEquals("", store.state.value.topUpAmountInput)

        store.dispatch(AppIntent.TopUpAmountChanged("250.50"))
        assertEquals("250.50", store.state.value.topUpAmountInput)

        store.dispatch(AppIntent.TopUpAmountChanged("250.505"))
        assertEquals("250.50", store.state.value.topUpAmountInput)
    }

    @Test
    fun walletAmountInputsNormalizeLeadingDot() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.TopUpAmountChanged("."))
        assertEquals("0", store.state.value.topUpAmountInput)

        store.dispatch(AppIntent.WithdrawAmountChanged("."))
        assertEquals("0", store.state.value.withdrawAmountInput)
    }

    @Test
    fun zeroAmountKeepsWalletConfirmsDisabled() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.TopUpAmountChanged("0.00"))
        assertEquals(false, store.state.value.canConfirmTopUp)

        store.dispatch(AppIntent.WithdrawAmountChanged("0.00"))
        assertEquals(false, store.state.value.canConfirmWithdraw)
    }

    @Test
    fun confirmTopUpIncreasesUsdBalanceOnly() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialUsd = Decimal.fromLong(10_000), initialBtc = Decimal.parse("0.5"))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.TopUpAmountChanged("250.50"))
        store.dispatch(AppIntent.ConfirmTopUp)
        runCurrent()

        val wallet = store.state.value.wallet
        assertEquals(Decimal.parse("10250.50"), wallet?.usdBalance)
        assertEquals(Decimal.parse("0.5"), wallet?.btcBalance)
        assertEquals(Decimal.ZERO, wallet?.remainingCostBasis)
        assertEquals(Decimal.ZERO, wallet?.realizedPnl)
        assertEquals("", store.state.value.topUpAmountInput)
        assertEquals(false, store.state.value.topUpSubmitting)
    }

    @Test
    fun dismissTopUpClearsInput() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.TopUpAmountChanged("12.34"))
        store.dispatch(AppIntent.DismissTopUp)

        assertEquals("", store.state.value.topUpAmountInput)
    }

    @Test
    fun dismissWhileTopUpInFlightKeepsConfirmLatched() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), mutationDelayMillis = 1_000)
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.TopUpAmountChanged("12.34"))
        store.dispatch(AppIntent.ConfirmTopUp)
        runCurrent()
        assertEquals(true, store.state.value.topUpSubmitting)

        store.dispatch(AppIntent.DismissTopUp)
        runCurrent()
        assertEquals(true, store.state.value.topUpSubmitting)
        assertEquals(false, store.state.value.canConfirmTopUp)

        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(false, store.state.value.topUpSubmitting)
    }

    @Test
    fun withdrawAmountInputRejectsMoreThanTwoDecimals() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.WithdrawAmountChanged("1.234"))
        assertEquals("", store.state.value.withdrawAmountInput)

        store.dispatch(AppIntent.WithdrawAmountChanged("250.50"))
        assertEquals("250.50", store.state.value.withdrawAmountInput)
    }

    @Test
    fun withdrawAmountAboveBalanceKeepsConfirmDisabled() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialUsd = Decimal.fromLong(100))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.WithdrawAmountChanged("250.50"))

        assertEquals("250.50", store.state.value.withdrawAmountInput)
        assertEquals(false, store.state.value.canConfirmWithdraw)

        store.dispatch(AppIntent.WithdrawAmountChanged("100.00"))
        assertEquals(true, store.state.value.canConfirmWithdraw)
    }

    @Test
    fun confirmWithdrawDecreasesUsdBalanceOnly() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialUsd = Decimal.fromLong(10_000), initialBtc = Decimal.parse("0.5"))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.WithdrawAmountChanged("250.50"))
        store.dispatch(AppIntent.ConfirmWithdraw)
        runCurrent()

        val wallet = store.state.value.wallet
        assertEquals(Decimal.parse("9749.50"), wallet?.usdBalance)
        assertEquals(Decimal.parse("0.5"), wallet?.btcBalance)
        assertEquals(Decimal.ZERO, wallet?.remainingCostBasis)
        assertEquals(Decimal.ZERO, wallet?.realizedPnl)
        assertEquals("", store.state.value.withdrawAmountInput)
        assertEquals(false, store.state.value.withdrawSubmitting)
    }

    @Test
    fun dismissWithdrawClearsInput() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList())
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.WithdrawAmountChanged("12.34"))
        store.dispatch(AppIntent.DismissWithdraw)

        assertEquals("", store.state.value.withdrawAmountInput)
    }

    @Test
    fun confirmWithdrawDoesNotSetMessageBanner() = runTest {
        val walletStore = FakeWalletStore(trades = emptyList(), initialUsd = Decimal.fromLong(1_000))
        val store = newSessionStore(backgroundScope, walletStore)
        store.start()
        runCurrent()

        store.dispatch(AppIntent.WithdrawAmountChanged("250.50"))
        store.dispatch(AppIntent.ConfirmWithdraw)
        runCurrent()

        assertNull(store.state.value.message)
    }
}
