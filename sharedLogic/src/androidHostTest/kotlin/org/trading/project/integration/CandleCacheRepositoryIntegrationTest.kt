package org.trading.project.integration

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.seconds
import org.trading.project.data.market.BinanceRestSource
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval

class CandleCacheRepositoryIntegrationTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val clock = MutableClock()

    @Test
    fun validRefreshValidatesSortsAndCachesCandles() = runTest {
        TestDatabase.memory().use { database ->
            val first = cachedCandle(Interval.ONE_DAY, 1)
            val second = cachedCandle(Interval.ONE_DAY, 2)
            var payload = klinesJson(listOf(second, first))
            val repository = repository(database, { payload })

            val result = repository.refresh(Interval.ONE_DAY)

            assertTrue(result.isSuccess)
            val cached = database.candleStore.read(Interval.ONE_DAY)
            assertEquals(listOf(first, second), cached?.candles)
            assertEquals(TEST_NOW, cached?.lastRestRefreshAt)
        }
    }

    @Test
    fun invalidRefreshIsRejectedWholeAndKeepsPreviousCache() = runTest {
        TestDatabase.memory().use { database ->
            val valid = cachedCandle(Interval.ONE_DAY, 1)
            var payload = klinesJson(listOf(valid))
            val repository = repository(database, { payload })
            assertTrue(repository.refresh(Interval.ONE_DAY).isSuccess)

            val invalid = valid.copy(high = valid.open - org.trading.project.domain.model.Decimal.ONE)
            payload = klinesJson(listOf(invalid))

            val failed = repository.refresh(Interval.ONE_DAY)

            assertTrue(failed.isFailure)
            assertEquals(listOf(valid), database.candleStore.read(Interval.ONE_DAY)?.candles)
        }
    }

    @Test
    fun conflictingDuplicateOpenTimeRejectsTheWholeRefresh() = runTest {
        TestDatabase.memory().use { database ->
            val candle = cachedCandle(Interval.ONE_DAY, 1)
            val one = org.trading.project.domain.model.Decimal.ONE
            val conflicting = candle.copy(close = candle.close + one, high = candle.high + one)
            var payload = klinesJson(listOf(candle, conflicting))
            val repository = repository(database, { payload })

            assertTrue(repository.refresh(Interval.ONE_DAY).isFailure)
            assertEquals(null, database.candleStore.read(Interval.ONE_DAY))
        }
    }

    @Test
    fun cachePrunesToNewestFiveHundredAndKeepsIntervalsSeparate() = runTest {
        TestDatabase.memory().use { database ->
            val hourly = (1L..505L).map { cachedCandle(Interval.ONE_HOUR, it) }
            database.candleStore.refresh(Interval.ONE_HOUR, hourly, TEST_NOW)
            val daily = listOf(cachedCandle(Interval.ONE_DAY, 1), cachedCandle(Interval.ONE_DAY, 2))
            database.candleStore.refresh(Interval.ONE_DAY, daily, TEST_NOW)

            val retained = database.candleStore.read(Interval.ONE_HOUR)
            assertEquals(500, retained?.candles?.size)
            assertEquals(cachedCandle(Interval.ONE_HOUR, 6).openTime, retained?.candles?.first()?.openTime)
            assertEquals(daily, database.candleStore.read(Interval.ONE_DAY)?.candles)
        }
    }

    @Test
    fun liveOneMinuteUpsertDoesNotAdvanceRestRefreshTimestamp() = runTest {
        TestDatabase.memory().use { database ->
            val first = cachedCandle(Interval.ONE_MINUTE, 1)
            database.candleStore.refresh(Interval.ONE_MINUTE, listOf(first), clock.now())
            val before = requireNotNull(database.candleStore.read(Interval.ONE_MINUTE))

            clock.now = clock.now.plus(2.seconds)
            val live = cachedCandle(Interval.ONE_MINUTE, 2)
            database.candleStore.upsertLive(live, clock.now())
            val after = requireNotNull(database.candleStore.read(Interval.ONE_MINUTE))

            assertEquals(before.lastRestRefreshAt, after.lastRestRefreshAt)
            assertEquals(clock.now(), after.lastCacheWriteAt)
            assertEquals(listOf(first, live), after.candles)
        }
    }

    private fun repository(
        database: TestDatabase,
        payload: () -> String,
    ): MarketDataRepository {
        val client = HttpClient(MockEngine { _ ->
            respond(
                content = payload(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }) {
            install(ContentNegotiation) { json(json) }
        }
        return MarketDataRepository(
            remote = BinanceRestSource(client, json, clock),
            cache = database.candleStore,
            clock = clock,
        )
    }

    private fun klinesJson(candles: List<Candle>): String = candles.joinToString(prefix = "[", postfix = "]") { candle ->
        val open = candle.openTime.toEpochMilliseconds()
        val close = candle.closeTime.toEpochMilliseconds()
        """[$open,"${candle.open}","${candle.high}","${candle.low}","${candle.close}","${candle.volume}",$close]"""
    }
}
