package org.trading.project.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval
import org.trading.project.domain.port.CachedCandles
import org.trading.project.domain.port.CandleCacheStore
import org.trading.project.domain.port.CandleRemoteSource
import org.trading.project.domain.port.WallClock

class MarketDataRepository(
    private val remote: CandleRemoteSource,
    private val cache: CandleCacheStore,
    private val clock: WallClock,
) {
    private val refreshMutex = Mutex()
    private var generation = 0L

    suspend fun cached(interval: Interval): CachedCandles? = cache.read(interval)

    suspend fun cacheLiveCandle(candle: Candle) = cache.upsertLive(candle, clock.now())

    suspend fun refresh(interval: Interval): Result<CachedCandles?> = refreshMutex.withLock {
        val requestGeneration = ++generation
        try {
            val candles = remote.candles(interval)
            if (requestGeneration != generation) return@withLock Result.success(cache.read(interval))
            cache.refresh(interval, candles, clock.now())
            Result.success(cache.read(interval))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
}
