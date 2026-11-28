package org.trading.project.ui.market

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import com.patrykandpatrick.vico.compose.cartesian.axis.BaseAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisTickComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.candlestickModel
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.layer.CandlestickCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.absolute
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberCandlestickCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import java.util.Locale
import kotlin.math.abs
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.math.PriceAxisScale
import org.trading.project.domain.math.priceAxisScale
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval
import org.trading.project.ui.shared.SnappedPriceRange
import org.trading.project.ui.shared.forVico
import org.trading.project.ui.shared.putChartPriceScale
import org.trading.project.ui.shared.rememberClampedAxisLabel
import org.trading.project.ui.shared.rememberPriceStepPlacer
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

/** Height reserved for the price and volume panes, excluding the date axis. */
internal const val CANDLE_CHART_HEIGHT_DP = 296

private const val STICK_TO_END_TOLERANCE = 0.5f
private const val CANDLE_WIDTH_DP = 8f
private const val BAR_SPACING_DP = 4f
private const val VOLUME_PANE_HEIGHT_DP = 64

// The price and volume panes are separate charts that must measure identically, otherwise the
// same visible slice maps to different candles in each. Both therefore use the same bar width,
// the same spacing, and an end axis pinned to this width. Do not change one pane without the other.
private const val AXIS_WIDTH_DP = 64

private fun formatChartTimestamp(epochMillis: Long, interval: Interval): String {
    val dateTime = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault())
    val month = dateTime.month.ordinal + 1
    return when (interval) {
        Interval.ONE_MONTH -> String.format(Locale.US, "%02d/%d", month, dateTime.year)
        Interval.ONE_WEEK -> String.format(Locale.US, "%02d/%02d/%d", month, dateTime.day, dateTime.year)
        else -> String.format(
            Locale.US,
            "%d-%02d-%02d %02d:%02d",
            dateTime.year,
            month,
            dateTime.day,
            dateTime.hour,
            dateTime.minute,
        )
    }
}

private fun formatBtcAxis(value: Double): String = when {
    abs(value) >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000)
    abs(value) >= 1_000 -> String.format(Locale.US, "%.1fK", value / 1_000)
    abs(value) >= 10 -> String.format(Locale.US, "%.0f", value)
    else -> String.format(Locale.US, "%.2f", value)
}

private enum class CandleDirection { BULLISH, BEARISH, NEUTRAL }

@Immutable
private class ChartAxes(
    val line: Fill,
    val guideline: Fill,
    val labelStyle: TextStyle,
)

@Composable
private fun rememberChartAxes(): ChartAxes = remember {
    ChartAxes(
        line = Fill(SecondaryText.copy(alpha = 0.5f)),
        guideline = Fill(SecondaryText.copy(alpha = 0.2f)),
        labelStyle = TextStyle(color = SecondaryText, fontSize = 10.sp),
    )
}

// Immutable snapshot of the candles the chart currently renders. The candles are the visible
// viewport only, so Vico's intrinsic y-range covers exactly what is on screen. The model
// transactions and the axis formatter both read from a single instance, so they stay consistent
// even while Compose recomposes with a new interval before the models are rebuilt.
@Immutable
private class ChartData(
    val candles: List<Candle>,
    val interval: Interval,
    private val firstIndex: Int,
) {
    // Absolute candle indexes keep a single x unit per candle across interval changes.
    val xValues: List<Double> = candles.indices.map { (firstIndex + it).toDouble() }
    val volumes: List<Double> = candles.map { it.volume.toPlainString().toDouble() }
    val directions: List<CandleDirection> = candles.map { candle ->
        when {
            candle.close > candle.open -> CandleDirection.BULLISH
            candle.close < candle.open -> CandleDirection.BEARISH
            else -> CandleDirection.NEUTRAL
        }
    }

    // Fitted to the visible window only, so the axis rescales as the viewport pans and zooms.
    val priceScale: PriceAxisScale = priceAxisScale(
        low = candles.minOf { it.low },
        high = candles.maxOf { it.high },
    )

    // Vico forbids a blank label, so out-of-range values fall back to the nearest rendered candle.
    fun formatX(value: Double): String {
        val index = (value.toInt() - firstIndex).coerceIn(candles.indices)
        return formatChartTimestamp(candles[index].openTime.toEpochMilliseconds(), interval)
    }
}

/**
 * Colours each volume bar by its candle's direction. A single series is used deliberately: Vico
 * sizes a grouped column collection from the series count, so splitting the bars into one series
 * per colour would change the column width and break alignment with the candles above.
 */
@Immutable
private class CandleVolumeColumns(
    private val bullish: LineComponent,
    private val bearish: LineComponent,
    private val neutral: LineComponent,
    private val directions: List<CandleDirection>,
) : ColumnCartesianLayer.ColumnProvider {
    override fun getColumn(
        entry: ColumnCartesianLayerModel.Entry,
        extraStore: ExtraStore,
    ): LineComponent = when (directions.getOrNull(entry.x.toInt())) {
        CandleDirection.BULLISH -> bullish
        CandleDirection.BEARISH -> bearish
        CandleDirection.NEUTRAL, null -> neutral
    }

    override fun getWidestSeriesColumn(
        seriesKey: Any,
        seriesIndex: Int,
        extraStore: ExtraStore,
    ): LineComponent = bullish
}

@Composable
internal fun CandleChart(candles: List<Candle>, interval: Interval, modifier: Modifier = Modifier) {
    if (candles.isEmpty()) {
        // Keep the chart's space reserved so the layout doesn't jump; the loading
        // overlay or error banner communicates the state instead.
        Box(modifier = modifier)
        return
    }
    // Vico derives the price range from the model, so the model holds only the candles inside
    // the viewport. Panning or zooming re-slices it, which makes the range provider fit the axis
    // to exactly what is on screen for both panes.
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
        Column {
            PricePane(chartData, modifier = Modifier.fillMaxWidth().weight(1f))
            VolumePane(
                chartData,
                modifier = Modifier.fillMaxWidth().height(VOLUME_PANE_HEIGHT_DP.dp),
            )
        }
    }
}

@Composable
private fun PricePane(chartData: ChartData, modifier: Modifier) {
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
            extras { extraStore -> extraStore.putChartPriceScale(chartData.priceScale.forVico()) }
        }
    }
    val axes = rememberChartAxes()
    val axisLabel = rememberClampedAxisLabel(axes.labelStyle)
    val priceFormatter = remember {
        CartesianValueFormatter { _, value, _ -> String.format(Locale.US, "%,.2f", value) }
    }
    val candleWidth = CANDLE_WIDTH_DP.dp
    val bullish = rememberLineComponent(Fill(BuyGreen), candleWidth)
    val bearish = rememberLineComponent(Fill(SellRed), candleWidth)
    val neutral = rememberLineComponent(Fill(SecondaryText), candleWidth)
    Box(modifier = modifier) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberCandlestickCartesianLayer(
                    candleProvider = CandlestickCartesianLayer.CandleProvider.absolute(
                        bullish = CandlestickCartesianLayer.Candle(bullish),
                        neutral = CandlestickCartesianLayer.Candle(neutral),
                        bearish = CandlestickCartesianLayer.Candle(bearish),
                    ),
                    candleSpacing = BAR_SPACING_DP.dp,
                    rangeProvider = SnappedPriceRange,
                ),
                bottomAxis = null,
                endAxis = VerticalAxis.rememberEnd(
                    line = rememberAxisLineComponent(axes.line),
                    label = axisLabel,
                    valueFormatter = priceFormatter,
                    tick = rememberAxisTickComponent(axes.line),
                    guideline = rememberAxisGuidelineComponent(axes.guideline),
                    itemPlacer = rememberPriceStepPlacer(),
                    size = BaseAxis.Size.Fixed(AXIS_WIDTH_DP.dp),
                ),
            ),
            modelProducer = modelProducer,
            modifier = Modifier.fillMaxSize(),
            // The viewport gesture re-slices the model, so Vico's own scroll and zoom would only
            // fight it and keep the price range pinned to the full history.
            scrollState = rememberVicoScrollState(scrollEnabled = false),
            zoomState = rememberVicoZoomState(zoomEnabled = false, initialZoom = Zoom.Content),
            animationSpec = null,
            initialAnimationSpec = null,
        )
    }
}

@Composable
private fun VolumePane(chartData: ChartData, modifier: Modifier) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(chartData) {
        modelProducer.runTransaction {
            columnModel {
                series(x = chartData.xValues, y = chartData.volumes)
            }
        }
    }
    val axes = rememberChartAxes()
    val axisLabel = rememberClampedAxisLabel(axes.labelStyle)
    val dateFormatter = remember(chartData) {
        CartesianValueFormatter { _, value, _ -> chartData.formatX(value) }
    }
    val volumeFormatter = remember {
        CartesianValueFormatter { _, value, _ -> formatBtcAxis(value) }
    }
    val barWidth = CANDLE_WIDTH_DP.dp
    val bullish = rememberLineComponent(Fill(BuyGreen), barWidth)
    val bearish = rememberLineComponent(Fill(SellRed), barWidth)
    val neutral = rememberLineComponent(Fill(SecondaryText), barWidth)
    val columns = remember(chartData.directions, bullish, bearish, neutral) {
        CandleVolumeColumns(
            bullish = bullish,
            bearish = bearish,
            neutral = neutral,
            directions = chartData.directions,
        )
    }
    Box(modifier = modifier) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = columns,
                    columnCollectionSpacing = BAR_SPACING_DP.dp,
                    rangeProvider = remember { CartesianLayerRangeProvider.auto() },
                ),
                bottomAxis = HorizontalAxis.rememberBottom(
                    line = rememberAxisLineComponent(axes.line),
                    label = axisLabel,
                    valueFormatter = dateFormatter,
                    tick = rememberAxisTickComponent(axes.line),
                    guideline = rememberAxisGuidelineComponent(axes.guideline),
                ),
                endAxis = VerticalAxis.rememberEnd(
                    line = rememberAxisLineComponent(axes.line),
                    label = axisLabel,
                    valueFormatter = volumeFormatter,
                    tick = rememberAxisTickComponent(axes.line),
                    guideline = rememberAxisGuidelineComponent(axes.guideline),
                    size = BaseAxis.Size.Fixed(AXIS_WIDTH_DP.dp),
                ),
            ),
            modelProducer = modelProducer,
            modifier = Modifier.fillMaxSize(),
            scrollState = rememberVicoScrollState(scrollEnabled = false),
            zoomState = rememberVicoZoomState(zoomEnabled = false, initialZoom = Zoom.Content),
            animationSpec = null,
            initialAnimationSpec = null,
        )
        Text(
            text = "Volume (BTC)",
            color = SecondaryText,
            fontSize = 9.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 2.dp),
        )
    }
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
