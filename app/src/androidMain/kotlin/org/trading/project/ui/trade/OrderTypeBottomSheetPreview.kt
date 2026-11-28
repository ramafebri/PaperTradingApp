package org.trading.project.ui.trade

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.domain.model.OrderType
import org.trading.project.ui.preview.PreviewBottomSheet

@Preview(name = "Order type sheet (limit)", widthDp = 412, heightDp = 600, showBackground = true)
@Composable
private fun OrderTypeBottomSheetLimitPreview() {
    PreviewBottomSheet {
        OrderTypeSheetContent(
            selectedOrderType = OrderType.LIMIT,
            onOrderTypeSelected = {},
        )
    }
}

@Preview(name = "Order type sheet (market)", widthDp = 412, heightDp = 600, showBackground = true)
@Composable
private fun OrderTypeBottomSheetMarketPreview() {
    PreviewBottomSheet {
        OrderTypeSheetContent(
            selectedOrderType = OrderType.MARKET,
            onOrderTypeSelected = {},
        )
    }
}
