package org.trading.project.ui.market

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.domain.model.OrderBookState
import org.trading.project.ui.preview.PreviewScreen
import org.trading.project.ui.preview.previewState

@Preview(name = "Market ready", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun MarketScreenReadyPreview() {
    PreviewScreen {
        MarketScreen(state = previewState(), dispatch = {}, onTrade = {})
    }
}

@Preview(name = "Market loading", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun MarketScreenLoadingPreview() {
    PreviewScreen {
        MarketScreen(
            state = previewState().copy(
                candles = emptyList(),
                latestPrice = null,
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
