package org.trading.project.domain.port

import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquityPoint
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.LedgerPage
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.model.OrderBookLevel
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.TickerStatistics
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.model.TradeTransition
import org.trading.project.domain.model.Wallet

interface WalletStore {
    suspend fun initialize(now: Instant): Wallet
    fun observeWallet(): Flow<Wallet?>
    suspend fun wallet(): Wallet?
    suspend fun commit(transition: TradeTransition): Trade
    suspend fun topUpUsd(amount: Decimal, now: Instant, idempotencyKey: String): Wallet
    suspend fun withdrawUsd(amount: Decimal, now: Instant, idempotencyKey: String): Wallet
    suspend fun ledgerPage(beforeLedgerId: Long? = null, limit: Int = 50): LedgerPage
    fun observeTrades(): Flow<List<Trade>>
    suspend fun reserveLimitOrder(order: LimitOrder, now: Instant): Wallet
    suspend fun settleLimitOrderFill(order: LimitOrder, tick: TradeTick, now: Instant): Trade
    suspend fun releaseLimitOrder(order: LimitOrder, now: Instant): Wallet
}

/**
 * Builds the account-value series from the append-only ledger.
 *
 * [rebuild] persists the daily points and the series-start point, and returns
 * `true` once the series-start point exists (so the live chart has a baseline).
 */
interface EquitySeriesStore {
    suspend fun rebuild(now: Instant, livePrice: Decimal?): Boolean
    suspend fun series(since: Instant): List<EquityPoint>
}

interface LimitOrderStore {
    suspend fun insert(order: LimitOrder)
    fun observeOpenOrders(): Flow<List<LimitOrder>>
    suspend fun openOrders(): List<LimitOrder>
    suspend fun byOrderId(localOrderId: String): LimitOrder?
    suspend fun updateStatus(localOrderId: String, status: LimitOrderStatus, filledQuantity: Decimal, now: Instant): Boolean
}

data class CachedCandles(
    val candles: List<Candle>,
    val lastCacheWriteAt: Instant,
    val lastRestRefreshAt: Instant?,
)

interface CandleCacheStore {
    suspend fun read(interval: Interval): CachedCandles?
    suspend fun refresh(interval: Interval, candles: List<Candle>, now: Instant)
    suspend fun upsertLive(candle: Candle, now: Instant)
}

interface CandleRemoteSource {
    suspend fun candles(interval: Interval): List<Candle>
}

interface TickerRemoteSource {
    suspend fun statistics(): TickerStatistics
}

interface LivePriceSource {
    fun prices(): Flow<PriceSnapshot>
}

interface OrderBookSource {
    fun orderBook(): Flow<OrderBookUpdate>
}

sealed interface OrderBookUpdate {
    data class Snapshot(val orderBook: OrderBook) : OrderBookUpdate
    data class Delta(
        val bids: List<OrderBookLevel>,
        val asks: List<OrderBookLevel>,
        val firstUpdateId: Long,
        val finalUpdateId: Long,
    ) : OrderBookUpdate
    data object Disconnected : OrderBookUpdate
}

interface WallClock {
    fun now(): Instant
}
