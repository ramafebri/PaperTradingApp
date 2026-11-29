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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.TickerStatistics
import org.trading.project.session.AppIntent
import org.trading.project.session.AppUiState
import org.trading.project.ui.market.chart.candleChartIsLoading
import org.trading.project.ui.market.chart.rememberChartPreparation
import org.trading.project.ui.shared.MetricRow
import org.trading.project.ui.shared.OrderBookPanel
import org.trading.project.ui.shared.TradeTapePanel
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

private const val ORDER_BOOK_DEPTH = 20
private const val NO_VALUE = "—"

/** Below this content width the 24h figures move under the price instead of beside it. */
private val STATS_SIDE_BY_SIDE_MIN_WIDTH = 320.dp

/** The price shrinks to fit the space left of the stats column, down to this size. */
private val MIN_PRICE_SIZE = 18.sp
private val MAX_PRICE_SIZE = 32.sp

/**
 * Fixed so the stats column cannot claim the whole row: its [MetricRow]s fill their width, and an
 * unweighted child that fills its width leaves the weighted price column with nothing.
 */
private val STATS_COLUMN_WIDTH = 148.dp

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
        val chartError = state.chartError
        val preparation = rememberChartPreparation(state.candles, state.selectedInterval)
        val chart = preparation.readyFor(state.selectedInterval)
        val chartLoading = candleChartIsLoading(
            chartLoading = state.chartLoading,
            hasCandles = state.candles.isNotEmpty(),
            prepared = preparation.prepared,
            drawnInterval = preparation.drawnInterval,
            interval = state.selectedInterval,
        )
        Box(modifier = Modifier.fillMaxWidth().height(CANDLE_CHART_HEIGHT_DP.dp)) {
            if (chart != null) {
                CandleChart(
                    prepared = chart,
                    modifier = Modifier.fillMaxSize(),
                    onFirstDraw = preparation::markDrawn,
                )
            }
            when {
                chartLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                chart == null && chartError != null -> Text(
                    text = chartError,
                    color = SecondaryText,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onTrade(OrderSide.BUY) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = BuyGreen)) { Text("Buy") }
            Button(onClick = { onTrade(OrderSide.SELL) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = SellRed)) { Text("Sell") }
        }
        var panelName by rememberSaveable { mutableStateOf(MarketPanel.ORDER_BOOK.name) }
        MarketPanelSection(
            state = state,
            selectedPanel = MarketPanel.entries.firstOrNull { it.name == panelName } ?: MarketPanel.ORDER_BOOK,
            onSelectPanel = { panelName = it.name },
        )
    }
}

/** The panels a trader can pin under the trade buttons. */
internal enum class MarketPanel(val label: String) {
    ORDER_BOOK("Order Book"),
    TRADES("Trades"),
}

/**
 * Tab strip plus the selected panel. Extracted from [MarketScreen] so previews can render either
 * panel without reaching into the screen's saved selection.
 */
@Composable
internal fun MarketPanelSection(
    state: AppUiState,
    selectedPanel: MarketPanel,
    onSelectPanel: (MarketPanel) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PrimaryTabRow(
            selectedTabIndex = selectedPanel.ordinal,
            containerColor = Color.Transparent,
            divider = {},
        ) {
            MarketPanel.entries.forEach { panel ->
                Tab(
                    selected = panel == selectedPanel,
                    onClick = { onSelectPanel(panel) },
                    text = { Text(text = panel.label, maxLines = 1) },
                )
            }
        }
        when (selectedPanel) {
            MarketPanel.ORDER_BOOK -> OrderBookPanel(
                orderBookState = state.orderBookState,
                currentPrice = state.livePrice?.price,
                depth = ORDER_BOOK_DEPTH,
                midPriceColor = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth(),
                sideBySide = true,
            )
            MarketPanel.TRADES -> TradeTapePanel(
                trades = state.recentTrades,
                connected = state.tradesConnected,
                depth = ORDER_BOOK_DEPTH,
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val sideBySide = maxWidth >= STATS_SIDE_BY_SIDE_MIN_WIDTH
        val summary = PriceSummary(
            priceText = priceText,
            changeText = changeText,
            priceColor = priceColor,
            movementColor = movementColor,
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
                    modifier = Modifier.width(STATS_COLUMN_WIDTH),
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
)

@Composable
private fun PriceAndChange(summary: PriceSummary, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = summary.priceText,
            style = MaterialTheme.typography.headlineLarge,
            color = summary.priceColor,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = MIN_PRICE_SIZE, maxFontSize = MAX_PRICE_SIZE),
        )
        Text(text = summary.changeText, color = summary.movementColor)
    }
}

/** Rolling 24h figures from the ticker; display-only, refreshed on its own timer. */
@Composable
private fun TickerStats(ticker: TickerStatistics?, stale: Boolean, modifier: Modifier) {
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
    val valueColor = if (stale) SecondaryText else MaterialTheme.colorScheme.onBackground
    val high = ticker?.high?.let(TradeMath::displayUsdAmount) ?: NO_VALUE
    val low = ticker?.low?.let(TradeMath::displayUsdAmount) ?: NO_VALUE
    val baseVolume = ticker?.baseVolume?.let(TradeMath::displayGroupedAmount) ?: NO_VALUE
    val quoteVolume = ticker?.quoteVolume?.let(TradeMath::displayCompactUsd) ?: NO_VALUE
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        MetricRow("24h High", high, valueColor, style)
        MetricRow("24h Low", low, valueColor, style)
        MetricRow("24h Vol(BTC)", baseVolume, valueColor, style)
        MetricRow("24h Vol(USD)", quoteVolume, valueColor, style)
    }
}

private fun formattedChange(changePercent: Decimal?): String {
    if (changePercent == null) return NO_VALUE
    val sign = if (changePercent.isNegative()) "" else "+"
    return "$sign${TradeMath.displayPercentage(changePercent)}%"
}

private fun directionColor(changePercent: Decimal?): Color =
    if (changePercent?.isNegative() == true) SellRed else BuyGreen
