package org.trading.project.ui.topup

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.ui.preview.PreviewScreen
import org.trading.project.ui.preview.previewState

@Preview(name = "Top up ready", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun TopUpScreenReadyPreview() {
    PreviewScreen {
        TopUpScreen(
            state = previewState().copy(topUpAmountInput = "500.00"),
            dispatch = {},
            onClose = {},
        )
    }
}

@Preview(name = "Top up error", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun TopUpScreenErrorPreview() {
    PreviewScreen {
        TopUpScreen(
            state = previewState().copy(message = "Enter an amount greater than zero"),
            dispatch = {},
            onClose = {},
        )
    }
}
