package org.trading.project.ui.market.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.TextComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import org.trading.project.ui.shared.rememberClampedAxisLabel
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

/** Every bar is the same width so a volume bar and its candle body line up. */
internal const val CANDLE_WIDTH_DP = 8f

/** Space between neighbouring bars; with the width it sets the x spacing of both panes. */
internal const val BAR_SPACING_DP = 4f

/** The price and volume panes both pin their end axis to this width. */
internal const val AXIS_WIDTH_DP = 64

/**
 * The colours, widths and axis components the two panes and the window publisher share.
 *
 * Both panes are separate Vico charts that must measure identically: the same bar width, the same
 * spacing, and an end axis of the same width. Keeping them in one object is what makes that a fact
 * rather than a convention.
 */
@Immutable
internal class ChartStyle(
    val barWidth: Dp,
    val barGap: Dp,
    val axisWidth: Dp,
    val axisLine: Fill,
    val guideline: Fill,
    val axisLabel: TextComponent,
    val bullish: LineComponent,
    val bearish: LineComponent,
    val neutral: LineComponent,
)

@Composable
internal fun rememberChartStyle(): ChartStyle {
    val barWidth = CANDLE_WIDTH_DP.dp
    val bullish = rememberLineComponent(Fill(BuyGreen), barWidth)
    val bearish = rememberLineComponent(Fill(SellRed), barWidth)
    val neutral = rememberLineComponent(Fill(SecondaryText), barWidth)
    val axisLabelStyle = remember { TextStyle(color = SecondaryText, fontSize = 10.sp) }
    val axisLabel = rememberClampedAxisLabel(axisLabelStyle)
    val axisLine = remember { Fill(SecondaryText.copy(alpha = 0.5f)) }
    val guideline = remember { Fill(SecondaryText.copy(alpha = 0.2f)) }
    return remember(bullish, bearish, neutral, axisLabel, axisLine, guideline) {
        ChartStyle(
            barWidth = CANDLE_WIDTH_DP.dp,
            barGap = BAR_SPACING_DP.dp,
            axisWidth = AXIS_WIDTH_DP.dp,
            axisLine = axisLine,
            guideline = guideline,
            axisLabel = axisLabel,
            bullish = bullish,
            bearish = bearish,
            neutral = neutral,
        )
    }
}
