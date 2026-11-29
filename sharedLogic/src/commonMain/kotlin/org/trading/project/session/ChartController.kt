package org.trading.project.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.PriceSnapshot

/** The candle chart's interval loads and the live 1m candle merged into the series. */
internal class ChartController(
    private val scope: CoroutineScope,
    private val sessionState: SessionState,
    private val marketRepository: MarketDataRepository,
) {
    private var chartJob: Job? = null

    fun selectInterval(interval: Interval) {
        chartJob?.cancel()
        // Clear the old candles in the same update that selects the interval: the chart must never
        // be built from one interval's candles under another interval's axis rules.
        sessionState.update {
            it.copy(
                selectedInterval = interval,
                candles = emptyList(),
                chartCached = false,
                chartLoading = true,
                chartError = null,
            )
        }
        chartJob = scope.launch {
            val cached = marketRepository.cached(interval)
            if (sessionState.current.selectedInterval != interval) return@launch
            sessionState.update { it.copy(candles = cached?.candles.orEmpty(), chartCached = cached != null) }
            val result = marketRepository.refresh(interval)
            if (sessionState.current.selectedInterval != interval) return@launch
            result.onSuccess { refreshed ->
                sessionState.update { it.copy(candles = refreshed?.candles.orEmpty(), chartLoading = false, chartCached = false) }
            }.onFailure { error ->
                sessionState.update { it.copy(chartLoading = false, chartError = userMessage(error)) }
            }
        }
    }

    fun cancel() {
        chartJob?.cancel()
    }

    fun mergeCandle(candles: List<Candle>, snapshot: PriceSnapshot) =
        (candles.filterNot { it.openTime == snapshot.candle.openTime } + snapshot.candle).sortedBy { it.openTime }.takeLast(500)
}
