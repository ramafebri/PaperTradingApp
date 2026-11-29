package org.trading.project.ui.trade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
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
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Wallet
import org.trading.project.session.AppIntent
import org.trading.project.ui.theme.AccentYellow
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed
import org.trading.project.ui.theme.TradingSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModifyOrderBottomSheet(
    order: LimitOrder,
    currentPrice: Decimal?,
    priceInput: String,
    quantityInput: String,
    totalInput: String,
    submitting: Boolean,
    error: String?,
    wallet: Wallet?,
    dispatch: (AppIntent) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = { dispatch(AppIntent.DismissModifyOrder) },
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        containerColor = TradingSurface,
    ) {
        ModifyOrderSheetContent(
            order = order,
            currentPrice = currentPrice,
            priceInput = priceInput,
            quantityInput = quantityInput,
            totalInput = totalInput,
            submitting = submitting,
            error = error,
            wallet = wallet,
            dispatch = dispatch,
        )
    }
}

@Composable
internal fun ModifyOrderSheetContent(
    order: LimitOrder,
    currentPrice: Decimal?,
    priceInput: String,
    quantityInput: String,
    totalInput: String,
    submitting: Boolean,
    error: String?,
    wallet: Wallet?,
    dispatch: (AppIntent) -> Unit,
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp)
            .padding(bottom = 10.dp)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ModifyOrderHeader(onDismiss = { dispatch(AppIntent.DismissModifyOrder) })
        ModifyOrderSummary(order = order)

        InfoRow(label = "Current price", value = currentPrice?.let { TradeMath.displayUsdAmount(it) } ?: "—")
        InfoRow(label = "Price", value = TradeMath.displayUsdAmount(order.limitPrice))
        InfoRow(label = "Order quantity", value = "${TradeMath.displayBtc(order.quantity)} BTC")

        ModifyInputField(
            label = "Price (USD)",
            value = priceInput,
            onValueChange = { dispatch(AppIntent.ModifyPriceChanged(it)) },
        )

        ModifyInputField(
            label = "Order quantity (BTC)",
            value = quantityInput,
            onValueChange = { dispatch(AppIntent.ModifyQuantityChanged(it)) },
        )

        ModifyAmountPresets(dispatch = dispatch)

        ModifyInputField(
            label = "Total (USD)",
            value = totalInput,
            onValueChange = { dispatch(AppIntent.ModifyTotalChanged(it)) },
        )

        InfoRow(label = "Available", value = availableBalance(wallet = wallet, order = order))

        error?.let { message ->
            Text(
                text = message,
                color = SellRed,
                fontSize = 14.sp,
            )
        }

        ConfirmModifyButton(
            submitting = submitting,
            price = priceInput,
            quantity = quantityInput,
            dispatch = dispatch,
        )
    }
}

@Composable
private fun ModifyOrderHeader(onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Modify order",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close",
                tint = SecondaryText,
            )
        }
    }
}

@Composable
private fun ModifyOrderSummary(order: LimitOrder) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "BTC/USD",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
        ModifyBadge(
            text = order.side.name.lowercase().replaceFirstChar { it.uppercase() },
            color = if (order.side == OrderSide.BUY) BuyGreen else SellRed,
        )
        ModifyBadge(text = "Limit", color = SecondaryText)
    }
}

@Composable
private fun ModifyAmountPresets(dispatch: (AppIntent) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AmountPreset.entries.forEach { preset ->
            TextButton(
                onClick = { dispatch(AppIntent.ModifyApplyPreset(preset)) },
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2B3139)),
            ) {
                Text(
                    text = presetLabel(preset),
                    color = SecondaryText,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ConfirmModifyButton(
    submitting: Boolean,
    price: String,
    quantity: String,
    dispatch: (AppIntent) -> Unit,
) {
    Button(
        onClick = { dispatch(AppIntent.ConfirmModifyOrder) },
        enabled = !submitting && price.isNotEmpty() && quantity.isNotEmpty(),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White,
            contentColor = Color.Black,
            disabledContainerColor = Color.White.copy(alpha = 0.4f),
        ),
    ) {
        Text(
            text = if (submitting) "Confirming…" else "Confirm",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun presetLabel(preset: AmountPreset): String =
    if (preset == AmountPreset.MAX) {
        "Max"
    } else {
        "${preset.numerator * 100 / preset.denominator}%"
    }

private fun availableBalance(wallet: Wallet?, order: LimitOrder): String = when (order.side) {
    OrderSide.BUY -> wallet?.usdBalance?.let { TradeMath.displayUsdAmount(it) } ?: "—"
    OrderSide.SELL -> wallet?.btcBalance?.let { "${TradeMath.displayBtc(it)} BTC" } ?: "—"
}

@Composable
private fun ModifyBadge(text: String, color: Color) {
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
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, color = SecondaryText, fontSize = 14.sp)
        Text( modifier = Modifier.padding(start = 8.dp), text = value, color = Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun ModifyInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = Color(0xFF2B3139),
            focusedContainerColor = Color(0xFF2B3139),
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = AccentYellow,
        ),
    )
}
