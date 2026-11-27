package org.trading.project.data.persistence

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Instant
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.TRADING_SYMBOL
import org.trading.project.domain.port.CachedCandles
import org.trading.project.domain.port.CandleCacheStore

class SqlDelightCandleCacheStore(
    private val database: PaperTradingDatabase,
) : CandleCacheStore {
    private val queries = database.candleQueries

    override suspend fun read(interval: Interval): CachedCandles? = withContext(Dispatchers.Default) {
        val metadata = queries.selectCache(TRADING_SYMBOL, interval.code).executeAsOneOrNull() ?: return@withContext null
        CachedCandles(
            candles = queries.selectCandles(TRADING_SYMBOL, interval.code).executeAsList().map { it.toDomain() },
            lastCacheWriteAt = Instant.fromEpochMilliseconds(metadata.last_cache_write_at_epoch_ms),
            lastRestRefreshAt = metadata.last_rest_refresh_at_epoch_ms?.let(Instant::fromEpochMilliseconds),
        )
    }

    override suspend fun refresh(interval: Interval, candles: List<Candle>, now: Instant) = withContext(Dispatchers.Default) {
        database.transaction {
            queries.ensureCache(TRADING_SYMBOL, interval.code, now.toEpochMilliseconds())
            candles.forEach { upsert(interval, it) }
            queries.refreshMetadata(now.toEpochMilliseconds(), TRADING_SYMBOL, interval.code)
            queries.prune(TRADING_SYMBOL, interval.code)
        }
    }

    override suspend fun upsertLive(candle: Candle, now: Instant) = withContext(Dispatchers.Default) {
        database.transaction {
            queries.ensureCache(TRADING_SYMBOL, Interval.ONE_MINUTE.code, now.toEpochMilliseconds())
            upsert(Interval.ONE_MINUTE, candle)
            queries.liveMetadata(now.toEpochMilliseconds(), TRADING_SYMBOL, Interval.ONE_MINUTE.code)
            queries.prune(TRADING_SYMBOL, Interval.ONE_MINUTE.code)
        }
    }

    private fun upsert(interval: Interval, candle: Candle) {
        queries.upsertCandle(
            symbol = TRADING_SYMBOL,
            interval_code = interval.code,
            open_time_epoch_ms = candle.openTime.toEpochMilliseconds(),
            close_time_epoch_ms = candle.closeTime.toEpochMilliseconds(),
            open_price = candle.open,
            high_price = candle.high,
            low_price = candle.low,
            close_price = candle.close,
            base_asset_volume = candle.volume,
        )
    }
}
