package org.trading.project.ui.withdraw

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.ui.preview.PreviewScreen
import org.trading.project.ui.preview.previewState

@Preview(name = "Withdraw ready", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun WithdrawScreenReadyPreview() {
    PreviewScreen {
        WithdrawScreen(
            state = previewState().copy(withdrawAmountInput = "250.00"),
            dispatch = {},
            onClose = {},
        )
    }
}

@Preview(name = "Withdraw insufficient balance", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun WithdrawScreenInsufficientBalancePreview() {
    PreviewScreen {
        WithdrawScreen(
            state = previewState().copy(
                withdrawAmountInput = "25000.00",
                message = "Amount exceeds available USD balance",
            ),
            dispatch = {},
            onClose = {},
        )
    }
}
