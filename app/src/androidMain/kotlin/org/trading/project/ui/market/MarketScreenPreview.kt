package org.trading.project.ui.market

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderBookState
import org.trading.project.ui.market.chart.prepareChart
import org.trading.project.ui.preview.PreviewScreen
import org.trading.project.ui.preview.previewCandles
import org.trading.project.ui.preview.previewState

@Preview(name = "Market ready", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun MarketScreenReadyPreview() {
    PreviewScreen {
        MarketScreen(state = previewState(), dispatch = {}, onTrade = {})
    }
}

/** Narrow phone: the four order-book columns must still fit without wrapping. */
@Preview(name = "Market narrow", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun MarketScreenNarrowPreview() {
    PreviewScreen {
        MarketScreen(state = previewState(), dispatch = {}, onTrade = {})
    }
}

/** The chart alone at phone width: volume colours and the date-label spread are visible here. */
@Preview(name = "Candle chart", widthDp = 360, heightDp = 320, showBackground = true)
@Composable
private fun CandleChartPreview() {
    val prepared = remember { prepareChart(previewCandles(), Interval.ONE_DAY) }
    PreviewScreen {
        if (prepared != null) {
            CandleChart(
                prepared = prepared,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CANDLE_CHART_HEIGHT_DP.dp)
                    .padding(horizontal = 8.dp),
            )
        }
    }
}

/** The tape panel in place, without reaching into the screen's saved tab selection. */
@Preview(name = "Market trades tab", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun MarketTradesTabPreview() {
    PreviewScreen {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            MarketPanelSection(
                state = previewState(),
                selectedPanel = MarketPanel.TRADES,
                onSelectPanel = {},
            )
        }
    }
}

@Preview(name = "Market loading", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun MarketScreenLoadingPreview() {
    PreviewScreen {
        MarketScreen(
            state = previewState().copy(
                candles = emptyList(),
                livePrice = null,
                ticker = null,
                tickerStale = true,
                chartLoading = true,
                orderBookState = OrderBookState.Loading,
            ),
            dispatch = {},
            onTrade = {},
        )
    }
}

/** Switching timeframe: the previous interval's candles must not show through the indicator. */
@Preview(name = "Market switching interval", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun MarketScreenSwitchingIntervalPreview() {
    PreviewScreen {
        MarketScreen(
            state = previewState().copy(
                candles = previewCandles(),
                selectedInterval = Interval.ONE_HOUR,
                chartLoading = true,
            ),
            dispatch = {},
            onTrade = {},
        )
    }
}
