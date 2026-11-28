package org.trading.project.ui.market

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Scroll
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisTickComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.candlestickModel
import com.patrykandpatrick.vico.compose.cartesian.layer.CandlestickCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.absolute
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberCandlestickCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import java.util.Locale
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderSide
import org.trading.project.session.AppIntent
import org.trading.project.session.AppUiState
import org.trading.project.ui.shared.OrderBookPanel
import org.trading.project.ui.shared.rememberClampedAxisLabel
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

private const val STICK_TO_END_TOLERANCE_PX = 48f
private const val VISIBLE_CANDLE_COUNT = 30
private const val MIN_VISIBLE_CANDLE_COUNT = 5.0
private const val CANDLE_WIDTH_DP = 8f
private const val CHART_HEIGHT_DP = 300
private const val ORDER_BOOK_DEPTH = 20

private fun formatChartTimestamp(epochMillis: Long, interval: Interval): String {
    val dateTime = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault())
    return when (interval) {
        Interval.ONE_MONTH -> String.format(Locale.US, "%02d/%d", dateTime.month.ordinal + 1, dateTime.year)
        Interval.ONE_WEEK -> String.format(Locale.US, "%02d/%02d/%d", dateTime.month.ordinal + 1, dateTime.day, dateTime.year)
        else -> String.format(Locale.US, "%d-%02d-%02d %02d:%02d", dateTime.year, dateTime.month.ordinal + 1, dateTime.day, dateTime.hour, dateTime.minute)
    }
}

// Immutable snapshot of everything the chart renders for a given (candles, interval) pair.
// The model transaction and the axis formatter both read from a single instance, so they stay
// consistent even while Compose recomposes with a new interval before the model is rebuilt.
@Immutable
private class ChartData(
    val candles: List<Candle>,
    val interval: Interval,
) {
    // Use one x unit for every interval: one candle occupies one x step. Vico's xStep is
    // therefore always 1.0, so a model from the previous interval can never be misinterpreted
    // by the new interval's zoom configuration while a data refresh is in flight.
    val xValues: List<Double> = candles.indices.map { it.toDouble() }

    // Vico forbids a blank label, so out-of-range values fall back to the nearest real candle.
    fun formatX(value: Double): String {
        val index = value.toInt().coerceIn(candles.indices)
        return formatChartTimestamp(candles[index].openTime.toEpochMilliseconds(), interval)
    }
}

@Composable
fun MarketScreen(state: AppUiState, dispatch: (AppIntent) -> Unit, onTrade: (OrderSide) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("BTC/USD", style = MaterialTheme.typography.titleLarge)
        Text(
            state.latestPrice?.price?.let(TradeMath::displayUsdAmount) ?: "—",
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
        Box(modifier = Modifier.fillMaxWidth().height(CHART_HEIGHT_DP.dp)) {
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
            currentPrice = state.latestPrice?.price,
            depth = ORDER_BOOK_DEPTH,
            midPriceColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth(),
            sideBySide = true,
        )
    }
}

@Composable
private fun CandleChart(candles: List<Candle>, interval: Interval, modifier: Modifier) {
    if (candles.isEmpty()) {
        // Keep the chart's space reserved so the layout doesn't jump; the loading
        // overlay or error banner communicates the state instead.
        Box(modifier = modifier)
        return
    }
    // Bundle the candles, interval, and x-values into one atomically-remembered snapshot.
    // The model transaction and the axis formatter both read from this single snapshot, so
    // they can never observe a transient mix of a new interval with the previous chart model.
    val chartData = remember(candles, interval) { ChartData(candles, interval) }
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(chartData) {
        modelProducer.runTransaction {
            candlestickModel(
                x = chartData.xValues,
                opening = chartData.candles.map { it.open.toPlainString().toDouble() },
                closing = chartData.candles.map { it.close.toPlainString().toDouble() },
                low = chartData.candles.map { it.low.toPlainString().toDouble() },
                high = chartData.candles.map { it.high.toPlainString().toDouble() },
            )
        }
    }
    val axisColor = SecondaryText.copy(alpha = 0.5f)
    val gridColor = SecondaryText.copy(alpha = 0.2f)
    val axisLabelStyle = remember { TextStyle(color = SecondaryText, fontSize = 10.sp) }
    val bottomAxisLabel = rememberClampedAxisLabel(axisLabelStyle)
    val endAxisLabel = rememberClampedAxisLabel(axisLabelStyle)
    val dateTimeFormatter = remember(chartData) {
        CartesianValueFormatter { _, value, _ -> chartData.formatX(value) }
    }
    val priceFormatter = remember {
        CartesianValueFormatter { _, value, _ -> String.format(Locale.US, "%,.2f", value) }
    }
    val scrollState = rememberVicoScrollState(
        initialScroll = Scroll.Absolute.End,
        xSnapStep = 1.0,
    )
    val initialZoom = remember { Zoom.x(VISIBLE_CANDLE_COUNT.toDouble()) }
    val maxZoom = remember {
        // Keep maxZoom >= minZoom even when the history contains fewer than
        // MIN_VISIBLE_CANDLE_COUNT candles.
        Zoom.max(Zoom.x(MIN_VISIBLE_CANDLE_COUNT), Zoom.Content)
    }
    val zoomState = rememberVicoZoomState(
        zoomEnabled = true,
        initialZoom = initialZoom,
        minZoom = Zoom.Content,
        maxZoom = maxZoom,
    )
    val stickToEnd = remember { mutableStateOf(true) }
    LaunchedEffect(interval, scrollState) {
        stickToEnd.value = true
        scrollState.scroll(Scroll.Absolute.End)
    }
    LaunchedEffect(scrollState) {
        var lastMaxValue = scrollState.maxValue
        snapshotFlow { scrollState.value to scrollState.maxValue }.collect { (value, maxValue) ->
            if (maxValue != lastMaxValue) {
                if (stickToEnd.value && maxValue > 0f) scrollState.scroll(Scroll.Absolute.End)
                lastMaxValue = maxValue
            } else {
                stickToEnd.value = value >= maxValue - STICK_TO_END_TOLERANCE_PX
            }
        }
    }
    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (event.changes.size > 1) {
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberCandlestickCartesianLayer(
                    candleProvider = CandlestickCartesianLayer.CandleProvider.absolute(
                        bullish = CandlestickCartesianLayer.Candle(rememberLineComponent(Fill(BuyGreen), CANDLE_WIDTH_DP.dp)),
                        neutral = CandlestickCartesianLayer.Candle(rememberLineComponent(Fill(SecondaryText), CANDLE_WIDTH_DP.dp)),
                        bearish = CandlestickCartesianLayer.Candle(rememberLineComponent(Fill(SellRed), CANDLE_WIDTH_DP.dp)),
                    ),
                    rangeProvider = CartesianLayerRangeProvider.auto(),
                ),
                bottomAxis = HorizontalAxis.rememberBottom(
                    line = rememberAxisLineComponent(Fill(axisColor)),
                    label = bottomAxisLabel,
                    valueFormatter = dateTimeFormatter,
                    tick = rememberAxisTickComponent(Fill(axisColor)),
                    guideline = rememberAxisGuidelineComponent(Fill(gridColor)),
                ),
                endAxis = VerticalAxis.rememberEnd(
                    line = rememberAxisLineComponent(Fill(axisColor)),
                    label = endAxisLabel,
                    valueFormatter = priceFormatter,
                    tick = rememberAxisTickComponent(Fill(axisColor)),
                    guideline = rememberAxisGuidelineComponent(Fill(gridColor)),
                ),
            ),
            modelProducer = modelProducer,
            modifier = Modifier.fillMaxSize(),
            scrollState = scrollState,
            zoomState = zoomState,
        )
    }
}

