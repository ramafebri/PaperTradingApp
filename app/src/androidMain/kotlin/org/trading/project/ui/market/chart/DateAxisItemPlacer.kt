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

    /** The text for a label the axis is drawing; values outside the last tick list stay short. */
    fun format(value: Double): String {
        val millis = value.roundToLong()
        return labelTexts[millis]
            ?: DateAxisTicks.formatText(millis, interval, timeZone, includeYear = false)
    }

    override fun getLabelValues(
        context: CartesianDrawingContext,
        visibleXRange: ClosedFloatingPointRange<Double>,
        fullXRange: ClosedFloatingPointRange<Double>,
        maxLabelWidth: Float,
    ): List<Double> {
        val plotWidth = context.layerBounds.width
        val xStep = context.ranges.xStep
        val pxPerMillis =
            if (xStep > 0.0) context.layerDimensions.xSpacing / xStep.toFloat() else 0f
        val labels = DateAxisTicks.labels(
            startMillis = visibleXRange.start.roundToLong(),
            endMillis = visibleXRange.endInclusive.roundToLong(),
            interval = interval,
            maxLabels = DateAxisTicks.maxLabels(plotWidth, maxLabelWidth),
            timeZone = timeZone,
        )
        val halfLabelWidth = maxLabelWidth / 2f
        val fullyVisible = labels.filter { tick ->
            val px = (tick.xMillis - visibleXRange.start).toFloat() * pxPerMillis
            px >= halfLabelWidth && px <= plotWidth - halfLabelWidth
        }
        val shown = if (fullyVisible.size >= DateAxisTicks.MIN_LABELS) fullyVisible else labels
        labelTexts = shown.associate { it.xMillis to it.text }
        return shown.map { it.xMillis.toDouble() }
    }

    override fun getWidthMeasurementLabelValues(
        context: CartesianMeasuringContext,
        layerDimensions: CartesianLayerDimensions,
        fullXRange: ClosedFloatingPointRange<Double>,
    ): List<Double> =
        DateAxisTicks
            .labels(
                startMillis = fullXRange.start.roundToLong(),
                endMillis = fullXRange.endInclusive.roundToLong(),
                interval = interval,
                maxLabels = DateAxisTicks.MAX_LABELS,
                timeZone = timeZone,
            )
            .map { it.xMillis.toDouble() }
            .ifEmpty { listOf(fullXRange.endInclusive) }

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
