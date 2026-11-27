package org.trading.project.ui.portfolio

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Scroll
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisTickComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import java.util.Locale
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquitySeries
import org.trading.project.session.AppUiState
import org.trading.project.ui.shared.StatusBanner
import org.trading.project.ui.shared.TradingCard
import org.trading.project.ui.shared.rememberClampedAxisLabel
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

private val CHART_HEIGHT = 220.dp
private const val INTRADAY_LABEL_SPAN_MS = 24L * 60 * 60 * 1000
private val LIVE_POINT_INTERVAL = 5.seconds

private data class LiveEquityPoint(val atEpochMs: Long, val totalEquity: Decimal)

@Composable
fun TotalEquityCard(state: AppUiState) {
    val series = state.equitySeries
    val livePoint = rememberLiveEquityPoint(state.portfolio?.totalValue)
    val pointCount = series.points.size + if (livePoint != null) 1 else 0
    TradingCard(modifier = Modifier.fillMaxWidth()) {
        Text("Total Equity", color = SecondaryText)
        Text(totalEquityText(state), style = MaterialTheme.typography.titleLarge, color = totalEquityColor(state))
        if (pointCount < 2) {
            StatusBanner("Equity history builds up as the app records daily points")
        } else {
            EquityLineChart(series, livePoint, modifier = Modifier.fillMaxWidth().height(CHART_HEIGHT))
        }
    }
}

private fun totalEquityText(state: AppUiState): String {
    val currentTotal = state.portfolio?.totalValue ?: state.wallet?.totalUsd ?: return "—"
    return TradeMath.displayUsdAmount(currentTotal)
}

@Composable
private fun totalEquityColor(state: AppUiState) = when (yearToDateChange(state)?.isNegative()) {
    true -> SellRed
    false -> BuyGreen
    null -> MaterialTheme.colorScheme.onSurface
}

private fun yearToDateChange(state: AppUiState): Decimal? {
    val currentTotal = state.portfolio?.totalValue ?: state.wallet?.totalUsd ?: return null
    val baseline = state.equitySeries.points.firstOrNull()?.totalEquity ?: return null
    return currentTotal - baseline
}

/**
 * Samples the live value at most once every five seconds. The chart is a
 * historical account-value curve; it must not rebuild on every price tick.
 */
@Composable
private fun rememberLiveEquityPoint(currentValue: Decimal?): LiveEquityPoint? {
    val latest by rememberUpdatedState(currentValue)
    var livePoint by remember {
        mutableStateOf(currentValue?.let { LiveEquityPoint(Clock.System.now().toEpochMilliseconds(), it) })
    }
    LaunchedEffect(Unit) {
        while (true) {
            val value = latest
            if (value != null) {
                livePoint = LiveEquityPoint(Clock.System.now().toEpochMilliseconds(), value)
            }
            delay(LIVE_POINT_INTERVAL)
        }
    }
    return livePoint
}

@Composable
private fun EquityLineChart(series: EquitySeries, livePoint: LiveEquityPoint?, modifier: Modifier) {
    val modelProducer = remember { CartesianChartModelProducer() }
    val chartData = remember(series.points, livePoint) {
        val historicalX = series.points.map { it.at.toEpochMilliseconds() }
        val historicalY = series.points.map { it.totalEquity.toPlainString().toDouble() }
        if (livePoint != null) {
            val lastX = historicalX.lastOrNull()
            val liveX = if (lastX == null) livePoint.atEpochMs else maxOf(livePoint.atEpochMs, lastX + 1)
            (historicalX + liveX) to (historicalY + livePoint.totalEquity.toPlainString().toDouble())
        } else {
            historicalX to historicalY
        }
    }

    LaunchedEffect(chartData) {
        modelProducer.runTransaction {
            lineModel {
                series(x = chartData.first, y = chartData.second)
            }
        }
    }

    val includeTimeInLabels = remember(chartData) {
        val xs = chartData.first
        xs.size >= 2 && xs.last() - xs.first() < INTRADAY_LABEL_SPAN_MS
    }
    val axisColor = SecondaryText.copy(alpha = 0.5f)
    val gridColor = SecondaryText.copy(alpha = 0.2f)
    val dateFormatter = remember(includeTimeInLabels) {
        CartesianValueFormatter { _, value, _ -> formatEquityDate(value.toLong(), includeTimeInLabels) }
    }
    val equityFormatter = remember {
        CartesianValueFormatter { _, value, _ -> formatCompactUsd(value) }
    }
    val axisLabelStyle = remember { TextStyle(color = SecondaryText, fontSize = 10.sp) }
    val bottomAxisLabel = rememberClampedAxisLabel(axisLabelStyle)
    val endAxisLabel = rememberClampedAxisLabel(axisLabelStyle)
    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberLineCartesianLayer(
                lineProvider = LineCartesianLayer.LineProvider.series(
                    LineCartesianLayer.Line(
                        fill = LineCartesianLayer.LineFill.single(Fill(BuyGreen)),
                        areaFill = LineCartesianLayer.AreaFill.single(Fill(BuyGreen.copy(alpha = 0.15f))),
                    ),
                ),
                rangeProvider = PaddedEquityRange,
            ),
            bottomAxis = HorizontalAxis.rememberBottom(
                line = rememberAxisLineComponent(Fill(axisColor)),
                label = bottomAxisLabel,
                valueFormatter = dateFormatter,
                tick = rememberAxisTickComponent(Fill(axisColor)),
                guideline = rememberAxisGuidelineComponent(Fill(gridColor)),
            ),
            endAxis = VerticalAxis.rememberEnd(
                line = rememberAxisLineComponent(Fill(axisColor)),
                label = endAxisLabel,
                valueFormatter = equityFormatter,
                tick = rememberAxisTickComponent(Fill(axisColor)),
                guideline = rememberAxisGuidelineComponent(Fill(gridColor)),
            ),
        ),
        modelProducer = modelProducer,
        modifier = modifier,
        scrollState = rememberVicoScrollState(
            scrollEnabled = false,
            initialScroll = Scroll.Absolute.End,
        ),
        animationSpec = null,
        initialAnimationSpec = null,
    )
}

/**
 * Pads the value range so ordinary account-value moves are readable; the
 * default Vico range pins the minimum to zero. The padding is at least 1% of
 * the account value, which keeps the axis labels meaningful when the curve is
 * almost flat.
 */
private object PaddedEquityRange : CartesianLayerRangeProvider {
    override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double {
        val padded = minY - padding(minY, maxY)
        return if (minY >= 0.0) padded.coerceAtLeast(0.0) else padded
    }

    override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double =
        maxY + padding(minY, maxY)

    private fun padding(minY: Double, maxY: Double): Double {
        val span = (maxY - minY).takeIf { it > 0.0 } ?: 1.0
        val value = maxOf(abs(minY), abs(maxY))
        return maxOf(span * 0.05, value * 0.01, 0.5)
    }
}

private fun formatEquityDate(epochMillis: Long, includeTime: Boolean): String {
    val dateTime = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault())
    val month = dateTime.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    val date = "${dateTime.day} $month"
    if (!includeTime) return date
    val hour = dateTime.hour.toString().padStart(2, '0')
    val minute = dateTime.minute.toString().padStart(2, '0')
    return "$date $hour:$minute"
}

private fun formatCompactUsd(value: Double): String = when {
    abs(value) >= 1_000_000 -> String.format(Locale.US, "$%.1f M", value / 1_000_000)
    abs(value) >= 1_000 -> String.format(Locale.US, "$%.1f K", value / 1_000)
    else -> String.format(Locale.US, "$%.0f", value)
}
