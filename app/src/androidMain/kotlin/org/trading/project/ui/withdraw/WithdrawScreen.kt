package org.trading.project.ui.withdraw

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.trading.project.domain.math.TradeMath
import org.trading.project.session.AppIntent
import org.trading.project.session.AppUiState
import org.trading.project.ui.shared.MetricRow
import org.trading.project.ui.shared.StatusBanner
import org.trading.project.ui.shared.TradingCard
import org.trading.project.ui.theme.SellRed

@Composable
fun WithdrawScreen(state: AppUiState, dispatch: (AppIntent) -> Unit, onClose: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Withdraw USD", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onClose) { Text("Close") }
        }
        TradingCard {
            MetricRow("Current USD balance", state.wallet?.usdBalance?.let(TradeMath::displayUsd) ?: "—")
        }
        OutlinedTextField(
            value = state.withdrawAmountInput,
            onValueChange = { dispatch(AppIntent.WithdrawAmountChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("USD amount") },
            isError = state.withdrawInputError != null,
            supportingText = { state.withdrawInputError?.let { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        state.message?.let { StatusBanner(it, SellRed) }
        Button(
            onClick = { dispatch(AppIntent.ConfirmWithdraw) },
            enabled = state.canConfirmWithdraw,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (state.withdrawSubmitting) "Processing…" else "Confirm Withdraw") }
    }
}
