package org.trading.project.session

import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.time.Instant
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquityPoint
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.LedgerPage
import org.trading.project.domain.model.OrderSide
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

internal val FIXTURE_NOW: Instant = Instant.fromEpochMilliseconds(1_000)

internal fun newSessionStore(
    scope: CoroutineScope,
    walletStore: FakeWalletStore,
    executionSnapshot: PriceSnapshot? = null,
    connectivityObserver: FakeConnectivityObserver = FakeConnectivityObserver(),
    candleRemote: CandleRemoteSource = EmptyCandleRemoteSource,
    candleCache: CandleCacheStore = EmptyCandleCacheStore,
): TradingSessionStore {
    val clock = FixedClock(FIXTURE_NOW)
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

internal object FakeLimitOrderStore : org.trading.project.domain.port.LimitOrderStore {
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

internal object FakeOrderBookSource : OrderBookSource {
    override fun orderBook(): Flow<OrderBookUpdate> = emptyFlow()
}

internal object NoopEquitySeriesStore : EquitySeriesStore {
    override suspend fun rebuild(now: Instant, livePrice: Decimal?): Boolean = false
    override suspend fun series(since: Instant): List<EquityPoint> = emptyList()
}

internal fun snapshot(sessionId: Long): PriceSnapshot {
    val candle = Candle(
        openTime = FIXTURE_NOW,
        closeTime = FIXTURE_NOW,
        open = Decimal.fromLong(50_000),
        high = Decimal.fromLong(50_000),
        low = Decimal.fromLong(50_000),
        close = Decimal.fromLong(50_000),
        volume = Decimal.ONE,
    )
    return PriceSnapshot(
        price = Decimal.fromLong(50_000),
        sourceAt = FIXTURE_NOW,
        receivedAt = FIXTURE_NOW,
        freshnessMark = TimeSource.Monotonic.markNow(),
        sessionId = sessionId,
        tickId = 1L,
        candle = candle,
    )
}

internal fun trade(ledgerId: Long, usdAmount: Long = 50_000): Trade = Trade(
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

internal fun candle(close: Long): Candle = Candle(
    openTime = FIXTURE_NOW,
    closeTime = FIXTURE_NOW,
    open = Decimal.fromLong(100),
    high = Decimal.fromLong(maxOf(100, close)),
    low = Decimal.fromLong(minOf(100, close)),
    close = Decimal.fromLong(close),
    volume = Decimal.fromLong(10),
)

internal class FixedClock(private val instant: Instant) : WallClock {
    override fun now(): Instant = instant
}

internal object EmptyCandleRemoteSource : CandleRemoteSource {
    override suspend fun candles(interval: Interval): List<Candle> = emptyList()
}

internal class FakeCandleRemoteSource(
    private val candles: List<Candle>,
    private val delayMillis: Long = 0,
) : CandleRemoteSource {
    override suspend fun candles(interval: Interval): List<Candle> {
        if (delayMillis > 0) delay(delayMillis)
        return candles
    }
}

internal class FakeCandleCacheStore(initial: List<Candle>?) : CandleCacheStore {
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

internal object EmptyCandleCacheStore : CandleCacheStore {
    override suspend fun read(interval: Interval): CachedCandles? = null
    override suspend fun refresh(interval: Interval, candles: List<Candle>, now: Instant) = Unit
    override suspend fun upsertLive(candle: Candle, now: Instant) = Unit
}

internal object FakeTickerSource : TickerRemoteSource {
    override suspend fun statistics(): TickerStatistics = TickerStatistics(
        changePercent = Decimal.ZERO,
        high = Decimal.fromLong(51_000),
        low = Decimal.fromLong(49_000),
        baseVolume = Decimal.fromLong(1_200),
        quoteVolume = Decimal.fromLong(60_000_000),
        updatedAt = Instant.DISTANT_PAST,
    )
}

internal class FakeWalletStore(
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

internal class FakeConnectivityObserver : ConnectivityObserver {
    val connected = MutableStateFlow(true)
    override val isConnected: Flow<Boolean> = connected
    override fun startObserving() = Unit
    override fun stopObserving() = Unit
}
