package org.trading.project.session

import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.model.EquitySeries
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderBookState
import org.trading.project.domain.model.yearToDateStart
import org.trading.project.domain.port.EquitySeriesStore
import org.trading.project.domain.port.OrderBookSource
import org.trading.project.domain.port.OrderBookUpdate
import org.trading.project.domain.port.TickerRemoteSource
import org.trading.project.domain.port.WallClock

private val EQUITY_SERIES_CHECK_INTERVAL = 60.seconds
private const val UTC_DAY_MILLIS = 86_400_000L

/** The periodic session signals: freshness, ticker, equity series, and the order book stream. */
internal class SessionSignals(
    private val scope: CoroutineScope,
    private val sessionState: SessionState,
    private val marketRepository: MarketDataRepository,
    private val clock: WallClock,
    private val tickerSource: TickerRemoteSource,
    private val orderBookSource: OrderBookSource,
    private val equitySeriesStore: EquitySeriesStore,
) {
    private var tickerJob: Job? = null
    private var freshnessJob: Job? = null
    private var equitySeriesJob: Job? = null
    private var equityBootstrapJob: Job? = null
    private var orderBookJob: Job? = null
    private val equitySeriesMutex = Mutex()
    private var lastSeriesDay: Long? = null
    private var seriesStartRecorded = false

    /** Monotonic receive time of the newest accepted book frame; null while no book is streaming. */
    private val lastOrderBookMark = MutableStateFlow<TimeMark?>(null)

    fun startFreshnessTimer() {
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

    fun startTicker() {
        tickerJob = scope.launch {
            while (true) {
                recoverOperation { tickerSource.statistics() }
                    .onSuccess { ticker -> sessionState.update { it.copy(ticker = ticker, tickerStale = false) } }
                    .onFailure { sessionState.update { it.copy(tickerStale = true) } }
                delay(60.seconds)
            }
        }
    }

    fun startEquitySeries() {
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

    fun startOrderBook() {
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

    /** Records the day's first live tick once; later ticks leave the bootstrap to the daily timer. */
    fun onLiveTick() {
        if (!seriesStartRecorded && equityBootstrapJob?.isActive != true) {
            equityBootstrapJob = scope.launch { refreshEquitySeries(refreshCandles = false) }
        }
    }

    fun clearOrderBookMark() {
        lastOrderBookMark.value = null
    }

    fun cancelTicker() {
        tickerJob?.cancel()
    }

    fun cancel() {
        tickerJob?.cancel()
        freshnessJob?.cancel()
        equitySeriesJob?.cancel()
        equityBootstrapJob?.cancel()
        orderBookJob?.cancel()
    }

    suspend fun refreshEquitySeries(refreshCandles: Boolean) {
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
}
