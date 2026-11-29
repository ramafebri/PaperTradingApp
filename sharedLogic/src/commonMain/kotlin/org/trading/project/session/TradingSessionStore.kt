package org.trading.project.session

import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import org.trading.project.data.market.PriceUpdate
import org.trading.project.data.market.TradeUpdate
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.math.TradeStatistics
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.EquitySeries
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderBookState
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.model.ValuationQuote
import org.trading.project.domain.model.yearToDateStart
import org.trading.project.domain.port.ConnectivityObserver
import org.trading.project.domain.port.EquitySeriesStore
import org.trading.project.domain.port.OrderBookSource
import org.trading.project.domain.port.OrderBookUpdate
import org.trading.project.domain.port.TickerRemoteSource
import org.trading.project.domain.port.WalletStore

private val EQUITY_SERIES_CHECK_INTERVAL = 60.seconds
private const val UTC_DAY_MILLIS = 86_400_000L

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

    private val mutableLimitOrderFills = MutableSharedFlow<Trade>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Committed limit-order fills, emitted after the ledger transaction succeeds. */
    val limitOrderFills: SharedFlow<Trade> = mutableLimitOrderFills.asSharedFlow()

    private var chartJob: Job? = null
    private var tickerJob: Job? = null
    private var freshnessJob: Job? = null
    private var liveJob: Job? = null
    private var tradeJob: Job? = null
    private var equitySeriesJob: Job? = null
    private var equityBootstrapJob: Job? = null
    private var orderBookJob: Job? = null
    private val equitySeriesMutex = Mutex()
    private var lastSeriesDay: Long? = null
    private var seriesStartRecorded = false
    private var lastLiveCandle: Candle? = null
    private var lastKlineSnapshot: PriceSnapshot? = null
    private var connectedSession: Long? = null
    private var started = false

    /** Monotonic receive time of the newest accepted book frame; null while no book is streaming. */
    private val lastOrderBookMark = MutableStateFlow<TimeMark?>(null)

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
            launch { refreshEquitySeries(refreshCandles = true) }
            walletStore.observeWallet().collect { wallet ->
                sessionState.update { it.copy(wallet = wallet) }
            }
        }
        scope.launch { loadLedger() }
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
                connectedSession = null
                lastKlineSnapshot = null
                lastOrderBookMark.value = null
                sessionState.update {
                    it.copy(
                        foreground = active,
                        livePrice = null,
                        connected = false,
                        orderBookState = OrderBookState.Loading,
                    )
                }
                liveJob?.cancel()
                tickerJob?.cancel()
                freshnessJob?.cancel()
                equitySeriesJob?.cancel()
                equityBootstrapJob?.cancel()
                orderBookJob?.cancel()
                if (active) {
                    startLivePrices()
                    startTicker()
                    startFreshnessTimer()
                    startEquitySeries()
                    startOrderBook()
                    selectInterval(sessionState.current.selectedInterval)
                    scope.launch { refreshEquitySeries(refreshCandles = true) }
                }
            }
        }
        startTradeStream()
        selectInterval(Interval.ONE_DAY)
    }

    private fun refreshAllData() {
        liveJob?.cancel()
        tickerJob?.cancel()
        chartJob?.cancel()
        startLivePrices()
        startTicker()
        selectInterval(sessionState.current.selectedInterval)
        scope.launch {
            loadLedger()
            refreshEquitySeries(refreshCandles = true)
        }
    }

    fun dispatch(intent: AppIntent) {
        when (intent) {
            is AppIntent.SelectInterval -> selectInterval(intent.interval)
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
            AppIntent.RetryChart -> selectInterval(sessionState.current.selectedInterval)
            AppIntent.LoadMoreLedger -> loadMoreLedger()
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
            is AppIntent.TopUpAmountChanged -> updateTopUpAmount(intent.value)
            AppIntent.ConfirmTopUp -> confirmTopUp()
            AppIntent.DismissTopUp -> sessionState.update { it.copy(topUpAmountInput = "") }
            is AppIntent.WithdrawAmountChanged -> updateWithdrawAmount(intent.value)
            AppIntent.ConfirmWithdraw -> confirmWithdraw()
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

    private fun loadMoreLedger() {
        scope.launch {
            val current = sessionState.current
            val cursor = current.ledgerNextBeforeId ?: return@launch
            if (!current.ledgerLoading) loadLedger(cursor)
        }
    }

    private fun selectInterval(interval: Interval) {
        chartJob?.cancel()
        // Clear the old candles in the same update that selects the interval: the chart must never
        // be built from one interval's candles under another interval's axis rules.
        sessionState.update {
            it.copy(
                selectedInterval = interval,
                candles = emptyList(),
                chartCached = false,
                chartLoading = true,
                chartError = null,
            )
        }
        chartJob = scope.launch {
            val cached = marketRepository.cached(interval)
            if (sessionState.current.selectedInterval != interval) return@launch
            sessionState.update { it.copy(candles = cached?.candles.orEmpty(), chartCached = cached != null) }
            val result = marketRepository.refresh(interval)
            if (sessionState.current.selectedInterval != interval) return@launch
            result.onSuccess { refreshed ->
                sessionState.update { it.copy(candles = refreshed?.candles.orEmpty(), chartLoading = false, chartCached = false) }
            }.onFailure { error ->
                sessionState.update { it.copy(chartLoading = false, chartError = userMessage(error)) }
            }
        }
    }

    private fun startLivePrices() {
        liveJob = scope.launch {
            livePrices.collect { update ->
                when (update) {
                    is PriceUpdate.Connected -> {
                        connectedSession = update.sessionId
                        lastLiveCandle = null
                        lastKlineSnapshot = null
                        sessionState.update { it.copy(connected = true, livePrice = null) }
                    }
                    PriceUpdate.Disconnected -> {
                        connectedSession = null
                        lastKlineSnapshot = null
                        sessionState.update { it.copy(connected = false, livePrice = null) }
                    }
                    is PriceUpdate.Tick -> {
                        lastKlineSnapshot = update.snapshot
                        acceptTick(update.snapshot)
                        persistCompletedLiveCandle(update.snapshot.candle)
                        if (!seriesStartRecorded && equityBootstrapJob?.isActive != true) {
                            equityBootstrapJob = scope.launch { refreshEquitySeries(refreshCandles = false) }
                        }
                    }
                }
            }
        }
    }

    private fun acceptTick(snapshot: PriceSnapshot) {
        val fresh = snapshot.freshnessMark.elapsedNow() <= ExecutionEligibility.FRESHNESS_THRESHOLD
        sessionState.update {
            it.copy(
                livePrice = snapshot.takeIf { fresh },
                displayQuote = ValuationQuote(snapshot.price, snapshot.receivedAt),
                connected = true,
                candles = if (it.selectedInterval == Interval.ONE_MINUTE) mergeCandle(it.candles, snapshot) else it.candles,
            )
        }
    }

    private fun startTradeStream() {
        tradeJob = scope.launch {
            tradePrices.collect { update ->
                when (update) {
                    is TradeUpdate.Connected -> sessionState.updateRaw { it.copy(tradesConnected = true) }
                    TradeUpdate.Disconnected -> sessionState.updateRaw {
                        it.copy(tradesConnected = false, recentTrades = emptyList())
                    }
                    is TradeUpdate.Tick -> acceptTradeTick(update.tick)
                }
            }
        }
    }

    private fun acceptTradeTick(tick: TradeTick) {
        val refined = lastKlineSnapshot?.copy(
            price = tick.price,
            receivedAt = tick.receivedAt,
            freshnessMark = tick.freshnessMark,
        )
        sessionState.update { state ->
            val withPrint = state.copy(
                recentTrades = listOf(tick) + state.recentTrades.take(AppUiState.TRADE_TAPE_LIMIT - 1),
            )
            if (refined == null) {
                withPrint
            } else {
                val fresh = refined.freshnessMark.elapsedNow() <= ExecutionEligibility.FRESHNESS_THRESHOLD
                withPrint.copy(
                    livePrice = refined.takeIf { fresh },
                    displayQuote = ValuationQuote(refined.price, refined.receivedAt),
                )
            }
        }
        // Matching does not need a kline snapshot: a fresh live trade tick alone may
        // settle a resting limit order, including while the app is backgrounded.
        scope.launch { matchLimitOrders(tick) }
    }

    private suspend fun matchLimitOrders(tick: TradeTick) {
        val fills = limitOrderManager.onTradeTick(tick)
        if (fills.isEmpty()) return
        val last = fills.last()
        sessionState.update { it.copy(lastFill = last, ledger = fills.reversed() + it.ledger) }
        fills.forEach { mutableLimitOrderFills.emit(it) }
        fillFeedback.scheduleDismiss()
    }

    private suspend fun persistCompletedLiveCandle(candle: Candle) {
        val completed = lastLiveCandle
        if (completed != null && completed.openTime != candle.openTime) {
            recoverOperation { marketRepository.cacheLiveCandle(completed) }
        }
        lastLiveCandle = candle
    }

    private fun startFreshnessTimer() {
        freshnessJob = scope.launch {
            while (true) {
                delay(ExecutionEligibility.REEVALUATION_INTERVAL)
                val bookIdle = lastOrderBookMark.value?.elapsedNow()
                sessionState.update { state ->
                    val expired = state.livePrice?.freshnessMark?.elapsedNow()
                        ?.let { it > ExecutionEligibility.FRESHNESS_THRESHOLD } == true
                    val priced = if (expired) state.copy(livePrice = null) else state
                    if (bookIdle == null) {
                        priced
                    } else {
                        priced.copy(
                            orderBookState = bookStateAfterSilence(bookIdle, priced.orderBookState),
                        )
                    }
                }
            }
        }
    }

    private fun startTicker() {
        tickerJob = scope.launch {
            while (true) {
                recoverOperation { tickerSource.statistics() }
                    .onSuccess { ticker -> sessionState.update { it.copy(ticker = ticker, tickerStale = false) } }
                    .onFailure { sessionState.update { it.copy(tickerStale = true) } }
                delay(60.seconds)
            }
        }
    }

    private fun startEquitySeries() {
        equitySeriesJob = scope.launch {
            while (true) {
                delay(EQUITY_SERIES_CHECK_INTERVAL)
                val day = utcDay(clock.now())
                if (day != lastSeriesDay || !seriesStartRecorded) {
                    refreshEquitySeries(refreshCandles = day != lastSeriesDay)
                }
            }
        }
    }

    private fun startOrderBook() {
        orderBookJob = scope.launch {
            orderBookSource.orderBook().collect { update ->
                when (update) {
                    is OrderBookUpdate.Snapshot -> {
                        lastOrderBookMark.value = TimeSource.Monotonic.markNow()
                        sessionState.update { it.copy(orderBookState = OrderBookState.Ready(update.orderBook)) }
                    }
                    OrderBookUpdate.Disconnected -> {
                        lastOrderBookMark.value = null
                        sessionState.update { it.copy(orderBookState = OrderBookState.Loading) }
                    }
                }
            }
        }
    }

    private suspend fun refreshEquitySeries(refreshCandles: Boolean) {
        equitySeriesMutex.withLock {
            if (refreshCandles) recoverOperation { marketRepository.refresh(Interval.ONE_DAY) }
            val now = clock.now()
            val currentPrice = sessionState.current.livePrice?.price
            val started = recoverOperation { equitySeriesStore.rebuild(now, currentPrice) }.getOrDefault(false)
            val points = recoverOperation { equitySeriesStore.series(yearToDateStart(now, TimeZone.UTC)) }
                .getOrDefault(emptyList())
            seriesStartRecorded = seriesStartRecorded || started
            lastSeriesDay = utcDay(now)
            sessionState.update { it.copy(equitySeries = EquitySeries(points)) }
        }
    }

    private fun utcDay(instant: Instant): Long = instant.toEpochMilliseconds() / UTC_DAY_MILLIS


    private fun updateTopUpAmount(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsUsdAmountInput(normalized)) return
        sessionState.update { it.copy(topUpAmountInput = normalized) }
    }

    private fun confirmTopUp() {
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

    private fun updateWithdrawAmount(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsUsdAmountInput(normalized)) return
        sessionState.update { it.copy(withdrawAmountInput = normalized, message = null) }
    }

    private fun confirmWithdraw() {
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

    private suspend fun loadLedger(before: Long? = null) {
        sessionState.update { it.copy(ledgerLoading = true, ledgerError = null) }
        recoverOperation { walletStore.ledgerPage(before) }
            .onSuccess { page -> sessionState.update { it.copy(ledger = if (before == null) page.trades else it.ledger + page.trades, ledgerNextBeforeId = page.nextBeforeLedgerId, ledgerLoading = false) } }
            .onFailure { error -> sessionState.update { it.copy(ledgerLoading = false, ledgerError = userMessage(error)) } }
    }

    private fun mergeCandle(candles: List<Candle>, snapshot: PriceSnapshot) =
        (candles.filterNot { it.openTime == snapshot.candle.openTime } + snapshot.candle).sortedBy { it.openTime }.takeLast(500)
}
