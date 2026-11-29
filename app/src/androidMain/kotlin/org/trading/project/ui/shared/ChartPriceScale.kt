package org.trading.project.ui.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import com.patrykandpatrick.vico.compose.common.data.MutableExtraStore
import org.trading.project.domain.math.PriceAxisScale

/**
 * A [PriceAxisScale] expressed in the [Double]s Vico draws with, converted once per model so the
 * draw and measure passes never touch [org.trading.project.domain.model.Decimal].
 */
internal class VicoPriceScale(
    val min: Double,
    val max: Double,
    val step: Double,
    val decimals: Int,
)

internal val VicoPriceScaleKey = ExtraStore.Key<VicoPriceScale>()

internal fun PriceAxisScale.forVico(): VicoPriceScale =
    VicoPriceScale(
        min = min.toPlainString().toDouble(),
        max = max.toPlainString().toDouble(),
        step = step.toPlainString().toDouble(),
        decimals = decimals,
    )

internal fun MutableExtraStore.putChartPriceScale(scale: VicoPriceScale) {
    this[VicoPriceScaleKey] = scale
}

/**
 * Returns the bounds the model published instead of Vico's default range, which pins the minimum
 * to zero and keeps the axis on the full history. Both the range and the labels read the same
 * scale, so they cannot disagree. Without a published scale (the first frame) the previous
 * padded range is used.
 *
 * Both the candle chart's panes use this: the price pane publishes the visible bucket's price
 * bounds, the volume pane a zero-based scale for the same bucket. Each chart has its own model
 * extras, so the shared key never mixes them.
 */
internal object SnappedPriceRange : CartesianLayerRangeProvider {
    override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double =
        extraStore.getOrNull(VicoPriceScaleKey)?.min ?: (minY - padding(minY, maxY))

    override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double =
        extraStore.getOrNull(VicoPriceScaleKey)?.max ?: (maxY + padding(minY, maxY))

    private fun padding(minY: Double, maxY: Double): Double {
        val span = (maxY - minY).takeIf { it > 0.0 } ?: 1.0
        return maxOf(span * FALLBACK_PADDING_FRACTION, FALLBACK_MIN_PADDING)
    }
}

/**
 * Labels the axis at multiples of the step the model published. Vico still fits the labels to the
 * axis height by multiplying the step and keeps its margins and tick handling; only the default
 * magnitude-based step is replaced.
 */
@Composable
internal fun rememberPriceStepPlacer(): VerticalAxis.ItemPlacer = remember {
    VerticalAxis.ItemPlacer.step(
        step = { extraStore -> extraStore.getOrNull(VicoPriceScaleKey)?.step },
    )
}

private const val FALLBACK_PADDING_FRACTION = 0.04
private const val FALLBACK_MIN_PADDING = 0.01
