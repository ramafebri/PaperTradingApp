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
    PreviewBottomSheet {
        ModifyOrderSheetContent(
            state = previewState().copy(
                modifyPriceInput = "94000.00",
                modifyQuantityInput = "0.01000000",
                modifyTotalInput = "940.00",
            ),
            order = previewLimitOrder(side = OrderSide.BUY),
            dispatch = {},
        )
    }
}
