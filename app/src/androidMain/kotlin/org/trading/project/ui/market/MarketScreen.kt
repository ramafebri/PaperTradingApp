package org.trading.project.ui.market

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderSide
import org.trading.project.session.AppIntent
import org.trading.project.session.AppUiState
import org.trading.project.ui.shared.OrderBookPanel
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

private const val ORDER_BOOK_DEPTH = 20

@Composable
fun MarketScreen(state: AppUiState, dispatch: (AppIntent) -> Unit, onTrade: (OrderSide) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("BTC/USD", style = MaterialTheme.typography.titleLarge)
        Text(
            state.livePrice?.price?.let(TradeMath::displayUsdAmount) ?: "—",
            style = MaterialTheme.typography.headlineLarge,
            color = if (state.tickerStale) MaterialTheme.colorScheme.onBackground else if (state.ticker?.changePercent?.isNegative() == true) SellRed else BuyGreen,
        )
        val change = state.ticker?.let { "${if (it.changePercent.isNegative()) "" else "+"}${TradeMath.displayPercentage(it.changePercent)}%" } ?: "—"
        Text(change, color = if (state.tickerStale) SecondaryText else if (state.ticker?.changePercent?.isNegative() == true) SellRed else BuyGreen)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Interval.entries.forEach { interval ->
                FilterChip(selected = state.selectedInterval == interval, onClick = { dispatch(AppIntent.SelectInterval(interval)) }, label = { Text(interval.code) })
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(CANDLE_CHART_HEIGHT_DP.dp)) {
            CandleChart(
                candles = state.candles,
                interval = state.selectedInterval,
                modifier = Modifier.fillMaxSize(),
            )
            if (state.chartLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onTrade(OrderSide.BUY) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = BuyGreen)) { Text("Buy") }
            Button(onClick = { onTrade(OrderSide.SELL) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = SellRed)) { Text("Sell") }
        }
        Text("Order Book", style = MaterialTheme.typography.titleMedium)
        OrderBookPanel(
            orderBookState = state.orderBookState,
            currentPrice = state.livePrice?.price,
            depth = ORDER_BOOK_DEPTH,
            midPriceColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth(),
            sideBySide = true,
        )
    }
}
