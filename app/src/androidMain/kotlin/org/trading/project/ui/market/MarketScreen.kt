package org.trading.project.ui.market

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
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
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import java.util.Locale
import kotlin.math.abs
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

private const val STICK_TO_END_TOLERANCE = 0.5f
private const val PRICE_RANGE_PADDING_FRACTION = 0.04
private const val MIN_PRICE_RANGE_PADDING = 0.01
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

// Immutable snapshot of the candles the chart currently renders. The candles are the visible
// viewport only, so Vico's intrinsic y-range covers exactly what is on screen. The model
// transaction and the axis formatter both read from a single instance, so they stay consistent
// even while Compose recomposes with a new interval before the model is rebuilt.
@Immutable
private class ChartData(
    val candles: List<Candle>,
    val interval: Interval,
    private val firstIndex: Int,
) {
    // Absolute candle indexes keep a single x unit per candle across interval changes.
    val xValues: List<Double> = candles.indices.map { (firstIndex + it).toDouble() }

    // Vico forbids a blank label, so out-of-range values fall back to the nearest rendered candle.
    fun formatX(value: Double): String {
        val index = (value.toInt() - firstIndex).coerceIn(candles.indices)
        return formatChartTimestamp(candles[index].openTime.toEpochMilliseconds(), interval)
    }
}

/**
 * Pads the visible candles' low/high range equally on both sides, so the candle band's midpoint
 * stays at the plot's vertical center and wicks never touch the layer edges. Unlike
 * [CartesianLayerRangeProvider.auto], it never pins the minimum to zero, and because the model
 * contains only the viewport it rescales as the window pans and zooms.
 */
internal object PaddedPriceRange : CartesianLayerRangeProvider {
    override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double =
        minY - padding(minY, maxY)

    override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double =
        maxY + padding(minY, maxY)

    private fun padding(minY: Double, maxY: Double): Double {
        val span = (maxY - minY).takeIf { it > 0.0 } ?: 1.0
        return maxOf(span * PRICE_RANGE_PADDING_FRACTION, MIN_PRICE_RANGE_PADDING)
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
    // Vico derives the price range from the model, so the model holds only the candles inside
    // the viewport. Panning or zooming re-slices it, which makes the padded range provider fit
    // the axis to exactly what is on screen and keep the band vertically centered.
    val viewportState = remember { mutableStateOf<CandleViewport?>(null) }
    val stickToEnd = remember { mutableStateOf(true) }
    LaunchedEffect(interval) {
        viewportState.value = null
        stickToEnd.value = true
    }
    LaunchedEffect(candles.size) {
        if (stickToEnd.value) {
            viewportState.value =
                CandleViewport.atEnd(
                    total = candles.size,
                    count = viewportState.value?.count ?: CandleViewport.DEFAULT_COUNT,
                )
        }
    }
    val viewport = viewportState.value ?: CandleViewport.atEnd(candles.size)
    val visibleCount = viewport.visibleCount(candles.size)
    val startIndex = viewport.startIndex(candles.size)
    val latestCandleCount = rememberUpdatedState(candles.size)
    val controller =
        remember { CandleChartViewportController(viewportState, stickToEnd, latestCandleCount) }
    val chartData = remember(candles, startIndex, visibleCount, interval) {
        ChartData(
            candles = candles.subList(startIndex, startIndex + visibleCount),
            interval = interval,
            firstIndex = startIndex,
        )
    }
    Box(modifier = modifier.candleChartGestures(controller)) {
        CandleChartPlot(chartData, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun CandleChartPlot(chartData: ChartData, modifier: Modifier) {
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
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberCandlestickCartesianLayer(
                candleProvider = CandlestickCartesianLayer.CandleProvider.absolute(
                    bullish = CandlestickCartesianLayer.Candle(rememberLineComponent(Fill(BuyGreen), CANDLE_WIDTH_DP.dp)),
                    neutral = CandlestickCartesianLayer.Candle(rememberLineComponent(Fill(SecondaryText), CANDLE_WIDTH_DP.dp)),
                    bearish = CandlestickCartesianLayer.Candle(rememberLineComponent(Fill(SellRed), CANDLE_WIDTH_DP.dp)),
                ),
                rangeProvider = PaddedPriceRange,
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
        modifier = modifier,
        // The viewport gesture re-slices the model, so Vico's own scroll and zoom would only
        // fight it and keep the price range pinned to the full history.
        scrollState = rememberVicoScrollState(scrollEnabled = false),
        zoomState = rememberVicoZoomState(zoomEnabled = false, initialZoom = Zoom.Content),
        animationSpec = null,
        initialAnimationSpec = null,
    )
}

private fun Modifier.candleChartGestures(
    controller: CandleChartViewportController,
): Modifier =
    pointerInput(controller) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val widthPx = size.width.toFloat()
            var handling = true
            var pastSlop = false
            var accumulatedPan = Offset.Zero
            var accumulatedZoom = 1f
            while (handling) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val pressedCount = event.changes.count { it.pressed }
                if (pressedCount == 0) {
                    handling = false
                } else {
                    val pan = event.calculatePan()
                    val zoom = event.calculateZoom()
                    if (!pastSlop) {
                        accumulatedPan += pan
                        accumulatedZoom *= zoom
                        val panSlop = accumulatedPan.getDistance() > viewConfiguration.touchSlop
                        val zoomSlop =
                            abs(1f - accumulatedZoom) *
                                event.calculateCentroidSize(useCurrent = false) >
                                viewConfiguration.touchSlop
                        if (panSlop || zoomSlop) {
                            // Vertical drags belong to the parent scroll container.
                            pastSlop =
                                pressedCount > 1 || abs(accumulatedPan.x) > abs(accumulatedPan.y)
                            handling = pastSlop
                        }
                    }
                    if (handling && pastSlop) {
                        controller.transform(event, pan, zoom, widthPx)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            }
        }
    }

private class CandleChartViewportController(
    private val viewport: MutableState<CandleViewport?>,
    private val stickToEnd: MutableState<Boolean>,
    private val candleCount: State<Int>,
) {
    fun transform(event: PointerEvent, pan: Offset, zoom: Float, widthPx: Float) {
        val centroid = event.calculateCentroid(useCurrent = false)
        if (centroid == Offset.Unspecified || widthPx <= 0f) return
        val total = candleCount.value
        val window = viewport.value ?: CandleViewport.atEnd(total)
        val displayed = window.visibleCount(total)
        val next =
            window.transformed(
                dragCandles = pan.x / (widthPx / displayed),
                zoom = zoom,
                anchorFraction = centroid.x / widthPx,
                total = total,
            )
        viewport.value = next
        stickToEnd.value = next.first >= total - next.visibleCount(total) - STICK_TO_END_TOLERANCE
    }
}

