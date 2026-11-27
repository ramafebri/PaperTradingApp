package org.trading.project.ui.trade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.session.AppIntent
import org.trading.project.session.AppUiState
import org.trading.project.ui.shared.OrderBookPanel
import org.trading.project.ui.shared.StatusBanner
import org.trading.project.ui.theme.AccentYellow
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed
import org.trading.project.ui.theme.TradingSurface

@Composable
fun TradeScreen(state: AppUiState, dispatch: (AppIntent) -> Unit) {
    DisposableEffect(Unit) {
        onDispose { dispatch(AppIntent.DismissTradeFeedback) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Text("BTC/USD", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(10.dp))
        Row(modifier = Modifier
            .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .weight(0.6f)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BuySellToggle(
                    selectedSide = state.selectedSide,
                    onSideSelected = { dispatch(AppIntent.SelectSide(it)) },
                )
                OrderTypeSelector(
                    selectedOrderType = state.selectedOrderType,
                    onOrderTypeSelected = { dispatch(AppIntent.SelectOrderType(it)) },
                )
                if (state.selectedOrderType == OrderType.LIMIT) {
                    PriceInput(
                        state = state,
                        onPriceChanged = { dispatch(AppIntent.PriceChanged(it)) },
                    )
                }
                AmountInput(
                    state = state,
                    onAmountChanged = { dispatch(AppIntent.AmountChanged(it)) },
                )
                if (state.selectedOrderType == OrderType.LIMIT) {
                    TotalInput(
                        state = state,
                        onTotalChanged = { dispatch(AppIntent.TotalChanged(it)) },
                    )
                }
                PercentageButtons(
                    onPresetSelected = { dispatch(AppIntent.ApplyPreset(it)) },
                )
                AvailableBalance(state = state)
                TradeActionButton(
                    state = state,
                    onSubmit = { dispatch(AppIntent.SubmitOrder) },
                )

                Row(modifier = Modifier.height(50.dp)) {
                    state.lastFill?.let {
                        StatusBanner(
                            "${it.side.name} filled: ${TradeMath.displayBtc(it.btcQuantity)} BTC at $${TradeMath.displayUsd(it.executionPrice)}",
                            BuyGreen,
                        )
                    }
                }
            }
            OrderBookPanel(
                state = state,
                depth = TRADE_ORDER_BOOK_DEPTH,
                midPriceColor = if (state.selectedSide == OrderSide.BUY) SellRed else BuyGreen,
                modifier = Modifier
                    .weight(0.4f)
                    .padding(end = 16.dp, top = 8.dp),
            )
        }

        HorizontalDivider(color = TradingSurface, thickness = 3.dp)
        OpenOrdersSection(state = state, dispatch = dispatch)
    }

    state.modifyOrderId?.let { orderId ->
        state.openOrders.find { it.localOrderId == orderId }?.let { order ->
            ModifyOrderBottomSheet(
                state = state,
                order = order,
                dispatch = dispatch,
            )
        }
    }
}

@Composable
private fun BuySellToggle(
    selectedSide: OrderSide,
    onSideSelected: (OrderSide) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(TradingSurface),
    ) {
        OrderSide.entries.forEach { side ->
            val isSelected = selectedSide == side
            val backgroundColor = when {
                isSelected && side == OrderSide.BUY -> BuyGreen
                isSelected && side == OrderSide.SELL -> SellRed
                else -> Color.Transparent
            }
            val textColor = if (isSelected) Color.White else SecondaryText

            TextButton(
                onClick = { onSideSelected(side) },
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(backgroundColor),
            ) {
                Text(
                    text = side.name.lowercase().replaceFirstChar { it.uppercase() },
                    color = textColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderTypeSelector(
    selectedOrderType: OrderType,
    onOrderTypeSelected: (OrderType) -> Unit,
) {
    var showBottomSheet by rememberSaveable { mutableStateOf(false) }

    Button(
        onClick = { showBottomSheet = true },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = TradingSurface,
            contentColor = Color.White,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedOrderType.name.lowercase().replaceFirstChar { it.uppercase() },
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Select order type",
                tint = SecondaryText,
            )
        }
    }

    if (showBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBottomSheet = false },
            sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
            containerColor = TradingSurface,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Order Type",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(24.dp))

                OrderTypeOption(
                    title = "Limit",
                    description = "Buy or Sell at a specific price or better.",
                    selected = selectedOrderType == OrderType.LIMIT,
                    enabled = true,
                    onClick = {
                        onOrderTypeSelected(OrderType.LIMIT)
                        showBottomSheet = false
                    },
                )
                Spacer(modifier = Modifier.height(16.dp))
                OrderTypeOption(
                    title = "Market",
                    description = "Buy or Sell at the best available market price",
                    selected = selectedOrderType == OrderType.MARKET,
                    enabled = true,
                    onClick = {
                        onOrderTypeSelected(OrderType.MARKET)
                        showBottomSheet = false
                    },
                )
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun OrderTypeOption(
    title: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val contentColor = if (enabled) Color.White else SecondaryText
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = contentColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = description,
                    color = SecondaryText,
                    fontSize = 14.sp,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun AmountInput(
    state: AppUiState,
    onAmountChanged: (String) -> Unit,
) {
    val isBuy = state.selectedSide == OrderSide.BUY
    val isLimit = state.selectedOrderType == OrderType.LIMIT
    val label = when {
        isLimit -> "Amount"
        isBuy -> "Total"
        else -> "Amount"
    }
    val currency = when {
        isLimit -> "BTC"
        isBuy -> "USD"
        else -> "BTC"
    }

    OutlinedTextField(
        value = state.amountInput,
        onValueChange = onAmountChanged,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        trailingIcon = {
            Text(
                text = currency,
                color = SecondaryText,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(end = 12.dp),
            )
        },
        isError = state.inputError != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = TradingSurface,
            focusedContainerColor = TradingSurface,
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = AccentYellow,
        ),
    )
}

@Composable
private fun PriceInput(
    state: AppUiState,
    onPriceChanged: (String) -> Unit,
) {
    OutlinedTextField(
        value = state.priceInput,
        onValueChange = onPriceChanged,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Price") },
        trailingIcon = {
            Text(
                text = "USD",
                color = SecondaryText,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(end = 12.dp),
            )
        },
        isError = state.priceInputError != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = TradingSurface,
            focusedContainerColor = TradingSurface,
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = AccentYellow,
        ),
    )
}

@Composable
private fun TotalInput(
    state: AppUiState,
    onTotalChanged: (String) -> Unit,
) {
    OutlinedTextField(
        value = state.totalInput,
        onValueChange = onTotalChanged,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Total") },
        trailingIcon = {
            Text(
                text = "USD",
                color = SecondaryText,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(end = 12.dp),
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = TradingSurface,
            focusedContainerColor = TradingSurface,
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = AccentYellow,
        ),
    )
}

@Composable
private fun PercentageButtons(
    onPresetSelected: (AmountPreset) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AmountPreset.entries
            .filter { it != AmountPreset.THREE_QUARTERS }
            .forEach { preset ->
                val label = if (preset == AmountPreset.MAX) {
                    "Max"
                } else {
                    "${preset.numerator * 100 / preset.denominator}%"
                }
                TextButton(
                    onClick = { onPresetSelected(preset) },
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(TradingSurface),
                ) {
                    Text(
                        text = label,
                        color = SecondaryText,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
    }
}

@Composable
private fun AvailableBalance(state: AppUiState) {
    val isBuy = state.selectedSide == OrderSide.BUY
    val balance = if (isBuy) {
        state.wallet?.usdBalance?.let { "${TradeMath.displayUsd(it)} USD" } ?: "—"
    } else {
        state.wallet?.btcBalance?.let { "${TradeMath.displayBtc(it)} BTC" } ?: "—"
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
            text = balance,
            color = Color.White,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun TradeActionButton(
    state: AppUiState,
    onSubmit: () -> Unit,
) {
    val isBuy = state.selectedSide == OrderSide.BUY
    val buttonColor = if (isBuy) BuyGreen else SellRed
    val buttonText = when {
        state.submitting -> "Submitting…"
        isBuy -> "Buy BTC"
        else -> "Sell BTC"
    }

    Button(
        onClick = onSubmit,
        enabled = state.canSubmitOrder,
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

private const val TRADE_ORDER_BOOK_DEPTH = 10

@Composable
private fun OpenOrdersSection(state: AppUiState, dispatch: (AppIntent) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Open Orders (${state.openOrders.size})",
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
            if (state.openOrders.isNotEmpty()) {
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
        if (state.openOrders.isEmpty()) {
            EmptyState(state = state)
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.openOrders.forEach { order ->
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
private fun EmptyState(state: AppUiState) {
    val isBuy = state.selectedSide == OrderSide.BUY
    val balance = state.wallet?.let { wallet ->
        if (isBuy) wallet.usdBalance else wallet.btcBalance
    }
    val isZeroBalance = balance == null || balance.isZero()
    val currency = if (isBuy) "USD" else "BTC"
    val displayBalance = balance?.let {
        if (isBuy) TradeMath.displayUsd(it) else TradeMath.displayBtc(it)
    } ?: "0.00"

    if (isZeroBalance) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Available Funds: $displayBalance $currency",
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
