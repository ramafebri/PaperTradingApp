package org.trading.project.integration

import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.TickerStatistics
import org.trading.project.domain.port.CandleRemoteSource
import org.trading.project.domain.port.ConnectivityObserver
import org.trading.project.domain.port.OrderBookSource
import org.trading.project.domain.port.OrderBookUpdate
import org.trading.project.domain.port.TickerRemoteSource

/** A hot flow that records how many collectors are active. */
class CountingFeed<T> {
    private val shared = MutableSharedFlow<T>(extraBufferCapacity = 64)

    var activeCollectors: Int = 0
        private set
    var totalSubscriptions: Int = 0
        private set

    val flow: Flow<T> = flow {
        activeCollectors++
        totalSubscriptions++
        try {
            shared.collect { emit(it) }
        } finally {
            activeCollectors--
        }
    }

    suspend fun emit(value: T) {
        shared.emit(value)
    }
}

class TestTickerSource(
    var fail: Boolean = false,
    var result: () -> TickerStatistics = { testTicker() },
) : TickerRemoteSource {
    var calls: Int = 0
        private set

    override suspend fun statistics(): TickerStatistics {
        calls++
        if (fail) error("Ticker statistics unavailable")
        return result()
    }
}

class TestCandleRemoteSource(
    var fail: Boolean = false,
    var result: (Interval) -> List<Candle> = { emptyList() },
) : CandleRemoteSource {
    var calls: Int = 0
        private set

    override suspend fun candles(interval: Interval): List<Candle> {
        calls++
        if (fail) error("Candle request failed")
        return result(interval)
    }
}

class TestOrderBookSource : OrderBookSource {
    val updates = CountingFeed<OrderBookUpdate>()

    override fun orderBook(): Flow<OrderBookUpdate> = updates.flow

    suspend fun emit(update: OrderBookUpdate) = updates.emit(update)
}

class TestConnectivityObserver : ConnectivityObserver {
    val connected = MutableStateFlow(true)
    var observing: Boolean = false
        private set

    override val isConnected: Flow<Boolean> = connected

    override fun startObserving() {
        observing = true
    }

    override fun stopObserving() {
        observing = false
    }
}

fun testTicker(changePercent: Decimal = Decimal.ZERO): TickerStatistics = TickerStatistics(
    changePercent = changePercent,
    high = Decimal.fromLong(51_000),
    low = Decimal.fromLong(49_000),
    baseVolume = Decimal.fromLong(1_200),
    quoteVolume = Decimal.fromLong(60_000_000),
    updatedAt = Instant.DISTANT_PAST,
)

fun cachedCandle(interval: Interval, index: Long, openPrice: Long = 50_000): Candle {
    val openAt = index * interval.durationMillis
    return Candle(
        openTime = Instant.fromEpochMilliseconds(openAt),
        closeTime = Instant.fromEpochMilliseconds(openAt + interval.durationMillis - 1),
        open = Decimal.fromLong(openPrice),
        high = Decimal.fromLong(openPrice + 100),
        low = Decimal.fromLong(openPrice - 100),
        close = Decimal.fromLong(openPrice + 50),
        volume = Decimal.ONE,
    )
}
