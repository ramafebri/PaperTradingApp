package org.trading.project.ui.trade

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.ui.preview.PreviewScreen
import org.trading.project.ui.preview.previewLimitOrder
import org.trading.project.ui.preview.previewState
import org.trading.project.ui.preview.previewTrade

@Preview(name = "Trade market buy", widthDp = 412, heightDp = 1200, showBackground = true)
@Composable
private fun TradeScreenMarketBuyPreview() {
    PreviewScreen {
        TradeScreen(state = previewState(), dispatch = {})
    }
}

@Preview(name = "Trade limit with open orders", widthDp = 412, heightDp = 1700, showBackground = true)
@Composable
private fun TradeScreenLimitOrdersPreview() {
    val state = previewState().copy(
        selectedSide = OrderSide.SELL,
        selectedOrderType = OrderType.LIMIT,
        priceInput = "98500.00",
        amountInput = "0.02000000",
        totalInput = "1970.00",
        lastFill = previewTrade(),
        openOrders = listOf(
            previewLimitOrder(id = "preview-buy", side = OrderSide.BUY, price = 94_250),
            previewLimitOrder(
                id = "preview-sell",
                side = OrderSide.SELL,
                price = 98_900,
                quantity = "0.01500000",
            ),
        ),
    )
    PreviewScreen {
        TradeScreen(state = state, dispatch = {})
    }
}
