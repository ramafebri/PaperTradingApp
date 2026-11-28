package org.trading.project.ui.market

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.TickerStatistics
import org.trading.project.session.AppIntent
import org.trading.project.session.AppUiState
import org.trading.project.ui.shared.MetricRow
import org.trading.project.ui.shared.OrderBookPanel
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

private const val ORDER_BOOK_DEPTH = 20
private const val NO_VALUE = "—"

/** Below this content width the 24h figures move under the price instead of beside it. */
private val STATS_SIDE_BY_SIDE_MIN_WIDTH = 320.dp

/** Narrower than this, a side-by-side header steps the price down so both columns still fit. */
private val COMFORTABLE_HEADER_WIDTH = 340.dp
private val TIGHT_PRICE_SIZE = 26.sp

@Composable
fun MarketScreen(state: AppUiState, dispatch: (AppIntent) -> Unit, onTrade: (OrderSide) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("BTC/USD", style = MaterialTheme.typography.titleLarge)
        PriceHeader(
            priceText = state.livePrice?.price?.let(TradeMath::displayUsdAmount) ?: NO_VALUE,
            ticker = state.ticker,
            stale = state.tickerStale,
        )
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

@Composable
private fun PriceHeader(
    priceText: String,
    ticker: TickerStatistics?,
    stale: Boolean,
) {
    val changeText = formattedChange(ticker?.changePercent)
    val movementColor = if (stale) SecondaryText else directionColor(ticker?.changePercent)
    val priceColor = if (stale) MaterialTheme.colorScheme.onBackground else movementColor
    val basePriceStyle = MaterialTheme.typography.headlineLarge
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val sideBySide = maxWidth >= STATS_SIDE_BY_SIDE_MIN_WIDTH
        val summary = PriceSummary(
            priceText = priceText,
            changeText = changeText,
            priceColor = priceColor,
            movementColor = movementColor,
            priceStyle = if (sideBySide && maxWidth < COMFORTABLE_HEADER_WIDTH) {
                basePriceStyle.copy(fontSize = TIGHT_PRICE_SIZE)
            } else {
                basePriceStyle
            },
        )
        if (!sideBySide) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PriceAndChange(summary)
                TickerStats(ticker = ticker, stale = stale, modifier = Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                PriceAndChange(summary, Modifier.weight(1f))
                TickerStats(
                    ticker = ticker,
                    stale = stale,
                    modifier = Modifier.widthIn(min = 132.dp),
                )
            }
        }
    }
}

private data class PriceSummary(
    val priceText: String,
    val changeText: String,
    val priceColor: Color,
    val movementColor: Color,
    val priceStyle: TextStyle,
)

@Composable
private fun PriceAndChange(summary: PriceSummary, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = summary.priceText,
            style = summary.priceStyle,
            color = summary.priceColor,
            maxLines = 1,
        )
        Text(text = summary.changeText, color = summary.movementColor)
    }
}

/** Rolling 24h figures from the ticker; display-only, refreshed on its own timer. */
@Composable
private fun TickerStats(ticker: TickerStatistics?, stale: Boolean, modifier: Modifier) {
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
    val valueColor = if (stale) SecondaryText else MaterialTheme.colorScheme.onBackground
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        MetricRow("24h High", ticker?.high?.let(TradeMath::displayUsdAmount) ?: NO_VALUE, valueColor, style)
        MetricRow("24h Low", ticker?.low?.let(TradeMath::displayUsdAmount) ?: NO_VALUE, valueColor, style)
        MetricRow("24h Vol(BTC)", ticker?.baseVolume?.let(TradeMath::displayGroupedAmount) ?: NO_VALUE, valueColor, style)
        MetricRow("24h Vol(USD)", ticker?.quoteVolume?.let(TradeMath::displayCompactUsd) ?: NO_VALUE, valueColor, style)
    }
}

private fun formattedChange(changePercent: Decimal?): String {
    if (changePercent == null) return NO_VALUE
    val sign = if (changePercent.isNegative()) "" else "+"
    return "$sign${TradeMath.displayPercentage(changePercent)}%"
}

private fun directionColor(changePercent: Decimal?): Color =
    if (changePercent?.isNegative() == true) SellRed else BuyGreen
