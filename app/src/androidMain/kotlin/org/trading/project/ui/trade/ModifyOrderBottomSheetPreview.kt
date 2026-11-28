package org.trading.project.ui.trade

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.domain.model.OrderSide
import org.trading.project.ui.preview.PreviewBottomSheet
import org.trading.project.ui.preview.previewLimitOrder
import org.trading.project.ui.preview.previewState

@Preview(name = "Modify order sheet", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun ModifyOrderBottomSheetPreview() {
    val state = previewState().copy(
        modifyPriceInput = "94000.00",
        modifyQuantityInput = "0.01000000",
        modifyTotalInput = "940.00",
    )
    PreviewBottomSheet {
        ModifyOrderSheetContent(
            order = previewLimitOrder(side = OrderSide.BUY),
            currentPrice = state.latestPrice?.price,
            priceInput = state.modifyPriceInput,
            quantityInput = state.modifyQuantityInput,
            totalInput = state.modifyTotalInput,
            submitting = state.modifySubmitting,
            error = state.modifyError,
            wallet = state.wallet,
            dispatch = {},
        )
    }
}
