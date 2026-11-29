package org.trading.project.ui.market.chart

import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.layer.CartesianLayerDimensions
import kotlin.math.roundToLong
import kotlinx.datetime.TimeZone
import org.trading.project.domain.model.Interval

/**
 * Places [DateAxisTicks] on the volume pane's bottom axis.
 *
 * The placer deliberately reports no first or last label value: Vico turns those into
 * unscalable layer padding, which would make this pane scale its x axis differently from the price
 * pane above and shift the volume bars off their candles. Labels near an edge are inset by half a
 * label width instead, so they are drawn whole without reserving layer padding.
 */
internal class DateAxisItemPlacer(
    private val interval: Interval,
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) : HorizontalAxis.ItemPlacer {
    private var labelTexts: Map<Long, String> = emptyMap()

    /** The text for a label the axis is drawing; values outside the last tick list are formatted directly. */
    fun format(value: Double): String {
        val millis = value.roundToLong()
        return labelTexts[millis] ?: DateAxisTicks.formatText(millis, interval, timeZone)
    }

    override fun getLabelValues(
        context: CartesianDrawingContext,
        visibleXRange: ClosedFloatingPointRange<Double>,
        fullXRange: ClosedFloatingPointRange<Double>,
        maxLabelWidth: Float,
    ): List<Double> {
        val plotWidth = context.layerBounds.width
        val xSpacing = context.layerDimensions.xSpacing
        val budget = maxLabelWidth + DateAxisTicks.LABEL_GAP_PX
        val stride = DateAxisTicks.strideCandles(budget, xSpacing, interval)
        val xStep = context.ranges.xStep
        val pxPerMillis = if (xStep > 0.0) xSpacing / xStep.toFloat() else 0f
        val startMillis = visibleXRange.start.roundToLong()
        val endMillis = visibleXRange.endInclusive.roundToLong()
        val labels = DateAxisTicks.labels(startMillis, endMillis, interval, stride, timeZone)
        val halfLabelWidth = maxLabelWidth / 2f
        val fullyVisible = labels.filter { tick ->
            val px = (tick.xMillis - visibleXRange.start).toFloat() * pxPerMillis
            px >= halfLabelWidth && px <= plotWidth - halfLabelWidth
        }
        // No label fits whole: draw the tick nearest the plot centre alone, so two edge labels
        // never overlap and nothing is clipped.
        val shown = fullyVisible.ifEmpty {
            val centreMillis = startMillis + (endMillis - startMillis) / 2
            val xMillis = DateAxisTicks.nearestTick(centreMillis, interval, stride)
            listOf(DateAxisTick(xMillis, DateAxisTicks.formatText(xMillis, interval, timeZone)))
        }
        labelTexts = shown.associate { it.xMillis to it.text }
        return shown.map { it.xMillis.toDouble() }
    }

    override fun getWidthMeasurementLabelValues(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        fullXRange: ClosedFloatingPointRange<Double>,
    ): List<Double> = listOf(fullXRange.endInclusive)

    override fun getHeightMeasurementLabelValues(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        fullXRange: ClosedFloatingPointRange<Double>,
        maxLabelWidth: Float,
    ): List<Double> = listOf(context.ranges.minX)

    // Both panes must measure identically; any layer margin here would narrow this pane's plot
    // area and misalign its bars from the candles above.
    override fun getStartLayerMargin(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        tickThickness: Float,
        maxLabelWidth: Float,
    ): Float = 0f

    override fun getEndLayerMargin(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        tickThickness: Float,
        maxLabelWidth: Float,
    ): Float = 0f
}
