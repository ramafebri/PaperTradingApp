package org.trading.project.ui.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.model.OrderBookLevel
import org.trading.project.domain.model.OrderBookState
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

private const val QUANTITY_COLUMN_WEIGHT = 0.27f
private const val PRICE_COLUMN_WEIGHT = 0.23f
private val QUANTITY_STYLE = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum")
private val PRICE_STYLE = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum")
private val HEADER_STYLE = TextStyle(fontSize = 10.sp, fontFeatureSettings = "tnum")

@Composable
fun OrderBookPanel(
    orderBookState: OrderBookState,
    currentPrice: Decimal?,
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

        when (orderBookState) {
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
                        currentPrice = currentPrice,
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
            style = PRICE_STYLE,
            lineHeight = 16.sp,
        )
        Text(
            text = "Amount\n(BTC)",
            color = SecondaryText,
            style = PRICE_STYLE,
            lineHeight = 16.sp,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun SideBySideHeader() {
    Row(modifier = Modifier.fillMaxWidth()) {
        HeaderLabel("Amount (BTC)", TextAlign.Start, Modifier.weight(QUANTITY_COLUMN_WEIGHT))
        HeaderLabel("Bid (USD)", TextAlign.Start, Modifier.weight(PRICE_COLUMN_WEIGHT))
        HeaderLabel("Ask (USD)", TextAlign.Start, Modifier.weight(PRICE_COLUMN_WEIGHT))
        HeaderLabel("Amount (BTC)", TextAlign.End, Modifier.weight(QUANTITY_COLUMN_WEIGHT))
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
private fun OrderBookLoading(depth: Int, sideBySide: Boolean) {
    if (sideBySide) {
        Column(modifier = Modifier.fillMaxWidth()) {
            repeat(depth) {
                SideBySideLevelRow(
                    bidQuantity = "",
                    bidPrice = "—",
                    askPrice = "—",
                    askQuantity = "",
                )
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
    val displayAsks = availableLevels(orderBook.asks).take(depth).reversed()
    val displayBids = availableLevels(orderBook.bids).take(depth)

    if (displayAsks.isEmpty()) {
        OrderBookRow(price = "—", amount = "—", color = SellRed)
    } else {
        displayAsks.forEach { level ->
            OrderBookRow(
                price = TradeMath.displayUsdAmount(level.price),
                amount = TradeMath.displayBtcAmount(level.quantity),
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
    Spacer(modifier = Modifier.height(4.dp))

    if (displayBids.isEmpty()) {
        OrderBookRow(price = "—", amount = "—", color = BuyGreen)
    } else {
        displayBids.forEach { level ->
            OrderBookRow(
                price = TradeMath.displayUsdAmount(level.price),
                amount = TradeMath.displayBtcAmount(level.quantity),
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
    val displayBids = availableLevels(orderBook.bids).take(depth)
    val displayAsks = availableLevels(orderBook.asks).take(depth)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Always render `depth` rows so a thin or empty side cannot change the panel height.
        repeat(depth) { index ->
            val bid = displayBids.getOrNull(index)
            val ask = displayAsks.getOrNull(index)
            SideBySideLevelRow(
                bidQuantity = bid?.let { TradeMath.displayBtcAmount(it.quantity) }.orEmpty(),
                bidPrice = bid?.let { TradeMath.displayUsdAmount(it.price) }.orEmpty(),
                askPrice = ask?.let { TradeMath.displayUsdAmount(it.price) }.orEmpty(),
                askQuantity = ask?.let { TradeMath.displayBtcAmount(it.quantity) }.orEmpty(),
            )
        }
    }
}

/** Drops any level without resting size, which a stale diff could leave behind. */
private fun availableLevels(levels: List<OrderBookLevel>): List<OrderBookLevel> =
    levels.filter { it.quantity.isPositive() }

@Composable
private fun SideBySideLevelRow(
    bidQuantity: String,
    bidPrice: String,
    askPrice: String,
    askQuantity: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
    ) {
        LevelText(
            text = bidQuantity,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            style = QUANTITY_STYLE,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(QUANTITY_COLUMN_WEIGHT),
        )
        LevelText(
            text = bidPrice,
            color = BuyGreen,
            style = PRICE_STYLE,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(PRICE_COLUMN_WEIGHT),
        )
        LevelText(
            text = askPrice,
            color = SellRed,
            style = PRICE_STYLE,
            textAlign = TextAlign.Start,
            modifier = Modifier.weight(PRICE_COLUMN_WEIGHT),
        )
        LevelText(
            text = askQuantity,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            style = QUANTITY_STYLE,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(QUANTITY_COLUMN_WEIGHT),
        )
    }
}

@Composable
private fun LevelText(
    text: String,
    color: Color,
    style: TextStyle,
    textAlign: TextAlign,
    modifier: Modifier,
) {
    Text(
        text = text,
        color = color,
        style = style,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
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
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
        )
    }
}
