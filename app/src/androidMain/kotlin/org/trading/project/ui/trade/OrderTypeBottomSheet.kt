package org.trading.project.ui.trade

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.trading.project.domain.model.OrderType
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.TradingSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrderTypeSelector(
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
            OrderTypeSheetContent(
                selectedOrderType = selectedOrderType,
                onOrderTypeSelected = {
                    onOrderTypeSelected(it)
                    showBottomSheet = false
                },
            )
        }
    }
}

@Composable
internal fun OrderTypeSheetContent(
    selectedOrderType: OrderType,
    onOrderTypeSelected: (OrderType) -> Unit,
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
            onClick = { onOrderTypeSelected(OrderType.LIMIT) },
        )
        Spacer(modifier = Modifier.height(16.dp))
        OrderTypeOption(
            title = "Market",
            description = "Buy or Sell at the best available market price",
            selected = selectedOrderType == OrderType.MARKET,
            enabled = true,
            onClick = { onOrderTypeSelected(OrderType.MARKET) },
        )
        Spacer(modifier = Modifier.height(32.dp))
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
