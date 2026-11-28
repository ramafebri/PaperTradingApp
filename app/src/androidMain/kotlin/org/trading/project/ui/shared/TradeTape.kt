package org.trading.project.ui.shared

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.TradeTick
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

private const val TIME_COLUMN_WEIGHT = 0.30f
private const val TRADE_PRICE_COLUMN_WEIGHT = 0.34f
private const val TRADE_AMOUNT_COLUMN_WEIGHT = 0.36f
private const val NO_VALUE = "—"

/**
 * The Market screen tape: the newest aggregate prints first, one row per taker order.
 * Always renders [depth] rows so it matches the order-book panel in height.
 */
@Composable
fun TradeTapePanel(
    trades: List<TradeTick>,
    connected: Boolean,
    depth: Int,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        TradeTapeHeader()
        Spacer(modifier = Modifier.height(8.dp))
        if (!connected) {
            Text(
                text = "Waiting for live trades…",
                color = SecondaryText,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }
        repeat(depth) { index ->
            TradeTapeRow(tick = trades.getOrNull(index))
        }
    }
}

@Composable
private fun TradeTapeHeader() {
    Row(modifier = Modifier.fillMaxWidth()) {
        HeaderLabel("Time", TextAlign.Start, Modifier.weight(TIME_COLUMN_WEIGHT))
        HeaderLabel("Price (USD)", TextAlign.Start, Modifier.weight(TRADE_PRICE_COLUMN_WEIGHT))
        HeaderLabel("Amount (USD)", TextAlign.End, Modifier.weight(TRADE_AMOUNT_COLUMN_WEIGHT))
    }
}

@Composable
private fun HeaderLabel(text: String, textAlign: TextAlign, modifier: Modifier) {
    Text(
        text = text,
        color = SecondaryText,
        style = HEADER_STYLE,
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun TradeTapeRow(tick: TradeTick?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
    ) {
        TapeText(
            text = tick?.let { formatClockTime(it.eventAt) } ?: NO_VALUE,
            color = SecondaryText,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(TIME_COLUMN_WEIGHT),
        )
        TapeText(
            text = tick?.let { TradeMath.displayUsdAmount(it.price) } ?: NO_VALUE,
            color = tick?.sideColor() ?: SecondaryText,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(TRADE_PRICE_COLUMN_WEIGHT),
        )
        TapeText(
            text = tick?.let { TradeMath.displayGroupedAmount(it.quoteAmount) } ?: NO_VALUE,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(TRADE_AMOUNT_COLUMN_WEIGHT),
        )
    }
}

@Composable
private fun TapeText(text: String, color: Color, textAlign: TextAlign, modifier: Modifier) {
    Text(
        text = text,
        color = color,
        style = PRICE_STYLE,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** A print the buyer rested on is a seller crossing the spread, so the reference colours it red. */
private fun TradeTick.sideColor(): Color =
    if (takerSide == OrderSide.BUY) BuyGreen else SellRed
