package org.trading.project.ui.trade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Wallet
import org.trading.project.session.AppIntent
import org.trading.project.ui.theme.AccentYellow
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.TradingSurface

@Composable
internal fun OpenOrdersSection(
    openOrders: List<LimitOrder>,
    side: OrderSide,
    wallet: Wallet?,
    dispatch: (AppIntent) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Open Orders (${openOrders.size})",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(3.dp)
                        .background(AccentYellow),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (openOrders.isNotEmpty()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    TextButton(
                        onClick = { dispatch(AppIntent.CancelAllLimitOrders) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(TradingSurface),
                    ) {
                        Text(
                            text = "Cancel all",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
        if (openOrders.isEmpty()) {
            EmptyState(side = side, wallet = wallet)
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                openOrders.forEach { order ->
                    LimitOrderCard(
                        order = order,
                        onModify = { dispatch(AppIntent.ModifyLimitOrder(order.localOrderId)) },
                        onCancel = { dispatch(AppIntent.CancelLimitOrder(order.localOrderId)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(side: OrderSide, wallet: Wallet?) {
    val isBuy = side == OrderSide.BUY
    val balance = wallet?.let { if (isBuy) it.usdBalance else it.btcBalance }
    val isZeroBalance = balance == null || balance.isZero()
    val displayBalance = balance?.let {
        if (isBuy) TradeMath.displayUsdAmount(it) else "${TradeMath.displayBtc(it)} BTC"
    } ?: if (isBuy) "\$0.00" else "0.00000000 BTC"

    if (isZeroBalance) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Available Funds: $displayBalance",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Transfer funds to your Spot wallet to trade",
                color = SecondaryText,
                fontSize = 14.sp,
            )
        }
    }
}
