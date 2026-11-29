package org.trading.project.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.trading.project.data.market.PriceUpdate
import org.trading.project.data.market.TradeUpdate
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.math.TradeStatistics
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderBookState
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.yearToDateStart
import org.trading.project.domain.port.ConnectivityObserver
import org.trading.project.domain.port.EquitySeriesStore
import org.trading.project.domain.port.OrderBookSource
import org.trading.project.domain.port.TickerRemoteSource
import org.trading.project.domain.port.WalletStore

class TradingSessionStore(
    private val scope: CoroutineScope,
    private val foreground: Flow<Boolean>,
    private val walletStore: WalletStore,
    private val marketRepository: MarketDataRepository,
    private val livePrices: Flow<PriceUpdate>,
    private val tradePrices: Flow<TradeUpdate>,
    private val tickerSource: TickerRemoteSource,
    private val executor: OrderExecutor,
    private val clock: org.trading.project.domain.port.WallClock,
    private val orderIdGenerator: () -> String,
    private val equitySeriesStore: EquitySeriesStore,
    private val connectivityObserver: ConnectivityObserver,
    private val orderBookSource: OrderBookSource,
    private val limitOrderManager: LimitOrderManager,
) {
    private val sessionState = SessionState()
    val state: StateFlow<AppUiState> = sessionState.state

    private val fillFeedback = FillFeedback(scope, sessionState)

    private val ticketController = TradeTicketController(sessionState, fillFeedback)

    private val orderController = OrderController(
        scope,
        sessionState,
        fillFeedback,
        executor,
        limitOrderManager,
        orderIdGenerator,
    )

    private val walletController = WalletController(
        scope,
        sessionState,
        walletStore,
        clock,
        orderIdGenerator,
    )

    private val chartController = ChartController(scope, sessionState, marketRepository)

    private val mutableLimitOrderFills = MutableSharedFlow<Trade>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Committed limit-order fills, emitted after the ledger transaction succeeds. */
    val limitOrderFills: SharedFlow<Trade> = mutableLimitOrderFills.asSharedFlow()

    private val signals = SessionSignals(
        scope,
        sessionState,
        marketRepository,
        clock,
        tickerSource,
        orderBookSource,
        equitySeriesStore,
    )

    private val liveMarketFeed = LiveMarketFeed(
        scope,
        sessionState,
        livePrices,
        tradePrices,
        marketRepository,
        limitOrderManager,
        fillFeedback,
        chartController,
        signals,
        mutableLimitOrderFills,
    )

    private var started = false

    fun start() {
        if (started) return
        started = true
        connectivityObserver.startObserving()
        scope.launch {
            var wasConnected = true
            connectivityObserver.isConnected
                .distinctUntilChanged()
                .collect { isConnected ->
                    sessionState.update { it.copy(hasInternetConnection = isConnected) }
                    if (!wasConnected && isConnected && sessionState.current.foreground) {
                        refreshAllData()
                    }
                    wasConnected = isConnected
                }
        }
        scope.launch {
            walletStore.initialize(clock.now())
            launch { signals.refreshEquitySeries(refreshCandles = true) }
            walletStore.observeWallet().collect { wallet ->
                sessionState.update { it.copy(wallet = wallet) }
            }
        }
        scope.launch { walletController.loadLedger() }
        scope.launch {
            walletStore.observeTrades().collect { trades ->
                val yearStart = yearToDateStart(clock.now(), TimeZone.currentSystemDefault())
                sessionState.update { it.copy(ytdStats = TradeStatistics.yearToDate(trades, yearStart)) }
            }
        }
        scope.launch {
            limitOrderManager.openOrders.collect { orders ->
                sessionState.update { it.copy(openOrders = orders) }
            }
        }
        scope.launch {
            foreground.collect { active ->
                liveMarketFeed.clearSession()
                signals.clearOrderBookMark()
                sessionState.update {
                    it.copy(
                        foreground = active,
                        livePrice = null,
                        connected = false,
                        orderBookState = OrderBookState.Loading,
                    )
                }
                liveMarketFeed.cancel()
                signals.cancel()
                if (active) {
                    liveMarketFeed.startPrices()
                    signals.startTicker()
                    signals.startFreshnessTimer()
                    signals.startEquitySeries()
                    signals.startOrderBook()
                    chartController.selectInterval(sessionState.current.selectedInterval)
                    scope.launch { signals.refreshEquitySeries(refreshCandles = true) }
                }
            }
        }
        liveMarketFeed.startTradeStream()
        chartController.selectInterval(Interval.ONE_DAY)
    }

    private fun refreshAllData() {
        liveMarketFeed.cancel()
        signals.cancelTicker()
        chartController.cancel()
        liveMarketFeed.startPrices()
        signals.startTicker()
        chartController.selectInterval(sessionState.current.selectedInterval)
        scope.launch {
            walletController.loadLedger()
            signals.refreshEquitySeries(refreshCandles = true)
        }
    }

    fun dispatch(intent: AppIntent) {
        when (intent) {
            is AppIntent.SelectInterval -> chartController.selectInterval(intent.interval)
            is AppIntent.SelectSide -> ticketController.selectSide(intent.side)
            is AppIntent.SelectOrderType -> ticketController.selectOrderType(intent.orderType)
            is AppIntent.AmountChanged -> ticketController.updateAmount(intent.value)
            is AppIntent.PriceChanged -> ticketController.updatePrice(intent.value)
            is AppIntent.TotalChanged -> ticketController.updateTotal(intent.value)
            is AppIntent.ApplyPreset -> ticketController.applyPreset(intent.preset)
            else -> dispatchNonTradeIntent(intent)
        }
    }

    private fun dispatchNonTradeIntent(intent: AppIntent) {
        when (intent) {
            AppIntent.SubmitOrder,
            AppIntent.RetryChart,
            AppIntent.LoadMoreLedger,
            AppIntent.DismissMessage,
            AppIntent.DismissTradeFeedback -> dispatchOrderIntent(intent)

            is AppIntent.TopUpAmountChanged,
            AppIntent.ConfirmTopUp,
            AppIntent.DismissTopUp,
            is AppIntent.WithdrawAmountChanged,
            AppIntent.ConfirmWithdraw,
            AppIntent.DismissWithdraw -> dispatchWalletIntent(intent)

            is AppIntent.CancelLimitOrder,
            AppIntent.CancelAllLimitOrders,
            is AppIntent.ModifyLimitOrder,
            is AppIntent.ModifyPriceChanged,
            is AppIntent.ModifyQuantityChanged,
            is AppIntent.ModifyTotalChanged,
            is AppIntent.ModifyApplyPreset,
            AppIntent.ConfirmModifyOrder,
            AppIntent.DismissModifyOrder -> dispatchLimitOrderIntent(intent)

            else -> Unit
        }
    }

    private fun dispatchOrderIntent(intent: AppIntent) {
        when (intent) {
            AppIntent.SubmitOrder -> orderController.submitOrder()
            AppIntent.RetryChart -> chartController.selectInterval(sessionState.current.selectedInterval)
            AppIntent.LoadMoreLedger -> walletController.loadMoreLedger()
            AppIntent.DismissMessage -> sessionState.update { it.copy(message = null, lastFill = null) }
            AppIntent.DismissTradeFeedback -> {
                fillFeedback.cancelDismiss()
                sessionState.update { it.copy(inputError = null, message = null, lastFill = null) }
            }
            else -> Unit
        }
    }

    private fun dispatchWalletIntent(intent: AppIntent) {
        when (intent) {
            is AppIntent.TopUpAmountChanged -> walletController.updateTopUpAmount(intent.value)
            AppIntent.ConfirmTopUp -> walletController.confirmTopUp()
            AppIntent.DismissTopUp -> sessionState.update { it.copy(topUpAmountInput = "") }
            is AppIntent.WithdrawAmountChanged -> walletController.updateWithdrawAmount(intent.value)
            AppIntent.ConfirmWithdraw -> walletController.confirmWithdraw()
            AppIntent.DismissWithdraw -> sessionState.update { it.copy(withdrawAmountInput = "") }
            else -> Unit
        }
    }

    private fun dispatchLimitOrderIntent(intent: AppIntent) {
        when (intent) {
            is AppIntent.CancelLimitOrder -> orderController.cancelLimitOrder(intent.localOrderId)
            AppIntent.CancelAllLimitOrders -> orderController.cancelAllLimitOrders()
            is AppIntent.ModifyLimitOrder -> orderController.openModifyOrder(intent.localOrderId)
            is AppIntent.ModifyPriceChanged -> orderController.updateModifyPrice(intent.value)
            is AppIntent.ModifyQuantityChanged -> orderController.updateModifyQuantity(intent.value)
            is AppIntent.ModifyTotalChanged -> orderController.updateModifyTotal(intent.value)
            is AppIntent.ModifyApplyPreset -> orderController.applyModifyPreset(intent.preset)
            AppIntent.ConfirmModifyOrder -> orderController.confirmModifyOrder()
            AppIntent.DismissModifyOrder -> orderController.dismissModifyOrder()
            else -> Unit
        }
    }
}
