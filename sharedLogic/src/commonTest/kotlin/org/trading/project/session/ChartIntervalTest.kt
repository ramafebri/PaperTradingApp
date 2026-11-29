package org.trading.project.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.trading.project.domain.model.Interval

@OptIn(ExperimentalCoroutinesApi::class)
class ChartIntervalTest {

    @Test
    fun selectingAnIntervalClearsTheChartUntilTheNewIntervalIsPublished() = runTest {
        val cachedCandle = candle(close = 101)
        val freshCandle = candle(close = 102)
        val store = newSessionStore(
            scope = backgroundScope,
            walletStore = FakeWalletStore(trades = emptyList()),
            candleRemote = FakeCandleRemoteSource(listOf(freshCandle), delayMillis = 1_000),
            candleCache = FakeCandleCacheStore(listOf(cachedCandle)),
        )

        store.dispatch(AppIntent.SelectInterval(Interval.ONE_HOUR))

        assertEquals(Interval.ONE_HOUR, store.state.value.selectedInterval)
        assertEquals(emptyList(), store.state.value.candles)
        assertEquals(true, store.state.value.chartLoading)

        runCurrent()

        assertEquals(listOf(cachedCandle), store.state.value.candles)
        assertEquals(true, store.state.value.chartLoading)
        assertEquals(true, store.state.value.chartCached)

        advanceTimeBy(1_000)
        runCurrent()

        assertEquals(listOf(freshCandle), store.state.value.candles)
        assertEquals(false, store.state.value.chartLoading)
        assertEquals(false, store.state.value.chartCached)
    }
}
