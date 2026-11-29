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
import androidx.compose.ui.unit.Dp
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
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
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
import kotlin.math.abs
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval
import org.trading.project.ui.market.chart.CandleDirection
import org.trading.project.ui.market.chart.ChartSeries
import org.trading.project.ui.market.chart.ChartWindow
import org.trading.project.ui.market.chart.DateAxisItemPlacer
import org.trading.project.ui.market.chart.formatPriceAxis
import org.trading.project.ui.market.chart.formatVolumeAxis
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

@Immutable
private class ChartAxes(
    val line: Fill,
    val guideline: Fill,
    val labelStyle: TextStyle,
)

/** The bullish, bearish and neutral components both panes draw with, at the pane's bar width. */
@Immutable
private class DirectionComponents(
    val bullish: LineComponent,
    val bearish: LineComponent,
    val neutral: LineComponent,
)

@Composable
private fun rememberDirectionComponents(thickness: Dp): DirectionComponents {
    val bullish = rememberLineComponent(Fill(BuyGreen), thickness)
    val bearish = rememberLineComponent(Fill(SellRed), thickness)
    val neutral = rememberLineComponent(Fill(SecondaryText), thickness)
    return remember(bullish, bearish, neutral) { DirectionComponents(bullish, bearish, neutral) }
}

/** One x unit is one candle open time, so the step is the interval rather than a data gap. */
@Composable
private fun rememberCandleXStep(interval: Interval): (CartesianChartModel, Double, Double) -> Double {
    val step = interval.durationMillis.toDouble()
    return remember(step) {
        { _: CartesianChartModel, _: Double, _: Double -> step }
    }
}

@Composable
private fun rememberChartAxes(): ChartAxes = remember {
    ChartAxes(
        line = Fill(SecondaryText.copy(alpha = 0.5f)),
        guideline = Fill(SecondaryText.copy(alpha = 0.2f)),
        labelStyle = TextStyle(color = SecondaryText, fontSize = 10.sp),
    )
}

/**
 * Colours each volume bar by its candle's direction. The series is the whole history, so a bar's
 * colour is looked up by its x value (the candle's open time) and cannot be offset by the window.
 * A single series is used deliberately: Vico sizes a grouped column collection from the series
 * count, so splitting the bars into one series per colour would change the column width and break
 * alignment with the candles above.
 */
@Immutable
private class CandleVolumeColumns(
    private val bullish: LineComponent,
    private val bearish: LineComponent,
    private val neutral: LineComponent,
    private val series: ChartSeries,
) : ColumnCartesianLayer.ColumnProvider {
    override fun getColumn(
        entry: ColumnCartesianLayerModel.Entry,
        extraStore: ExtraStore,
    ): LineComponent = when (series.directionAt(entry.x)) {
        CandleDirection.BULLISH -> bullish
        CandleDirection.BEARISH -> bearish
        CandleDirection.NEUTRAL -> neutral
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
    // The series carries the absolute candle times; the window only decides which candles feed
    // Vico's y range. Panning or zooming re-slices the window, so the price axis stays fitted to
    // exactly what is on screen for both panes.
    val series = remember(candles, interval) { ChartSeries(candles, interval) }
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
    val window = remember(series, startIndex, visibleCount) {
        series.window(startIndex = startIndex, count = visibleCount)
    }
    Box(modifier = modifier.candleChartGestures(controller)) {
        Column {
            PricePane(window, series, modifier = Modifier.fillMaxWidth().weight(1f))
            VolumePane(
                window,
                series,
                modifier = Modifier.fillMaxWidth().height(VOLUME_PANE_HEIGHT_DP.dp),
            )
        }
    }
}

@Composable
private fun PricePane(window: ChartWindow, series: ChartSeries, modifier: Modifier) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(window) {
        modelProducer.runTransaction {
            candlestickModel(
                x = window.x,
                opening = window.opening,
                closing = window.closing,
                low = window.low,
                high = window.high,
            )
            extras { extraStore -> extraStore.putChartPriceScale(window.priceScale.forVico()) }
        }
    }
    val axes = rememberChartAxes()
    val axisLabel = rememberClampedAxisLabel(axes.labelStyle)
    val priceFormatter = remember {
        CartesianValueFormatter { _, value, _ -> formatPriceAxis(value) }
    }
    val xStep = rememberCandleXStep(series.interval)
    val colors = rememberDirectionComponents(CANDLE_WIDTH_DP.dp)
    Box(modifier = modifier) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberCandlestickCartesianLayer(
                    candleProvider = CandlestickCartesianLayer.CandleProvider.absolute(
                        bullish = CandlestickCartesianLayer.Candle(colors.bullish),
                        neutral = CandlestickCartesianLayer.Candle(colors.neutral),
                        bearish = CandlestickCartesianLayer.Candle(colors.bearish),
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
                getXStep = xStep,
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

/** The volume pane's date-axis placer and the two value formatters its axes read. */
@Immutable
private class VolumeAxisSpec(
    val placer: DateAxisItemPlacer,
    val dateFormatter: CartesianValueFormatter,
    val volumeFormatter: CartesianValueFormatter,
)

@Composable
private fun rememberVolumeAxisSpec(interval: Interval): VolumeAxisSpec {
    val placer = remember(interval) { DateAxisItemPlacer(interval) }
    val dateFormatter = remember(placer) {
        CartesianValueFormatter { _, value, _ -> placer.format(value) }
    }
    val volumeFormatter = remember {
        CartesianValueFormatter { _, value, _ -> formatVolumeAxis(value) }
    }
    return remember(placer, dateFormatter, volumeFormatter) {
        VolumeAxisSpec(placer = placer, dateFormatter = dateFormatter, volumeFormatter = volumeFormatter)
    }
}

@Composable
private fun VolumePane(window: ChartWindow, chartSeries: ChartSeries, modifier: Modifier) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(window) {
        modelProducer.runTransaction {
            columnModel {
                series(x = window.x, y = window.volume)
            }
        }
    }
    val colors = rememberDirectionComponents(CANDLE_WIDTH_DP.dp)
    val columns = remember(chartSeries, colors) {
        CandleVolumeColumns(
            bullish = colors.bullish,
            bearish = colors.bearish,
            neutral = colors.neutral,
            series = chartSeries,
        )
    }
    Box(modifier = modifier) {
        VolumeChartHost(
            modelProducer = modelProducer,
            columns = columns,
            axisSpec = rememberVolumeAxisSpec(chartSeries.interval),
            xStep = rememberCandleXStep(chartSeries.interval),
        )
        Text(
            text = "Volume (BTC)",
            color = SecondaryText,
            fontSize = 9.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 2.dp),
        )
    }
}

@Composable
private fun VolumeChartHost(
    modelProducer: CartesianChartModelProducer,
    columns: CandleVolumeColumns,
    axisSpec: VolumeAxisSpec,
    xStep: (CartesianChartModel, Double, Double) -> Double,
) {
    val axes = rememberChartAxes()
    val axisLabel = rememberClampedAxisLabel(axes.labelStyle)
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
                valueFormatter = axisSpec.dateFormatter,
                tick = rememberAxisTickComponent(axes.line),
                guideline = rememberAxisGuidelineComponent(axes.guideline),
                itemPlacer = axisSpec.placer,
            ),
            endAxis = VerticalAxis.rememberEnd(
                line = rememberAxisLineComponent(axes.line),
                label = axisLabel,
                valueFormatter = axisSpec.volumeFormatter,
                tick = rememberAxisTickComponent(axes.line),
                guideline = rememberAxisGuidelineComponent(axes.guideline),
                size = BaseAxis.Size.Fixed(AXIS_WIDTH_DP.dp),
            ),
            getXStep = xStep,
        ),
        modelProducer = modelProducer,
        modifier = Modifier.fillMaxSize(),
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
