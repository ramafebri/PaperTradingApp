package org.trading.project.ui.portfolio

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.common.Fill
import java.util.Locale
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.math.PriceAxisScale
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.math.priceAxisScale
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquitySeries
import org.trading.project.domain.model.Valuation
import org.trading.project.ui.shared.SnappedPriceRange
import org.trading.project.ui.shared.StatusBanner
import org.trading.project.ui.shared.TradingCard
import org.trading.project.ui.shared.forVico
import org.trading.project.ui.shared.putChartPriceScale
import org.trading.project.ui.shared.rememberClampedAxisLabel
import org.trading.project.ui.shared.rememberPriceStepPlacer
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

private val CHART_HEIGHT = 220.dp
private const val INTRADAY_LABEL_SPAN_MS = 24L * 60 * 60 * 1000
private val LIVE_POINT_INTERVAL = 5.seconds

@Immutable
private data class LiveEquityPoint(val atEpochMs: Long, val totalEquity: Decimal)

@Composable
fun TotalEquityCard(series: EquitySeries, valuation: Valuation?) {
    val currentTotal = valuation?.total
    val livePoint = if (valuation is Valuation.Live) rememberLiveEquityPoint(currentTotal) else null
    val pointCount = series.points.size + if (livePoint != null) 1 else 0
    TradingCard(modifier = Modifier.fillMaxWidth()) {
        Text("Total Equity", color = SecondaryText)
        Text(
            valuationHeadline(valuation),
            style = MaterialTheme.typography.titleLarge,
            color = totalEquityColor(series, currentTotal, live = valuation is Valuation.Live),
        )
        if (pointCount < 2) {
            StatusBanner("Equity history builds up as the app records daily points")
        } else {
            EquityLineChart(series, livePoint, modifier = Modifier.fillMaxWidth().height(CHART_HEIGHT))
        }
    }
}

@Composable
private fun totalEquityColor(series: EquitySeries, currentTotal: Decimal?, live: Boolean) = when {
    !live -> MaterialTheme.colorScheme.onSurface
    yearToDateChange(series, currentTotal)?.isNegative() == true -> SellRed
    yearToDateChange(series, currentTotal)?.isNegative() == false -> BuyGreen
    else -> MaterialTheme.colorScheme.onSurface
}

private fun yearToDateChange(series: EquitySeries, currentTotal: Decimal?): Decimal? {
    val current = currentTotal ?: return null
    val baseline = series.points.firstOrNull()?.totalEquity ?: return null
    return current - baseline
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
    val chartData = remember(series.points, livePoint) { buildEquityChartData(series, livePoint) }

    LaunchedEffect(chartData) {
        modelProducer.runTransaction {
            lineModel {
                series(
                    x = chartData.x,
                    y = chartData.y.map { it.toPlainString().toDouble() },
                )
            }
            extras { extraStore -> extraStore.putChartPriceScale(chartData.scale.forVico()) }
        }
    }

    val includeTimeInLabels = remember(chartData) {
        val xs = chartData.x
        xs.size >= 2 && xs.last() - xs.first() < INTRADAY_LABEL_SPAN_MS
    }
    val axisColor = SecondaryText.copy(alpha = 0.5f)
    val gridColor = SecondaryText.copy(alpha = 0.2f)
    val dateFormatter = remember(includeTimeInLabels) {
        CartesianValueFormatter { _, value, _ -> formatEquityDate(value.toLong(), includeTimeInLabels) }
    }
    val equityFormatter = remember(chartData) {
        val decimals = chartData.scale.decimals
        CartesianValueFormatter { _, value, _ ->
            String.format(Locale.US, "\$%,.${decimals}f", value)
        }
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
                rangeProvider = SnappedPriceRange,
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
                itemPlacer = rememberPriceStepPlacer(),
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

@Immutable
private class EquityChartData(
    val x: List<Long>,
    val y: List<Decimal>,
    val scale: PriceAxisScale,
)

private fun buildEquityChartData(series: EquitySeries, livePoint: LiveEquityPoint?): EquityChartData {
    val historicalX = series.points.map { it.at.toEpochMilliseconds() }
    val historicalY = series.points.map { it.totalEquity }
    val x: List<Long>
    val y: List<Decimal>
    if (livePoint != null) {
        val lastX = historicalX.lastOrNull()
        val liveX = if (lastX == null) livePoint.atEpochMs else maxOf(livePoint.atEpochMs, lastX + 1)
        x = historicalX + liveX
        y = historicalY + livePoint.totalEquity
    } else {
        x = historicalX
        y = historicalY
    }
    return EquityChartData(
        x = x,
        y = y,
        scale = priceAxisScale(
            low = y.minOf { it },
            high = y.maxOf { it },
            minimum = Decimal.ZERO,
        ),
    )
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
