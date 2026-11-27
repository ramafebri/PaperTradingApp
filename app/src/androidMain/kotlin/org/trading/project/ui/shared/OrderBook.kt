package org.trading.project.ui.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.model.OrderBookState
import org.trading.project.session.AppUiState
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

@Composable
fun OrderBookPanel(
    state: AppUiState,
    depth: Int,
    midPriceColor: Color,
    modifier: Modifier = Modifier,
    sideBySide: Boolean = false,
) {
    Column(modifier = modifier) {
        if (sideBySide) {
            SideBySideHeader()
        } else {
            StackedHeader()
        }
        Spacer(modifier = Modifier.height(8.dp))

        when (val orderBookState = state.orderBookState) {
            is OrderBookState.Loading -> {
                OrderBookLoading(depth, sideBySide)
            }
            is OrderBookState.Error -> {
                OrderBookError(orderBookState.message)
            }
            is OrderBookState.Ready -> {
                if (sideBySide) {
                    SideBySideOrderBookContent(
                        orderBook = orderBookState.orderBook,
                        depth = depth,
                    )
                } else {
                    OrderBookContent(
                        orderBook = orderBookState.orderBook,
                        currentPrice = state.latestPrice?.price,
                        midPriceColor = midPriceColor,
                        depth = depth,
                    )
                }
            }
        }
    }
}

@Composable
private fun StackedHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "Price\n(USD)",
            color = SecondaryText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        )
        Text(
            text = "Amount\n(BTC)",
            color = SecondaryText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun SideBySideHeader() {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Bid(USD)",
            color = SecondaryText,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "Ask(USD)",
            color = SecondaryText,
            fontSize = 12.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun OrderBookLoading(depth: Int, sideBySide: Boolean) {
    if (sideBySide) {
        Column(modifier = Modifier.fillMaxWidth()) {
            repeat(depth) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "—",
                        color = BuyGreen,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 2.dp),
                    )
                    Text(
                        text = "—",
                        color = SellRed,
                        fontSize = 13.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            repeat(depth) {
                OrderBookRow(price = "—", amount = "—", color = SecondaryText)
            }
        }
    }
}

@Composable
private fun OrderBookError(message: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Failed to load",
            color = SellRed,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = message,
            color = SecondaryText,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun OrderBookContent(
    orderBook: OrderBook,
    currentPrice: Decimal?,
    midPriceColor: Color,
    depth: Int,
) {
    val displayAsks = orderBook.asks.take(depth).reversed()
    val displayBids = orderBook.bids.take(depth)

    if (displayAsks.isEmpty()) {
        OrderBookRow(price = "—", amount = "—", color = SellRed)
    } else {
        displayAsks.forEach { level ->
            OrderBookRow(
                price = formatPrice(level.price),
                amount = formatAmount(level.quantity),
                color = SellRed,
            )
        }
    }

    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = currentPrice?.let { TradeMath.displayUsdAmount(it) } ?: "—",
        color = midPriceColor,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    currentPrice?.let {
        Text(
            text = "≈ ${TradeMath.displayUsdAmount(it)}",
            color = SecondaryText,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
    Spacer(modifier = Modifier.height(4.dp))

    if (displayBids.isEmpty()) {
        OrderBookRow(price = "—", amount = "—", color = BuyGreen)
    } else {
        displayBids.forEach { level ->
            OrderBookRow(
                price = formatPrice(level.price),
                amount = formatAmount(level.quantity),
                color = BuyGreen,
            )
        }
    }
}

@Composable
private fun SideBySideOrderBookContent(
    orderBook: OrderBook,
    depth: Int,
) {
    val displayBids = orderBook.bids.take(depth)
    val displayAsks = orderBook.asks.take(depth)

    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(depth) { index ->
            Row(modifier = Modifier.fillMaxWidth()) {
                val bid = displayBids.getOrNull(index)
                Text(
                    text = bid?.let { formatPrice(it.price) } ?: "",
                    color = BuyGreen,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 2.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                val ask = displayAsks.getOrNull(index)
                Text(
                    text = ask?.let { formatPrice(it.price) } ?: "",
                    color = SellRed,
                    fontSize = 13.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 2.dp),
                )
            }
        }
    }
}

private fun formatPrice(price: Decimal): String {
    return price.toPlainString().toDoubleOrNull()?.let {
        String.format(Locale.US, "%,.2f", it)
    } ?: price.toPlainString()
}

private fun formatAmount(amount: Decimal): String {
    return amount.toPlainString().toDoubleOrNull()?.let {
        String.format(Locale.US, "%.5f", it)
    } ?: amount.toPlainString()
}

@Composable
private fun OrderBookRow(
    price: String,
    amount: String,
    color: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = price,
            color = color,
            fontSize = 13.sp,
        )
        Text(
            text = amount,
            color = Color.White,
            fontSize = 13.sp,
        )
    }
}
