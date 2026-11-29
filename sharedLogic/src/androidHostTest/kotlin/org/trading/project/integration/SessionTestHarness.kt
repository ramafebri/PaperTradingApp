@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package org.trading.project.integration

import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.trading.project.data.market.PriceUpdate
import org.trading.project.data.market.TradeUpdate
import org.trading.project.data.persistence.SqlDelightEquitySeriesStore
import org.trading.project.data.persistence.SqlDelightLimitOrderStore
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.port.CandleCacheStore
import org.trading.project.domain.port.CandleRemoteSource
import org.trading.project.domain.port.EquitySeriesStore
import org.trading.project.domain.port.LimitOrderStore
import org.trading.project.domain.port.TickerRemoteSource
import org.trading.project.domain.port.WalletStore
import org.trading.project.session.AppIntent
import org.trading.project.session.AppUiState
import org.trading.project.session.ExecutionEligibility
import org.trading.project.session.LimitOrderManager
import org.trading.project.session.OrderExecutor
import org.trading.project.session.TradingSessionStore

/**
 * End-to-end session wiring with the real database, stores, repository,
 * executor and limit-order manager. Only network feeds, clock and lifecycle
 * signals are test doubles.
 */
internal class SessionTestHarness(
    val database: TestDatabase,
    scope: CoroutineScope,
    private val initialForeground: Boolean = true,
    val clock: MutableClock = MutableClock(),
    val connectivity: TestConnectivityObserver = TestConnectivityObserver(),
    val candleRemote: CandleRemoteSource = TestCandleRemoteSource(),
    val tickerSource: TickerRemoteSource = TestTickerSource(),
    val orderBookSource: TestOrderBookSource = TestOrderBookSource(),
    walletStoreOverride: WalletStore? = null,
    equitySeriesStoreOverride: EquitySeriesStore? = null,
    cacheStoreOverride: CandleCacheStore? = null,
    limitOrderStoreOverride: LimitOrderStore? = null,
) {
    val foreground = MutableStateFlow(initialForeground)
    val priceFeed = CountingFeed<PriceUpdate>()
    val tradeFeed = CountingFeed<TradeUpdate>()

    val walletStore: WalletStore = walletStoreOverride ?: database.walletStore
    private val equitySeriesStore = equitySeriesStoreOverride ?: SqlDelightEquitySeriesStore(database.db)
    private val cacheStore = cacheStoreOverride ?: database.candleStore
    private val limitOrderStore = limitOrderStoreOverride ?: SqlDelightLimitOrderStore(database.db)

    private val orderIds = AtomicInteger(0)
    private var tradeIds = 0L

    val marketRepository = MarketDataRepository(candleRemote, cacheStore, clock)
    private lateinit var session: TradingSessionStore

    private val eligibility = ExecutionEligibility(
        foreground = { session.state.value.foreground },
        connectedSession = { session.state.value.livePrice?.sessionId },
        latestSnapshot = { session.state.value.livePrice },
    )

    val limitOrderManager = LimitOrderManager(limitOrderStore, walletStore, eligibility, clock)
    val executor = OrderExecutor(walletStore, eligibility, clock)

    val sessionStore: TradingSessionStore

    init {
        session = TradingSessionStore(
            scope = scope,
            foreground = foreground,
            walletStore = walletStore,
            marketRepository = marketRepository,
            livePrices = priceFeed.flow,
            tradePrices = tradeFeed.flow,
            tickerSource = tickerSource,
            executor = executor,
            clock = clock,
            orderIdGenerator = { "order-${orderIds.incrementAndGet()}" },
            equitySeriesStore = equitySeriesStore,
            connectivityObserver = connectivity,
            orderBookSource = orderBookSource,
            limitOrderManager = limitOrderManager,
        )
        sessionStore = session
    }

    val state: StateFlow<AppUiState> get() = session.state

    suspend fun start() {
        session.start()
        awaitUntil("wallet initialized") { state.value.wallet != null }
    }

    fun dispatch(intent: AppIntent) = session.dispatch(intent)

    fun setForeground(value: Boolean) {
        foreground.value = value
    }

    suspend fun emitConnected(sessionId: Long = 1L) {
        priceFeed.emit(PriceUpdate.Connected(sessionId))
    }

    suspend fun emitDisconnected() {
        priceFeed.emit(PriceUpdate.Disconnected)
    }

    suspend fun emitTick(
        price: String,
        sessionId: Long = 1L,
        tickId: Long = 1L,
        mark: TimeMark = TimeSource.Monotonic.markNow(),
    ) {
        priceFeed.emit(PriceUpdate.Tick(snapshot(price, sessionId, tickId, mark)))
    }

    suspend fun emitTradeTick(
        price: String,
        sessionId: Long = 1L,
        tradeId: Long = ++tradeIds,
        mark: TimeMark = TimeSource.Monotonic.markNow(),
    ) {
        tradeFeed.emit(TradeUpdate.Tick(tradeTick(price, sessionId, tradeId, mark)))
    }

    suspend fun emitTradeConnected(sessionId: Long = 1L) {
        tradeFeed.emit(TradeUpdate.Connected(sessionId))
    }

    suspend fun emitTradeDisconnected() {
        tradeFeed.emit(TradeUpdate.Disconnected)
    }

    suspend fun emitOrderBook(update: org.trading.project.domain.port.OrderBookUpdate) {
        orderBookSource.emit(update)
    }

    suspend fun submitMarketBuy(amount: String, price: String = "50000") {
        emitConnected(1)
        emitTick(price)
        awaitUntil("live price") { state.value.priceAvailability == org.trading.project.domain.model.PriceAvailability.LIVE }
        dispatch(AppIntent.AmountChanged(amount))
        dispatch(AppIntent.SubmitOrder)
    }
}

internal fun sessionTest(
    candleRemote: CandleRemoteSource = TestCandleRemoteSource(),
    tickerSource: TickerRemoteSource = TestTickerSource(),
    orderBookSource: TestOrderBookSource = TestOrderBookSource(),
    foreground: Boolean = true,
    connectivity: TestConnectivityObserver = TestConnectivityObserver(),
    walletStore: WalletStore? = null,
    equitySeriesStore: EquitySeriesStore? = null,
    cacheStore: CandleCacheStore? = null,
    limitOrderStore: LimitOrderStore? = null,
    block: suspend (SessionTestHarness, TestDatabase) -> Unit,
) = sessionTestOn(
    database = TestDatabase.memory(),
    candleRemote = candleRemote,
    tickerSource = tickerSource,
    orderBookSource = orderBookSource,
    foreground = foreground,
    connectivity = connectivity,
    walletStore = walletStore,
    equitySeriesStore = equitySeriesStore,
    cacheStore = cacheStore,
    limitOrderStore = limitOrderStore,
    block = block,
)

internal fun sessionTestOn(
    database: TestDatabase,
    candleRemote: CandleRemoteSource = TestCandleRemoteSource(),
    tickerSource: TickerRemoteSource = TestTickerSource(),
    orderBookSource: TestOrderBookSource = TestOrderBookSource(),
    foreground: Boolean = true,
    connectivity: TestConnectivityObserver = TestConnectivityObserver(),
    walletStore: WalletStore? = null,
    equitySeriesStore: EquitySeriesStore? = null,
    cacheStore: CandleCacheStore? = null,
    limitOrderStore: LimitOrderStore? = null,
    block: suspend (SessionTestHarness, TestDatabase) -> Unit,
) = runTest {
    val sessionJob = Job()
    val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + sessionJob)
    val harness = SessionTestHarness(
        database = database,
        scope = scope,
        initialForeground = foreground,
        connectivity = connectivity,
        candleRemote = candleRemote,
        tickerSource = tickerSource,
        orderBookSource = orderBookSource,
        walletStoreOverride = walletStore,
        equitySeriesStoreOverride = equitySeriesStore,
        cacheStoreOverride = cacheStore,
        limitOrderStoreOverride = limitOrderStore,
    )
    try {
        harness.start()
        runCurrent()
        block(harness, database)
    } finally {
        sessionJob.cancel()
        runCurrent()
        database.close()
    }
}

/**
 * Waits on the real clock while letting the test dispatcher run session coroutines.
 *
 * Polling with [yield] is not safe here: whenever the test coroutine suspends,
 * `runTest`'s work runner advances the scheduler's virtual clock to the next timer
 * event. The session's 1s freshness and 60s ticker/equity timers then fire in a
 * burst, so a poll can burn through simulated hours and queue unbounded SQLite work
 * behind the test JVM's single database worker. Instead, drain only the tasks that
 * are due at the current virtual time and block the test thread for the poll
 * interval: the work runner cannot run while we block, so virtual time stays put
 * while real SQLite work completes.
 */
internal suspend fun awaitUntil(
    description: String,
    detail: (() -> String)? = null,
    condition: () -> Boolean,
) {
    val scheduler = coroutineContext[TestCoroutineScheduler]
    val startedAt = System.nanoTime()
    val startedVirtual = scheduler?.currentTime
    var polls = 0
    while (!condition()) {
        val elapsedNanos = System.nanoTime() - startedAt
        if (elapsedNanos >= AWAIT_TIMEOUT_NANOS) {
            throw AssertionError(
                timeoutMessage(description, elapsedNanos, polls, startedVirtual, scheduler, detail),
            )
        }
        if (scheduler != null) {
            scheduler.runCurrent()
            if (condition()) return
            Thread.sleep(POLL_INTERVAL_MILLIS)
        } else {
            yield()
            withContext(Dispatchers.Default) { Thread.sleep(POLL_INTERVAL_MILLIS) }
        }
        polls++
    }
}

private fun timeoutMessage(
    description: String,
    elapsedNanos: Long,
    polls: Int,
    startedVirtual: Long?,
    scheduler: TestCoroutineScheduler?,
    detail: (() -> String)?,
): String = buildString {
    append("Timed out after ${elapsedNanos / 1_000_000} ms ($polls polls) waiting for $description")
    if (scheduler != null && startedVirtual != null) {
        append("; virtual clock +${scheduler.currentTime - startedVirtual} ms")
    }
    if (detail != null) {
        append("; last state: ")
        append(runCatching(detail).getOrElse { "unavailable (${it.message})" })
    }
}

private const val AWAIT_TIMEOUT_NANOS = 20_000_000_000L
private const val POLL_INTERVAL_MILLIS = 1L

internal fun AppUiState.marketDiagnostics(): String =
    "availability=$priceAvailability, connected=$connected, submitting=$submitting, " +
        "walletRevision=${wallet?.revision}, ledger=${ledger.size}, message=$message"

internal fun AppUiState.valuationDiagnostics(): String =
    "availability=$priceAvailability, connected=$connected, walletRevision=${wallet?.revision}, " +
        "btc=${wallet?.btcBalance?.toPlainString()}, valuation=${portfolio?.valuation}, " +
        "livePrice=${livePrice?.price?.toPlainString()}"

internal fun AppUiState.limitOrderDiagnostics(): String =
    "availability=$priceAvailability, walletRevision=${wallet?.revision}, " +
        "openOrders=${openOrders.map { "${it.localOrderId}:${it.limitPrice.toPlainString()}" }}, " +
        "submitting=$submitting, priceInput=$priceInput, amountInput=$amountInput, " +
        "inputError=$inputError, message=$message"
