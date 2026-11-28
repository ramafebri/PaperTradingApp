package org.trading.project.ui.trade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.ui.theme.AccentYellow
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed
import org.trading.project.ui.theme.TradingSurface

@Composable
internal fun BuySellToggle(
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

@Composable
internal fun AmountInput(
    side: OrderSide,
    orderType: OrderType,
    value: String,
    isError: Boolean,
    onAmountChanged: (String) -> Unit,
) {
    val isBuy = side == OrderSide.BUY
    val isLimit = orderType == OrderType.LIMIT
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
        value = value,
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
        isError = isError,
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
internal fun PriceInput(
    value: String,
    isError: Boolean,
    onPriceChanged: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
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
        isError = isError,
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
internal fun TotalInput(
    value: String,
    onTotalChanged: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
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
internal fun PercentageButtons(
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
