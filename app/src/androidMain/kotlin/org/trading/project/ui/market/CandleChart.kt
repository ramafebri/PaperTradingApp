package org.trading.project.ui.market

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.AutoScrollCondition
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Scroll
import com.patrykandpatrick.vico.compose.cartesian.VicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.VicoZoomState
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.BaseAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisTickComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CandlestickCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerDrawingModelInterpolator
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.CandlestickCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.absolute
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberCandlestickCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import kotlinx.coroutines.flow.distinctUntilChanged
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Interval
import org.trading.project.ui.market.chart.CandleDirection
import org.trading.project.ui.market.chart.CandleViewport
import org.trading.project.ui.market.chart.ChartSeries
import org.trading.project.ui.market.chart.ChartStyle
import org.trading.project.ui.market.chart.ChartWindowPublisher
import org.trading.project.ui.market.chart.DEFAULT_VISIBLE_CANDLES
import org.trading.project.ui.market.chart.DateAxisItemPlacer
import org.trading.project.ui.market.chart.MAX_VISIBLE_CANDLES
import org.trading.project.ui.market.chart.MIN_VISIBLE_CANDLES
import org.trading.project.ui.market.chart.formatPriceAxis
import org.trading.project.ui.market.chart.formatVolumeAxis
import org.trading.project.ui.market.chart.rememberChartStyle
import org.trading.project.ui.shared.SnappedPriceRange
import org.trading.project.ui.shared.rememberPriceStepPlacer
import org.trading.project.ui.theme.SecondaryText

/** Height reserved for the price and volume panes, excluding the date axis. */
internal const val CANDLE_CHART_HEIGHT_DP = 296

private const val VOLUME_PANE_HEIGHT_DP = 64

/** Within this many pixels of the end, new candles keep the viewport pinned to the latest one. */
private const val STICK_TO_END_TOLERANCE_PX = 1f

/**
 * One x unit is one candle open time, so the step is the interval rather than a data gap.
 */
@Composable
private fun rememberCandleXStep(interval: Interval): (CartesianChartModel, Double, Double) -> Double {
    val step = interval.durationMillis.toDouble()
    return remember(step) {
        { _: CartesianChartModel, _: Double, _: Double -> step }
    }
}

/**
 * Colours each volume bar by its candle's direction.
 *
 * The series is the whole history and the lookup is by x (the candle's open time), so a bar cannot
 * be offset by the visible window. A single series is used deliberately: Vico sizes a grouped
 * column collection from the series count, so splitting the bars into one series per colour would
 * change the column width and break alignment with the candles above.
 */
@Immutable
private class CandleVolumeColumns(
    private val style: ChartStyle,
    private val series: ChartSeries,
) : ColumnCartesianLayer.ColumnProvider {
    override fun getColumn(
        entry: ColumnCartesianLayerModel.Entry,
        extraStore: ExtraStore,
    ): LineComponent = when (series.directionAt(entry.x)) {
        CandleDirection.BULLISH -> style.bullish
        CandleDirection.BEARISH -> style.bearish
        CandleDirection.NEUTRAL -> style.neutral
    }

    override fun getWidestSeriesColumn(
        seriesKey: Any,
        seriesIndex: Int,
        extraStore: ExtraStore,
    ): LineComponent = style.bullish
}

/**
 * The candle chart: a price pane, a volume pane, and one viewport.
 *
 * Both panes render the whole series and share one [VicoScrollState] and one [VicoZoomState], so a
 * drag or pinch on either moves them together at Vico's own (sub-pixel) scroll resolution. The y
 * axes fit the visible window through [ChartWindowPublisher], which turns the viewport into a
 * rounded candle bucket and publishes its scales as extras; the model itself is never re-sliced.
 */
@Composable
internal fun CandleChart(candles: List<Candle>, interval: Interval, modifier: Modifier = Modifier) {
    if (candles.isEmpty()) {
        // Keep the chart's space reserved so the layout doesn't jump; the loading
        // overlay or error banner communicates the state instead.
        Box(modifier = modifier)
        return
    }
    val chartSeries = remember(candles, interval) { ChartSeries(candles, interval) }
    val style = rememberChartStyle()
    val viewport = rememberCandleViewport(interval)
    val panes = rememberPaneModels(chartSeries, style)
    val axisWidthPx = with(LocalDensity.current) { style.axisWidth.toPx() }

    // Publishing the bucket also loads the model: the first emission happens after layout, when
    // the plot has a width, and carries the scales of the window the viewport starts on.
    var chartWidthPx by remember { mutableFloatStateOf(0f) }
    val plotWidthPx = (chartWidthPx - axisWidthPx).coerceAtLeast(0f)
    LaunchedEffect(panes.publisher, plotWidthPx) {
        if (plotWidthPx <= 0f) return@LaunchedEffect
        snapshotFlow {
            panes.publisher.rangeFor(
                scrollPx = viewport.scrollState.value,
                zoom = viewport.zoomState.value,
                plotWidthPx = plotWidthPx,
            )
        }
            .distinctUntilChanged()
            .collect { range -> panes.publisher.publish(range) }
    }

    Box(modifier = modifier.onSizeChanged { chartWidthPx = it.width.toFloat() }) {
        Column {
            PricePane(
                series = chartSeries,
                style = style,
                viewport = viewport,
                modelProducer = panes.priceProducer,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            VolumePane(
                series = chartSeries,
                style = style,
                viewport = viewport,
                modelProducer = panes.volumeProducer,
                modifier = Modifier.fillMaxWidth().height(VOLUME_PANE_HEIGHT_DP.dp),
            )
        }
    }
}

/**
 * Both panes share this viewport. New candles keep it pinned to the latest one only when the user
 * was already there: panning back into history must not be undone by the next live tick.
 */
@Composable
private fun rememberCandleViewport(interval: Interval): CandleViewport {
    val atEnd = remember { mutableStateOf(true) }
    val step = interval.durationMillis.toDouble()
    val scrollState = remember(interval) {
        VicoScrollState(
            scrollEnabled = true,
            initialScroll = Scroll.Absolute.End,
            autoScroll = Scroll.Absolute.End,
            autoScrollCondition = AutoScrollCondition { _, _ -> atEnd.value },
            xSnapStep = step,
        )
    }
    val zoomState = remember(interval) {
        VicoZoomState(
            zoomEnabled = true,
            initialZoom = Zoom.x(DEFAULT_VISIBLE_CANDLES * step),
            minZoom = Zoom.max(Zoom.Content, Zoom.x(MAX_VISIBLE_CANDLES * step)),
            maxZoom = Zoom.max(Zoom.Content, Zoom.x(MIN_VISIBLE_CANDLES * step)),
        )
    }
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value to scrollState.maxValue }
            .collect { (value, maxValue) ->
                atEnd.value =
                    maxValue <= STICK_TO_END_TOLERANCE_PX ||
                    value >= maxValue - STICK_TO_END_TOLERANCE_PX
            }
    }
    return remember(scrollState, zoomState) { CandleViewport(scrollState, zoomState) }
}

private class PaneModels(
    val priceProducer: CartesianChartModelProducer,
    val volumeProducer: CartesianChartModelProducer,
    val publisher: ChartWindowPublisher,
)

@Composable
private fun rememberPaneModels(series: ChartSeries, style: ChartStyle): PaneModels {
    val density = LocalDensity.current
    val barWidthPx = with(density) { style.barWidth.toPx() }
    val gapPx = with(density) { style.barGap.toPx() }
    val priceProducer = remember { CartesianChartModelProducer() }
    val volumeProducer = remember { CartesianChartModelProducer() }
    val pricePartial = remember(series) {
        CandlestickCartesianLayerModel.partial(
            x = series.x,
            opening = series.opening,
            closing = series.closing,
            low = series.low,
            high = series.high,
        )
    }
    val volumePartial = remember(series) {
        ColumnCartesianLayerModel.partial {
            series(x = series.x, y = series.volume)
        }
    }
    val publisher = remember(
        series,
        priceProducer,
        volumeProducer,
        pricePartial,
        volumePartial,
        barWidthPx,
        gapPx,
    ) {
        ChartWindowPublisher(
            series = series,
            priceProducer = priceProducer,
            volumeProducer = volumeProducer,
            pricePartial = pricePartial,
            volumePartial = volumePartial,
            barWidthPx = barWidthPx,
            gapPx = gapPx,
        )
    }
    return remember(priceProducer, volumeProducer, publisher) {
        PaneModels(
            priceProducer = priceProducer,
            volumeProducer = volumeProducer,
            publisher = publisher,
        )
    }
}

@Composable
private fun PricePane(
    series: ChartSeries,
    style: ChartStyle,
    viewport: CandleViewport,
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier,
) {
    val interpolator = remember { CartesianLayerDrawingModelInterpolator.candlestick() }
    val priceFormatter = remember {
        CartesianValueFormatter { _, value, _ -> formatPriceAxis(value) }
    }
    val candleProvider = CandlestickCartesianLayer.CandleProvider.absolute(
        bullish = CandlestickCartesianLayer.Candle(style.bullish),
        neutral = CandlestickCartesianLayer.Candle(style.neutral),
        bearish = CandlestickCartesianLayer.Candle(style.bearish),
    )
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberCandlestickCartesianLayer(
                candleProvider = candleProvider,
                candleSpacing = style.barGap,
                rangeProvider = SnappedPriceRange,
                drawingModelInterpolator = interpolator,
            ),
            bottomAxis = null,
            endAxis = VerticalAxis.rememberEnd(
                line = rememberAxisLineComponent(style.axisLine),
                label = style.axisLabel,
                valueFormatter = priceFormatter,
                tick = rememberAxisTickComponent(style.axisLine),
                guideline = rememberAxisGuidelineComponent(style.guideline),
                itemPlacer = rememberPriceStepPlacer(),
                size = BaseAxis.Size.Fixed(style.axisWidth),
            ),
            getXStep = rememberCandleXStep(series.interval),
        ),
        modelProducer = modelProducer,
        modifier = modifier,
        scrollState = viewport.scrollState,
        zoomState = viewport.zoomState,
        animationSpec = null,
        initialAnimationSpec = null,
    )
}

@Composable
private fun VolumePane(
    series: ChartSeries,
    style: ChartStyle,
    viewport: CandleViewport,
    modelProducer: CartesianChartModelProducer,
    modifier: Modifier,
) {
    val columns = remember(style, series) { CandleVolumeColumns(style, series) }
    val dateAxisPlacer = remember(series.interval) { DateAxisItemPlacer(series.interval) }
    val dateFormatter = remember(dateAxisPlacer) {
        CartesianValueFormatter { _, value, _ -> dateAxisPlacer.format(value) }
    }
    val volumeFormatter = remember {
        CartesianValueFormatter { _, value, _ -> formatVolumeAxis(value) }
    }
    Box(modifier = modifier) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = columns,
                    columnCollectionSpacing = style.barGap,
                    rangeProvider = SnappedPriceRange,
                ),
                bottomAxis = HorizontalAxis.rememberBottom(
                    line = rememberAxisLineComponent(style.axisLine),
                    label = style.axisLabel,
                    valueFormatter = dateFormatter,
                    tick = rememberAxisTickComponent(style.axisLine),
                    guideline = rememberAxisGuidelineComponent(style.guideline),
                    itemPlacer = dateAxisPlacer,
                ),
                endAxis = VerticalAxis.rememberEnd(
                    line = rememberAxisLineComponent(style.axisLine),
                    label = style.axisLabel,
                    valueFormatter = volumeFormatter,
                    tick = rememberAxisTickComponent(style.axisLine),
                    guideline = rememberAxisGuidelineComponent(style.guideline),
                    itemPlacer = rememberPriceStepPlacer(),
                    size = BaseAxis.Size.Fixed(style.axisWidth),
                ),
                getXStep = rememberCandleXStep(series.interval),
            ),
            modelProducer = modelProducer,
            modifier = Modifier.fillMaxSize(),
            scrollState = viewport.scrollState,
            zoomState = viewport.zoomState,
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
