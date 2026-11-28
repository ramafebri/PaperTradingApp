package org.trading.project.domain.model

import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.time.Instant

const val TRADING_SYMBOL = "BTCUSDT"

enum class Interval(val code: String, val durationMillis: Long) {
    ONE_MINUTE("1m", 60_000),
    FIFTEEN_MINUTES("15m", 900_000),
    ONE_HOUR("1h", 3_600_000),
    ONE_DAY("1d", 86_400_000),
    ONE_WEEK("1w", 604_800_000),
    ONE_MONTH("1M", 2_592_000_000);

    val isCalendarBased: Boolean
        get() = this == ONE_WEEK || this == ONE_MONTH

    companion object {
        fun fromCode(code: String): Interval = entries.first { it.code == code }
    }
}

data class Candle(
    val openTime: Instant,
    val closeTime: Instant,
    val open: Decimal,
    val high: Decimal,
    val low: Decimal,
    val close: Decimal,
    val volume: Decimal,
)

data class PriceSnapshot(
    val price: Decimal,
    val sourceAt: Instant,
    val receivedAt: Instant,
    val freshnessMark: TimeMark,
    val sessionId: Long,
    val tickId: Long,
    val candle: Candle,
)

/**
 * One aggregate print: every fill of a single taker order at one price. [quantity] is base BTC and
 * [isBuyerMaker] is the exchange's flag for the aggressor, which the tape renders as the side.
 */
data class TradeTick(
    val price: Decimal,
    val quantity: Decimal,
    val eventAt: Instant,
    val receivedAt: Instant,
    val freshnessMark: TimeMark,
    val sessionId: Long,
    val tradeId: Long,
    val isBuyerMaker: Boolean,
) {
    init {
        require(quantity.isPositive()) { "Trade quantity must be positive" }
    }

    /** Quote amount of the print, computed once because the tape prints it for every row. */
    val quoteAmount: Decimal = price * quantity

    /** A buyer-maker print means a seller crossed the spread, so the taker is the seller. */
    val takerSide: OrderSide
        get() = if (isBuyerMaker) OrderSide.SELL else OrderSide.BUY
}

/**
 * Rolling 24-hour ticker figures. [baseVolume] is quoted in BTC, [quoteVolume] in USD;
 * they are display-only and never participate in pricing or execution eligibility.
 */
data class TickerStatistics(
    val changePercent: Decimal,
    val high: Decimal,
    val low: Decimal,
    val baseVolume: Decimal,
    val quoteVolume: Decimal,
    val updatedAt: Instant,
) {
    init {
        require(low.isPositive()) { "24h low must be positive" }
        require(high >= low) { "24h high must not be below 24h low" }
        require(!baseVolume.isNegative()) { "24h base volume must not be negative" }
        require(!quoteVolume.isNegative()) { "24h quote volume must not be negative" }
    }
}

data class OrderBook(
    val bids: List<OrderBookLevel>,
    val asks: List<OrderBookLevel>,
    val lastUpdateId: Long,
    val receivedAt: Instant,
) {
    init {
        require(bids.zipWithNext().all { (a, b) -> a.price >= b.price }) { "Bids must be sorted descending" }
        require(asks.zipWithNext().all { (a, b) -> a.price <= b.price }) { "Asks must be sorted ascending" }
    }
}

data class OrderBookLevel(
    val price: Decimal,
    val quantity: Decimal,
)

sealed interface OrderBookState {
    data object Loading : OrderBookState
    data class Ready(val orderBook: OrderBook) : OrderBookState
    data class Error(val message: String) : OrderBookState
}

enum class PriceAvailability { LIVE, STALE, UNAVAILABLE }

data class MarketPrice(
    val snapshot: PriceSnapshot? = null,
    val availability: PriceAvailability = PriceAvailability.UNAVAILABLE,
)

interface MonotonicClock {
    fun markNow(): TimeMark
}

object SystemMonotonicClock : MonotonicClock {
    override fun markNow(): TimeMark = TimeSource.Monotonic.markNow()
}
