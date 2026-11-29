package org.trading.project.ui.trade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.OrderSide
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed
import org.trading.project.ui.theme.TradingSurface

@Composable
fun LimitOrderCard(
    order: LimitOrder,
    onModify: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TradingSurface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "BTC/USD",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = formatOrderTimestamp(order.createdAt),
                color = SecondaryText,
                fontSize = 12.sp,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OrderBadge(
                text = order.side.name.lowercase().replaceFirstChar { it.uppercase() },
                color = if (order.side == OrderSide.BUY) BuyGreen else SellRed,
            )
            OrderBadge(text = "Limit", color = SecondaryText)
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            OrderField(
                label = "Order price(USD)",
                value = TradeMath.displayUsdAmount(order.limitPrice),
                modifier = Modifier.weight(1f),
            )
            OrderField(
                label = "Order value(USD)",
                value = TradeMath.displayUsdAmount(order.usdValue),
                modifier = Modifier.weight(1f),
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            OrderField(
                label = "Filled quantity(BTC)",
                value = TradeMath.displayBtc(order.filledQuantity),
                modifier = Modifier.weight(1f),
            )
            OrderField(
                label = "Order quantity(BTC)",
                value = TradeMath.displayBtc(order.quantity),
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OrderActionButton(text = "Modify", onClick = onModify, modifier = Modifier.weight(1f))
            OrderActionButton(text = "Cancel", onClick = onCancel, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun OrderBadge(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun OrderField(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, color = SecondaryText, fontSize = 12.sp)
        Text(text = value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun OrderActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF2B3139)),
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun formatOrderTimestamp(instant: Instant): String {
    val dateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    fun Int.twoDigits() = toString().padStart(2, '0')
    return "${dateTime.date} ${dateTime.hour.twoDigits()}:${dateTime.minute.twoDigits()}:${dateTime.second.twoDigits()}"
}
