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
import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquitySeries
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.LimitOrderRequest
import org.trading.project.domain.model.OrderBookState
import org.trading.project.domain.model.OrderRequest
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.model.ValuationQuote
import org.trading.project.domain.model.divide34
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
            is AppIntent.SelectSide -> selectSide(intent.side)
            is AppIntent.SelectOrderType -> selectOrderType(intent.orderType)
            is AppIntent.AmountChanged -> updateAmount(intent.value)
            is AppIntent.PriceChanged -> updatePrice(intent.value)
            is AppIntent.TotalChanged -> updateTotal(intent.value)
            is AppIntent.ApplyPreset -> applyPreset(intent.preset)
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
            AppIntent.SubmitOrder -> submitOrder()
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
            is AppIntent.CancelLimitOrder -> cancelLimitOrder(intent.localOrderId)
            AppIntent.CancelAllLimitOrders -> cancelAllLimitOrders()
            is AppIntent.ModifyLimitOrder -> openModifyOrder(intent.localOrderId)
            is AppIntent.ModifyPriceChanged -> updateModifyPrice(intent.value)
            is AppIntent.ModifyQuantityChanged -> updateModifyQuantity(intent.value)
            is AppIntent.ModifyTotalChanged -> updateModifyTotal(intent.value)
            is AppIntent.ModifyApplyPreset -> applyModifyPreset(intent.preset)
            AppIntent.ConfirmModifyOrder -> confirmModifyOrder()
            AppIntent.DismissModifyOrder -> dismissModifyOrder()
            else -> Unit
        }
    }

    private fun selectSide(side: OrderSide) {
        fillFeedback.cancelDismiss()
        sessionState.update {
            it.copy(
                selectedSide = side,
                lastFill = null,
                amountInput = "",
                inputError = null,
                totalInput = "",
                totalInputError = null,
                insufficientBalance = false,
                message = null,
            )
        }
    }

    private fun selectOrderType(orderType: OrderType) {
        fillFeedback.cancelDismiss()
        sessionState.update {
            it.copy(
                selectedOrderType = orderType,
                amountInput = "",
                inputError = null,
                priceInput = "",
                priceInputError = null,
                totalInput = "",
                totalInputError = null,
                insufficientBalance = false,
                lastFill = null,
                message = null,
            )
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

    private fun updateAmount(value: String) {
        val state = sessionState.current
        if (state.selectedOrderType == OrderType.LIMIT) {
            updateLimitAmount(value)
            return
        }
        val side = state.selectedSide
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsAmountInput(normalized, side)) return
        val parsed = normalized.takeIf { it.isNotEmpty() }?.let { parseInputAmount(it, side) }
        val balance = state.wallet?.let { if (side == OrderSide.BUY) it.usdBalance else it.btcBalance }
        val error = when {
            normalized.isEmpty() -> null
            parsed == null -> inputErrorMessage(side)
            balance != null && parsed > balance -> "Insufficient ${if (side == OrderSide.BUY) "USD" else "BTC"} balance"
            else -> null
        }
        fillFeedback.cancelDismiss()
        sessionState.update { it.copy(amountInput = normalized, inputError = error, lastFill = null, message = null) }
    }

    private fun updateLimitAmount(value: String) {
        val state = sessionState.current
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsBtcAmountInput(normalized)) return
        val quantity = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseBtcAmount(it) }
        val price = TradeMath.parseAmount(state.priceInput)
        val derivedTotal = if (quantity != null && price != null) TradeMath.limitTotal(quantity, price).toPlainString() else ""

        val isBuy = state.selectedSide == OrderSide.BUY
        val btcBalance = state.wallet?.btcBalance
        val usdBalance = state.wallet?.usdBalance
        val insufficientBalance = when {
            isBuy -> quantity != null && price != null && usdBalance != null && quantity * price > usdBalance
            else -> quantity != null && btcBalance != null && quantity > btcBalance
        }
        fillFeedback.cancelDismiss()
        sessionState.update {
            it.copy(
                amountInput = normalized,
                inputError = null,
                totalInput = derivedTotal,
                totalInputError = null,
                insufficientBalance = insufficientBalance,
                lastFill = null,
                message = null,
            )
        }
    }

    private fun updatePrice(value: String) {
        val normalized = normalizeInput(value)
        val parsed = parseOptionalAmount(normalized)
        fillFeedback.cancelDismiss()

        val state = sessionState.current
        val quantity = parseOptionalBtc(state.amountInput)
        val total = parseOptionalAmount(state.totalInput)
        val (newAmount, newTotal) = resolvePriceInputs(state, parsed, quantity, total)
        val insufficientBalance = hasInsufficientBalance(
            side = state.selectedSide,
            quantity = parseOptionalBtc(newAmount),
            price = parsed,
            wallet = state.wallet,
        )
        sessionState.update {
            it.copy(
                priceInput = normalized,
                priceInputError = null,
                amountInput = newAmount,
                totalInput = newTotal,
                insufficientBalance = insufficientBalance,
                lastFill = null,
                message = null,
            )
        }
    }

    private fun normalizeInput(value: String): String =
        if (value.startsWith('.')) "0${value.drop(1)}" else value

    private fun parseOptionalAmount(value: String): Decimal? =
        value.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }

    private fun parseOptionalBtc(value: String): Decimal? =
        value.takeIf { it.isNotEmpty() }?.let { TradeMath.parseBtcAmount(it) }

    private fun resolvePriceInputs(
        state: AppUiState,
        price: Decimal?,
        quantity: Decimal?,
        total: Decimal?,
    ): Pair<String, String> = when {
        quantity != null && price != null -> state.amountInput to TradeMath.limitTotal(quantity, price).toPlainString()
        total != null && price != null -> TradeMath.limitQuantity(total, price).toPlainString() to state.totalInput
        else -> state.amountInput to state.totalInput
    }

    private fun hasInsufficientBalance(
        side: OrderSide,
        quantity: Decimal?,
        price: Decimal?,
        wallet: org.trading.project.domain.model.Wallet?,
    ): Boolean = when (side) {
        OrderSide.BUY -> insufficientBuyBalance(quantity, price, wallet?.usdBalance)
        OrderSide.SELL -> insufficientSellBalance(quantity, wallet?.btcBalance)
    }

    private fun insufficientBuyBalance(quantity: Decimal?, price: Decimal?, usdBalance: Decimal?): Boolean {
        if (quantity == null || price == null || usdBalance == null) return false
        return quantity * price > usdBalance
    }

    private fun insufficientSellBalance(quantity: Decimal?, btcBalance: Decimal?): Boolean {
        if (quantity == null || btcBalance == null) return false
        return quantity > btcBalance
    }

    private fun updateTotal(value: String) {
        val state = sessionState.current
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsUsdAmountInput(normalized)) return
        val total = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val price = TradeMath.parseAmount(state.priceInput)
        val derivedAmount = if (total != null && price != null) TradeMath.limitQuantity(total, price).toPlainString() else ""

        val isBuy = state.selectedSide == OrderSide.BUY
        val usdBalance = state.wallet?.usdBalance
        val btcBalance = state.wallet?.btcBalance
        val insufficientBalance = when {
            isBuy -> total != null && usdBalance != null && total > usdBalance
            else -> total != null && price != null && btcBalance != null &&
                TradeMath.limitQuantity(total, price) > btcBalance
        }
        fillFeedback.cancelDismiss()
        sessionState.update {
            it.copy(
                totalInput = normalized,
                totalInputError = null,
                amountInput = derivedAmount,
                inputError = null,
                insufficientBalance = insufficientBalance,
                lastFill = null,
                message = null,
            )
        }
    }

    private fun parseInputAmount(value: String, side: OrderSide): Decimal? = when (side) {
        OrderSide.BUY -> TradeMath.parseAmount(value)
        OrderSide.SELL -> TradeMath.parseBtcAmount(value)
    }

    private fun inputErrorMessage(side: OrderSide): String = when (side) {
        OrderSide.BUY -> "Enter a positive USD amount with at most 2 decimals"
        OrderSide.SELL -> "Enter a positive BTC amount with at most 8 decimals"
    }

    private fun applyPreset(preset: AmountPreset) {
        val state = sessionState.current
        val wallet = state.wallet ?: return
        if (state.selectedOrderType == OrderType.LIMIT) {
            applyLimitPreset(state, preset, wallet)
            return
        }
        val amount = TradeMath.preset(state.selectedSide, preset, wallet)
        updateAmount(amount.toPlainString())
    }

    private fun applyLimitPreset(state: AppUiState, preset: AmountPreset, wallet: org.trading.project.domain.model.Wallet) {
        val fraction = divide34(Decimal.fromLong(preset.numerator), Decimal.fromLong(preset.denominator))
        when (state.selectedSide) {
            OrderSide.BUY -> updateTotal(TradeMath.floorToCents(wallet.usdBalance * fraction).toPlainString())
            OrderSide.SELL -> updateLimitAmount(TradeMath.floorToSatoshis(wallet.btcBalance * fraction).toPlainString())
        }
    }

    private fun submitOrder() {
        if (sessionState.current.selectedOrderType == OrderType.LIMIT) {
            submitLimitOrder()
        } else {
            submitMarketOrder()
        }
    }

    private fun submitMarketOrder() {
        val state = sessionState.current
        if (state.submitting) return
        val amount = parseInputAmount(state.amountInput, state.selectedSide) ?: return
        val unit = when (state.selectedSide) {
            OrderSide.BUY -> AmountUnit.USD
            OrderSide.SELL -> AmountUnit.BTC
        }
        val request = OrderRequest(orderIdGenerator(), state.selectedSide, amount, unit)
        sessionState.update { it.copy(submitting = true, message = null) }
        scope.launch {
            executor.execute(request)
                .onSuccess { trade ->
                    sessionState.update {
                        it.copy(
                            submitting = false,
                            lastFill = trade,
                            amountInput = "",
                            ledger = listOf(trade) + it.ledger,
                        )
                    }
                    fillFeedback.scheduleDismiss()
                }
                .onFailure { error -> sessionState.update { it.copy(submitting = false, message = userMessage(error)) } }
        }
    }

    private fun submitLimitOrder() {
        val state = sessionState.current
        if (state.submitting) return
        val price = TradeMath.parseAmount(state.priceInput) ?: return
        val quantity = TradeMath.parseBtcAmount(state.amountInput) ?: return
        val request = LimitOrderRequest(orderIdGenerator(), state.selectedSide, price, quantity)
        sessionState.update { it.copy(submitting = true, message = null) }
        scope.launch {
            limitOrderManager.place(request)
                .onSuccess {
                    sessionState.update {
                        it.copy(
                            submitting = false,
                            amountInput = "",
                            priceInput = "",
                            totalInput = "",
                            insufficientBalance = false,
                            message = "",
                        )
                    }
                }
                .onFailure { error -> sessionState.update { it.copy(submitting = false, message = userMessage(error)) } }
        }
    }

    private fun cancelLimitOrder(localOrderId: String) {
        scope.launch {
            limitOrderManager.cancel(localOrderId)
                .onFailure { error -> sessionState.update { it.copy(message = userMessage(error)) } }
        }
    }

    private fun cancelAllLimitOrders() {
        scope.launch {
            limitOrderManager.cancelAll()
                .onFailure { error -> sessionState.update { it.copy(message = userMessage(error)) } }
        }
    }

    private fun openModifyOrder(localOrderId: String) {
        val order = sessionState.current.openOrders.find { it.localOrderId == localOrderId } ?: return
        sessionState.update {
            it.copy(
                modifyOrderId = localOrderId,
                modifyPriceInput = order.limitPrice.toPlainString(),
                modifyQuantityInput = order.quantity.toPlainString(),
                // The USD input filter accepts at most 2 decimals, while usdValue is the
                // unrounded price Ã— quantity. Seeding the raw product would make every
                // edit (including backspace) fail validation and leave the field frozen.
                modifyTotalInput = TradeMath.displayUsd(order.usdValue),
                modifySubmitting = false,
                modifyError = null,
            )
        }
    }

    private fun dismissModifyOrder() {
        sessionState.update {
            it.copy(
                modifyOrderId = null,
                modifyPriceInput = "",
                modifyQuantityInput = "",
                modifyTotalInput = "",
                modifySubmitting = false,
                modifyError = null,
            )
        }
    }

    private fun updateModifyPrice(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        val parsed = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val state = sessionState.current
        val quantity = state.modifyQuantityInput.takeIf { it.isNotEmpty() }?.let { TradeMath.parseBtcAmount(it) }
        val newTotal = if (quantity != null && parsed != null) TradeMath.limitTotal(quantity, parsed).toPlainString() else state.modifyTotalInput
        sessionState.update {
            it.copy(
                modifyPriceInput = normalized,
                modifyTotalInput = newTotal,
                modifyError = null,
            )
        }
    }

    private fun updateModifyQuantity(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsBtcAmountInput(normalized)) return
        val parsed = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseBtcAmount(it) }
        val state = sessionState.current
        val price = state.modifyPriceInput.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val newTotal = if (parsed != null && price != null) TradeMath.limitTotal(parsed, price).toPlainString() else state.modifyTotalInput
        sessionState.update {
            it.copy(
                modifyQuantityInput = normalized,
                modifyTotalInput = newTotal,
                modifyError = null,
            )
        }
    }

    private fun updateModifyTotal(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsUsdAmountInput(normalized)) return
        val parsed = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val state = sessionState.current
        val price = state.modifyPriceInput.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val newQuantity = if (parsed != null && price != null) TradeMath.limitQuantity(parsed, price).toPlainString() else state.modifyQuantityInput
        sessionState.update {
            it.copy(
                modifyTotalInput = normalized,
                modifyQuantityInput = newQuantity,
                modifyError = null,
            )
        }
    }

    private fun applyModifyPreset(preset: AmountPreset) {
        val state = sessionState.current
        val wallet = state.wallet ?: return
        val order = state.openOrders.find { it.localOrderId == state.modifyOrderId } ?: return
        val fraction = divide34(Decimal.fromLong(preset.numerator), Decimal.fromLong(preset.denominator))
        when (order.side) {
            OrderSide.BUY -> {
                val total = TradeMath.floorToCents(wallet.usdBalance * fraction)
                updateModifyTotal(total.toPlainString())
            }
            OrderSide.SELL -> {
                val quantity = TradeMath.floorToSatoshis(wallet.btcBalance * fraction)
                updateModifyQuantity(quantity.toPlainString())
            }
        }
    }

    private fun confirmModifyOrder() {
        val state = sessionState.current
        if (state.modifySubmitting) return
        val orderId = state.modifyOrderId ?: return
        val order = state.openOrders.find { it.localOrderId == orderId } ?: return
        val price = TradeMath.parseAmount(state.modifyPriceInput) ?: return
        val quantity = TradeMath.parseBtcAmount(state.modifyQuantityInput) ?: return
        sessionState.update { it.copy(modifySubmitting = true, modifyError = null) }
        scope.launch {
            limitOrderManager.cancel(orderId)
                .onSuccess {
                    val request = LimitOrderRequest(orderIdGenerator(), order.side, price, quantity)
                    limitOrderManager.place(request)
                        .onSuccess {
                            sessionState.update {
                                it.copy(
                                    modifyOrderId = null,
                                    modifyPriceInput = "",
                                    modifyQuantityInput = "",
                                    modifyTotalInput = "",
                                    modifySubmitting = false,
                                    modifyError = null,
                                )
                            }
                        }
                        .onFailure { error ->
                            sessionState.update { it.copy(modifySubmitting = false, modifyError = userMessage(error)) }
                        }
                }
                .onFailure { error ->
                    sessionState.update { it.copy(modifySubmitting = false, modifyError = userMessage(error)) }
                }
        }
    }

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
