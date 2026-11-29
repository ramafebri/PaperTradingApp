package org.trading.project.ui.trade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Wallet
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

@Composable
internal fun AvailableBalance(side: OrderSide, wallet: Wallet?) {
    val isBuy = side == OrderSide.BUY
    val balance = if (isBuy) {
        wallet?.usdBalance?.let { TradeMath.displayUsdAmount(it) } ?: "—"
    } else {
        wallet?.btcBalance?.let { "${TradeMath.displayBtc(it)} BTC" } ?: "—"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "Available",
            color = SecondaryText,
            fontSize = 14.sp,
        )
        Text(
            modifier = Modifier.padding(start = 8.dp),
            text = balance,
            color = Color.White,
            fontSize = 14.sp,
        )
    }
}

@Composable
internal fun TradeActionButton(
    side: OrderSide,
    canSubmitOrder: Boolean,
    submitting: Boolean,
    onSubmit: () -> Unit,
) {
    val isBuy = side == OrderSide.BUY
    val buttonColor = if (isBuy) BuyGreen else SellRed
    val buttonText = when {
        submitting -> "Submitting…"
        isBuy -> "Buy BTC"
        else -> "Sell BTC"
    }

    Button(
        onClick = onSubmit,
        enabled = canSubmitOrder,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = buttonColor,
            disabledContainerColor = buttonColor.copy(alpha = 0.4f),
        ),
    ) {
        Text(
            text = buttonText,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}
