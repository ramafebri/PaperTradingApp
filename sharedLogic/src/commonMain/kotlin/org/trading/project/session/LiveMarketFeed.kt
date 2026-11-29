package org.trading.project.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import org.trading.project.data.market.PriceUpdate
import org.trading.project.data.market.TradeUpdate
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.model.ValuationQuote

/** The live price and trade WebSocket streams, limit-order matching, and live-candle persistence. */
internal class LiveMarketFeed(
    private val scope: CoroutineScope,
    private val sessionState: SessionState,
    private val livePrices: Flow<PriceUpdate>,
    private val tradePrices: Flow<TradeUpdate>,
    private val marketRepository: MarketDataRepository,
    private val limitOrderManager: LimitOrderManager,
    private val fillFeedback: FillFeedback,
    private val chartController: ChartController,
    private val signals: SessionSignals,
    private val limitOrderFills: MutableSharedFlow<Trade>,
) {
    private var liveJob: Job? = null
    private var tradeJob: Job? = null
    private var lastLiveCandle: Candle? = null
    private var lastKlineSnapshot: PriceSnapshot? = null
    private var connectedSession: Long? = null

    fun startPrices() {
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
                        signals.onLiveTick()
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
                candles = if (it.selectedInterval == Interval.ONE_MINUTE) chartController.mergeCandle(it.candles, snapshot) else it.candles,
            )
        }
    }

    fun startTradeStream() {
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
        fills.forEach { limitOrderFills.emit(it) }
        fillFeedback.scheduleDismiss()
    }

    private suspend fun persistCompletedLiveCandle(candle: Candle) {
        val completed = lastLiveCandle
        if (completed != null && completed.openTime != candle.openTime) {
            recoverOperation { marketRepository.cacheLiveCandle(completed) }
        }
        lastLiveCandle = candle
    }

    fun clearSession() {
        connectedSession = null
        lastKlineSnapshot = null
    }

    fun cancel() {
        liveJob?.cancel()
    }
}
