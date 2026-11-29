package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.time.Instant
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquityPoint
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.LedgerPage
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.TickerStatistics
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTransition
import org.trading.project.domain.model.Wallet
import org.trading.project.domain.port.CachedCandles
import org.trading.project.domain.port.CandleCacheStore
import org.trading.project.domain.port.CandleRemoteSource
import org.trading.project.domain.port.ConnectivityObserver
import org.trading.project.domain.port.EquitySeriesStore
import org.trading.project.domain.port.OrderBookSource
import org.trading.project.domain.port.OrderBookUpdate
import org.trading.project.domain.port.TickerRemoteSource
import org.trading.project.domain.port.WallClock
import org.trading.project.domain.port.WalletStore

@OptIn(ExperimentalCoroutinesApi::class)
class TradingSessionStoreTest {

    private val now: Instant = Instant.fromEpochMilliseconds(1_000)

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

    @Test
    fun selectingAnIntervalClearsTheChartUntilTheNewIntervalIsPublished() = runTest {
        val cachedCandle = candle(close = 101)
        val freshCandle = candle(close = 102)
        val store = newSessionStore(
            scope = backgroundScope,
            walletStore = FakeWalletStore(trades = emptyList()),
            candleRemote = FakeCandleRemoteSource(listOf(freshCandle), delayMillis = 1_000),
            candleCache = FakeCandleCacheStore(listOf(cachedCandle)),
        )

        store.dispatch(AppIntent.SelectInterval(Interval.ONE_HOUR))

        assertEquals(Interval.ONE_HOUR, store.state.value.selectedInterval)
        assertEquals(emptyList(), store.state.value.candles)
        assertEquals(true, store.state.value.chartLoading)

        runCurrent()

        assertEquals(listOf(cachedCandle), store.state.value.candles)
        assertEquals(true, store.state.value.chartLoading)
        assertEquals(true, store.state.value.chartCached)

        advanceTimeBy(1_000)
        runCurrent()

        assertEquals(listOf(freshCandle), store.state.value.candles)
        assertEquals(false, store.state.value.chartLoading)
        assertEquals(false, store.state.value.chartCached)
    }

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

    private fun newSessionStore(
        scope: CoroutineScope,
        walletStore: FakeWalletStore,
        executionSnapshot: PriceSnapshot? = null,
        connectivityObserver: FakeConnectivityObserver = FakeConnectivityObserver(),
        candleRemote: CandleRemoteSource = EmptyCandleRemoteSource,
        candleCache: CandleCacheStore = EmptyCandleCacheStore,
    ): TradingSessionStore {
        val clock = FixedClock(now)
        return TradingSessionStore(
            scope = scope,
            foreground = MutableStateFlow(false),
            walletStore = walletStore,
            marketRepository = MarketDataRepository(candleRemote, candleCache, clock),
            livePrices = emptyFlow(),
            tradePrices = emptyFlow(),
            tickerSource = FakeTickerSource,
            executor = OrderExecutor(
                walletStore,
                ExecutionEligibility({ true }, { executionSnapshot?.sessionId }, { executionSnapshot }),
                clock,
            ),
            clock = clock,
            orderIdGenerator = { "order-1" },
            equitySeriesStore = NoopEquitySeriesStore,
            connectivityObserver = connectivityObserver,
            orderBookSource = FakeOrderBookSource,
            limitOrderManager = LimitOrderManager(
                FakeLimitOrderStore,
                walletStore,
                ExecutionEligibility({ true }, { executionSnapshot?.sessionId }, { executionSnapshot }),
                clock,
            ),
        )
    }

    private object FakeLimitOrderStore : org.trading.project.domain.port.LimitOrderStore {
        override suspend fun insert(order: org.trading.project.domain.model.LimitOrder) = Unit
        override fun observeOpenOrders(): Flow<List<org.trading.project.domain.model.LimitOrder>> = MutableStateFlow(emptyList())
        override suspend fun openOrders(): List<org.trading.project.domain.model.LimitOrder> = emptyList()
        override suspend fun byOrderId(localOrderId: String): org.trading.project.domain.model.LimitOrder? = null
        override suspend fun updateStatus(
            localOrderId: String,
            status: org.trading.project.domain.model.LimitOrderStatus,
            filledQuantity: Decimal,
            now: Instant,
        ): Boolean = false
    }

    private object FakeOrderBookSource : OrderBookSource {
        override fun orderBook(): Flow<OrderBookUpdate> = emptyFlow()
    }

    private object NoopEquitySeriesStore : EquitySeriesStore {
        override suspend fun rebuild(now: Instant, livePrice: Decimal?): Boolean = false
        override suspend fun series(since: Instant): List<EquityPoint> = emptyList()
    }

    private fun snapshot(sessionId: Long): PriceSnapshot {
        val candle = Candle(
            openTime = now,
            closeTime = now,
            open = Decimal.fromLong(50_000),
            high = Decimal.fromLong(50_000),
            low = Decimal.fromLong(50_000),
            close = Decimal.fromLong(50_000),
            volume = Decimal.ONE,
        )
        return PriceSnapshot(
            price = Decimal.fromLong(50_000),
            sourceAt = now,
            receivedAt = now,
            freshnessMark = TimeSource.Monotonic.markNow(),
            sessionId = sessionId,
            tickId = 1L,
            candle = candle,
        )
    }

    private fun trade(ledgerId: Long, usdAmount: Long = 50_000): Trade = Trade(
        ledgerId = ledgerId,
        localOrderId = "order-$ledgerId",
        side = OrderSide.BUY,
        executionPrice = Decimal.fromLong(50_000),
        btcQuantity = Decimal.ONE,
        usdAmount = Decimal.fromLong(usdAmount),
        priceSourceAt = Instant.fromEpochMilliseconds(ledgerId),
        priceReceivedAt = Instant.fromEpochMilliseconds(ledgerId),
        recordedAt = Instant.fromEpochMilliseconds(ledgerId),
    )

    private fun candle(close: Long): Candle = Candle(
        openTime = now,
        closeTime = now,
        open = Decimal.fromLong(100),
        high = Decimal.fromLong(maxOf(100, close)),
        low = Decimal.fromLong(minOf(100, close)),
        close = Decimal.fromLong(close),
        volume = Decimal.fromLong(10),
    )

    private class FixedClock(private val instant: Instant) : WallClock {
        override fun now(): Instant = instant
    }

    private object EmptyCandleRemoteSource : CandleRemoteSource {
        override suspend fun candles(interval: Interval): List<Candle> = emptyList()
    }

    private class FakeCandleRemoteSource(
        private val candles: List<Candle>,
        private val delayMillis: Long = 0,
    ) : CandleRemoteSource {
        override suspend fun candles(interval: Interval): List<Candle> {
            if (delayMillis > 0) delay(delayMillis)
            return candles
        }
    }

    private class FakeCandleCacheStore(initial: List<Candle>?) : CandleCacheStore {
        private var cached: List<Candle>? = initial

        override suspend fun read(interval: Interval): CachedCandles? = cached?.let { candles ->
            CachedCandles(
                candles = candles,
                lastCacheWriteAt = Instant.fromEpochMilliseconds(0),
                lastRestRefreshAt = null,
            )
        }

        override suspend fun refresh(interval: Interval, candles: List<Candle>, now: Instant) {
            cached = candles
        }

        override suspend fun upsertLive(candle: Candle, now: Instant) = Unit
    }

    private object EmptyCandleCacheStore : CandleCacheStore {
        override suspend fun read(interval: Interval): CachedCandles? = null
        override suspend fun refresh(interval: Interval, candles: List<Candle>, now: Instant) = Unit
        override suspend fun upsertLive(candle: Candle, now: Instant) = Unit
    }

    private object FakeTickerSource : TickerRemoteSource {
        override suspend fun statistics(): TickerStatistics = TickerStatistics(
            changePercent = Decimal.ZERO,
            high = Decimal.fromLong(51_000),
            low = Decimal.fromLong(49_000),
            baseVolume = Decimal.fromLong(1_200),
            quoteVolume = Decimal.fromLong(60_000_000),
            updatedAt = Instant.DISTANT_PAST,
        )
    }

    private class FakeWalletStore(
        private val trades: List<Trade>,
        private val pageDelayMillis: Long = 0,
        private val committedTrade: Trade? = null,
        private val initialUsd: Decimal = Decimal.fromLong(10_000),
        private val initialBtc: Decimal = Decimal.ZERO,
        private val mutationDelayMillis: Long = 0,
    ) : WalletStore {
        private val walletFlow = MutableStateFlow<Wallet?>(null)
        val ledgerPageCalls = mutableListOf<Long?>()

        override suspend fun initialize(now: Instant): Wallet {
            val wallet = Wallet(
                usdBalance = initialUsd,
                btcBalance = initialBtc,
                remainingCostBasis = Decimal.ZERO,
                realizedPnl = Decimal.ZERO,
                revision = 0,
                createdAt = now,
                updatedAt = now,
            )
            walletFlow.value = wallet
            return wallet
        }

        override fun observeWallet(): Flow<Wallet?> = walletFlow

        override suspend fun wallet(): Wallet? = walletFlow.value

        override suspend fun commit(transition: TradeTransition): Trade = committedTrade ?: transition.trade

        override suspend fun topUpUsd(amount: Decimal, now: Instant, idempotencyKey: String): Wallet {
            if (mutationDelayMillis > 0) delay(mutationDelayMillis)
            val current = requireNotNull(walletFlow.value)
            val updated = current.copy(usdBalance = current.usdBalance + amount, revision = current.revision + 1, updatedAt = now)
            walletFlow.value = updated
            return updated
        }

        override suspend fun withdrawUsd(amount: Decimal, now: Instant, idempotencyKey: String): Wallet {
            if (mutationDelayMillis > 0) delay(mutationDelayMillis)
            val current = requireNotNull(walletFlow.value)
            require(amount <= current.usdBalance) { "Insufficient USD balance" }
            val updated = current.copy(usdBalance = current.usdBalance - amount, revision = current.revision + 1, updatedAt = now)
            walletFlow.value = updated
            return updated
        }

        override suspend fun ledgerPage(beforeLedgerId: Long?, limit: Int): LedgerPage {
            ledgerPageCalls += beforeLedgerId
            if (pageDelayMillis > 0) delay(pageDelayMillis)
            val rows = trades
                .sortedByDescending { it.ledgerId }
                .filter { beforeLedgerId == null || it.ledgerId < beforeLedgerId }
                .take(limit)
            val nextBeforeLedgerId = if (rows.size == limit) rows.lastOrNull()?.ledgerId else null
            return LedgerPage(rows, nextBeforeLedgerId)
        }

        override fun observeTrades(): Flow<List<Trade>> = MutableStateFlow(trades.sortedBy { it.ledgerId })

        override suspend fun reserveLimitOrder(order: org.trading.project.domain.model.LimitOrder, now: Instant): Wallet =
            requireNotNull(walletFlow.value)

        override suspend fun settleLimitOrderFill(
            order: org.trading.project.domain.model.LimitOrder,
            tick: org.trading.project.domain.model.TradeTick,
            now: Instant,
        ): Trade = committedTrade ?: Trade(
            ledgerId = 1,
            localOrderId = order.localOrderId,
            side = order.side,
            executionPrice = order.limitPrice,
            btcQuantity = order.quantity,
            usdAmount = order.usdValue,
            priceSourceAt = tick.eventAt,
            priceReceivedAt = tick.receivedAt,
            recordedAt = now,
        )

        override suspend fun releaseLimitOrder(order: org.trading.project.domain.model.LimitOrder, now: Instant): Wallet =
            requireNotNull(walletFlow.value)
    }

    private class FakeConnectivityObserver : ConnectivityObserver {
        val connected = MutableStateFlow(true)
        override val isConnected: Flow<Boolean> = connected
        override fun startObserving() = Unit
        override fun stopObserving() = Unit
    }
}
